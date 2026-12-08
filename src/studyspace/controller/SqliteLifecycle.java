package studyspace.controller;

import studyspace.db.SqlTime;
import studyspace.domain.Reservation;
import studyspace.domain.TimeSlot;
import studyspace.ui.port.WaitlistService.ActionResult;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite implementation of the reservation and waitlist lifecycle.
 * All statements use the connection owned by the caller's transaction.
 */
public final class SqliteLifecycle implements Lifecycle {

    private record QueueEntry(long id, String studentId) { }

    private record ReleasedSeat(long seatId, LocalDate date, int slotNo) { }

    private record PendingHold(
            long id,
            long entryId,
            long seatId,
            LocalDate date,
            int slotNo,
            LocalDateTime expiresAt,
            LocalDateTime slotEnd) { }

    private record ReservationRecord(
            long id,
            long seatId,
            LocalDate date,
            int slotNo,
            LocalDateTime deadline,
            LocalDateTime slotEnd,
            String status) { }

    private record HoldRecord(
            long id,
            long entryId,
            long seatId,
            String studentId,
            String roomId,
            LocalDate date,
            int slotNo,
            String holdStatus,
            String entryStatus,
            LocalDateTime expiresAt,
            LocalTime slotStart,
            LocalTime slotEnd,
            boolean seatEnabled) { }

    @Override
    public void processExpired(Connection c, LocalDateTime now) throws SQLException {
        expireEndedWaitlists(c, now);

        List<ReleasedSeat> releasedSeats = new ArrayList<>();
        expireReservations(c, now, releasedSeats);
        expirePendingHolds(c, now, releasedSeats);

        for (ReleasedSeat seat : releasedSeats) {
            releaseSeat(c, seat.seatId(), seat.date(), seat.slotNo(), now);
        }
    }

    @Override
    public void releaseSeat(
            Connection c,
            long seatId,
            LocalDate date,
            int slotNo,
            LocalDateTime now) throws SQLException {

        String roomId;
        try (PreparedStatement p = c.prepareStatement(
                "SELECT room_id,enabled FROM seats WHERE seat_id=?")) {
            p.setLong(1, seatId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next() || r.getInt(2) == 0) return;
                roomId = r.getString(1);
            }
        }

        LocalTime slotStart;
        LocalTime slotEndTime;
        try (PreparedStatement p = c.prepareStatement(
                "SELECT start_time,end_time FROM time_slots WHERE slot_no=?")) {
            p.setInt(1, slotNo);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return;
                slotStart = LocalTime.parse(r.getString(1));
                slotEndTime = LocalTime.parse(r.getString(2));
            }
        }

        LocalDateTime slotEnd = date.atTime(slotEndTime);
        if (!now.isBefore(slotEnd) || now.plusMinutes(25).isAfter(slotEnd)) {
            return;
        }
        if (!seatAvailable(c, seatId, date, slotNo, -1)) return;

        List<QueueEntry> queue = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("""
                SELECT entry_id,student_id
                FROM waitlist_entries
                WHERE room_id=? AND booking_date=? AND slot_no=? AND status='WAITING'
                ORDER BY registered_at,entry_id
                """)) {
            p.setString(1, roomId);
            p.setString(2, date.toString());
            p.setInt(3, slotNo);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    queue.add(new QueueEntry(r.getLong(1), r.getString(2)));
                }
            }
        }

        for (QueueEntry entry : queue) {
            if (!eligible(c, entry.studentId(), date, slotNo)) {
                update(c, """
                        UPDATE waitlist_entries SET status='INELIGIBLE'
                        WHERE entry_id=? AND status='WAITING'
                        """, entry.id());
                continue;
            }

            LocalDateTime expiresAt = now.plusMinutes(15);
            long holdId = insert(c, """
                    INSERT INTO temporary_seat_holds
                        (entry_id,seat_id,booking_date,slot_no,
                         hold_start_time,expiration_time,status)
                    VALUES(?,?,?,?,?,?,'PENDING')
                    """,
                    entry.id(), seatId, date.toString(), slotNo,
                    SqlTime.format(now), SqlTime.format(expiresAt));

            if (update(c, """
                    UPDATE waitlist_entries SET status='HOLD_OFFERED'
                    WHERE entry_id=? AND status='WAITING'
                    """, entry.id()) != 1) {
                throw new SQLException("Waitlist entry changed while creating hold");
            }

            update(c, """
                    INSERT INTO notifications
                        (student_id,hold_id,created_at,title,message)
                    VALUES(?,?,?,?,?)
                    """,
                    entry.studentId(), holdId, SqlTime.format(now),
                    "候補座位保留通知",
                    BackendContext.roomName(c, new studyspace.dao.CatalogDao(), roomId)
                            + " 的座位已為你保留（" + date + " Slot " + slotNo
                            + "）。請於 " + BackendContext.display(expiresAt) + " 前確認。");
            return;
        }
    }

    @Override
    public ActionResult acceptWaitlistOffer(
            Connection c,
            String studentId,
            long holdId,
            LocalDateTime now) throws SQLException {

        HoldRecord hold = findHold(c, holdId);
        if (hold == null || !studentId.equals(hold.studentId())) {
            return ActionResult.fail("找不到此候補保留");
        }
        if (!"PENDING".equals(hold.holdStatus())
                || !"HOLD_OFFERED".equals(hold.entryStatus())) {
            return ActionResult.fail("此候補保留已失效或已處理");
        }

        LocalDateTime slotEnd = hold.date().atTime(hold.slotEnd());
        if (!now.isBefore(slotEnd)) {
            expireHold(c, hold, "SLOT_ENDED");
            return ActionResult.fail("時段已結束，候補保留失效");
        }

        if (!now.isBefore(hold.expiresAt())) {
            expireHold(c, hold, "HOLD_EXPIRED");
            releaseSeat(c, hold.seatId(), hold.date(), hold.slotNo(), now);
            return ActionResult.fail("候補確認期限已過");
        }

        if (!eligible(c, studentId, hold.date(), hold.slotNo())) {
            invalidateHold(c, hold);
            releaseSeat(c, hold.seatId(), hold.date(), hold.slotNo(), now);
            return ActionResult.fail("資格不符，候補已失效");
        }

        if (!hold.seatEnabled()
                || !seatAvailable(c, hold.seatId(), hold.date(),
                                  hold.slotNo(), hold.id())) {
            update(c, """
                    UPDATE temporary_seat_holds SET status='CANCELLED'
                    WHERE hold_id=? AND status='PENDING'
                    """, hold.id());
            update(c, """
                    UPDATE waitlist_entries SET status='WAITING'
                    WHERE entry_id=? AND status='HOLD_OFFERED'
                    """, hold.entryId());
            releaseSeat(c, hold.seatId(), hold.date(), hold.slotNo(), now);
            return ActionResult.fail("保留座位目前不可使用，請重新查看候補狀態");
        }

        LocalDateTime slotStart = hold.date().atTime(hold.slotStart());
        LocalDateTime deadline;
        if (now.isBefore(slotStart)) {
            deadline = Reservation.ordinaryDeadline(
                    hold.date(),
                    new TimeSlot(hold.slotNo(), hold.slotStart(), hold.slotEnd()));
        } else {
            // Matches the current DemoBackend rule: equality counts as after start.
            deadline = now.plusMinutes(10);
            if (deadline.isAfter(slotEnd)) deadline = slotEnd;
        }

        if (update(c, """
                UPDATE temporary_seat_holds SET status='ACCEPTED'
                WHERE hold_id=? AND status='PENDING'
                """, hold.id()) != 1) {
            throw new SQLException("Hold state changed while accepting offer");
        }

        insert(c, """
                INSERT INTO reservations
                    (student_id,seat_id,booking_date,slot_no,created_at,
                     check_in_deadline,source_hold_id,status)
                VALUES(?,?,?,?,?,?,?,'RESERVED')
                """,
                studentId, hold.seatId(), hold.date().toString(),
                hold.slotNo(), SqlTime.format(now),
                SqlTime.format(deadline), hold.id());

        if (update(c, """
                UPDATE waitlist_entries SET status='CONFIRMED'
                WHERE entry_id=? AND status='HOLD_OFFERED'
                """, hold.entryId()) != 1) {
            throw new SQLException("Waitlist entry changed while accepting offer");
        }

        update(c, """
                INSERT INTO notifications
                    (student_id,hold_id,created_at,title,message)
                VALUES(?,NULL,?,?,?)
                """,
                studentId, SqlTime.format(now), "候補確認成功",
                "候補已轉為正式預約，請於 "
                        + BackendContext.display(deadline) + " 前報到。");

        return ActionResult.ok(
                "候補確認成功，請於 " + BackendContext.display(deadline) + " 前報到。");
    }

    private void expireEndedWaitlists(Connection c, LocalDateTime now)
            throws SQLException {
        List<Long> entryIds = new ArrayList<>();

        try (PreparedStatement p = c.prepareStatement("""
                SELECT e.entry_id,e.booking_date,t.end_time
                FROM waitlist_entries e
                JOIN time_slots t ON t.slot_no=e.slot_no
                WHERE e.status IN ('WAITING','HOLD_OFFERED')
                """);
             ResultSet r = p.executeQuery()) {
            while (r.next()) {
                LocalDate date = LocalDate.parse(r.getString(2));
                LocalDateTime end = date.atTime(LocalTime.parse(r.getString(3)));
                if (!now.isBefore(end)) entryIds.add(r.getLong(1));
            }
        }

        for (long entryId : entryIds) {
            update(c, """
                    UPDATE temporary_seat_holds SET status='EXPIRED'
                    WHERE entry_id=? AND status='PENDING'
                    """, entryId);
            update(c, """
                    UPDATE waitlist_entries SET status='SLOT_ENDED'
                    WHERE entry_id=? AND status IN ('WAITING','HOLD_OFFERED')
                    """, entryId);
        }
    }

    private void expireReservations(
            Connection c, LocalDateTime now, List<ReleasedSeat> released)
            throws SQLException {
        List<ReservationRecord> reservations = new ArrayList<>();

        try (PreparedStatement p = c.prepareStatement("""
                SELECT r.reservation_id,r.seat_id,r.booking_date,r.slot_no,
                       r.check_in_deadline,r.status,t.end_time
                FROM reservations r
                JOIN time_slots t ON t.slot_no=r.slot_no
                WHERE r.status IN ('RESERVED','CHECKED_IN')
                """);
             ResultSet r = p.executeQuery()) {
            while (r.next()) {
                LocalDate date = LocalDate.parse(r.getString(3));
                reservations.add(new ReservationRecord(
                        r.getLong(1), r.getLong(2), date, r.getInt(4),
                        SqlTime.parse(r.getString(5)),
                        date.atTime(LocalTime.parse(r.getString(7))),
                        r.getString(6)));
            }
        }

        for (ReservationRecord reservation : reservations) {
            if ("CHECKED_IN".equals(reservation.status())) {
                if (!now.isBefore(reservation.slotEnd())) {
                    update(c, """
                            UPDATE reservations SET status='COMPLETED'
                            WHERE reservation_id=? AND status='CHECKED_IN'
                            """, reservation.id());
                }
            } else if (!now.isBefore(reservation.deadline())
                    || !now.isBefore(reservation.slotEnd())) {
                update(c, """
                        UPDATE reservations SET status='NO_SHOW'
                        WHERE reservation_id=? AND status='RESERVED'
                        """, reservation.id());
                released.add(new ReleasedSeat(
                        reservation.seatId(),
                        reservation.date(),
                        reservation.slotNo()));
            }
        }
    }

    private void expirePendingHolds(
            Connection c, LocalDateTime now, List<ReleasedSeat> released)
            throws SQLException {
        List<PendingHold> holds = new ArrayList<>();

        try (PreparedStatement p = c.prepareStatement("""
                SELECT h.hold_id,h.entry_id,h.seat_id,h.booking_date,h.slot_no,
                       h.expiration_time,t.end_time
                FROM temporary_seat_holds h
                JOIN time_slots t ON t.slot_no=h.slot_no
                WHERE h.status='PENDING'
                """);
             ResultSet r = p.executeQuery()) {
            while (r.next()) {
                LocalDate date = LocalDate.parse(r.getString(4));
                holds.add(new PendingHold(
                        r.getLong(1), r.getLong(2), r.getLong(3),
                        date, r.getInt(5), SqlTime.parse(r.getString(6)),
                        date.atTime(LocalTime.parse(r.getString(7)))));
            }
        }

        for (PendingHold hold : holds) {
            if (now.isBefore(hold.slotEnd())
                    && !now.isBefore(hold.expiresAt())) {
                update(c, """
                        UPDATE temporary_seat_holds SET status='EXPIRED'
                        WHERE hold_id=? AND status='PENDING'
                        """, hold.id());
                update(c, """
                        UPDATE waitlist_entries SET status='HOLD_EXPIRED'
                        WHERE entry_id=? AND status='HOLD_OFFERED'
                        """, hold.entryId());
                released.add(new ReleasedSeat(
                        hold.seatId(), hold.date(), hold.slotNo()));
            }
        }
    }

    private boolean eligible(
            Connection c, String studentId, LocalDate date, int slotNo)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement("""
                SELECT enabled FROM accounts
                WHERE user_id=? AND role='STUDENT'
                """)) {
            p.setString(1, studentId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next() || r.getInt(1) == 0) return false;
            }
        }

        if (count(c, """
                SELECT COUNT(*) FROM reservations
                WHERE student_id=? AND status IN ('RESERVED','CHECKED_IN')
                """, studentId) >= 3) {
            return false;
        }

        return count(c, """
                SELECT COUNT(*)
                FROM reservations r
                JOIN time_slots old_slot ON old_slot.slot_no=r.slot_no
                JOIN time_slots new_slot ON new_slot.slot_no=?
                WHERE r.student_id=? AND r.booking_date=?
                  AND r.status IN ('RESERVED','CHECKED_IN')
                  AND old_slot.start_time < new_slot.end_time
                  AND new_slot.start_time < old_slot.end_time
                """, slotNo, studentId, date.toString()) == 0;
    }

    private boolean seatAvailable(
            Connection c, long seatId, LocalDate date, int slotNo, long exceptHoldId)
            throws SQLException {
        return count(c, """
                SELECT COUNT(*)
                FROM seats s
                WHERE s.seat_id=? AND s.enabled=1
                  AND NOT EXISTS (
                    SELECT 1 FROM reservations r
                    WHERE r.seat_id=s.seat_id AND r.booking_date=?
                      AND r.slot_no=? AND r.status IN ('RESERVED','CHECKED_IN'))
                  AND NOT EXISTS (
                    SELECT 1 FROM temporary_seat_holds h
                    WHERE h.seat_id=s.seat_id AND h.booking_date=?
                      AND h.slot_no=? AND h.status='PENDING'
                      AND h.hold_id<>?)
                """,
                seatId, date.toString(), slotNo,
                date.toString(), slotNo, exceptHoldId) == 1;
    }

    private HoldRecord findHold(Connection c, long holdId) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("""
                SELECT h.hold_id,h.entry_id,h.seat_id,e.student_id,e.room_id,
                       e.booking_date,e.slot_no,h.status,e.status,
                       h.expiration_time,t.start_time,t.end_time,s.enabled
                FROM temporary_seat_holds h
                JOIN waitlist_entries e ON e.entry_id=h.entry_id
                JOIN time_slots t ON t.slot_no=e.slot_no
                JOIN seats s ON s.seat_id=h.seat_id
                WHERE h.hold_id=?
                """)) {
            p.setLong(1, holdId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                return new HoldRecord(
                        r.getLong(1), r.getLong(2), r.getLong(3),
                        r.getString(4), r.getString(5),
                        LocalDate.parse(r.getString(6)), r.getInt(7),
                        r.getString(8), r.getString(9),
                        SqlTime.parse(r.getString(10)),
                        LocalTime.parse(r.getString(11)),
                        LocalTime.parse(r.getString(12)),
                        r.getInt(13) != 0);
            }
        }
    }

    private void expireHold(Connection c, HoldRecord hold, String entryStatus)
            throws SQLException {
        update(c, """
                UPDATE temporary_seat_holds SET status='EXPIRED'
                WHERE hold_id=? AND status='PENDING'
                """, hold.id());
        update(c, """
                UPDATE waitlist_entries SET status=?
                WHERE entry_id=? AND status='HOLD_OFFERED'
                """, entryStatus, hold.entryId());
    }

    private void invalidateHold(Connection c, HoldRecord hold)
            throws SQLException {
        update(c, """
                UPDATE temporary_seat_holds SET status='CANCELLED'
                WHERE hold_id=? AND status='PENDING'
                """, hold.id());
        update(c, """
                UPDATE waitlist_entries SET status='INELIGIBLE'
                WHERE entry_id=? AND status='HOLD_OFFERED'
                """, hold.entryId());
    }

    private static int count(Connection c, String sql, Object... args)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("Count query returned no row");
                return r.getInt(1);
            }
        }
    }

    private static int update(Connection c, String sql, Object... args)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            return p.executeUpdate();
        }
    }

    private static long insert(Connection c, String sql, Object... args)
            throws SQLException {
        update(c, sql, args);
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT last_insert_rowid()")) {
            if (!r.next()) throw new SQLException("Could not read inserted ID");
            return r.getLong(1);
        }
    }

    private static void bind(PreparedStatement p, Object... args)
            throws SQLException {
        for (int i = 0; i < args.length; i++) {
            p.setObject(i + 1, args[i]);
        }
    }
}

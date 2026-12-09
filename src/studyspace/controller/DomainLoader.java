package studyspace.controller;

import studyspace.db.SqlTime;
import studyspace.domain.HoldStatus;
import studyspace.domain.Reservation;
import studyspace.domain.ReservationStatus;
import studyspace.domain.Seat;
import studyspace.domain.Student;
import studyspace.domain.StudyRoom;
import studyspace.domain.TemporarySeatHold;
import studyspace.domain.TimeSlot;
import studyspace.domain.Waitlist;
import studyspace.domain.WaitlistEntry;
import studyspace.domain.WaitlistEntryStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 從 SQLite 載入 Class Diagram 中的領域物件（Student、StudyRoom、Seat、TimeSlot、Reservation、WaitlistEntry），
 * 讓 ReservationController 依 Sequence Diagram 呼叫這些物件的方法。
 *
 * <p>一個 DomainLoader 只在同一筆資料庫交易內使用；同一筆資料只建立一個物件，關聯才會一致。
 * 只載入判斷需要的有效資料：RESERVED／CHECKED_IN 的預約、WAITING／HOLD_OFFERED 的候補、PENDING 的保留。
 * 寫入資料庫仍由各 DAO 負責。</p>
 */
final class DomainLoader {

    private final Connection c;
    private final Map<Integer, TimeSlot> slots = new HashMap<>();
    private final Map<String, StudyRoom> rooms = new HashMap<>();
    private final Map<Long, Seat> seats = new HashMap<>();
    private final Map<String, Student> students = new HashMap<>();
    private final Set<String> fullyLoadedStudents = new HashSet<>();
    private final Map<Long, Reservation> reservations = new HashMap<>();
    private final Map<String, Waitlist> waitlists = new HashMap<>();
    private final Map<Long, WaitlistEntry> entries = new HashMap<>();
    private final Set<Long> holds = new HashSet<>();

    DomainLoader(Connection c) {
        this.c = c;
    }

    /** 預約時段；不存在時回傳 null。 */
    TimeSlot slot(int slotNo) throws SQLException {
        if (slots.isEmpty()) {
            try (PreparedStatement p = c.prepareStatement("SELECT slot_no,start_time,end_time FROM time_slots");
                 ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    slots.put(r.getInt(1), new TimeSlot(r.getInt(1),
                            LocalTime.parse(r.getString(2)), LocalTime.parse(r.getString(3))));
                }
            }
        }
        return slots.get(slotNo);
    }

    /** 自習室與其所有座位（含各座位的有效預約與待確認保留）；不存在時回傳 null。 */
    StudyRoom room(String roomId) throws SQLException {
        StudyRoom cached = rooms.get(roomId);
        if (cached != null) return cached;
        StudyRoom room;
        try (PreparedStatement p = c.prepareStatement("SELECT name FROM study_rooms WHERE room_id=?")) {
            p.setString(1, roomId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                room = new StudyRoom(roomId, r.getString(1));
            }
        }
        rooms.put(roomId, room);
        try (PreparedStatement p = c.prepareStatement(
                "SELECT seat_id,seat_label,enabled FROM seats WHERE room_id=? ORDER BY seat_label")) {
            p.setString(1, roomId);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    seats.put(r.getLong(1), new Seat(r.getLong(1), r.getString(2), room, r.getInt(3) != 0));
                }
            }
        }
        // 座位上的有效預約（Seat.isAvailable 需要）
        try (PreparedStatement p = c.prepareStatement("""
                SELECT r.reservation_id,r.student_id,r.seat_id,r.booking_date,r.slot_no,
                       r.created_at,r.check_in_deadline,r.checked_in_at,r.status
                FROM reservations r JOIN seats s ON s.seat_id=r.seat_id
                WHERE s.room_id=? AND r.status IN ('RESERVED','CHECKED_IN')
                """)) {
            p.setString(1, roomId);
            for (ResRow row : resRows(p)) reservation(row);
        }
        // 座位上的待確認保留（Seat.isAvailable 需要）
        try (PreparedStatement p = c.prepareStatement("""
                SELECT h.hold_id,h.entry_id,h.seat_id,h.hold_start_time,h.expiration_time
                FROM temporary_seat_holds h JOIN seats s ON s.seat_id=h.seat_id
                WHERE s.room_id=? AND h.status='PENDING'
                """)) {
            p.setString(1, roomId);
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) rows.add(new String[]{r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5)});
            }
            for (String[] h : rows) {
                WaitlistEntry entry = entry(Long.parseLong(h[1]));
                if (entry != null) hold(Long.parseLong(h[0]), entry, seats.get(Long.parseLong(h[2])), h[3], h[4]);
            }
        }
        return room;
    }

    /** 學生與其所有有效預約、有效候補（Student 的判斷方法需要）；不存在時回傳 null。 */
    Student student(String studentId) throws SQLException {
        Student s = studentShell(studentId);
        if (s == null || !fullyLoadedStudents.add(studentId)) return s;
        try (PreparedStatement p = c.prepareStatement("""
                SELECT reservation_id,student_id,seat_id,booking_date,slot_no,
                       created_at,check_in_deadline,checked_in_at,status
                FROM reservations WHERE student_id=? AND status IN ('RESERVED','CHECKED_IN')
                """)) {
            p.setString(1, studentId);
            for (ResRow row : resRows(p)) reservation(row);
        }
        try (PreparedStatement p = c.prepareStatement(
                "SELECT entry_id FROM waitlist_entries WHERE student_id=? AND status IN ('WAITING','HOLD_OFFERED')")) {
            p.setString(1, studentId);
            java.util.List<Long> ids = new java.util.ArrayList<>();
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) ids.add(r.getLong(1));
            }
            for (long id : ids) entry(id);
        }
        return s;
    }

    // ---------- 內部建立物件（每筆資料只建立一次） ----------

    private Student studentShell(String studentId) throws SQLException {
        Student cached = students.get(studentId);
        if (cached != null) return cached;
        try (PreparedStatement p = c.prepareStatement(
                "SELECT display_name,enabled FROM accounts WHERE user_id=? AND role='STUDENT'")) {
            p.setString(1, studentId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                Student s = new Student(studentId, r.getString(1), r.getInt(2) != 0);
                students.put(studentId, s);
                return s;
            }
        }
    }

    private Seat seat(long seatId) throws SQLException {
        Seat cached = seats.get(seatId);
        if (cached != null) return cached;
        String roomId;
        try (PreparedStatement p = c.prepareStatement("SELECT room_id FROM seats WHERE seat_id=?")) {
            p.setLong(1, seatId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                roomId = r.getString(1);
            }
        }
        room(roomId);
        return seats.get(seatId);
    }

    private record ResRow(long id, String studentId, long seatId, LocalDate date, int slotNo,
                          String created, String deadline, String checkedIn, ReservationStatus status) { }

    private static java.util.List<ResRow> resRows(PreparedStatement p) throws SQLException {
        java.util.List<ResRow> out = new java.util.ArrayList<>();
        try (ResultSet r = p.executeQuery()) {
            while (r.next()) {
                out.add(new ResRow(r.getLong(1), r.getString(2), r.getLong(3), LocalDate.parse(r.getString(4)),
                        r.getInt(5), r.getString(6), r.getString(7), r.getString(8),
                        ReservationStatus.valueOf(r.getString(9))));
            }
        }
        return out;
    }

    /** 由 reservations 的一列建立 Reservation（建構時會掛到 Student 與 Seat）。 */
    private void reservation(ResRow row) throws SQLException {
        if (reservations.containsKey(row.id())) return;
        Student s = studentShell(row.studentId());
        Seat seat = seat(row.seatId());
        if (reservations.containsKey(row.id())) return; // seat(...) 可能已經透過 room(...) 載入這筆
        reservations.put(row.id(), new Reservation(row.id(), s, seat, slot(row.slotNo()), row.date(),
                SqlTime.parse(row.created()), SqlTime.parse(row.deadline()),
                row.checkedIn() == null ? null : SqlTime.parse(row.checkedIn()), row.status()));
    }

    /** 候補登記（WAITING／HOLD_OFFERED），含其待確認保留。 */
    private WaitlistEntry entry(long entryId) throws SQLException {
        WaitlistEntry cached = entries.get(entryId);
        if (cached != null) return cached;
        String studentId, roomId, registered, status;
        LocalDate date;
        int slotNo;
        try (PreparedStatement p = c.prepareStatement(
                "SELECT student_id,room_id,booking_date,slot_no,registered_at,status FROM waitlist_entries WHERE entry_id=?")) {
            p.setLong(1, entryId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                studentId = r.getString(1);
                roomId = r.getString(2);
                date = LocalDate.parse(r.getString(3));
                slotNo = r.getInt(4);
                registered = r.getString(5);
                status = r.getString(6);
            }
        }
        TimeSlot slot = slot(slotNo);
        StudyRoom room = room(roomId);
        cached = entries.get(entryId); // room(...) 載入保留時可能已建立
        if (cached != null) return cached;
        Waitlist waitlist = waitlists.computeIfAbsent(roomId + "|" + date + "|" + slotNo,
                k -> new Waitlist(room, date, slot));
        WaitlistEntry e = new WaitlistEntry(entryId, studentShell(studentId), waitlist,
                SqlTime.parse(registered), WaitlistEntryStatus.valueOf(status));
        entries.put(entryId, e);
        try (PreparedStatement p = c.prepareStatement(
                "SELECT hold_id,seat_id,hold_start_time,expiration_time FROM temporary_seat_holds WHERE entry_id=? AND status='PENDING'")) {
            p.setLong(1, entryId);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) hold(r.getLong(1), e, seats.get(r.getLong(2)), r.getString(3), r.getString(4));
            }
        }
        return e;
    }

    private void hold(long holdId, WaitlistEntry entry, Seat seat, String start, String end) {
        if (seat == null || !holds.add(holdId)) return;
        new TemporarySeatHold(holdId, entry, seat, SqlTime.parse(start), SqlTime.parse(end), HoldStatus.PENDING);
    }
}

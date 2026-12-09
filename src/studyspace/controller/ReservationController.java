
package studyspace.controller;

import studyspace.ui.port.ReservationService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.TimeSlotView;
import studyspace.domain.Reservation;
import studyspace.domain.Seat;
import studyspace.domain.Student;
import studyspace.domain.StudyRoom;
import studyspace.domain.TimeSlot;
import studyspace.domain.WaitlistEntry;
import studyspace.domain.WaitlistEntryStatus;

import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Core UC-01; release and expiry are delegated to member D via Lifecycle. */
public final class ReservationController implements ReservationService {

    private final BackendContext x;

    public ReservationController(BackendContext context) {
        x = Objects.requireNonNull(context);
    }

    @Override
    public LocalDateTime now() {
        return x.now();
    }

    @Override
    public List<SeatView> searchSeats(String roomId, LocalDate date, int slotNo) {
        if (date == null) return List.of();

        try {
            return x.run((c, now) -> {
                // Sequence Diagram：searchSeats → TimeSlot.hasStarted → StudyRoom.getAvailableSeats
                DomainLoader load = new DomainLoader(c);
                TimeSlot slot = load.slot(slotNo);
                StudyRoom room = load.room(roomId);

                if (slot == null || room == null) return List.of();

                boolean started = slot.hasStarted(date, now);
                boolean valid = !started && withinBookingWindow(date, now);

                List<Seat> available = room.getAvailableSeats(date, slot, now);

                return room.getSeats()
                    .stream()
                    .map(s -> new SeatView(s.getSeatLabel(), valid && available.contains(s)))
                    .toList();
            });
        } catch (SQLException ex) {
            throw new IllegalStateException("Seat query failed", ex);
        }
    }

    @Override
    public boolean hasActiveWaitlistAt(
            String studentId, LocalDate date, int slotNo) {

        if (date == null) return false;

        try {
            return x.run((c, now) -> {
                // Sequence Diagram：hasActiveWaitlistAt → Student.hasWaitlistConflict
                DomainLoader load = new DomainLoader(c);
                Student student = load.student(studentId);
                TimeSlot slot = load.slot(slotNo);
                return student != null && slot != null
                    && student.hasWaitlistConflict(date, slot, now);
            });
        } catch (SQLException ex) {
            throw new IllegalStateException("Waitlist query failed", ex);
        }
    }

    @Override
    public ActionResult makeReservation(
            String studentId, String roomId,
            LocalDate date, int slotNo, String seatLabel) {

        try {
            return x.run((c, now) -> {
                // 依 Sequence Diagram 的順序呼叫領域物件；寫入資料庫仍由 DAO 在同一筆交易完成。
                DomainLoader load = new DomainLoader(c);
                TimeSlot slot = load.slot(slotNo);
                StudyRoom room = load.room(roomId);
                Student student = load.student(studentId);

                if (student == null)
                    return ActionResult.fail("學生帳號無效或已停用");

                // TimeSlot.hasStarted（C35）與 7 天內（C36）
                if (slot == null || date == null
                        || slot.hasStarted(date, now) || !withinBookingWindow(date, now))
                    return ActionResult.fail(
                        "時段已開始或不在 7 天內（C35/C36）"
                    );

                // Seat.isAvailable：重新確認座位仍可預約（UCD 步驟 7）
                Seat seat = room == null ? null : room.getSeats().stream()
                    .filter(s -> s.getSeatLabel().equals(seatLabel))
                    .findFirst()
                    .orElse(null);

                if (seat == null || !seat.isAvailable(date, slot, now))
                    return ActionResult.fail(
                        "此座位已無法預約，請重新選擇。"
                    );

                // Student.isEnabled / countActiveReservations / hasReservationConflict（UCD 步驟 8）
                if (!student.isEnabled())
                    return ActionResult.fail("學生帳號無效或已停用");

                if (student.countActiveReservations(now) >= 3)
                    return ActionResult.fail("已達有效預約上限（每人最多 3 筆）（C28）");

                if (student.hasReservationConflict(date, slot, now))
                    return ActionResult.fail("你在這個日期與時段已有其他有效預約（時段重疊），同一時段只能預約一個座位。（C18）");

                // 同時段的有效候補（S-2 要取消的對象），在建立預約前先找出
                List<WaitlistEntry> own = student.getWaitlistEntries().stream()
                    .filter(e -> e.isActive(now) && e.getTimeSlot().overlaps(e.getDate(), date, slot))
                    .toList();

                // <<create>> Reservation，再由 calculateCheckInDeadline() 算出報到期限（C15）
                Reservation reservation = new Reservation(student, seat, slot, date, now);
                LocalDateTime deadline = reservation.calculateCheckInDeadline();

                long id = x.reservations.insert(
                    c, studentId, seat.getSeatId(), date, slotNo, now, deadline
                );

                // S-2（C43/C44）：WaitlistEntry.updateStatus(CANCELLED)，紀錄保留；
                // 若該候補正持有保留座位，一併取消保留並釋出座位給下一位。
                for (WaitlistEntry e : own) {

                    e.updateStatus(WaitlistEntryStatus.CANCELLED);

                    var released = x.holds.cancelPendingForEntry(c, e.getEntryId());

                    if (!x.entries.cancel(c, e.getEntryId()))
                        throw new SQLException("Waitlist state changed");

                    for (long sid : released) {
                        x.lifecycle.releaseSeat(
                            c, sid, e.getDate(), e.getTimeSlot().getSlotNo(), now
                        );
                    }
                }

                return ActionResult.ok(
                    "預約成功！\n"
                    + "預約編號：" + id
                    + "\n自習室：" + room.getName()
                    + " 座位：" + seat.getSeatLabel()
                    + "\n日期：" + date + " " + new TimeSlotView(slot.getSlotNo(), slot.getStartTime(), slot.getEndTime())
                    + "\n請於時段開始後、" + BackendContext.display(deadline) + " 前登入並按「報到」。"
                    + (own.isEmpty() ? "" : "\n同時段候補已自動取消。")
                );
            });

        } catch (SQLException ex) {
            return ActionResult.fail(
                "預約未完成，資料庫交易已取消，請重新查詢。"
            );
        }
    }

    /** C36：只能預約今天起 7 天內（含當天）。 */
    private static boolean withinBookingWindow(LocalDate date, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        return date != null && !date.isBefore(today) && date.isBefore(today.plusDays(7));
    }

    @Override
    public List<ReservationView> getMyReservations(String studentId) {

        try {
            return x.run((c, now) -> {

                if (!x.accounts.enabledStudent(c, studentId))
                    return List.of();

                List<ReservationView> out = new ArrayList<>();

                for (var r : x.reservations.findByStudent(c, studentId)) {

                    var s = x.catalog.slot(c, r.slotNo()).orElseThrow();

                    out.add(new ReservationView(
                        r.id(),
                        r.roomName(),
                        r.seatLabel(),
                        r.date(),
                        BackendContext.slotView(s),
                        r.deadline(),
                        BackendContext.reservationLabel(r.status()),
                        "RESERVED".equals(r.status())
                            && !BackendContext.domainSlot(s)
                                .hasStarted(r.date(), now),
                        checkInOpen(r, s, now)
                    ));
                }

                return out;
            });

        } catch (SQLException ex) {
            throw new IllegalStateException("Reservation query failed", ex);
        }
    }

    @Override
    public ActionResult cancelReservation(
            String studentId, long reservationId) {

        try {
            return x.run((c, now) -> {

                if (!x.accounts.enabledStudent(c, studentId))
                    return ActionResult.fail("學生帳號無效或已停用");

                var r = x.reservations.findOwned(
                    c, studentId, reservationId
                ).orElse(null);

                if (r == null || !"RESERVED".equals(r.status()))
                    return ActionResult.fail("找不到可取消的預約");

                var s = x.catalog.slot(c, r.slotNo()).orElseThrow();

                // C19: Cancellation is prohibited after the slot starts.
                if (BackendContext.domainSlot(s).hasStarted(r.date(), now))
                    return ActionResult.fail(
                        "時段已開始，無法取消預約（C19）"
                    );

                if (!x.reservations.cancel(c, r.id()))
                    throw new SQLException("Reservation state changed");

                x.lifecycle.releaseSeat(
                    c, r.seatId(), r.date(), r.slotNo(), now
                );

                return ActionResult.ok(
                    "已取消預約：" + r.seatLabel()
                );
            });

        } catch (SQLException ex) {
            return ActionResult.fail(
                "取消未完成，資料庫交易已取消。"
            );
        }
    }

    /**
     * Check In（C54）。C37：時段開始前不可報到；C15／C55：期限已存於 check_in_deadline；
     * C45／C46：到達期限那一秒即逾時。逾時的預約在 processExpired 中由 Lifecycle 轉為 NO_SHOW。
     */
    @Override
    public ActionResult checkIn(String studentId, long reservationId) {
        try {
            return x.run((c, now) -> {
                if (!x.accounts.enabledStudent(c, studentId))
                    return ActionResult.fail("學生帳號無效或已停用");

                var r = x.reservations.findOwned(c, studentId, reservationId).orElse(null);
                if (r == null)
                    return ActionResult.fail("找不到此預約");
                if ("CHECKED_IN".equals(r.status()))
                    return ActionResult.fail("此預約已完成報到");
                if (!"RESERVED".equals(r.status()))
                    return ActionResult.fail("此預約目前狀態為「"
                        + BackendContext.reservationLabel(r.status()) + "」，無法報到");

                var s = x.catalog.slot(c, r.slotNo()).orElseThrow();
                var slot = BackendContext.domainSlot(s);
                if (!slot.hasStarted(r.date(), now))
                    return ActionResult.fail("時段尚未開始，不可提前報到（C37）。\n可報到時間："
                        + BackendContext.display(slot.getStartDateTime(r.date())) + " 起");
                if (!now.isBefore(r.deadline()) || slot.hasEnded(r.date(), now))
                    return ActionResult.fail("已超過報到期限（C15／C45）");

                if (!x.reservations.checkIn(c, r.id(), now))
                    throw new SQLException("Reservation state changed");

                return ActionResult.ok("報到成功！\n" + r.roomName() + " 座位 " + r.seatLabel()
                    + "\n報到時間：" + BackendContext.display(now));
            });
        } catch (SQLException ex) {
            return ActionResult.fail("報到未完成，資料庫交易已取消。");
        }
    }

    private static boolean checkInOpen(
            studyspace.dao.ReservationDao.Row r,
            studyspace.dao.CatalogDao.SlotRow s,
            LocalDateTime now) {
        var slot = BackendContext.domainSlot(s);
        return "RESERVED".equals(r.status())
            && slot.hasStarted(r.date(), now)
            && !slot.hasEnded(r.date(), now)
            && now.isBefore(r.deadline());
    }
}

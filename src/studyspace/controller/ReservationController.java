
package studyspace.controller;

import studyspace.ui.port.ReservationService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.domain.Reservation;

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
    public List<SeatView> searchSeats(String roomId, LocalDate date, int slotNo) {
        if (date == null) return List.of();

        try {
            return x.run((c, now) -> {
                var slot = x.catalog.slot(c, slotNo).orElse(null);

                if (slot == null) return List.of();

                boolean valid = BackendContext.bookable(date, slot, now);

                return x.catalog.seats(c, roomId, date, slotNo)
                    .stream()
                    .map(s -> new SeatView(s.label(), valid && s.free()))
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
            return x.run((c, now) ->
                !x.entries.activeAt(c, studentId, date, slotNo).isEmpty()
            );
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

                if (!x.accounts.enabledStudent(c, studentId))
                    return ActionResult.fail("學生帳號無效或已停用");

                var slot = x.catalog.slot(c, slotNo).orElse(null);

                if (slot == null || !BackendContext.bookable(date, slot, now))
                    return ActionResult.fail(
                        "時段已開始或不在 7 天內（C35/C36）"
                    );

                var seat = x.catalog.seats(c, roomId, date, slotNo)
                    .stream()
                    .filter(s -> s.label().equals(seatLabel) && s.free())
                    .findFirst()
                    .orElse(null);

                if (seat == null)
                    return ActionResult.fail(
                        "此座位已無法預約，請重新選擇。"
                    );

                if (x.reservations.countActive(c, studentId) >= 3)
                    return ActionResult.fail("已達有效預約上限（每人最多 3 筆）（C28）");

                if (x.reservations.hasActiveAt(c, studentId, date, slotNo))
                    return ActionResult.fail("你在這個日期與時段已有其他有效預約（時段重疊），同一時段只能預約一個座位。（C18）");

                // Calculate check-in deadline using Domain Entity.
                LocalDateTime deadline = Reservation.ordinaryDeadline(
                    date, BackendContext.domainSlot(slot)
                );

                long id = x.reservations.insert(
                    c, studentId, seat.id(), date, slotNo, now, deadline
                );

                // C43/C44: Cancel overlapping waitlist entries
                // only after the reservation has been inserted.
                var own = x.entries.activeAt(c, studentId, date, slotNo);

                for (var e : own) {

                    var released = x.holds.cancelPendingForEntry(c, e.id());

                    if (!x.entries.cancel(c, e.id()))
                        throw new SQLException("Waitlist state changed");

                    for (long sid : released) {
                        x.lifecycle.releaseSeat(
                            c, sid, e.date(), e.slotNo(), now
                        );
                    }
                }

                return ActionResult.ok(
                    "預約成功！\n"
                    + "預約編號：" + id
                    + "\n自習室：" + BackendContext.roomName(c, x.catalog, roomId)
                    + " 座位：" + seat.label()
                    + "\n日期：" + date + " " + BackendContext.slotView(slot)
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

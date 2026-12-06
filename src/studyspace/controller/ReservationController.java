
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
                    return ActionResult.fail("已達有效預約上限（C18）");

                if (x.reservations.hasActiveAt(c, studentId, date, slotNo))
                    return ActionResult.fail("時段重疊（C18）");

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
                    + "\n自習室：" + roomId
                    + " 座位：" + seat.label()
                    + "\n日期：" + date + " Slot " + slotNo
                    + "\n請於 " + deadline + " 前報到。"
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
                                .hasStarted(r.date(), now)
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
}

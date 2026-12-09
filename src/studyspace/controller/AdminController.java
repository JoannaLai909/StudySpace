package studyspace.controller;

import studyspace.dao.AdminDao;
import studyspace.security.PasswordHasher;
import studyspace.ui.port.AdminService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.StudyRoomView;
import studyspace.ui.port.WaitlistService.TimeSlotView;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 管理員功能（組員 E）：Manage Seats、View All Reservations、Cancel Reservation（Admin）、
 * Manage Student Accounts。釋位與遞補一律交給 Lifecycle（組員 D），並與本操作共用同一交易。
 * 每一項寫入都留下 admin_action_records（C33）。
 */
public final class AdminController implements AdminService {

    private static final String NO_REASON = "（未填寫）";

    private final BackendContext x;
    private final AdminDao admin = new AdminDao();

    public AdminController(BackendContext context) {
        x = Objects.requireNonNull(context);
    }

    @FunctionalInterface
    private interface AdminOp { ActionResult run(Connection c, LocalDateTime now) throws SQLException; }

    /** 驗證管理員身分後在同一交易中執行；非預期 SQL 錯誤 rollback。 */
    private ActionResult write(String adminId, String failMessage, AdminOp op) {
        try {
            return x.run((c, now) -> {
                if (!admin.enabledAdmin(c, adminId)) return ActionResult.fail("管理員帳號無效或已停用");
                return op.run(c, now);
            });
        } catch (SQLException ex) {
            return ActionResult.fail(failMessage + "，資料庫交易已取消。");
        }
    }

    private <T> List<T> read(String adminId, String what, BackendContext.Operation<List<T>> op) {
        try {
            return x.run((c, now) -> admin.enabledAdmin(c, adminId) ? op.run(c, now) : List.<T>of());
        } catch (SQLException ex) {
            throw new IllegalStateException(what + " query failed", ex);
        }
    }

    @Override public LocalDateTime now() { return x.now(); }

    @Override
    public List<StudyRoomView> getStudyRooms() {
        try {
            return x.run((c, t) -> x.catalog.rooms(c).stream().map(r -> new StudyRoomView(r.id(), r.name(), r.seatCount())).toList());
        } catch (SQLException ex) { throw new IllegalStateException("Room query failed", ex); }
    }

    @Override
    public List<TimeSlotView> getTimeSlots() {
        try {
            return x.run((c, t) -> x.catalog.slots(c).stream().map(BackendContext::slotView).toList());
        } catch (SQLException ex) { throw new IllegalStateException("Slot query failed", ex); }
    }

    // ===== Manage Seats =====

    @Override
    public List<SeatAdminView> getSeats(String adminId, String roomId) {
        return read(adminId, "Seat", (c, t) -> admin.seats(c, roomId).stream()
                .map(s -> new SeatAdminView(s.id(), s.roomId(), s.roomName(), s.label(), s.enabled(), s.activeReservations()))
                .toList());
    }

    @Override
    public ActionResult addSeat(String adminId, String roomId, String seatLabel) {
        String label = trim(seatLabel);
        if (label.isEmpty()) return ActionResult.fail("請輸入座位編號");
        return write(adminId, "新增座位未完成", (c, now) -> {
            if (!x.catalog.roomExists(c, roomId)) return ActionResult.fail("找不到此自習室");
            if (admin.seatLabelExists(c, roomId, label)) return ActionResult.fail("此自習室已有座位 " + label);
            long seatId = admin.insertSeat(c, roomId, label);
            admin.record(c, adminId, "ADD_SEAT", "SEAT", String.valueOf(seatId), NO_REASON, now);
            int offered = releaseToWaitlist(c, roomId, seatId, now);
            return ActionResult.ok("已新增座位 " + label + "。"
                    + (offered > 0 ? "\n依 C58 視同座位釋出，已為 " + offered + " 個時段的候補者保留此座位。" : ""));
        });
    }

    @Override
    public ActionResult renameSeat(String adminId, long seatId, String newLabel) {
        String label = trim(newLabel);
        if (label.isEmpty()) return ActionResult.fail("請輸入座位編號");
        return write(adminId, "修改座位未完成", (c, now) -> {
            var seat = admin.seat(c, seatId).orElse(null);
            if (seat == null) return ActionResult.fail("找不到此座位");
            if (seat.label().equals(label)) return ActionResult.fail("座位編號沒有變更");
            if (admin.seatLabelExists(c, seat.roomId(), label)) return ActionResult.fail("此自習室已有座位 " + label);
            admin.renameSeat(c, seatId, label);
            admin.record(c, adminId, "RENAME_SEAT", "SEAT", String.valueOf(seatId), seat.label() + " → " + label, now);
            return ActionResult.ok("座位 " + seat.label() + " 已改為 " + label);
        });
    }

    @Override
    public ActionResult disableSeat(String adminId, long seatId, String reason) {
        return write(adminId, "停用座位未完成", (c, now) -> {
            var seat = admin.seat(c, seatId).orElse(null);
            if (seat == null) return ActionResult.fail("找不到此座位");
            if (!seat.enabled()) return ActionResult.fail("此座位已是停用狀態");
            // C49：停用前須先取消該座位所有尚未結束的有效預約（RESERVED 與正在使用中的 CHECKED_IN）；C34：不刪除歷史預約
            if (seat.activeReservations() > 0)
                return ActionResult.fail("座位 " + seat.label() + " 還有 " + seat.activeReservations()
                        + " 筆尚未結束的有效預約（含正在使用中），請先在「所有預約」取消後再停用（C49）。");
            // C57：取消尚未確認的候補保留，候補者恢復等待並保留原順位
            var holds = admin.pendingHoldsForSeat(c, seatId);
            for (var h : holds) {
                admin.revertHoldToWaiting(c, h);
                admin.notify(c, h.studentId(), "候補保留已取消",
                        "保留給你的座位 " + seat.label() + "（" + h.date() + " Slot " + h.slotNo()
                                + "）已被管理員停用，你的候補已恢復等待並保留原順位。", now);
            }
            admin.setSeatEnabled(c, seatId, false);
            admin.record(c, adminId, "DISABLE_SEAT", "SEAT", String.valueOf(seatId), orDefault(reason), now);
            return ActionResult.ok("已停用座位 " + seat.label() + "。"
                    + (holds.isEmpty() ? "" : "\n" + holds.size() + " 筆候補保留已取消，候補者恢復等待（C57）。"));
        });
    }

    @Override
    public ActionResult enableSeat(String adminId, long seatId) {
        return write(adminId, "啟用座位未完成", (c, now) -> {
            var seat = admin.seat(c, seatId).orElse(null);
            if (seat == null) return ActionResult.fail("找不到此座位");
            if (seat.enabled()) return ActionResult.fail("此座位已是啟用狀態");
            admin.setSeatEnabled(c, seatId, true);
            admin.record(c, adminId, "ENABLE_SEAT", "SEAT", String.valueOf(seatId), NO_REASON, now);
            int offered = releaseToWaitlist(c, seat.roomId(), seatId, now);
            return ActionResult.ok("已啟用座位 " + seat.label() + "。"
                    + (offered > 0 ? "\n視同座位釋出，已為 " + offered + " 個時段的候補者保留此座位。" : ""));
        });
    }

    /** C58：新座位視同座位釋出；Lifecycle 依 C22、C30、C42、C56 決定是否建立保留。回傳建立保留的時段數。 */
    private int releaseToWaitlist(Connection c, String roomId, long seatId, LocalDateTime now) throws SQLException {
        int offered = 0;
        for (var slot : admin.waitingSlots(c, roomId)) {
            int before = pendingHoldCount(c, seatId);
            x.lifecycle.releaseSeat(c, seatId, slot.date(), slot.slotNo(), now);
            if (pendingHoldCount(c, seatId) > before) offered++;
        }
        return offered;
    }

    private int pendingHoldCount(Connection c, long seatId) throws SQLException {
        return admin.pendingHoldsForSeat(c, seatId).size();
    }

    // ===== View All Reservations／Cancel Reservation =====

    @Override
    public List<ReservationAdminView> getAllReservations(String adminId, LocalDate date) {
        return read(adminId, "Reservation", (c, now) -> {
            List<ReservationAdminView> out = new ArrayList<>();
            for (var r : admin.reservations(c, date)) {
                var s = x.catalog.slot(c, r.slotNo()).orElseThrow();
                out.add(new ReservationAdminView(r.id(), r.studentId(), r.studentName(), r.roomName(), r.seatLabel(),
                        r.date(), BackendContext.slotView(s), r.deadline(), BackendContext.reservationLabel(r.status()),
                        "RESERVED".equals(r.status()) || "CHECKED_IN".equals(r.status())));
            }
            return out;
        });
    }

    @Override
    public ActionResult cancelReservation(String adminId, long reservationId, String reason) {
        String why = trim(reason);
        if (why.isEmpty()) return ActionResult.fail("管理員取消預約必須填寫原因（C51）");
        return write(adminId, "取消預約未完成", (c, now) -> {
            var r = admin.reservation(c, reservationId).orElse(null);
            if (r == null) return ActionResult.fail("找不到此預約");
            // C48：不受 C19 限制，時段開始後仍可取消
            if (!admin.cancelActiveReservation(c, reservationId))
                return ActionResult.fail("此預約目前狀態為「" + BackendContext.reservationLabel(r.status()) + "」，無法取消");
            admin.record(c, adminId, "CANCEL_RESERVATION", "RESERVATION", String.valueOf(reservationId), why, now); // C33
            admin.notify(c, r.studentId(), "預約已被管理員取消",                                                    // C51
                    "你的預約（" + r.roomName() + " 座位 " + r.seatLabel() + "，" + r.date() + " Slot " + r.slotNo()
                            + "）已被管理員取消。\n原因：" + why, now);
            x.lifecycle.releaseSeat(c, r.seatId(), r.date(), r.slotNo(), now); // <<include>> Release Seat
            return ActionResult.ok("已取消 " + r.studentName() + " 的預約（" + r.roomName() + " " + r.seatLabel()
                    + "），已通知學生並留下操作紀錄。");
        });
    }

    // ===== Manage Student Accounts =====

    @Override
    public List<StudentAccountView> getStudents(String adminId) {
        return read(adminId, "Student", (c, t) -> admin.students(c).stream()
                .map(s -> new StudentAccountView(s.userId(), s.account(), s.displayName(), s.enabled())).toList());
    }

    @Override
    public ActionResult createStudent(String adminId, String account, String displayName, char[] password) {
        String acc = trim(account), name = trim(displayName);
        if (acc.isEmpty() || name.isEmpty()) return ActionResult.fail("請輸入帳號與姓名");
        if (!acc.matches("[A-Za-z0-9_.-]{1,32}")) return ActionResult.fail("帳號只能使用英數字、底線、點或連字號（最多 32 字）");
        if (password == null || password.length == 0) return ActionResult.fail("請輸入初始密碼");
        var credential = PasswordHasher.create(password); // 雜湊在交易外計算，避免長時間鎖住資料庫
        return write(adminId, "新增學生未完成", (c, now) -> {
            if (admin.accountExists(c, acc)) return ActionResult.fail("帳號 " + acc + " 已存在");
            admin.insertStudent(c, acc, name, credential);
            admin.record(c, adminId, "CREATE_STUDENT", "ACCOUNT", acc, NO_REASON, now);
            return ActionResult.ok("已新增學生帳號 " + acc + "（" + name + "）");
        });
    }

    @Override
    public ActionResult updateStudentName(String adminId, String userId, String displayName) {
        String name = trim(displayName);
        if (name.isEmpty()) return ActionResult.fail("請輸入姓名");
        return write(adminId, "修改學生資料未完成", (c, now) -> {
            var s = admin.student(c, userId).orElse(null);
            if (s == null) return ActionResult.fail("找不到此學生");
            admin.renameStudent(c, userId, name);
            admin.record(c, adminId, "UPDATE_STUDENT", "ACCOUNT", userId, s.displayName() + " → " + name, now);
            return ActionResult.ok("已更新學生 " + userId + " 的姓名");
        });
    }

    @Override
    public ActionResult resetPassword(String adminId, String userId, char[] newPassword) {
        if (newPassword == null || newPassword.length == 0) return ActionResult.fail("請輸入新密碼");
        var credential = PasswordHasher.create(newPassword);
        return write(adminId, "重設密碼未完成", (c, now) -> {
            if (admin.student(c, userId).isEmpty()) return ActionResult.fail("找不到此學生");
            admin.setPassword(c, userId, credential);
            admin.record(c, adminId, "RESET_PASSWORD", "ACCOUNT", userId, NO_REASON, now);
            return ActionResult.ok("已重設學生 " + userId + " 的密碼");
        });
    }

    @Override
    public ActionResult disableStudent(String adminId, String userId, String reason) {
        return write(adminId, "停用帳號未完成", (c, now) -> {
            var s = admin.student(c, userId).orElse(null);
            if (s == null) return ActionResult.fail("找不到此學生");
            if (!s.enabled()) return ActionResult.fail("此帳號已是停用狀態");
            // 先停用，Lifecycle 遞補時的資格檢查（C42）才會跳過此學生
            admin.setStudentEnabled(c, userId, false);
            // C53：未來的有效預約一併取消並釋出座位（紀錄保留不刪除）
            var reservations = admin.reservedOf(c, userId);
            for (var r : reservations) {
                if (!admin.cancelActiveReservation(c, r.id())) throw new SQLException("Reservation state changed");
                x.lifecycle.releaseSeat(c, r.seatId(), r.date(), r.slotNo(), now);
            }
            // C53：有效候補一併取消；保留中的座位釋出給下一位
            var entries = admin.activeEntriesOf(c, userId);
            for (var e : entries) {
                var seats = x.holds.cancelPendingForEntry(c, e.id());
                if (!x.entries.cancel(c, e.id())) throw new SQLException("Waitlist state changed");
                for (long seatId : seats) x.lifecycle.releaseSeat(c, seatId, e.date(), e.slotNo(), now);
            }
            admin.record(c, adminId, "DISABLE_STUDENT", "ACCOUNT", userId, orDefault(reason), now);
            return ActionResult.ok("已停用帳號 " + userId + "。\n取消預約 " + reservations.size() + " 筆、取消候補 "
                    + entries.size() + " 筆，紀錄均保留（C53）。");
        });
    }

    @Override
    public ActionResult enableStudent(String adminId, String userId) {
        return write(adminId, "啟用帳號未完成", (c, now) -> {
            var s = admin.student(c, userId).orElse(null);
            if (s == null) return ActionResult.fail("找不到此學生");
            if (s.enabled()) return ActionResult.fail("此帳號已是啟用狀態");
            admin.setStudentEnabled(c, userId, true);
            admin.record(c, adminId, "ENABLE_STUDENT", "ACCOUNT", userId, NO_REASON, now);
            return ActionResult.ok("已重新啟用帳號 " + userId);
        });
    }

    // ===== 操作紀錄 =====

    @Override
    public List<AdminActionView> getAdminActions(String adminId) {
        return read(adminId, "Admin action", (c, t) -> admin.actions(c).stream()
                .map(a -> new AdminActionView(a.id(), a.adminId(), a.action(), a.targetType(), a.targetId(), a.reason(), a.createdAt()))
                .toList());
    }

    private static String trim(String s) { return s == null ? "" : s.strip(); }

    private static String orDefault(String reason) { String r = trim(reason); return r.isEmpty() ? NO_REASON : r; }
}

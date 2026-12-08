package studyspace.db;

import studyspace.controller.*;
import studyspace.ui.port.AdminService;
import studyspace.ui.port.WaitlistService.ActionResult;

import java.nio.file.*;
import java.sql.*;
import java.time.*;

/**
 * Member E: check-in (C54), administrator functions (C23, C33, C48-C51, C53, C57, C58) and first-run seeding,
 * using the real SqliteLifecycle and a settable clock. Disposable database only.
 */
public final class IntegrationSmokeTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Taipei");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 10);

    /** Settable test clock. */
    private static final class TestClock extends Clock {
        private Instant now;
        TestClock(LocalDateTime t) { set(t); }
        void set(LocalDateTime t) { now = t.atZone(ZONE).toInstant(); }
        @Override public ZoneId getZone() { return ZONE; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("studyspace-e-");
        Path path = dir.resolve("test.db");
        try {
            Database db = new Database(path);
            db.initialize();
            check(TestAccounts.seedIfEmpty(db), "first run seeds accounts");
            check(!TestAccounts.seedIfEmpty(db), "seeding is idempotent");
            check(count(db, "SELECT COUNT(*) FROM accounts") == 4, "four test accounts");

            TestClock clock = new TestClock(DATE.minusDays(1).atTime(12, 0));
            Lifecycle life = new SqliteLifecycle();
            BackendContext x = new BackendContext(db, life, clock);
            ReservationController r = new ReservationController(x);
            WaitlistController w = new WaitlistController(x);
            AdminController a = new AdminController(x);

            // ===== Check In (C54, C15, C37, C45) =====
            check(r.makeReservation("s001", "A", DATE, 1, "A-01").success(), "reserve slot 1");
            long rid = r.getMyReservations("s001").get(0).reservationId();
            check(r.makeReservation("s001", "A", DATE, 2, "A-01").success(), "reserve slot 2");
            check(!r.getMyReservations("s001").get(0).checkInAllowed(), "button disabled before start");
            check(!r.checkIn("s001", rid).success(), "C37 no early check-in");
            clock.set(DATE.atTime(7, 59, 59));
            check(!r.checkIn("s001", rid).success(), "C37 one second before start");
            clock.set(DATE.atTime(8, 0));
            check(r.getMyReservations("s001").get(0).checkInAllowed(), "button enabled at start");
            check(!r.checkIn("s002", rid).success(), "other student cannot check in");
            check(r.checkIn("s001", rid).success(), "check in at start");
            check(r.getMyReservations("s001").get(0).statusText().equals("已報到"), "status CHECKED_IN");
            check(!r.checkIn("s001", rid).success(), "no double check-in");
            check(r.getMyReservations("s001").stream().filter(v -> v.statusText().equals("有效預約") || v.statusText().equals("已報到")).count() == 2,
                    "C38 checked-in still counts as active");
            long rid2 = r.getMyReservations("s001").get(1).reservationId();
            clock.set(DATE.atTime(10, 15));
            check(!r.checkIn("s001", rid2).success(), "C45 deadline instant is late");
            check(r.getMyReservations("s001").get(1).statusText().equals("逾時未報到"), "NO_SHOW after deadline");
            check(r.getMyReservations("s001").get(0).statusText().equals("已結束"), "checked-in completes at slot end");

            // ===== Admin: authorization =====
            check(!a.cancelReservation("s001", 1, "x").success(), "students cannot use admin service");
            check(a.getStudents("s001").isEmpty(), "students cannot read admin data");

            // ===== Admin cancel (C48, C51, C33) + release to waitlist =====
            clock.set(DATE.minusDays(1).atTime(12, 0));
            fillRoom(db, r, DATE, 3);
            check(w.getAvailableSeatCount("A", DATE, 3) == 0, "room A slot 3 full");
            check(w.registerWaitlist("s002", "A", DATE, 3).success(), "s002 waits");
            var victim = a.getAllReservations("admin", DATE).stream()
                    .filter(v -> v.slot().slotNo() == 3 && v.seatLabel().equals("A-01")).findFirst().orElseThrow();
            check(!a.cancelReservation("admin", victim.reservationId(), "  ").success(), "C51 reason required");
            check(a.cancelReservation("admin", victim.reservationId(), "設備維修").success(), "admin cancel");
            check(count(db, "SELECT COUNT(*) FROM admin_action_records WHERE action='CANCEL_RESERVATION' AND reason='設備維修'") == 1, "C33 action recorded");
            check(count(db, "SELECT COUNT(*) FROM notifications WHERE student_id='" + victim.studentId() + "' AND title='預約已被管理員取消'") == 1, "C51 student notified");
            check(w.getNotifications("s002").stream().anyMatch(n -> n.actionable()), "released seat offered to waitlist");

            // C48: an admin may cancel after the slot starts (C19 does not apply)
            clock.set(DATE.atTime(12, 5));
            var started = a.getAllReservations("admin", DATE).stream()
                    .filter(v -> v.slot().slotNo() == 3 && v.cancellable()).findFirst().orElseThrow();
            check(a.cancelReservation("admin", started.reservationId(), "違規使用").success(), "C48 cancel after start");

            // ===== Disable seat (C49, C57) =====
            clock.set(DATE.minusDays(1).atTime(12, 0));
            LocalDate d2 = DATE.plusDays(1);
            fillRoom(db, r, d2, 1);
            check(w.registerWaitlist("s002", "A", d2, 1).success(), "s002 waits on d2");
            var a02 = a.getSeats("admin", "A").stream().filter(s -> s.seatLabel().equals("A-02")).findFirst().orElseThrow();
            check(!a.disableSeat("admin", a02.seatId(), "").success(), "C49 blocked while future reservation exists");
            var resA02 = a.getAllReservations("admin", d2).stream().filter(v -> v.seatLabel().equals("A-02") && v.cancellable()).findFirst().orElseThrow();
            check(a.cancelReservation("admin", resA02.reservationId(), "座位停用").success(), "cancel before disable");
            check(count(db, "SELECT COUNT(*) FROM temporary_seat_holds WHERE seat_id=" + a02.seatId() + " AND status='PENDING'") == 1, "hold created on A-02");
            check(a.disableSeat("admin", a02.seatId(), "椅子損壞").success(), "disable seat");
            check(count(db, "SELECT COUNT(*) FROM temporary_seat_holds WHERE seat_id=" + a02.seatId() + " AND status='CANCELLED'") == 1, "C57 hold cancelled");
            var entry = w.getMyWaitlistEntries("s002").stream().filter(e -> e.date().equals(d2)).findFirst().orElseThrow();
            check(entry.statusText().equals("候補等待中") && entry.position() == 1, "C57 back to waiting with original position");
            check(count(db, "SELECT COUNT(*) FROM reservations WHERE seat_id=" + a02.seatId()) >= 1, "C34 history kept");
            check(r.searchSeats("A", d2, 1).stream().noneMatch(s -> s.seatLabel().equals("A-02") && s.available()), "disabled seat not bookable");

            // ===== Add seat (C58) =====
            check(!a.addSeat("admin", "A", "A-03").success(), "duplicate label rejected");
            check(a.addSeat("admin", "A", "A-11").success(), "add seat");
            check(count(db, "SELECT COUNT(*) FROM temporary_seat_holds h JOIN seats s ON s.seat_id=h.seat_id WHERE s.seat_label='A-11' AND h.status='PENDING'") == 1,
                    "C58 new seat offered to waiting student");
            check(a.getStudyRooms().get(0).seatCount() == 10, "room count = enabled seats (A-02 off, A-11 on)");

            // ===== Student accounts (C50, C53) =====
            char[] pw = "init123".toCharArray();
            check(a.createStudent("admin", "s100", "新同學", pw).success(), "create student");
            check(!a.createStudent("admin", "S100", "重複", "x".toCharArray()).success(), "duplicate account rejected");
            AuthenticationController auth = new AuthenticationController(db, life, clock);
            check(auth.login("s100", "init123".toCharArray()).success(), "new student can log in");
            check(a.resetPassword("admin", "s100", "new456".toCharArray()).success(), "reset password");
            check(!auth.login("s100", "init123".toCharArray()).success() && auth.login("s100", "new456".toCharArray()).success(), "new password works");
            check(a.updateStudentName("admin", "s100", "改名同學").success(), "rename student");

            LocalDate d3 = DATE.plusDays(2);
            check(r.makeReservation("s100", "B", d3, 1, "B-01").success(), "s100 reserves");
            fillRoom(db, r, d3, 2);
            check(w.registerWaitlist("s100", "A", d3, 2).success(), "s100 waits");
            check(a.disableStudent("admin", "s100", "畢業").success(), "disable student");
            check(!auth.login("s100", "new456".toCharArray()).success(), "C53 disabled cannot log in");
            check(count(db, "SELECT COUNT(*) FROM reservations WHERE student_id='s100' AND status='CANCELLED'") == 1, "C53 reservation cancelled, kept");
            check(count(db, "SELECT COUNT(*) FROM waitlist_entries WHERE student_id='s100' AND status='CANCELLED'") == 1, "C53 waitlist cancelled, kept");
            check(a.enableStudent("admin", "s100").success(), "re-enable student");
            check(a.getAdminActions("admin").size() >= 10, "all admin writes recorded");

            System.out.println("PASS: check-in, admin seats/reservations/accounts, action records, first-run seeding");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }

    /** Fill every free seat of room A at (date, slot) with disposable occupant accounts. */
    private static void fillRoom(Database db, ReservationController r, LocalDate date, int slot) throws SQLException {
        Transactions.write(db, c -> {
            try (PreparedStatement p = c.prepareStatement("INSERT INTO accounts(user_id,account,display_name,role,password_hash,password_salt,password_iterations,enabled) SELECT ?,?,?,'STUDENT',password_hash,password_salt,password_iterations,1 FROM accounts WHERE user_id='s002' ON CONFLICT DO NOTHING")) {
                for (int i = 1; i <= 10; i++) {
                    String id = "occ-" + date + "-" + slot + "-" + i;
                    p.setString(1, id); p.setString(2, id); p.setString(3, id); p.executeUpdate();
                }
            }
            return null;
        });
        int i = 0;
        for (var seat : r.searchSeats("A", date, slot)) {
            if (seat.available()) r.makeReservation("occ-" + date + "-" + slot + "-" + (++i), "A", date, slot, seat.seatLabel());
        }
    }

    private static int count(Database db, String sql) throws SQLException {
        try (Connection c = db.open(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); }
}

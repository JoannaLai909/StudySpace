package studyspace.db;

import studyspace.controller.SqliteLifecycle;
import studyspace.controller.BackendContext;
import studyspace.controller.ReservationController;
import studyspace.controller.WaitlistController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Integration smoke tests for the production SQLite lifecycle implementation. */
public final class SqliteLifecycleSmokeTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Taipei");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 6);
    private static final LocalDateTime BEFORE_SLOT = LocalDateTime.of(2026, 12, 5, 8, 0);

    private SqliteLifecycleSmokeTest() { }

    public static void main(String[] args) throws Exception {
        testReleaseAndAccept();
        testHoldExpiryAdvancesQueue();
        testIneligibleCandidateIsSkipped();
        testNoShowReleasesSeat();
        testTwentyFiveMinuteThreshold();
        testAfterStartWithoutEligibleCandidate();
        testSlotEndExpiresRecords();
        testConfirmationAtSlotStart();
        System.out.println("PASS: SQLite lifecycle allocation, expiry, eligibility and acceptance");
    }

    private static void testReleaseAndAccept() throws Exception {
        try (Fixture f = new Fixture()) {
            long holdId = f.offerToFirst(BEFORE_SLOT);
            check(f.holdEntry(holdId) == f.firstEntry, "first candidate receives hold");
            check(f.count("SELECT COUNT(*) FROM notifications WHERE hold_id=?", holdId) == 1,
                    "hold notification created");

            var result = f.waitlists.acceptWaitlistOffer("s001", holdId);
            check(result.success(), "valid hold accepted");
            check("ACCEPTED".equals(f.text(
                    "SELECT status FROM temporary_seat_holds WHERE hold_id=?", holdId)),
                    "hold accepted status");
            check("CONFIRMED".equals(f.text(
                    "SELECT status FROM waitlist_entries WHERE entry_id=?", f.firstEntry)),
                    "entry confirmed status");
            check(f.text("""
                    SELECT check_in_deadline FROM reservations
                    WHERE source_hold_id=?
                    """, holdId).equals(SqlTime.format(DATE.atTime(8, 15))),
                    "pre-start confirmation uses ordinary deadline");
        }
    }

    private static void testHoldExpiryAdvancesQueue() throws Exception {
        try (Fixture f = new Fixture()) {
            long firstHold = f.offerToFirst(BEFORE_SLOT);
            LocalDateTime expiresAt = BEFORE_SLOT.plusMinutes(15);
            Transactions.write(f.db, c -> {
                f.lifecycle.processExpired(c, expiresAt);
                return null;
            });

            check("HOLD_EXPIRED".equals(f.text(
                    "SELECT status FROM waitlist_entries WHERE entry_id=?", f.firstEntry)),
                    "expired offer retained as history");
            check("EXPIRED".equals(f.text(
                    "SELECT status FROM temporary_seat_holds WHERE hold_id=?", firstHold)),
                    "expired hold status");
            long nextHold = f.holdForEntry(f.secondEntry);
            check(nextHold > 0, "next candidate gets expired seat");
        }
    }

    private static void testIneligibleCandidateIsSkipped() throws Exception {
        try (Fixture f = new Fixture()) {
            f.cancelSeatReservation();
            Transactions.write(f.db, c -> {
                long roomBSeat = scalarLong(c,
                        "SELECT seat_id FROM seats WHERE room_id='B' AND seat_label='B-01'");
                update(c, """
                        INSERT INTO reservations
                            (student_id,seat_id,booking_date,slot_no,created_at,
                             check_in_deadline,status)
                        VALUES('s001',?,?,1,?,?, 'RESERVED')
                        """,
                        roomBSeat, DATE.toString(), SqlTime.format(BEFORE_SLOT),
                        SqlTime.format(DATE.atTime(8, 15)));
                f.lifecycle.releaseSeat(c, f.seatId, DATE, 1, BEFORE_SLOT);
                return null;
            });

            check("INELIGIBLE".equals(f.text(
                    "SELECT status FROM waitlist_entries WHERE entry_id=?", f.firstEntry)),
                    "candidate with overlapping reservation is invalidated");
            check(f.holdForEntry(f.secondEntry) > 0, "later eligible candidate gets hold");
        }
    }

    private static void testNoShowReleasesSeat() throws Exception {
        try (Fixture f = new Fixture(DATE.atTime(8, 15))) {
            Transactions.write(f.db, c -> {
                f.lifecycle.processExpired(c, DATE.atTime(8, 15));
                return null;
            });

            check("NO_SHOW".equals(f.text("""
                    SELECT status FROM reservations
                    WHERE seat_id=? AND booking_date=? AND slot_no=1
                    """, f.seatId, DATE.toString())), "missed check-in becomes no-show");
            check(f.holdForEntry(f.firstEntry) > 0, "no-show seat offered to first candidate");
        }
    }

    private static void testTwentyFiveMinuteThreshold() throws Exception {
        try (Fixture f = new Fixture()) {
            long holdId = f.offerToFirst(DATE.atTime(9, 35));
            check(holdId > 0, "exactly 25 minutes remaining permits a hold");
        }

        try (Fixture f = new Fixture()) {
            f.cancelSeatReservation();
            Transactions.write(f.db, c -> {
                f.lifecycle.releaseSeat(c, f.seatId, DATE, 1, DATE.atTime(9, 35, 1));
                return null;
            });
            check(f.holdForEntry(f.firstEntry) == 0,
                    "less than 25 minutes remaining does not create a hold");
        }
    }

    private static void testSlotEndExpiresRecords() throws Exception {
        try (Fixture f = new Fixture()) {
            long holdId = f.offerToFirst(BEFORE_SLOT);
            Transactions.write(f.db, c -> {
                update(c, """
                        UPDATE reservations SET status='CHECKED_IN'
                        WHERE seat_id=(SELECT seat_id FROM seats
                                       WHERE room_id='A' AND seat_label='A-02')
                          AND booking_date=? AND slot_no=1
                        """, DATE.toString());
                f.lifecycle.processExpired(c, DATE.atTime(10, 0));
                return null;
            });

            check("SLOT_ENDED".equals(f.text(
                    "SELECT status FROM waitlist_entries WHERE entry_id=?", f.firstEntry)),
                    "waitlist entry expires at slot end");
            check("EXPIRED".equals(f.text(
                    "SELECT status FROM temporary_seat_holds WHERE hold_id=?", holdId)),
                    "pending hold expires at slot end");
            check("COMPLETED".equals(f.text("""
                    SELECT r.status FROM reservations r
                    JOIN seats s ON s.seat_id=r.seat_id
                    WHERE s.room_id='A' AND s.seat_label='A-02'
                      AND r.booking_date=? AND r.slot_no=1
                    """, DATE.toString())), "checked-in reservation completes at slot end");
        }
    }

    private static void testAfterStartWithoutEligibleCandidate() throws Exception {
        try (Fixture f = new Fixture()) {
            f.cancelSeatReservation();
            Transactions.write(f.db, c -> {
                long roomBSeat1 = scalarLong(c,
                        "SELECT seat_id FROM seats WHERE room_id='B' AND seat_label='B-01'");
                long roomBSeat2 = scalarLong(c,
                        "SELECT seat_id FROM seats WHERE room_id='B' AND seat_label='B-02'");
                for (Object[] row : List.of(
                        new Object[]{"s001", roomBSeat1},
                        new Object[]{"s002", roomBSeat2})) {
                    update(c, """
                            INSERT INTO reservations
                                (student_id,seat_id,booking_date,slot_no,created_at,
                                 check_in_deadline,status)
                            VALUES(?,?,?,1,?,?, 'RESERVED')
                            """,
                            row[0], row[1], DATE.toString(),
                            SqlTime.format(BEFORE_SLOT),
                            SqlTime.format(DATE.atTime(8, 15)));
                }
                f.lifecycle.releaseSeat(c, f.seatId, DATE, 1, DATE.atTime(9, 0));
                return null;
            });

            check(f.holdForEntry(f.firstEntry) == 0
                            && f.holdForEntry(f.secondEntry) == 0,
                    "no eligible waitlist candidate receives a post-start hold");

            Clock clock = Clock.fixed(DATE.atTime(9, 0).atZone(ZONE).toInstant(), ZONE);
            ReservationController reservations = new ReservationController(
                    new BackendContext(f.db, f.lifecycle, clock));
            check(reservations.searchSeats("A", DATE, 1).stream()
                            .noneMatch(seat -> seat.available()),
                    "post-start released seats are not open for ordinary booking");
        }
    }

    private static void testConfirmationAtSlotStart() throws Exception {
        try (Fixture f = new Fixture()) {
            long holdId = f.offerToFirst(DATE.atTime(8, 0));
            var result = Transactions.write(f.db, c ->
                    f.lifecycle.acceptWaitlistOffer(c, "s001", holdId, DATE.atTime(8, 0)));
            check(result.success(), "hold can be accepted at slot start");
            check(f.text("SELECT check_in_deadline FROM reservations WHERE source_hold_id=?",
                    holdId).equals(SqlTime.format(DATE.atTime(8, 10))),
                    "exact-start confirmation currently follows after-start deadline");
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final Path directory;
        private final Database db;
        private final SqliteLifecycle lifecycle = new SqliteLifecycle();
        private final WaitlistController waitlists;
        private final long seatId;
        private final long firstEntry;
        private final long secondEntry;

        Fixture() throws Exception {
            this(DATE.atTime(8, 15));
        }

        Fixture(LocalDateTime initialDeadline) throws Exception {
            directory = Files.createTempDirectory("studyspace-lifecycle-");
            db = new Database(directory.resolve("test.db"));
            db.initialize();
            TestAccounts.seed(db);
            seedOccupants(initialDeadline);

            ZoneId zone = ZONE;
            Clock clock = Clock.fixed(
                    BEFORE_SLOT.atZone(zone).toInstant(), zone);
            var context = new studyspace.controller.BackendContext(db, lifecycle, clock);
            waitlists = new WaitlistController(context);

            seatId = scalarLong("SELECT seat_id FROM seats WHERE room_id='A' AND seat_label='A-01'");
            var first = waitlists.registerWaitlist("s001", "A", DATE, 1);
            var second = waitlists.registerWaitlist("s002", "A", DATE, 1);
            check(first.success() && second.success(), "fixture candidates registered");
            firstEntry = waitlists.getMyWaitlistEntries("s001").get(0).entryId();
            secondEntry = waitlists.getMyWaitlistEntries("s002").get(0).entryId();
        }

        private void seedOccupants(LocalDateTime deadline) throws Exception {
            Transactions.write(db, c -> {
                for (int i = 1; i <= 10; i++) {
                    String id = "occupant-" + i;
                    update(c, """
                            INSERT INTO accounts
                                (user_id,account,display_name,role,password_hash,
                                 password_salt,password_iterations,enabled)
                            SELECT ?,?,?,'STUDENT',password_hash,password_salt,
                                   password_iterations,1
                            FROM accounts WHERE user_id='s002'
                            """, id, id, id);
                }

                List<long[]> seats = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("""
                        SELECT seat_id FROM seats
                        WHERE room_id='A' ORDER BY seat_label
                        """);
                     ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        seats.add(new long[]{r.getLong(1)});
                    }
                }

                for (int i = 0; i < seats.size(); i++) {
                    update(c, """
                            INSERT INTO reservations
                                (student_id,seat_id,booking_date,slot_no,created_at,
                                 check_in_deadline,status)
                            VALUES(?,?,?,1,?,?,'RESERVED')
                            """,
                            "occupant-" + (i + 1), seats.get(i)[0], DATE.toString(),
                            SqlTime.format(BEFORE_SLOT), SqlTime.format(deadline));
                }
                return null;
            });
        }

        long offerToFirst(LocalDateTime now) throws Exception {
            cancelSeatReservation();
            Transactions.write(db, c -> {
                lifecycle.releaseSeat(c, seatId, DATE, 1, now);
                return null;
            });
            return holdForEntry(firstEntry);
        }

        void cancelSeatReservation() throws Exception {
            Transactions.write(db, c -> {
                update(c, """
                        UPDATE reservations SET status='CANCELLED'
                        WHERE seat_id=? AND booking_date=? AND slot_no=1
                          AND status='RESERVED'
                        """, seatId, DATE.toString());
                return null;
            });
        }

        long holdForEntry(long entryId) throws Exception {
            return scalarLong("""
                    SELECT COALESCE(MAX(hold_id),0) FROM temporary_seat_holds
                    WHERE entry_id=?
                    """, entryId);
        }

        long holdEntry(long holdId) throws Exception {
            return scalarLong("SELECT entry_id FROM temporary_seat_holds WHERE hold_id=?",
                    holdId);
        }

        long count(String sql, Object... args) throws Exception {
            return scalarLong(sql, args);
        }

        String text(String sql, Object... args) throws Exception {
            try (Connection c = db.open();
                 PreparedStatement p = c.prepareStatement(sql)) {
                bind(p, args);
                try (ResultSet r = p.executeQuery()) {
                    if (!r.next()) throw new AssertionError("Query returned no row");
                    return r.getString(1);
                }
            }
        }

        private long scalarLong(String sql, Object... args) throws Exception {
            try (Connection c = db.open();
                 PreparedStatement p = c.prepareStatement(sql)) {
                bind(p, args);
                try (ResultSet r = p.executeQuery()) {
                    if (!r.next()) throw new AssertionError("Query returned no row");
                    return r.getLong(1);
                }
            }
        }

        @Override
        public void close() throws Exception {
            for (String suffix : List.of("", "-wal", "-shm")) {
                Files.deleteIfExists(Path.of(dbPath().toString() + suffix));
            }
            Files.deleteIfExists(directory);
        }

        private Path dbPath() {
            return directory.resolve("test.db");
        }
    }

    private static long scalarLong(Connection c, String sql, Object... args)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new AssertionError("Query returned no row");
                return r.getLong(1);
            }
        }
    }

    private static void update(Connection c, String sql, Object... args)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            p.executeUpdate();
        }
    }

    private static void bind(PreparedStatement p, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}

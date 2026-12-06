package studyspace.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import studyspace.db.Database;

/** Run against a temporary database; never modifies the application database. */
public final class DatabaseSmokeTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("studyspace-db-test-");
        Path path = dir.resolve("test.db");
        try {
            Database db = new Database(path);
            db.initialize();
            try (Connection c = db.open(); Statement s = c.createStatement()) {
                check(s, "PRAGMA foreign_keys", 1);
                check(s, "SELECT COUNT(*) FROM study_rooms", 3);
                check(s, "SELECT COUNT(*) FROM seats WHERE room_id='A'", 10);
                check(s, "SELECT COUNT(*) FROM seats WHERE room_id='B'", 15);
                check(s, "SELECT COUNT(*) FROM seats WHERE room_id='C'", 20);
                check(s, "SELECT COUNT(*) FROM time_slots", 7);
                check(s, "SELECT COUNT(*) FROM time_slots WHERE slot_no=7 AND end_time='22:00:00'", 1);
                reject(s, "INSERT INTO seats(room_id,seat_label) VALUES('A','A-01')");
                reject(s, "INSERT INTO seats(room_id,seat_label) VALUES('Z','Z-01')");
                s.executeUpdate("UPDATE seats SET enabled=0 WHERE room_id='A' AND seat_label='A-01'");
            }
            db.initialize();
            try (Connection c = db.open(); Statement s = c.createStatement()) {
                check(s, "SELECT COUNT(*) FROM seats", 45);
                check(s, "SELECT enabled FROM seats WHERE room_id='A' AND seat_label='A-01'", 0);
            }
            System.out.println("PASS: seed data, foreign keys, unique seat labels, restart persistence");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }

    private static void check(Statement s, String sql, int expected) throws SQLException {
        try (var rs = s.executeQuery(sql)) {
            if (!rs.next() || rs.getInt(1) != expected) {
                throw new AssertionError("Failed: " + sql + " expected=" + expected);
            }
        }
    }

    private static void reject(Statement s, String sql) throws SQLException {
        try { s.executeUpdate(sql); }
        catch (SQLException expected) {
            if (expected.getErrorCode() != 19 && (expected.getErrorCode() & 0xff) != 19) throw expected;
            return;
        }
        throw new AssertionError("Expected constraint failure: " + sql);
    }
}

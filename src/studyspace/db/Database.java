package studyspace.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/** SQLite connection and initial reference data. Not the complete backend. */
public final class Database {
    private final Path path;

    public Database(Path path) {
        this.path = Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    public Connection open() throws SQLException {
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("transaction_mode", "IMMEDIATE");
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + path, properties);
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys = ON");
            s.execute("PRAGMA busy_timeout = 5000");
            return c;
        } catch (SQLException ex) {
            try { c.close(); } catch (SQLException closeEx) { ex.addSuppressed(closeEx); }
            throw ex;
        }
    }

    public void initialize() throws SQLException, IOException {
        Files.createDirectories(path.getParent());
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try {
                createTables(c);
                BackendSchema.create(c);
                seedReferenceDataOnce(c);
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException rollbackEx) { ex.addSuppressed(rollbackEx); }
                throw ex;
            }
        }
    }

    private static void createTables(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS accounts (
                    user_id TEXT PRIMARY KEY NOT NULL,
                    account TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    display_name TEXT NOT NULL,
                    role TEXT NOT NULL CHECK (role IN ('STUDENT', 'ADMIN')),
                    password_hash TEXT NOT NULL,
                    password_salt TEXT NOT NULL,
                    password_iterations INTEGER NOT NULL CHECK (password_iterations > 0),
                    enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1))
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS study_rooms (
                    room_id TEXT PRIMARY KEY NOT NULL,
                    name TEXT NOT NULL
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS seats (
                    seat_id INTEGER PRIMARY KEY,
                    room_id TEXT NOT NULL REFERENCES study_rooms(room_id),
                    seat_label TEXT NOT NULL,
                    enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
                    UNIQUE (room_id, seat_label)
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS time_slots (
                    slot_no INTEGER PRIMARY KEY CHECK (slot_no BETWEEN 1 AND 7),
                    start_time TEXT NOT NULL,
                    end_time TEXT NOT NULL,
                    CHECK (start_time < end_time)
                )
                """);
        }
    }

    private static void seedReferenceDataOnce(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS app_metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            try (var r = s.executeQuery("SELECT value FROM app_metadata WHERE key='reference_seed_v1'")) {
                if (r.next()) return;
            }
            seedReferenceData(c);
            s.executeUpdate("INSERT INTO app_metadata(key,value) VALUES('reference_seed_v1','done')");
        }
    }

    private static void seedReferenceData(Connection c) throws SQLException {
        String[] ids = {"A", "B", "C"};
        int[] counts = {10, 15, 20};
        try (PreparedStatement room = c.prepareStatement(
                    "INSERT INTO study_rooms(room_id,name) VALUES(?,?) ON CONFLICT(room_id) DO NOTHING");
             PreparedStatement seat = c.prepareStatement(
                    "INSERT INTO seats(room_id,seat_label) VALUES(?,?) ON CONFLICT(room_id,seat_label) DO NOTHING");
             PreparedStatement slot = c.prepareStatement(
                    "INSERT INTO time_slots(slot_no,start_time,end_time) VALUES(?,?,?) ON CONFLICT(slot_no) DO NOTHING")) {
            for (int i = 0; i < ids.length; i++) {
                room.setString(1, ids[i]);
                room.setString(2, "Study Room " + ids[i]);
                room.executeUpdate();
                for (int n = 1; n <= counts[i]; n++) {
                    seat.setString(1, ids[i]);
                    // Temporary display format aligned with the existing DemoBackend.
                    seat.setString(2, String.format(Locale.ROOT, "%s-%02d", ids[i], n));
                    seat.executeUpdate();
                }
            }
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
            for (int i = 0; i < 7; i++) {
                LocalTime start = LocalTime.of(8 + i * 2, 0);
                slot.setInt(1, i + 1);
                slot.setString(2, start.format(fmt));
                slot.setString(3, start.plusHours(2).format(fmt));
                slot.executeUpdate();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path path = Path.of(args.length == 0 ? "data/studyspace.db" : args[0]);
        Database db = new Database(path);
        db.initialize();
        try (Connection c = db.open(); Statement s = c.createStatement()) {
            for (String table : new String[]{"accounts", "study_rooms", "seats", "time_slots", "reservations", "waitlist_entries", "temporary_seat_holds", "notifications", "admin_action_records"}) {
                try (var rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    rs.next();
                    System.out.println(table + ": " + rs.getInt(1));
                }
            }
        }
        System.out.println("SQLite initialized: " + db.path);
    }
}

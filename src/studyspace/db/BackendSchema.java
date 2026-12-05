package studyspace.db;

import java.sql.*;

/** Persistent storage constraints, not the official UML model. */
final class BackendSchema {
    private BackendSchema() { }
    static void create(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS waitlist_entries (
                    entry_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id TEXT NOT NULL REFERENCES accounts(user_id),
                    room_id TEXT NOT NULL REFERENCES study_rooms(room_id),
                    booking_date TEXT NOT NULL,
                    slot_no INTEGER NOT NULL REFERENCES time_slots(slot_no),
                    registered_at TEXT NOT NULL,
                    status TEXT NOT NULL CHECK(status IN ('WAITING','HOLD_OFFERED','CONFIRMED','HOLD_EXPIRED','CANCELLED','INELIGIBLE','SLOT_ENDED')),
                    UNIQUE(entry_id, booking_date, slot_no)
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS temporary_seat_holds (
                    hold_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    entry_id INTEGER NOT NULL,
                    seat_id INTEGER NOT NULL REFERENCES seats(seat_id),
                    booking_date TEXT NOT NULL,
                    slot_no INTEGER NOT NULL REFERENCES time_slots(slot_no),
                    hold_start_time TEXT NOT NULL,
                    expiration_time TEXT NOT NULL CHECK(expiration_time > hold_start_time),
                    status TEXT NOT NULL CHECK(status IN ('PENDING','ACCEPTED','EXPIRED','CANCELLED')),
                    FOREIGN KEY(entry_id,booking_date,slot_no) REFERENCES waitlist_entries(entry_id,booking_date,slot_no)
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS reservations (
                    reservation_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id TEXT NOT NULL REFERENCES accounts(user_id),
                    seat_id INTEGER NOT NULL REFERENCES seats(seat_id),
                    booking_date TEXT NOT NULL,
                    slot_no INTEGER NOT NULL REFERENCES time_slots(slot_no),
                    created_at TEXT NOT NULL,
                    check_in_deadline TEXT NOT NULL,
                    checked_in_at TEXT,
                    source_hold_id INTEGER UNIQUE REFERENCES temporary_seat_holds(hold_id),
                    status TEXT NOT NULL CHECK(status IN ('RESERVED','CHECKED_IN','CANCELLED','NO_SHOW','COMPLETED','EXPIRED'))
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS notifications (
                    notification_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id TEXT NOT NULL REFERENCES accounts(user_id),
                    hold_id INTEGER REFERENCES temporary_seat_holds(hold_id),
                    created_at TEXT NOT NULL, title TEXT NOT NULL, message TEXT NOT NULL
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS admin_action_records (
                    action_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    admin_id TEXT NOT NULL REFERENCES accounts(user_id),
                    action TEXT NOT NULL, target_type TEXT NOT NULL, target_id TEXT NOT NULL,
                    reason TEXT NOT NULL, created_at TEXT NOT NULL
                )
                """);
            s.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS uq_res_seat_active ON reservations(seat_id,booking_date,slot_no) WHERE status IN ('RESERVED','CHECKED_IN')");
            s.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS uq_res_student_active ON reservations(student_id,booking_date,slot_no) WHERE status IN ('RESERVED','CHECKED_IN')");
            s.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS uq_wait_student_active ON waitlist_entries(student_id,booking_date,slot_no) WHERE status IN ('WAITING','HOLD_OFFERED')");
            s.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS uq_hold_entry_pending ON temporary_seat_holds(entry_id) WHERE status='PENDING'");
            s.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS uq_hold_seat_pending ON temporary_seat_holds(seat_id,booking_date,slot_no) WHERE status='PENDING'");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS ix_wait_queue ON waitlist_entries(room_id,booking_date,slot_no,status,registered_at,entry_id)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS ix_notification_student ON notifications(student_id,created_at)");
            // Cross-table safety: a seat cannot simultaneously have a pending hold and an active reservation.
            for (String event : new String[]{"INSERT", "UPDATE"}) {
                s.executeUpdate("CREATE TRIGGER IF NOT EXISTS guard_res_" + event.toLowerCase(java.util.Locale.ROOT) + " BEFORE " + event + " ON reservations " + """
                    WHEN NEW.status IN ('RESERVED','CHECKED_IN')
                    BEGIN
                      SELECT RAISE(ABORT,'seat has pending hold') WHERE EXISTS (
                        SELECT 1 FROM temporary_seat_holds h WHERE h.seat_id=NEW.seat_id AND h.booking_date=NEW.booking_date AND h.slot_no=NEW.slot_no AND h.status='PENDING');
                      SELECT RAISE(ABORT,'seat disabled') WHERE NOT EXISTS (SELECT 1 FROM seats WHERE seat_id=NEW.seat_id AND enabled=1);
                    END
                    """);
                s.executeUpdate("CREATE TRIGGER IF NOT EXISTS guard_hold_" + event.toLowerCase(java.util.Locale.ROOT) + " BEFORE " + event + " ON temporary_seat_holds " + """
                    WHEN NEW.status='PENDING'
                    BEGIN
                      SELECT RAISE(ABORT,'seat reserved') WHERE EXISTS (
                        SELECT 1 FROM reservations r WHERE r.seat_id=NEW.seat_id AND r.booking_date=NEW.booking_date AND r.slot_no=NEW.slot_no AND r.status IN ('RESERVED','CHECKED_IN'));
                      SELECT RAISE(ABORT,'hold room mismatch or seat disabled') WHERE NOT EXISTS (
                        SELECT 1 FROM waitlist_entries e JOIN seats s ON s.room_id=e.room_id WHERE e.entry_id=NEW.entry_id AND s.seat_id=NEW.seat_id AND s.enabled=1);
                    END
                    """);
            }
        }
    }
}

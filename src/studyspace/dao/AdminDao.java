package studyspace.dao;
import java.sql.*;
import java.time.*;
import java.util.*;
import studyspace.db.SqlTime;
import studyspace.security.PasswordHasher.Credential;

/** Administrator queries and updates (member E). Row records are persistence DTOs, not the Class Diagram. */
public final class AdminDao {
    public record SeatRow(long id,String roomId,String roomName,String label,boolean enabled,int activeReservations) { }
    public record ReservationRow(long id,String studentId,String studentName,long seatId,String roomName,String seatLabel,LocalDate date,int slotNo,LocalDateTime deadline,String status) { }
    public record StudentRow(String userId,String account,String displayName,boolean enabled) { }
    public record ActionRow(long id,String adminId,String action,String targetType,String targetId,String reason,LocalDateTime createdAt) { }
    public record EntryRow(long id,String studentId,LocalDate date,int slotNo) { }
    public record SlotKey(LocalDate date,int slotNo) { }
    public record HoldRow(long id,long entryId,String studentId,LocalDate date,int slotNo) { }

    private static final String ACTIVE="('RESERVED','CHECKED_IN')";
    private static final String RES_SELECT="SELECT r.reservation_id,r.student_id,a.display_name,r.seat_id,room.name,s.seat_label,r.booking_date,r.slot_no,r.check_in_deadline,r.status FROM reservations r JOIN accounts a ON a.user_id=r.student_id JOIN seats s ON s.seat_id=r.seat_id JOIN study_rooms room ON room.room_id=s.room_id ";
    private static ReservationRow mapRes(ResultSet r)throws SQLException{return new ReservationRow(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getString(5),r.getString(6),LocalDate.parse(r.getString(7)),r.getInt(8),SqlTime.parse(r.getString(9)),r.getString(10));}

    public boolean enabledAdmin(Connection c,String id)throws SQLException{return Sql.count(c,"SELECT COUNT(*) FROM accounts WHERE user_id=? AND role='ADMIN' AND enabled=1",id)==1;}

    // ===== Seats =====
    public List<SeatRow> seats(Connection c,String roomId)throws SQLException{
        return Sql.list(c,"SELECT s.seat_id,s.room_id,room.name,s.seat_label,s.enabled,(SELECT COUNT(*) FROM reservations r WHERE r.seat_id=s.seat_id AND r.status IN "+ACTIVE+") FROM seats s JOIN study_rooms room ON room.room_id=s.room_id WHERE s.room_id=? ORDER BY s.seat_label",
            r->new SeatRow(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5)!=0,r.getInt(6)),roomId);
    }
    public Optional<SeatRow> seat(Connection c,long seatId)throws SQLException{
        return Sql.list(c,"SELECT s.seat_id,s.room_id,room.name,s.seat_label,s.enabled,(SELECT COUNT(*) FROM reservations r WHERE r.seat_id=s.seat_id AND r.status IN "+ACTIVE+") FROM seats s JOIN study_rooms room ON room.room_id=s.room_id WHERE s.seat_id=?",
            r->new SeatRow(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5)!=0,r.getInt(6)),seatId).stream().findFirst();
    }
    public boolean seatLabelExists(Connection c,String roomId,String label)throws SQLException{return Sql.count(c,"SELECT COUNT(*) FROM seats WHERE room_id=? AND seat_label=?",roomId,label)>0;}
    public long insertSeat(Connection c,String roomId,String label)throws SQLException{return Sql.insert(c,"INSERT INTO seats(room_id,seat_label,enabled) VALUES(?,?,1)",roomId,label);}
    public boolean renameSeat(Connection c,long seatId,String label)throws SQLException{return Sql.update(c,"UPDATE seats SET seat_label=? WHERE seat_id=?",label,seatId)==1;}
    public boolean setSeatEnabled(Connection c,long seatId,boolean enabled)throws SQLException{return Sql.update(c,"UPDATE seats SET enabled=? WHERE seat_id=?",enabled?1:0,seatId)==1;}
    /** (date, slot) pairs that still have waiting entries in a room; used to treat a new/re-enabled seat as a release (C58). */
    public List<SlotKey> waitingSlots(Connection c,String roomId)throws SQLException{
        return Sql.list(c,"SELECT booking_date,slot_no FROM waitlist_entries WHERE room_id=? AND status='WAITING' GROUP BY booking_date,slot_no ORDER BY booking_date,slot_no",
            r->new SlotKey(LocalDate.parse(r.getString(1)),r.getInt(2)),roomId);
    }
    public List<HoldRow> pendingHoldsForSeat(Connection c,long seatId)throws SQLException{
        return Sql.list(c,"SELECT h.hold_id,h.entry_id,e.student_id,h.booking_date,h.slot_no FROM temporary_seat_holds h JOIN waitlist_entries e ON e.entry_id=h.entry_id WHERE h.seat_id=? AND h.status='PENDING'",
            r->new HoldRow(r.getLong(1),r.getLong(2),r.getString(3),LocalDate.parse(r.getString(4)),r.getInt(5)),seatId);
    }
    /** C57: cancel the hold and put the entry back in the queue; registered_at is unchanged so the original position is kept. */
    public void revertHoldToWaiting(Connection c,HoldRow h)throws SQLException{
        Sql.update(c,"UPDATE temporary_seat_holds SET status='CANCELLED' WHERE hold_id=? AND status='PENDING'",h.id());
        Sql.update(c,"UPDATE waitlist_entries SET status='WAITING' WHERE entry_id=? AND status='HOLD_OFFERED'",h.entryId());
    }

    // ===== Reservations =====
    public List<ReservationRow> reservations(Connection c,LocalDate date)throws SQLException{
        return date==null
            ? Sql.list(c,RES_SELECT+"ORDER BY r.booking_date DESC,r.slot_no,room.room_id,s.seat_label",AdminDao::mapRes)
            : Sql.list(c,RES_SELECT+"WHERE r.booking_date=? ORDER BY r.slot_no,room.room_id,s.seat_label",AdminDao::mapRes,date.toString());
    }
    public Optional<ReservationRow> reservation(Connection c,long id)throws SQLException{return Sql.list(c,RES_SELECT+"WHERE r.reservation_id=?",AdminDao::mapRes,id).stream().findFirst();}
    /** C48: an administrator may cancel any active reservation, including one already checked in. */
    public boolean cancelActiveReservation(Connection c,long id)throws SQLException{return Sql.update(c,"UPDATE reservations SET status='CANCELLED' WHERE reservation_id=? AND status IN "+ACTIVE,id)==1;}
    public List<ReservationRow> reservedOf(Connection c,String studentId)throws SQLException{return Sql.list(c,RES_SELECT+"WHERE r.student_id=? AND r.status='RESERVED'",AdminDao::mapRes,studentId);}
    public List<EntryRow> activeEntriesOf(Connection c,String studentId)throws SQLException{
        return Sql.list(c,"SELECT entry_id,student_id,booking_date,slot_no FROM waitlist_entries WHERE student_id=? AND status IN ('WAITING','HOLD_OFFERED')",
            r->new EntryRow(r.getLong(1),r.getString(2),LocalDate.parse(r.getString(3)),r.getInt(4)),studentId);
    }

    // ===== Accounts =====
    public List<StudentRow> students(Connection c)throws SQLException{return Sql.list(c,"SELECT user_id,account,display_name,enabled FROM accounts WHERE role='STUDENT' ORDER BY user_id",r->new StudentRow(r.getString(1),r.getString(2),r.getString(3),r.getInt(4)!=0));}
    public Optional<StudentRow> student(Connection c,String id)throws SQLException{return Sql.list(c,"SELECT user_id,account,display_name,enabled FROM accounts WHERE role='STUDENT' AND user_id=?",r->new StudentRow(r.getString(1),r.getString(2),r.getString(3),r.getInt(4)!=0),id).stream().findFirst();}
    public boolean accountExists(Connection c,String account)throws SQLException{return Sql.count(c,"SELECT COUNT(*) FROM accounts WHERE user_id=? OR account=? COLLATE NOCASE",account,account)>0;}
    public void insertStudent(Connection c,String account,String name,Credential cred)throws SQLException{
        Sql.update(c,"INSERT INTO accounts(user_id,account,display_name,role,enabled,password_hash,password_salt,password_iterations) VALUES(?,?,?,'STUDENT',1,?,?,?)",account,account,name,cred.hash(),cred.salt(),cred.iterations());
    }
    public boolean renameStudent(Connection c,String id,String name)throws SQLException{return Sql.update(c,"UPDATE accounts SET display_name=? WHERE user_id=? AND role='STUDENT'",name,id)==1;}
    public boolean setPassword(Connection c,String id,Credential cred)throws SQLException{return Sql.update(c,"UPDATE accounts SET password_hash=?,password_salt=?,password_iterations=? WHERE user_id=? AND role='STUDENT'",cred.hash(),cred.salt(),cred.iterations(),id)==1;}
    public boolean setStudentEnabled(Connection c,String id,boolean enabled)throws SQLException{return Sql.update(c,"UPDATE accounts SET enabled=? WHERE user_id=? AND role='STUDENT'",enabled?1:0,id)==1;}

    // ===== Admin action records（C33）and notifications =====
    public void record(Connection c,String adminId,String action,String targetType,String targetId,String reason,LocalDateTime now)throws SQLException{
        Sql.update(c,"INSERT INTO admin_action_records(admin_id,action,target_type,target_id,reason,created_at) VALUES(?,?,?,?,?,?)",adminId,action,targetType,targetId,reason,SqlTime.format(now));
    }
    public List<ActionRow> actions(Connection c)throws SQLException{
        return Sql.list(c,"SELECT action_id,admin_id,action,target_type,target_id,reason,created_at FROM admin_action_records ORDER BY created_at DESC,action_id DESC",
            r->new ActionRow(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),SqlTime.parse(r.getString(7))));
    }
    public void notify(Connection c,String studentId,String title,String message,LocalDateTime now)throws SQLException{
        Sql.update(c,"INSERT INTO notifications(student_id,hold_id,created_at,title,message) VALUES(?,NULL,?,?,?)",studentId,SqlTime.format(now),title,message);
    }
    public int accountCount(Connection c)throws SQLException{return Sql.count(c,"SELECT COUNT(*) FROM accounts");}
}

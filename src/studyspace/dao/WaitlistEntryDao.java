package studyspace.dao;
import java.sql.*;
import java.time.*;
import java.util.*;
import studyspace.db.SqlTime;

public final class WaitlistEntryDao {
    public record Row(long id,String studentId,String roomId,String roomName,LocalDate date,int slotNo,LocalDateTime registeredAt,String status) { }
    private static final String SELECT="SELECT e.entry_id,e.student_id,e.room_id,r.name,e.booking_date,e.slot_no,e.registered_at,e.status FROM waitlist_entries e JOIN study_rooms r ON r.room_id=e.room_id ";
    private static Row map(ResultSet r)throws SQLException{return new Row(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),LocalDate.parse(r.getString(5)),r.getInt(6),SqlTime.parse(r.getString(7)),r.getString(8));}
    public List<Row> findByStudent(Connection c,String id)throws SQLException{return Sql.list(c,SELECT+"WHERE e.student_id=? ORDER BY e.booking_date,e.slot_no,e.entry_id",WaitlistEntryDao::map,id);}
    public List<Row> activeAt(Connection c,String id,LocalDate date,int slot)throws SQLException{return Sql.list(c,SELECT+"WHERE e.student_id=? AND e.booking_date=? AND e.slot_no=? AND e.status IN ('WAITING','HOLD_OFFERED')",WaitlistEntryDao::map,id,date.toString(),slot);}
    public Optional<Row> findOwned(Connection c,String id,long entry)throws SQLException{return Sql.list(c,SELECT+"WHERE e.student_id=? AND e.entry_id=?",WaitlistEntryDao::map,id,entry).stream().findFirst();}
    public int countActive(Connection c,String id)throws SQLException{return Sql.count(c,"SELECT COUNT(*) FROM waitlist_entries WHERE student_id=? AND status IN ('WAITING','HOLD_OFFERED')",id);}
    public long insert(Connection c,String id,String room,LocalDate date,int slot,LocalDateTime now)throws SQLException{return Sql.insert(c,"INSERT INTO waitlist_entries(student_id,room_id,booking_date,slot_no,registered_at,status) VALUES(?,?,?,?,?,'WAITING')",id,room,date.toString(),slot,SqlTime.format(now));}
    public boolean cancel(Connection c,long entry)throws SQLException{return Sql.update(c,"UPDATE waitlist_entries SET status='CANCELLED' WHERE entry_id=? AND status IN ('WAITING','HOLD_OFFERED')",entry)==1;}
    public int position(Connection c,Row e)throws SQLException{return 1+Sql.count(c,"SELECT COUNT(*) FROM waitlist_entries WHERE room_id=? AND booking_date=? AND slot_no=? AND status='WAITING' AND (registered_at<? OR (registered_at=? AND entry_id<?))",e.roomId(),e.date().toString(),e.slotNo(),SqlTime.format(e.registeredAt()),SqlTime.format(e.registeredAt()),e.id());}
}

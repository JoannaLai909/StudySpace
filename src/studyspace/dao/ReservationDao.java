package studyspace.dao;
import java.sql.*;
import java.time.*;
import java.util.*;
import studyspace.db.SqlTime;

public final class ReservationDao {
    public record Row(long id,String studentId,long seatId,String roomName,String seatLabel,LocalDate date,int slotNo,LocalDateTime deadline,String status) { }
    private static final String SELECT="SELECT r.reservation_id,r.student_id,r.seat_id,room.name,s.seat_label,r.booking_date,r.slot_no,r.check_in_deadline,r.status FROM reservations r JOIN seats s ON s.seat_id=r.seat_id JOIN study_rooms room ON room.room_id=s.room_id ";
    private static Row map(ResultSet r)throws SQLException {return new Row(r.getLong(1),r.getString(2),r.getLong(3),r.getString(4),r.getString(5),LocalDate.parse(r.getString(6)),r.getInt(7),SqlTime.parse(r.getString(8)),r.getString(9));}
    public List<Row> findByStudent(Connection c,String id)throws SQLException {return Sql.list(c,SELECT+"WHERE r.student_id=? ORDER BY r.booking_date,r.slot_no,r.reservation_id",ReservationDao::map,id);}
    public Optional<Row> findOwned(Connection c,String id,long rid)throws SQLException {return Sql.list(c,SELECT+"WHERE r.student_id=? AND r.reservation_id=?",ReservationDao::map,id,rid).stream().findFirst();}
    public int countActive(Connection c,String id)throws SQLException {return Sql.count(c,"SELECT COUNT(*) FROM reservations WHERE student_id=? AND status IN ('RESERVED','CHECKED_IN')",id);}
    public boolean hasActiveAt(Connection c,String id,LocalDate date,int slot)throws SQLException {return Sql.count(c,"SELECT COUNT(*) FROM reservations WHERE student_id=? AND booking_date=? AND slot_no=? AND status IN ('RESERVED','CHECKED_IN')",id,date.toString(),slot)>0;}
    public long insert(Connection c,String id,long seat,LocalDate date,int slot,LocalDateTime now,LocalDateTime deadline)throws SQLException {
        return Sql.insert(c,"INSERT INTO reservations(student_id,seat_id,booking_date,slot_no,created_at,check_in_deadline,status) VALUES(?,?,?,?,?,?,'RESERVED')",id,seat,date.toString(),slot,SqlTime.format(now),SqlTime.format(deadline));
    }
    public boolean checkIn(Connection c,long id,LocalDateTime now)throws SQLException {return Sql.update(c,"UPDATE reservations SET status='CHECKED_IN',checked_in_at=? WHERE reservation_id=? AND status='RESERVED'",SqlTime.format(now),id)==1;}
    public boolean cancel(Connection c,long id)throws SQLException {return Sql.update(c,"UPDATE reservations SET status='CANCELLED' WHERE reservation_id=? AND status='RESERVED'",id)==1;}
}

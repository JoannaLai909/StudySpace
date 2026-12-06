package studyspace.dao;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Room, Seat and TimeSlot reference-data access. Row records are persistence DTOs. */
public final class CatalogDao {
    public record RoomRow(String id,String name,int seatCount) { }
    public record SlotRow(int no,LocalTime start,LocalTime end) { }
    public record SeatRow(long id,String roomId,String label,boolean enabled,boolean free) { }
    public List<RoomRow> rooms(Connection c)throws SQLException {
        return Sql.list(c,"SELECT r.room_id,r.name,COUNT(s.seat_id) n FROM study_rooms r LEFT JOIN seats s ON s.room_id=r.room_id AND s.enabled=1 GROUP BY r.room_id,r.name ORDER BY r.room_id",r->new RoomRow(r.getString(1),r.getString(2),r.getInt(3)));
    }
    public boolean roomExists(Connection c,String id)throws SQLException {return Sql.count(c,"SELECT COUNT(*) FROM study_rooms WHERE room_id=?",id)==1;}
    public List<SlotRow> slots(Connection c)throws SQLException {return Sql.list(c,"SELECT slot_no,start_time,end_time FROM time_slots ORDER BY slot_no",r->new SlotRow(r.getInt(1),LocalTime.parse(r.getString(2)),LocalTime.parse(r.getString(3))));}
    public Optional<SlotRow> slot(Connection c,int no)throws SQLException {return slots(c).stream().filter(s->s.no()==no).findFirst();}
    public List<SeatRow> seats(Connection c,String room,LocalDate date,int slot)throws SQLException {
        return Sql.list(c,"""
            SELECT s.seat_id,s.room_id,s.seat_label,s.enabled,
              CASE WHEN s.enabled=1 AND NOT EXISTS(SELECT 1 FROM reservations r WHERE r.seat_id=s.seat_id AND r.booking_date=? AND r.slot_no=? AND r.status IN ('RESERVED','CHECKED_IN'))
              AND NOT EXISTS(SELECT 1 FROM temporary_seat_holds h WHERE h.seat_id=s.seat_id AND h.booking_date=? AND h.slot_no=? AND h.status='PENDING') THEN 1 ELSE 0 END AS free
            FROM seats s WHERE s.room_id=? ORDER BY s.seat_label
            """,r->new SeatRow(r.getLong(1),r.getString(2),r.getString(3),r.getInt(4)!=0,r.getInt(5)!=0),date.toString(),slot,date.toString(),slot,room);
    }
}

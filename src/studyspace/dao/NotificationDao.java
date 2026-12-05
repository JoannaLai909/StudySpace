package studyspace.dao;
import java.sql.*;
import java.time.*;
import java.util.*;
import studyspace.db.SqlTime;
public final class NotificationDao {
    public record Row(long id,LocalDateTime createdAt,String title,String message,Long holdId,Long entryId,String seatLabel,LocalDateTime expires,boolean pending) { }
    public List<Row> findByStudent(Connection c,String id)throws SQLException {
        return Sql.list(c,"""
            SELECT n.notification_id,n.created_at,n.title,n.message,h.hold_id,h.entry_id,s.seat_label,h.expiration_time,h.status,e.status
            FROM notifications n LEFT JOIN temporary_seat_holds h ON h.hold_id=n.hold_id
            LEFT JOIN waitlist_entries e ON e.entry_id=h.entry_id LEFT JOIN seats s ON s.seat_id=h.seat_id
            WHERE n.student_id=? ORDER BY n.created_at DESC,n.notification_id DESC
            """,r->new Row(r.getLong(1),SqlTime.parse(r.getString(2)),r.getString(3),r.getString(4),r.getObject(5)==null?null:r.getLong(5),r.getObject(6)==null?null:r.getLong(6),r.getString(7),r.getString(8)==null?null:SqlTime.parse(r.getString(8)),"PENDING".equals(r.getString(9))&&"HOLD_OFFERED".equals(r.getString(10))),id);
    }
}

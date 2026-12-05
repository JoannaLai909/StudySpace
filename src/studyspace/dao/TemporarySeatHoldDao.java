package studyspace.dao;
import java.sql.*;
import java.util.*;
public final class TemporarySeatHoldDao {
    /** Cancel any current hold without deleting history. Return released seats for member D. */
    public List<Long> cancelPendingForEntry(Connection c,long entry)throws SQLException {
        List<Long> seats=Sql.list(c,"SELECT seat_id FROM temporary_seat_holds WHERE entry_id=? AND status='PENDING'",r->r.getLong(1),entry);
        Sql.update(c,"UPDATE temporary_seat_holds SET status='CANCELLED' WHERE entry_id=? AND status='PENDING'",entry);
        return seats;
    }
}

package studyspace.controller;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import studyspace.ui.port.WaitlistService.ActionResult;

/** Integration contract for member D. All calls run inside the caller's transaction.
 * Implementations must not commit, close the connection, or open a second writer.
 * No silent production no-op is provided. Status names are provisional until joint review.
 */
public interface Lifecycle {
    void processExpired(Connection c, LocalDateTime now) throws SQLException;
    void releaseSeat(Connection c, long seatId, LocalDate date, int slotNo, LocalDateTime now) throws SQLException;
    /** Return a failure for deliberate invalidation (e.g. C42) to commit it; throw SQL errors to roll back. */
    ActionResult acceptWaitlistOffer(Connection c, String studentId, long holdId, LocalDateTime now) throws SQLException;
}

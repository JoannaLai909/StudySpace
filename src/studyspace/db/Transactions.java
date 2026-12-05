package studyspace.db;
import java.sql.*;
/** The Xerial connection uses transaction_mode=IMMEDIATE. Use one connection for all business updates. */
public final class Transactions {
    private Transactions() { }
    @FunctionalInterface public interface Work<T> { T run(Connection c) throws SQLException; }
    public static <T> T write(Database db, Work<T> work) throws SQLException {
        try (Connection c = db.open()) {
            c.setAutoCommit(false);
            try {
                T result=work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            }
        }
    }
}

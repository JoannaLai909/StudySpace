package studyspace.dao;
import java.sql.*;
import java.util.Optional;
import studyspace.security.PasswordHasher.Credential;
import studyspace.ui.port.AuthService.Role;

/** JDBC row mapping. AccountRow is not an approved domain Class Diagram. */
public final class AccountDao {
    public record AccountRow(String userId, String account, String displayName, Role role, boolean enabled, Credential credential) { }
    public Optional<AccountRow> findByAccount(Connection c, String account) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT * FROM accounts WHERE account=? COLLATE NOCASE")) {
            p.setString(1, account);
            try (ResultSet r = p.executeQuery()) {
                return r.next() ? Optional.of(new AccountRow(r.getString("user_id"), r.getString("account"), r.getString("display_name"), Role.valueOf(r.getString("role")), r.getInt("enabled") != 0, new Credential(r.getString("password_hash"), r.getString("password_salt"), r.getInt("password_iterations")))) : Optional.empty();
            }
        }
    }
    public boolean enabledStudent(Connection c, String id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT 1 FROM accounts WHERE user_id=? AND role='STUDENT' AND enabled=1")) {
            p.setString(1,id); try (ResultSet r=p.executeQuery()) { return r.next(); }
        }
    }
    public void insertIfAbsent(Connection c, String id, String account, String name, Role role, boolean enabled, Credential credential) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO accounts(user_id,account,display_name,role,enabled,password_hash,password_salt,password_iterations) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(user_id) DO NOTHING")) {
            p.setString(1,id); p.setString(2,account); p.setString(3,name); p.setString(4,role.name()); p.setInt(5,enabled?1:0); p.setString(6,credential.hash()); p.setString(7,credential.salt()); p.setInt(8,credential.iterations()); p.executeUpdate();
        }
    }
}

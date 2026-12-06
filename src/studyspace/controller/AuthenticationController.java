package studyspace.controller;
import studyspace.dao.AccountDao;
import studyspace.db.Database;
import studyspace.db.Transactions;
import studyspace.security.PasswordHasher;
import studyspace.ui.port.AuthService;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class AuthenticationController implements AuthService {
    private final Database database;
    private final AccountDao accounts = new AccountDao();
    private final Lifecycle lifecycle;
    private final Clock clock;
    public AuthenticationController(Database db, Lifecycle lifecycle, Clock clock) {
        this.database=Objects.requireNonNull(db); this.lifecycle=Objects.requireNonNull(lifecycle); this.clock=Objects.requireNonNull(clock);
    }
    @Override public LoginResult login(String account, char[] password) {
        if (account==null || account.isBlank() || password==null || password.length==0) return LoginResult.fail("請輸入帳號與密碼");
        try {
            return Transactions.write(database, c -> {
                lifecycle.processExpired(c, LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
                var row=accounts.findByAccount(c, account.trim()).orElse(null);
                if (row==null || !PasswordHasher.verify(password,row.credential())) return LoginResult.fail("帳號或密碼錯誤");
                if (!row.enabled()) return LoginResult.fail("此帳號已停用，請洽管理員");
                return LoginResult.ok(row.userId(),row.displayName(),row.role());
            });
        } catch (SQLException ex) { return LoginResult.fail("資料庫暫時無法使用，請稍後再試"); }
    }
}

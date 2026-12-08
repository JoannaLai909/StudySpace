package studyspace.db;
import studyspace.dao.AccountDao;
import studyspace.security.PasswordHasher;
import studyspace.ui.port.AuthService.Role;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;

/** Explicit opt-in for fake accounts only. Never run on a real user database. */
public final class TestAccounts {
    private TestAccounts() { }
    public static void seed(Database db) throws SQLException {
        Transactions.write(db,c -> {
            AccountDao dao = new AccountDao();
            String[][] rows={{"s001","測試學生甲"},{"s002","測試學生乙"},{"s003","已停用學生"},{"admin","測試管理員"}};
            for (String[] r : rows) {
                boolean admin=r[0].equals("admin");
                char[] password=(admin?"admin123":"test123").toCharArray();
                try { dao.insertIfAbsent(c,r[0],r[0],r[1],admin?Role.ADMIN:Role.STUDENT,!r[0].equals("s003"),PasswordHasher.create(password)); }
                finally { Arrays.fill(password,'\0'); }
            }
            return null;
        });
    }
    /**
     * 首次啟動用（組員 E）：只有在資料庫完全沒有任何帳號時才建立展示用測試帳號，可重複呼叫。
     * 已有任何帳號（包含管理員新增的學生）時不做任何事。回傳是否有建立帳號。
     */
    public static boolean seedIfEmpty(Database db) throws SQLException {
        boolean empty = Transactions.write(db, c -> {
            try (var s = c.createStatement(); var r = s.executeQuery("SELECT COUNT(*) FROM accounts")) {
                r.next();
                return r.getInt(1) == 0;
            }
        });
        if (empty) seed(db);
        return empty;
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=2 || !args[0].equals("--test-only")) { System.err.println("Usage: TestAccounts --test-only PATH_TO_TEST_DB"); return; }
        Database db=new Database(Path.of(args[1])); db.initialize(); seed(db);
        System.out.println("TEST ONLY accounts initialized (existing accounts preserved).");
    }
}

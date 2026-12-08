package studyspace;

import studyspace.controller.SqliteLifecycle;
import studyspace.ui.LoginFrame;
import studyspace.ui.UiStyle;
import studyspace.ui.demo.DemoBackend;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

/**
 * StudySpace 程式進入點（組員 E 整合）。
 *
 * <pre>
 * java -cp 'out:lib/*' studyspace.Main                 正式 SQLite 後端（預設 data/studyspace.db）
 * java -cp 'out:lib/*' studyspace.Main PATH_TO_DB      指定資料庫檔案
 * java -cp out studyspace.Main --demo                  DEMO ONLY 記憶體假資料（不需 SQLite）
 * </pre>
 */
public final class Main {

    static final Path DEFAULT_DATABASE = Path.of("data", "studyspace.db");

    private Main() { }

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--demo")) {
            SwingUtilities.invokeLater(() -> {
                UiStyle.install();
                DemoBackend backend = new DemoBackend();
                new LoginFrame(backend, backend, backend, null).setVisible(true);
            });
            return;
        }
        Path database = args.length > 0 ? Path.of(args[0]) : DEFAULT_DATABASE;
        try {
            SqliteLauncher.launch(database, new SqliteLifecycle());
        } catch (Exception ex) {
            ex.printStackTrace();
            String hint = ex instanceof java.sql.SQLException && String.valueOf(ex.getMessage()).contains("No suitable driver")
                    ? "\n\n找不到 SQLite JDBC，請確認執行時 classpath 含有 lib/*（見 docs/member-E-integration.md）。"
                    : "";
            JOptionPane.showMessageDialog(null,
                    "無法開啟資料庫：" + database.toAbsolutePath() + "\n" + ex.getMessage() + hint
                            + "\n\n若只想看畫面，可使用 --demo 參數啟動 DEMO 模式。",
                    "StudySpace 啟動失敗", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}

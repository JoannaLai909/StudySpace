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
        if (args.length > 0 && args[0].startsWith("-")) {
            // 不認得的選項（例如 --help）只顯示用法，避免被當成資料庫路徑而建立奇怪的檔案
            System.out.println("用法：java -cp 'out:lib/*' studyspace.Main [資料庫檔案路徑 | --demo]");
            return;
        }
        Path database = args.length > 0 ? Path.of(args[0]) : DEFAULT_DATABASE;
        try {
            SqliteLauncher.launch(database, new SqliteLifecycle());
        } catch (Exception ex) {
            ex.printStackTrace();
            // 詳細原因印在主控台（見上方 printStackTrace）；畫面只顯示給使用者看的訊息
            JOptionPane.showMessageDialog(null,
                    "系統無法開啟資料庫，請確認程式檔案完整後再試一次。\n\n資料庫位置：" + database.toAbsolutePath(),
                    "StudySpace 啟動失敗", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}

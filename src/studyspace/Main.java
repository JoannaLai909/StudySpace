package studyspace;

import studyspace.ui.LoginFrame;
import studyspace.ui.UiStyle;
import studyspace.ui.demo.DemoBackend;

import javax.swing.SwingUtilities;

/**
 * StudySpace 程式進入點。
 *
 * <p>目前使用 DEMO ONLY 的 {@link DemoBackend}。之後組員 C / D 完成正式類別與 SQLite 存取後，
 * 只要把這裡換成正式的 AuthService / WaitlistService 實作即可。
 */
public final class Main {

    private Main() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiStyle.install();
            DemoBackend backend = new DemoBackend();
            new LoginFrame(backend, backend, backend).setVisible(true);
        });
    }
}

package studyspace.ui;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 組員 E：把資料庫操作移到背景執行緒（SwingWorker），避免畫面卡住。
 *
 * <p>執行期間在視窗上蓋一層透明遮罩並顯示等待游標，防止使用者重複按按鈕；
 * 完成後在事件執行緒（EDT）呼叫 {@code onDone}。發生非預期錯誤時顯示友善訊息。
 */
public final class UiTasks {

    private UiTasks() { }

    public static <T> void run(Component owner, Supplier<T> work, Consumer<T> onDone) {
        JRootPane root = SwingUtilities.getRootPane(owner);
        Component glass = root == null ? null : root.getGlassPane();
        if (glass instanceof JComponent g && g.getMouseListeners().length == 0) {
            g.addMouseListener(new MouseAdapter() { }); // 吃掉滑鼠事件
        }
        if (glass != null) {
            glass.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            glass.setVisible(true);
        }
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() {
                return work.get();
            }

            @Override
            protected void done() {
                if (glass != null) {
                    glass.setVisible(false);
                    glass.setCursor(Cursor.getDefaultCursor());
                }
                T result;
                try {
                    result = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException ex) {
                    showError(owner, ex.getCause());
                    return;
                }
                onDone.accept(result);
            }
        }.execute();
    }

    static void showError(Component owner, Throwable cause) {
        JOptionPane.showMessageDialog(owner,
                "系統暫時無法完成此操作，請稍後再試。\n（" + UiGuard.describe(cause) + "）",
                "系統錯誤", JOptionPane.ERROR_MESSAGE);
    }
}

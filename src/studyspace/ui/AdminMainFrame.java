package studyspace.ui;

import studyspace.ui.port.AdminService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理員登入後的主畫面（組員 E）：座位管理、所有預約、學生帳號、操作紀錄。
 * 版面沿用學生主畫面（上方標題列、左側選單、右側內容）。
 */
public final class AdminMainFrame extends JFrame {

    private final Runnable onLogout;
    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final Map<String, StudentMainFrame.NavItem> navs = new LinkedHashMap<>();
    private final Map<String, AdminPanels.TablePage<?>> panels = new LinkedHashMap<>();

    public AdminMainFrame(AdminService service, String adminId, String displayName, Runnable onLogout) {
        super("StudySpace — 管理員");
        this.onLogout = onLogout;

        addPage("seats", "座位管理", new AdminPanels.SeatsPage(service, adminId));
        addPage("reservations", "所有預約", new AdminPanels.ReservationsPage(service, adminId));
        addPage("students", "學生帳號", new AdminPanels.StudentsPage(service, adminId));
        addPage("actions", "操作紀錄", new AdminPanels.ActionsPage(service, adminId));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiStyle.BG);
        root.add(buildTopBar(displayName, adminId), BorderLayout.NORTH);
        root.add(buildSidebar(), BorderLayout.WEST);
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        root.add(content, BorderLayout.CENTER);
        setContentPane(root);

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) { logout(); }
        });
        setSize(1180, 720);
        setMinimumSize(new Dimension(1000, 620));
        setLocationRelativeTo(null);
        show("seats");
    }

    private void addPage(String key, String title, AdminPanels.TablePage<?> panel) {
        navs.put(key, new StudentMainFrame.NavItem(title, () -> show(key)));
        panels.put(key, panel);
        content.add(panel, key);
    }

    private JComponent buildTopBar(String displayName, String adminId) {
        return StudentMainFrame.topBar("管理員", displayName, adminId, this::logout);
    }

    private JComponent buildSidebar() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBackground(UiStyle.SURFACE);
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(16, 0, 16, 0)));
        side.setPreferredSize(new Dimension(200, 0));
        JLabel section = UiStyle.label("管理功能", Font.BOLD, 12, UiStyle.MUTED);
        section.setBorder(BorderFactory.createEmptyBorder(0, 20, 6, 0));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(section);
        for (StudentMainFrame.NavItem nav : navs.values()) {
            side.add(nav);
        }
        side.add(Box.createVerticalGlue());
        return side;
    }

    private void show(String key) {
        pages.show(content, key);
        navs.forEach((k, nav) -> nav.setActive(k.equals(key)));
        panels.get(key).refresh(); // 切換分頁時重新讀取（其他分頁的操作可能影響資料）
    }

    private void logout() {
        dispose();
        onLogout.run();
    }
}

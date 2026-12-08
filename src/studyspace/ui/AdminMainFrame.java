package studyspace.ui;

import studyspace.ui.port.AdminService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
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

        addPage("seats", "座位管理", "新增、修改、停用座位", new AdminPanels.SeatsPage(service, adminId));
        addPage("reservations", "所有預約", "查看與取消預約", new AdminPanels.ReservationsPage(service, adminId));
        addPage("students", "學生帳號", "帳號、密碼與停用", new AdminPanels.StudentsPage(service, adminId));
        addPage("actions", "操作紀錄", "管理員操作追查", new AdminPanels.ActionsPage(service, adminId));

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

    private void addPage(String key, String title, String subtitle, AdminPanels.TablePage<?> panel) {
        navs.put(key, new StudentMainFrame.NavItem(title, subtitle, () -> show(key)));
        panels.put(key, panel);
        content.add(panel, key);
    }

    private JComponent buildTopBar(String displayName, String adminId) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(UiStyle.SURFACE);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(12, 24, 12, 20)));
        JPanel brand = UiStyle.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brand.add(UiStyle.label("StudySpace", Font.BOLD, 20, UiStyle.PRIMARY));
        brand.add(UiStyle.hint("管理員後台"));
        bar.add(brand, BorderLayout.WEST);

        JPanel right = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        JPanel who = UiStyle.clear(null);
        who.setLayout(new BoxLayout(who, BoxLayout.Y_AXIS));
        who.add(UiStyle.label(displayName, Font.BOLD, 14, UiStyle.TEXT));
        who.add(UiStyle.hint("管理員 · " + adminId));
        right.add(UiStyle.avatar(displayName));
        right.add(who);
        JButton logout = UiStyle.secondary("登出");
        logout.addActionListener(e -> logout());
        right.add(logout);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private JComponent buildSidebar() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBackground(UiStyle.SURFACE);
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(20, 14, 20, 14)));
        side.setPreferredSize(new Dimension(220, 0));
        JLabel section = UiStyle.label("管理功能", Font.BOLD, 12, UiStyle.MUTED);
        section.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 0));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(section);
        for (StudentMainFrame.NavItem nav : navs.values()) {
            side.add(nav);
            side.add(Box.createVerticalStrut(6));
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

package studyspace.ui;

import studyspace.ui.demo.DemoControls;
import studyspace.ui.port.WaitlistService;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** 學生登入後的主畫面：候補登記、候補通知兩個分頁。 */
public final class StudentMainFrame extends JFrame {

    private static final int TAB_WAITLIST = 0;
    private static final int TAB_NOTIFICATION = 1;

    private final WaitlistService service;
    private final String studentId;
    private final Runnable onLogout;

    private final JTabbedPane tabs = new JTabbedPane();
    private final WaitlistPanel waitlistPanel;
    private final NotificationPanel notificationPanel;

    public StudentMainFrame(WaitlistService service, String studentId, String displayName, Runnable onLogout) {
        super("StudySpace — 學生");
        this.service = service;
        this.studentId = studentId;
        this.onLogout = onLogout;

        waitlistPanel = new WaitlistPanel(service, studentId, this::refreshAll);
        notificationPanel = new NotificationPanel(service, studentId, this::refreshAll);

        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(UiStyle.padding(12));

        JPanel header = new JPanel(new BorderLayout());
        JLabel welcome = new JLabel("歡迎，" + displayName + "（" + studentId + "）");
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD, 16f));
        header.add(welcome, BorderLayout.WEST);
        JButton logout = new JButton("登出");
        logout.addActionListener(e -> logout());
        header.add(logout, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        tabs.addTab("候補登記", waitlistPanel);
        tabs.addTab("候補通知", notificationPanel);
        tabs.addChangeListener(e -> refreshAll());
        root.add(tabs, BorderLayout.CENTER);

        setContentPane(root);
        if (service instanceof DemoControls demo) {
            setJMenuBar(buildDemoMenu(demo));
        }

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                logout();
            }
        });
        setSize(900, 620);
        setLocationRelativeTo(null);

        refreshAll();
        // C11：登入後若有待確認的候補保留，直接切到通知分頁提醒學生
        if (notificationPanel.pendingHoldCount() > 0) {
            tabs.setSelectedIndex(TAB_NOTIFICATION);
        }
    }

    /** 兩個分頁的資料互相影響（例如確認候補後候補狀態改變），所以一起重新整理。 */
    private void refreshAll() {
        waitlistPanel.refresh();
        notificationPanel.refresh();
        int pending = notificationPanel.pendingHoldCount();
        tabs.setTitleAt(TAB_NOTIFICATION, pending > 0 ? "候補通知 (" + pending + " 待確認)" : "候補通知");
        tabs.setTitleAt(TAB_WAITLIST, "候補登記");
    }

    private JMenuBar buildDemoMenu(DemoControls demo) {
        JMenuBar bar = new JMenuBar();
        JMenu menu = new JMenu("DEMO ONLY");
        JMenuItem release = new JMenuItem("模擬目前選擇的時段有座位釋出…");
        release.addActionListener(e -> {
            WaitlistPanel.Selection s = waitlistPanel.currentSelection();
            String msg = demo.simulateSeatRelease(s.roomId(), s.date(), s.slotNo());
            JOptionPane.showMessageDialog(this, msg + "\n\n（正式的釋出與遞補邏輯由組員 D 實作）",
                    "DEMO ONLY", JOptionPane.INFORMATION_MESSAGE);
            refreshAll();
        });
        menu.add(release);
        bar.add(menu);
        return bar;
    }

    private void logout() {
        notificationPanel.stopTimer();
        dispose();
        onLogout.run();
    }
}

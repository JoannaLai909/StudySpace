package studyspace.ui;

import studyspace.ui.demo.DemoControls;
import studyspace.ui.port.ReservationService;
import studyspace.ui.port.WaitlistService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** 學生登入後的主畫面：上方標題列、左側選單（候補登記／候補通知）、右側內容。 */
public final class StudentMainFrame extends JFrame {

    private static final String PAGE_RESERVE = "reserve";
    private static final String PAGE_MY_RESERVATIONS = "myReservations";
    private static final String PAGE_WAITLIST = "waitlist";
    private static final String PAGE_NOTIFICATION = "notification";

    private final Runnable onLogout;

    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final ReservationPanel reservationPanel;
    private final MyReservationsPanel myReservationsPanel;
    private final WaitlistPanel waitlistPanel;
    private final NotificationPanel notificationPanel;
    private final NavItem reserveNav;
    private final NavItem myReservationsNav;
    private final NavItem waitlistNav;
    private final NavItem notificationNav;

    public StudentMainFrame(WaitlistService service, ReservationService reservationService,
                            String studentId, String displayName, Runnable onLogout) {
        super("StudySpace — 學生");
        this.onLogout = onLogout;

        reservationPanel = new ReservationPanel(reservationService, service, studentId, this::refreshAll);
        myReservationsPanel = new MyReservationsPanel(reservationService, studentId, this::refreshAll);
        waitlistPanel = new WaitlistPanel(service, studentId, this::refreshAll);
        notificationPanel = new NotificationPanel(service, studentId, this::refreshAll);
        reserveNav = new NavItem("座位預約", "查詢座位並預約", () -> show(PAGE_RESERVE));
        myReservationsNav = new NavItem("我的預約", "查看、報到與取消", () -> show(PAGE_MY_RESERVATIONS));
        waitlistNav = new NavItem("候補登記", "登記與管理我的候補", () -> show(PAGE_WAITLIST));
        notificationNav = new NavItem("候補通知", "查看座位保留並確認", () -> show(PAGE_NOTIFICATION));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiStyle.BG);
        root.add(buildTopBar(displayName, studentId, service), BorderLayout.NORTH);
        root.add(buildSidebar(), BorderLayout.WEST);

        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        content.add(reservationPanel, PAGE_RESERVE);
        content.add(myReservationsPanel, PAGE_MY_RESERVATIONS);
        content.add(waitlistPanel, PAGE_WAITLIST);
        content.add(notificationPanel, PAGE_NOTIFICATION);
        root.add(content, BorderLayout.CENTER);
        setContentPane(root);

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                logout();
            }
        });
        setSize(1120, 700);
        setMinimumSize(new Dimension(980, 620));
        setLocationRelativeTo(null);

        refreshAll();
        // C11：登入後若有待確認的候補保留，直接切到通知頁提醒學生
        show(notificationPanel.pendingHoldCount() > 0 ? PAGE_NOTIFICATION : PAGE_RESERVE);
    }

    private JComponent buildTopBar(String displayName, String studentId, WaitlistService service) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(UiStyle.SURFACE);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(12, 24, 12, 20)));

        JPanel brand = UiStyle.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        JLabel logo = UiStyle.label("StudySpace", Font.BOLD, 20, UiStyle.PRIMARY);
        brand.add(logo);
        brand.add(UiStyle.hint("校園自習室座位預約與候補"));
        bar.add(brand, BorderLayout.WEST);

        JPanel right = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        if (service instanceof DemoControls demo) {
            JButton demoButton = UiStyle.secondary("DEMO：模擬座位釋出");
            demoButton.setForeground(UiStyle.WARNING);
            demoButton.addActionListener(e -> simulateRelease(demo));
            right.add(demoButton);
        }
        JPanel who = UiStyle.clear(null);
        who.setLayout(new BoxLayout(who, BoxLayout.Y_AXIS));
        who.add(UiStyle.label(displayName, Font.BOLD, 14, UiStyle.TEXT));
        who.add(UiStyle.hint("學生 · " + studentId));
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

        side.add(sectionLabel("預約服務"));
        side.add(reserveNav);
        side.add(Box.createVerticalStrut(6));
        side.add(myReservationsNav);
        side.add(Box.createVerticalStrut(18));
        side.add(sectionLabel("候補服務"));
        side.add(waitlistNav);
        side.add(Box.createVerticalStrut(6));
        side.add(notificationNav);
        side.add(Box.createVerticalGlue());

        JLabel note = UiStyle.hint("<html>報到：時段開始後到<br>「我的預約」按「報到」</html>");
        note.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(note);
        return side;
    }

    private static JLabel sectionLabel(String text) {
        JLabel section = UiStyle.label(text, Font.BOLD, 12, UiStyle.MUTED);
        section.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 0));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        return section;
    }

    private void show(String page) {
        pages.show(content, page);
        reserveNav.setActive(PAGE_RESERVE.equals(page));
        myReservationsNav.setActive(PAGE_MY_RESERVATIONS.equals(page));
        waitlistNav.setActive(PAGE_WAITLIST.equals(page));
        notificationNav.setActive(PAGE_NOTIFICATION.equals(page));
        refreshAll();
    }

    /** 各頁的資料互相影響（例如預約會取消同時段候補、取消預約會釋出座位），所以一起重新整理。 */
    private void refreshAll() {
        reservationPanel.refresh();
        myReservationsPanel.refresh();
        waitlistPanel.refresh();
        notificationPanel.refresh();
        notificationNav.setBadge(notificationPanel.pendingHoldCount());
    }

    private void simulateRelease(DemoControls demo) {
        WaitlistPanel.Selection s = waitlistPanel.currentSelection();
        String msg = demo.simulateSeatRelease(s.roomId(), s.date(), s.slotNo());
        JOptionPane.showMessageDialog(this,
                "依「候補登記」頁目前選擇的自習室／日期／時段：\n" + msg
                        + "\n\n（DEMO ONLY：正式的釋出與遞補邏輯由組員 D 實作）",
                "DEMO ONLY", JOptionPane.INFORMATION_MESSAGE);
        refreshAll();
    }

    private void logout() {
        notificationPanel.stopTimer();
        dispose();
        onLogout.run();
    }

    /** 左側選單項目，可顯示待處理數量徽章。 */
    static final class NavItem extends JPanel {
        private final JLabel title;
        private final UiStyle.Pill badge = new UiStyle.Pill("", UiStyle.DANGER, Color.WHITE);
        private boolean active;
        private boolean hovering;

        NavItem(String text, String subtitle, Runnable onClick) {
            super(new BorderLayout(8, 2));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            title = UiStyle.label(text, Font.BOLD, 14, UiStyle.TEXT);
            JPanel texts = UiStyle.clear(new BorderLayout(0, 2));
            texts.add(title, BorderLayout.NORTH);
            texts.add(UiStyle.hint(subtitle), BorderLayout.SOUTH);
            add(texts, BorderLayout.CENTER);
            badge.setVisible(false);
            add(badge, BorderLayout.EAST);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) { onClick.run(); }

                @Override
                public void mouseEntered(MouseEvent e) { hovering = true; repaint(); }

                @Override
                public void mouseExited(MouseEvent e) { hovering = false; repaint(); }
            });
        }

        void setActive(boolean active) {
            this.active = active;
            title.setForeground(active ? UiStyle.PRIMARY : UiStyle.TEXT);
            repaint();
        }

        void setBadge(int count) {
            badge.setText(count > 0 ? String.valueOf(count) : "");
            badge.setVisible(count > 0);
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (active || hovering) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiStyle.antialias(g2);
                g2.setColor(active ? UiStyle.PRIMARY_SOFT : UiStyle.BG);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                if (active) {
                    g2.setColor(UiStyle.PRIMARY);
                    g2.fillRoundRect(0, 10, 4, getHeight() - 20, 4, 4);
                }
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }
}

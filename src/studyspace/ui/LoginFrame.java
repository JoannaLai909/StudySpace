package studyspace.ui;

import studyspace.ui.port.AdminService;
import studyspace.ui.port.AuthService;
import studyspace.ui.port.AuthService.LoginResult;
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
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Arrays;

/**
 * 登入畫面（組員 A）。學生登入後進入學生主畫面；管理員登入後進入管理員主畫面（組員 E）。
 */
public final class LoginFrame extends JFrame {

    private final AuthService authService;
    private final WaitlistService waitlistService;
    private final ReservationService reservationService;
    /** 管理員服務；DEMO 模式為 null。 */
    private final AdminService adminService;

    private final JTextField accountField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JLabel errorLabel = UiStyle.label(" ", Font.PLAIN, 13, UiStyle.DANGER);

    public LoginFrame(AuthService authService, WaitlistService waitlistService,
                      ReservationService reservationService) {
        this(authService, waitlistService, reservationService, null);
    }

    public LoginFrame(AuthService authService, WaitlistService waitlistService,
                      ReservationService reservationService, AdminService adminService) {
        super("StudySpace 登入");
        // 組員 E：後端非預期錯誤不讓畫面當掉，改顯示友善訊息
        this.authService = UiGuard.wrap(AuthService.class, authService);
        this.waitlistService = UiGuard.wrap(WaitlistService.class, waitlistService);
        this.reservationService = UiGuard.wrap(ReservationService.class, reservationService);
        this.adminService = UiGuard.wrap(AdminService.class, adminService);

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout());
        JComponent brand = buildBrandPanel();
        brand.setPreferredSize(new Dimension(370, 0));
        root.add(brand, BorderLayout.WEST);
        root.add(buildFormPanel(), BorderLayout.CENTER);
        setContentPane(root);
        setSize(940, 680);
        setResizable(false);
        setLocationRelativeTo(null);
    }

    /** 左側品牌區：漸層背景與系統特色。 */
    private JComponent buildBrandPanel() {
        JPanel brand = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiStyle.antialias(g2);
                g2.setPaint(new GradientPaint(0, 0, new Color(0x4F46E5), getWidth(), getHeight(), new Color(0x7C3AED)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                // 裝飾圓
                g2.setColor(new Color(255, 255, 255, 22));
                g2.fillOval(getWidth() - 170, -60, 260, 260);
                g2.fillOval(-80, getHeight() - 150, 220, 220);
                g2.dispose();
            }
        };
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setBorder(BorderFactory.createEmptyBorder(60, 44, 40, 44));

        JLabel logo = UiStyle.label("StudySpace", Font.BOLD, 34, Color.WHITE);
        JLabel subtitle = UiStyle.label("校園自習室座位預約與候補管理系統", Font.PLAIN, 15, new Color(0xE0E7FF));
        brand.add(left(logo));
        brand.add(Box.createVerticalStrut(8));
        brand.add(left(subtitle));
        brand.add(Box.createVerticalStrut(44));
        brand.add(left(feature("查看自習室座位狀況")));
        brand.add(Box.createVerticalStrut(14));
        brand.add(left(feature("座位已滿時登記候補，依順位遞補")));
        brand.add(Box.createVerticalStrut(14));
        brand.add(left(feature("登入即可查看候補通知並確認座位")));
        brand.add(Box.createVerticalGlue());
        return brand;
    }

    private JLabel feature(String text) {
        return UiStyle.label("✓  " + text, Font.PLAIN, 14, Color.WHITE);
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    /** 右側登入表單。 */
    private JComponent buildFormPanel() {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(UiStyle.SURFACE);
        wrap.setBorder(BorderFactory.createEmptyBorder(44, 40, 28, 40));

        JPanel form = UiStyle.clear(null);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        form.add(left(UiStyle.title("歡迎回來")));
        form.add(Box.createVerticalStrut(6));
        form.add(left(UiStyle.hint("請使用學號或管理員帳號登入")));
        form.add(Box.createVerticalStrut(30));

        form.add(left(UiStyle.label("帳號", Font.BOLD, 13, UiStyle.TEXT)));
        form.add(Box.createVerticalStrut(6));
        form.add(left(styleInput(accountField)));
        form.add(Box.createVerticalStrut(16));
        form.add(left(UiStyle.label("密碼", Font.BOLD, 13, UiStyle.TEXT)));
        form.add(Box.createVerticalStrut(6));
        form.add(left(styleInput(passwordField)));
        form.add(Box.createVerticalStrut(8));
        form.add(left(errorLabel));
        form.add(Box.createVerticalStrut(12));

        JButton loginButton = UiStyle.primary("登入");
        loginButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        loginButton.addActionListener(e -> doLogin());
        getRootPane().setDefaultButton(loginButton); // 按 Enter 即可登入
        form.add(left(loginButton));
        wrap.add(form, BorderLayout.NORTH);

        wrap.add(buildTestAccounts(), BorderLayout.SOUTH);
        return wrap;
    }

    /**
     * TEST ONLY 測試帳號表：清楚列出角色、帳號、密碼，按「帶入」自動填入。
     * 這些都是假資料，正式版本會移除。
     */
    private JComponent buildTestAccounts() {
        JPanel box = new UiStyle.RoundPanel(new BorderLayout(0, 10), UiStyle.WARNING_SOFT, null, 12);
        box.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel head = UiStyle.clear(new BorderLayout(0, 2));
        head.add(UiStyle.label("測試帳號（TEST ONLY，僅供展示）", Font.BOLD, 13, UiStyle.WARNING), BorderLayout.NORTH);
        head.add(UiStyle.label("按「帶入」會自動填好帳號和密碼，再按「登入」即可", Font.PLAIN, 12, UiStyle.WARNING),
                BorderLayout.SOUTH);
        box.add(head, BorderLayout.NORTH);

        JPanel table = UiStyle.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 0, 3, 14);

        String[][] rows = {
                {"學生甲", "s001", "test123", "一般學生"},
                {"學生乙", "s002", "test123", "一般學生"},
                {"學生丙", "s003", "test123", "已停用，用來測試無法登入"},
                {"管理員", "admin", "admin123", "管理座位、預約與學生帳號"},
        };
        String[] headers = {"身分", "帳號", "密碼", "說明", ""};
        for (int col = 0; col < headers.length; col++) {
            c.gridx = col;
            c.gridy = 0;
            table.add(UiStyle.label(headers[col], Font.BOLD, 12, UiStyle.MUTED), c);
        }
        for (int r = 0; r < rows.length; r++) {
            String[] row = rows[r];
            c.gridy = r + 1;
            c.gridx = 0; table.add(UiStyle.label(row[0], Font.BOLD, 13, UiStyle.TEXT), c);
            c.gridx = 1; table.add(mono(row[1]), c);
            c.gridx = 2; table.add(mono(row[2]), c);
            c.gridx = 3; table.add(UiStyle.label(row[3], Font.PLAIN, 12, UiStyle.MUTED), c);
            c.gridx = 4; c.insets = new Insets(3, 0, 3, 0);
            JButton fill = UiStyle.secondary("帶入");
            fill.setFont(UiStyle.font(Font.BOLD, 12));
            fill.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
            fill.addActionListener(e -> {
                accountField.setText(row[1]);
                passwordField.setText(row[2]);
                errorLabel.setText(" ");
                getRootPane().getDefaultButton().requestFocusInWindow();
            });
            table.add(fill, c);
            c.insets = new Insets(3, 0, 3, 14);
        }
        // 右側空白欄吃掉多餘寬度，讓表格靠左對齊
        c.gridx = 5; c.gridy = 0; c.weightx = 1;
        table.add(Box.createHorizontalGlue(), c);
        box.add(table, BorderLayout.CENTER);
        return box;
    }

    /** 帳號、密碼用等寬字型顯示，避免 0/O、1/l 看錯。 */
    private static JLabel mono(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
        l.setForeground(UiStyle.TEXT);
        return l;
    }

    private JComponent styleInput(JTextField field) {
        field.setFont(UiStyle.font(Font.PLAIN, 15));
        field.setForeground(UiStyle.TEXT);
        field.setBackground(UiStyle.SURFACE);
        field.setCaretColor(UiStyle.PRIMARY);
        field.setBorder(UiStyle.inputBorder());
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) { field.repaint(); }

            @Override
            public void focusLost(FocusEvent e) { field.repaint(); }
        });
        return field;
    }

    private void doLogin() {
        char[] password = passwordField.getPassword();
        String account = accountField.getText();
        passwordField.setText("");
        // 密碼雜湊驗證需要一點時間，放到背景執行緒，避免畫面卡住
        UiTasks.run(this, () -> {
            try {
                return authService.login(account, password);
            } finally {
                Arrays.fill(password, '\0');
            }
        }, this::onLoginResult);
    }

    private void onLoginResult(LoginResult result) {
        if (!result.success()) {
            errorLabel.setText(result.message());
            passwordField.requestFocusInWindow();
            return;
        }
        errorLabel.setText(" ");

        switch (result.role()) {
            case STUDENT -> {
                StudentMainFrame main = new StudentMainFrame(waitlistService, reservationService, result.userId(), result.displayName(),
                        () -> {
                            accountField.setText("");
                            setVisible(true);
                            accountField.requestFocusInWindow();
                        });
                main.setVisible(true);
                setVisible(false);
            }
            case ADMIN -> {
                if (adminService == null) {
                    JOptionPane.showMessageDialog(this,
                            "DEMO 模式沒有管理員功能。\n請以正式 SQLite 模式啟動（不加 --demo）。",
                            "管理員", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                AdminMainFrame main = new AdminMainFrame(adminService, result.userId(), result.displayName(),
                        () -> {
                            accountField.setText("");
                            setVisible(true);
                            accountField.requestFocusInWindow();
                        });
                main.setVisible(true);
                setVisible(false);
            }
        }
    }
}

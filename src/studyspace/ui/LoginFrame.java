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
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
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
    /** 管理員服務；沒有管理員後端時為 null。 */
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
        root.setBackground(UiStyle.BG);
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildBody(), BorderLayout.CENTER);
        setContentPane(root);
        setSize(940, 680);
        setResizable(false);
        setLocationRelativeTo(null);
    }

    /** 上方系統名稱列。 */
    private JComponent buildHeader() {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(UiStyle.PRIMARY);
        header.setBorder(BorderFactory.createEmptyBorder(18, 32, 18, 32));
        header.add(left(UiStyle.label("校園自習室座位預約與候補管理系統", Font.BOLD, 20, Color.WHITE)));
        header.add(Box.createVerticalStrut(4));
        header.add(left(UiStyle.label("StudySpace", Font.PLAIN, 13, new Color(0xC9D6E5))));
        return header;
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    /** 中間的登入框與下方說明。 */
    private JComponent buildBody() {
        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBackground(UiStyle.SURFACE);
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiStyle.BORDER),
                BorderFactory.createEmptyBorder(0, 0, 28, 0)));

        JLabel boxTitle = UiStyle.label("使用者登入", Font.BOLD, 15, UiStyle.TEXT);
        boxTitle.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(12, 28, 12, 28)));
        boxTitle.setOpaque(true);
        boxTitle.setBackground(new Color(0xF7F8FA));
        boxTitle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        box.add(left(boxTitle));

        JPanel form = UiStyle.clear(null);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(24, 28, 0, 28));
        form.add(left(UiStyle.label("帳號（學號）", Font.PLAIN, 13, UiStyle.TEXT)));
        form.add(Box.createVerticalStrut(6));
        form.add(left(styleInput(accountField)));
        form.add(Box.createVerticalStrut(14));
        form.add(left(UiStyle.label("密碼", Font.PLAIN, 13, UiStyle.TEXT)));
        form.add(Box.createVerticalStrut(6));
        form.add(left(styleInput(passwordField)));
        form.add(Box.createVerticalStrut(6));
        form.add(left(errorLabel));
        form.add(Box.createVerticalStrut(10));

        JButton loginButton = UiStyle.primary("登入");
        loginButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        loginButton.setPreferredSize(new Dimension(0, 40));
        loginButton.addActionListener(e -> doLogin());
        getRootPane().setDefaultButton(loginButton); // 按 Enter 即可登入
        form.add(left(loginButton));
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(form);

        JPanel column = UiStyle.clear(null);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        column.add(box);
        column.add(Box.createVerticalStrut(12));
        column.add(left(UiStyle.hint("忘記密碼或帳號無法使用，請洽自習室管理員。")));
        column.setPreferredSize(new Dimension(380, column.getPreferredSize().height));

        JPanel center = UiStyle.clear(new GridBagLayout());
        center.add(column, new GridBagConstraints());

        JPanel body = UiStyle.clear(new BorderLayout());
        body.add(center, BorderLayout.CENTER);
        JLabel copyright = UiStyle.hint("© StudySpace");
        copyright.setHorizontalAlignment(JLabel.CENTER);
        copyright.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
        body.add(copyright, BorderLayout.SOUTH);
        return body;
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
                    JOptionPane.showMessageDialog(this, "目前無法使用管理員功能。",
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

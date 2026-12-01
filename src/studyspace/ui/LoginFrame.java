package studyspace.ui;

import studyspace.ui.port.AuthService;
import studyspace.ui.port.AuthService.LoginResult;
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
import java.awt.GridLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Arrays;

/**
 * 登入畫面（組員 A）。學生登入後進入候補登記／通知畫面；管理員畫面由其他組員負責。
 */
public final class LoginFrame extends JFrame {

    private final AuthService authService;
    private final WaitlistService waitlistService;

    private final JTextField accountField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JLabel errorLabel = UiStyle.label(" ", Font.PLAIN, 13, UiStyle.DANGER);

    public LoginFrame(AuthService authService, WaitlistService waitlistService) {
        super("StudySpace 登入");
        this.authService = authService;
        this.waitlistService = waitlistService;

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JPanel root = new JPanel(new GridLayout(1, 2));
        root.add(buildBrandPanel());
        root.add(buildFormPanel());
        setContentPane(root);
        setSize(860, 520);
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
        wrap.setBorder(BorderFactory.createEmptyBorder(56, 48, 32, 48));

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

        JPanel demo = new UiStyle.RoundPanel(new BorderLayout(0, 4), UiStyle.WARNING_SOFT, null, 12);
        demo.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        demo.add(UiStyle.label("TEST ONLY 測試帳號", Font.BOLD, 12, UiStyle.WARNING), BorderLayout.NORTH);
        demo.add(UiStyle.label("<html>學生：s001 / test123、s002 / test123<br>管理員：admin / admin123</html>",
                Font.PLAIN, 12, UiStyle.WARNING), BorderLayout.CENTER);
        wrap.add(demo, BorderLayout.SOUTH);
        return wrap;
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
        LoginResult result;
        try {
            result = authService.login(accountField.getText(), password);
        } finally {
            Arrays.fill(password, '\0');
            passwordField.setText("");
        }

        if (!result.success()) {
            errorLabel.setText(result.message());
            passwordField.requestFocusInWindow();
            return;
        }
        errorLabel.setText(" ");

        switch (result.role()) {
            case STUDENT -> {
                StudentMainFrame main = new StudentMainFrame(waitlistService, result.userId(), result.displayName(),
                        () -> {
                            accountField.setText("");
                            setVisible(true);
                            accountField.requestFocusInWindow();
                        });
                main.setVisible(true);
                setVisible(false);
            }
            case ADMIN -> JOptionPane.showMessageDialog(this,
                    "管理員 " + result.displayName() + " 登入成功。\n管理員畫面由其他組員負責，尚未整合。",
                    "管理員", JOptionPane.INFORMATION_MESSAGE);
        }
    }
}

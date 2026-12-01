package studyspace.ui;

import studyspace.ui.port.AuthService;
import studyspace.ui.port.AuthService.LoginResult;
import studyspace.ui.port.WaitlistService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;

/**
 * 登入畫面（組員 A）。學生登入後進入候補登記／通知畫面；管理員畫面由其他組員負責。
 */
public final class LoginFrame extends JFrame {

    private final AuthService authService;
    private final WaitlistService waitlistService;

    private final JTextField accountField = new JTextField(16);
    private final JPasswordField passwordField = new JPasswordField(16);
    private final JLabel errorLabel = new JLabel(" ");

    public LoginFrame(AuthService authService, WaitlistService waitlistService) {
        super("StudySpace 登入");
        this.authService = authService;
        this.waitlistService = waitlistService;

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setContentPane(buildContent());
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBorder(UiStyle.padding(28));

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.add(UiStyle.title("StudySpace"), BorderLayout.NORTH);
        header.add(UiStyle.hint("校園自習室座位預約與候補管理系統"), BorderLayout.SOUTH);
        root.add(header, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 0, 6, 10);
        c.anchor = GridBagConstraints.WEST;

        c.gridx = 0; c.gridy = 0;
        form.add(new JLabel("帳號"), c);
        c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        form.add(accountField, c);

        c.gridx = 0; c.gridy = 1; c.fill = GridBagConstraints.NONE; c.weightx = 0;
        form.add(new JLabel("密碼"), c);
        c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        form.add(passwordField, c);

        c.gridx = 1; c.gridy = 2;
        errorLabel.setForeground(UiStyle.DANGER);
        form.add(errorLabel, c);
        root.add(form, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        JButton loginButton = UiStyle.primary("登入");
        loginButton.addActionListener(e -> doLogin());
        getRootPane().setDefaultButton(loginButton); // 按 Enter 即可登入
        bottom.add(loginButton, BorderLayout.NORTH);

        JPanel demo = new JPanel(new BorderLayout());
        demo.setBorder(BorderFactory.createTitledBorder("TEST ONLY 測試帳號"));
        demo.add(UiStyle.hint("<html>學生：s001 / test123、s002 / test123<br>管理員：admin / admin123</html>"));
        bottom.add(demo, BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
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

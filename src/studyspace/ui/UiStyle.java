package studyspace.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.UIManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Font;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 共用的 UI 樣式與格式工具。 */
public final class UiStyle {

    public static final Color PRIMARY = new Color(0x2F6FDE);
    public static final Color DANGER = new Color(0xC62828);
    public static final Color SUCCESS = new Color(0x2E7D32);
    public static final Color MUTED = new Color(0x6B7280);
    public static final Color DEMO = new Color(0xB45309);

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm");
    public static final DateTimeFormatter DATE_TIME_SEC = DateTimeFormatter.ofPattern("MM/dd HH:mm:ss");

    private UiStyle() { }

    /** 套用系統外觀，並使用支援中文的邏輯字型 Dialog。 */
    public static void install() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // 使用預設外觀
        }
        Font base = new Font(Font.DIALOG, Font.PLAIN, 14);
        for (Object key : UIManager.getDefaults().keySet().toArray()) {
            if (UIManager.get(key) instanceof javax.swing.plaf.FontUIResource) {
                UIManager.put(key, new javax.swing.plaf.FontUIResource(base));
            }
        }
    }

    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 20f));
        return l;
    }

    public static JLabel hint(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(MUTED);
        l.setFont(l.getFont().deriveFont(12f));
        return l;
    }

    public static JLabel demoTag(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(DEMO);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 12f));
        return l;
    }

    public static JButton primary(String text) {
        JButton b = new JButton(text);
        b.setFont(b.getFont().deriveFont(Font.BOLD));
        return b;
    }

    public static Border padding(int px) {
        return BorderFactory.createEmptyBorder(px, px, px, px);
    }

    public static String fmt(LocalDateTime t) {
        return t == null ? "" : DATE_TIME.format(t);
    }
}

package studyspace.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 共用的 UI 樣式與自繪元件。
 *
 * <p>只使用 Java 內建 Swing，不需要額外套件，組員直接 javac 即可編譯。
 */
public final class UiStyle {

    // ===== 色彩 =====
    public static final Color BG = new Color(0xF2F3F5);
    public static final Color SURFACE = Color.WHITE;
    public static final Color BORDER = new Color(0xD3D7DD);
    public static final Color TEXT = new Color(0x222222);
    public static final Color MUTED = new Color(0x5F6670);
    public static final Color PRIMARY = new Color(0x1F4E79);
    public static final Color PRIMARY_DARK = new Color(0x163A5C);
    public static final Color PRIMARY_SOFT = new Color(0xE6EDF5);
    public static final Color SUCCESS = new Color(0x2E7D32);
    public static final Color SUCCESS_SOFT = new Color(0xE7F2E8);
    public static final Color DANGER = new Color(0xB3261E);
    public static final Color DANGER_SOFT = new Color(0xFBEAEA);
    public static final Color WARNING = new Color(0x8A5A00);
    public static final Color WARNING_SOFT = new Color(0xFFF3D6);
    public static final Color DEMO = WARNING;

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm");
    public static final DateTimeFormatter DATE_TIME_SEC = DateTimeFormatter.ofPattern("MM/dd HH:mm:ss");

    private UiStyle() { }

    /** 使用跨平台外觀（讓自訂顏色在 macOS / Windows 一致），並設定支援中文的字型。 */
    public static void install() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // 使用預設外觀
        }
        Font base = font(Font.PLAIN, 14);
        for (Object key : UIManager.getDefaults().keySet().toArray()) {
            if (UIManager.get(key) instanceof javax.swing.plaf.FontUIResource) {
                UIManager.put(key, new javax.swing.plaf.FontUIResource(base));
            }
        }
        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("ComboBox.selectionBackground", PRIMARY_SOFT);
        UIManager.put("ComboBox.selectionForeground", TEXT);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("ToolTip.background", SURFACE);
    }

    /** 支援中文的字型：優先使用 macOS 的蘋方、Windows 的微軟正黑體，否則用 Dialog。 */
    public static Font font(int style, float size) {
        for (String name : new String[]{"PingFang TC", "Microsoft JhengHei", "Noto Sans CJK TC"}) {
            Font f = new Font(name, style, Math.round(size));
            if (f.getFamily().equals(name)) {
                return f.deriveFont(size);
            }
        }
        return new Font(Font.DIALOG, style, Math.round(size)).deriveFont(size);
    }

    // ===== 文字 =====

    public static JLabel title(String text) {
        return label(text, Font.BOLD, 19, TEXT);
    }

    public static JLabel heading(String text) {
        return label(text, Font.BOLD, 15, TEXT);
    }

    public static JLabel hint(String text) {
        return label(text, Font.PLAIN, 12, MUTED);
    }

    public static JLabel demoTag(String text) {
        JLabel l = label(text, Font.BOLD, 12, WARNING);
        l.setOpaque(true);
        l.setBackground(WARNING_SOFT);
        l.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        return l;
    }

    public static JLabel label(String text, int style, float size, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    // ===== 按鈕 =====

    public static JButton primary(String text) {
        return new RoundButton(text, PRIMARY, PRIMARY_DARK, Color.WHITE, null);
    }

    public static JButton secondary(String text) {
        return new RoundButton(text, SURFACE, PRIMARY_SOFT, TEXT, BORDER);
    }

    public static JButton danger(String text) {
        return new RoundButton(text, SURFACE, DANGER_SOFT, DANGER, new Color(0xE3B4B0));
    }

    // ===== 邊框與容器 =====

    public static Border padding(int px) {
        return BorderFactory.createEmptyBorder(px, px, px, px);
    }

    /** 輸入框用的圓角邊框。 */
    public static Border inputBorder() {
        return BorderFactory.createCompoundBorder(new RoundBorder(BORDER, 4),
                BorderFactory.createEmptyBorder(7, 10, 7, 10));
    }

    /** 白色圓角卡片。 */
    public static JPanel card(LayoutManager layout) {
        JPanel p = new RoundPanel(layout, SURFACE, BORDER, 4);
        p.setBorder(padding(16));
        return p;
    }

    /** 透明容器（沿用父層背景）。 */
    public static JPanel clear(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** 規則編號（例如「（C18）」「依 C58」）只給開發與報告對照用，不顯示在正式畫面上。 */
    private static final java.util.regex.Pattern RULE_CODES = java.util.regex.Pattern.compile(
            "\\s*[（(]\\s*(?:必填[，,、]\\s*)?C\\d+(?:\\s*[／/、,，]\\s*C\\d+)*\\s*[）)]"
                    + "|依\\s*C\\d+\\s*|C\\d+[：:]\\s*");

    /** 移除訊息中的規則編號，並把驚嘆號改為句號，讓畫面上的文字語氣一致、適合直接給使用者看。 */
    public static String clean(String text) {
        return text == null ? null : RULE_CODES.matcher(text).replaceAll("").replace("！", "。");
    }

    /** 依狀態文字決定膠囊標籤顏色：{背景, 文字}。 */
    public static Color[] statusColors(String text) {
        String t = text == null ? "" : text;
        if (t.contains("待確認") || t.contains("保留中")) return new Color[]{WARNING_SOFT, WARNING};
        if (t.contains("未報到") || t.equals("停用")) return new Color[]{DANGER_SOFT, DANGER};
        if (t.contains("等待") || t.contains("已報到")) return new Color[]{PRIMARY_SOFT, PRIMARY};
        if (t.contains("有效") || t.contains("已確認") || t.equals("啟用")) return new Color[]{SUCCESS_SOFT, SUCCESS};
        return new Color[]{new Color(0xF3F4F6), MUTED};
    }

    /** 圖例用的小色塊加文字。 */
    public static JComponent legend(String text, Color fill, Color line) {
        JLabel l = label(text, Font.PLAIN, 12, MUTED);
        l.setIcon(new javax.swing.Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                antialias(g2);
                g2.setColor(fill);
                g2.fillRect(x, y, 14, 14);
                if (line != null) {
                    g2.setColor(line);
                    g2.drawRect(x, y, 13, 13);
                }
                g2.dispose();
            }

            @Override
            public int getIconWidth() { return 14; }

            @Override
            public int getIconHeight() { return 14; }
        });
        l.setIconTextGap(6);
        return l;
    }

    /** 表格外框與扁平捲軸（取代預設的立體捲軸）。 */
    public static javax.swing.JScrollPane scroll(Component view) {
        javax.swing.JScrollPane sp = new javax.swing.JScrollPane(view);
        sp.setBorder(new RoundBorder(BORDER, 2));
        sp.getViewport().setBackground(SURFACE);
        sp.setBackground(SURFACE);
        sp.getVerticalScrollBar().setUI(new FlatScrollBarUI());
        sp.getHorizontalScrollBar().setUI(new FlatScrollBarUI());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        javax.swing.JPanel corner = new javax.swing.JPanel();
        corner.setBackground(new Color(0xF9FAFB));
        sp.setCorner(javax.swing.ScrollPaneConstants.UPPER_RIGHT_CORNER, corner);
        return sp;
    }

    /** 細的圓角捲軸。 */
    static final class FlatScrollBarUI extends javax.swing.plaf.basic.BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(0xCBD5E1);
            trackColor = SURFACE;
        }

        @Override
        protected JButton createDecreaseButton(int orientation) { return zeroButton(); }

        @Override
        protected JButton createIncreaseButton(int orientation) { return zeroButton(); }

        private static JButton zeroButton() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle r) {
            g.setColor(SURFACE);
            g.fillRect(r.x, r.y, r.width, r.height);
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, java.awt.Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setColor(isDragging ? new Color(0x94A3B8) : thumbColor);
            g2.fillRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4);
            g2.dispose();
        }
    }

    public static String fmt(LocalDateTime t) {
        return t == null ? "" : DATE_TIME.format(t);
    }

    static void antialias(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    // =====================================================================
    // 自繪元件
    // =====================================================================

    /** 圓角按鈕，滑鼠移上去會變色。 */
    public static final class RoundButton extends JButton {
        private final Color normal;
        private final Color hover;
        private final Color line;
        private boolean hovering;

        RoundButton(String text, Color normal, Color hover, Color foreground, Color line) {
            super(text);
            this.normal = normal;
            this.hover = hover;
            this.line = line;
            setForeground(foreground);
            setFont(font(Font.PLAIN, 14));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) { hovering = true; repaint(); }

                @Override
                public void mouseExited(MouseEvent e) { hovering = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            Color fill = !isEnabled() ? new Color(0xE5E7EB) : (hovering || getModel().isPressed()) ? hover : normal;
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 4, 4);
            if (line != null && isEnabled()) {
                g2.setColor(line);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 4, 4);
            }
            g2.dispose();
            Color fg = getForeground();
            if (!isEnabled()) {
                setForeground(new Color(0x9CA3AF));
            }
            super.paintComponent(g);
            setForeground(fg);
        }
    }

    /** 圓角背景面板。 */
    public static final class RoundPanel extends JPanel {
        private final Color fill;
        private final Color line;
        private final int arc;

        public RoundPanel(LayoutManager layout, Color fill, Color line, int arc) {
            super(layout);
            this.fill = fill;
            this.line = line;
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            if (line != null) {
                g2.setColor(line);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 圓角線框。 */
    public static final class RoundBorder extends AbstractBorder {
        private final Color color;
        private final int arc;

        public RoundBorder(Color color, int arc) {
            this.color = color;
            this.arc = arc;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            antialias(g2);
            g2.setColor(c.hasFocus() ? PRIMARY : color);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(x, y, w - 1, h - 1, arc, arc);
            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(2, 2, 2, 2);
        }
    }

    /** 圓角膠囊標籤（狀態、徽章）。 */
    public static final class Pill extends JLabel {
        private Color fill;

        public Pill(String text, Color fill, Color foreground) {
            super(text);
            this.fill = fill;
            setForeground(foreground);
            setFont(font(Font.PLAIN, 12));
            setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
            setOpaque(false);
        }

        public void setColors(Color fill, Color foreground) {
            this.fill = fill;
            setForeground(foreground);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (fill != null && getText() != null && !getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g.create();
                antialias(g2);
                g2.setColor(fill);
                FontMetrics fm = getFontMetrics(getFont());
                Insets in = getInsets();
                int w = Math.min(getWidth(), fm.stringWidth(getText()) + in.left + in.right);
                int h = fm.getHeight() + in.top + in.bottom;
                int y = (getHeight() - h) / 2;
                int x = switch (getHorizontalAlignment()) {
                    case CENTER -> (getWidth() - w) / 2;
                    default -> 0;
                };
                g2.fillRoundRect(x, y, w, h, 4, 4);
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** 圓角下拉選單，箭頭改為扁平樣式。 */
    public static void styleCombo(javax.swing.JComboBox<?> box) {
        box.setFont(font(Font.PLAIN, 14));
        box.setBackground(SURFACE);
        box.setForeground(TEXT);
        box.setBorder(BorderFactory.createCompoundBorder(new RoundBorder(BORDER, 4),
                BorderFactory.createEmptyBorder(2, 6, 2, 4)));
        box.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton b = new JButton() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        antialias(g2);
                        int cx = getWidth() / 2;
                        int cy = getHeight() / 2;
                        g2.setColor(MUTED);
                        g2.setStroke(new BasicStroke(1.4f));
                        g2.drawPolyline(new int[]{cx - 5, cx, cx + 5}, new int[]{cy - 2, cy + 3, cy - 2}, 3);
                        g2.dispose();
                    }
                };
                b.setBorder(BorderFactory.createEmptyBorder());
                b.setContentAreaFilled(false);
                b.setFocusPainted(false);
                b.setPreferredSize(new Dimension(28, 28));
                return b;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, java.awt.Rectangle bounds, boolean hasFocus) {
                g.setColor(SURFACE);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }
        });
        // 讓清單選項有左右留白
        javax.swing.ListCellRenderer<Object> base = new javax.swing.DefaultListCellRenderer();
        @SuppressWarnings("unchecked")
        javax.swing.JComboBox<Object> raw = (javax.swing.JComboBox<Object>) box;
        raw.setRenderer((list, value, index, selected, focus) -> {
            JLabel l = (JLabel) base.getListCellRendererComponent(list, value, index, selected, false);
            l.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            if (index == -1) {
                l.setBackground(SURFACE);
                l.setForeground(TEXT);
            } else {
                l.setBackground(selected ? PRIMARY_SOFT : SURFACE);
                l.setForeground(TEXT);
            }
            return l;
        });
    }
}

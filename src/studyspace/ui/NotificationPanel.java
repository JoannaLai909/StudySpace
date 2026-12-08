package studyspace.ui;

import studyspace.ui.port.WaitlistService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.NotificationView;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.Duration;
import java.util.List;

/**
 * 候補通知畫面（組員 A）。
 *
 * <p>C11：學生登入後在系統內查看通知，不使用 Email／推播。
 * 收到候補保留時顯示 15 分鐘確認倒數（C09），可確認座位（Accept Waitlist Offer）或放棄保留（C21）。
 */
public final class NotificationPanel extends JPanel {

    /** C09：確認期限長度，只用於畫面上的進度條比例。 */
    private static final long HOLD_WINDOW_SECONDS = Duration.ofMinutes(15).toSeconds();

    private final WaitlistService service;
    private final String studentId;
    private final Runnable onDataChanged;

    private final DefaultListModel<NotificationView> listModel = new DefaultListModel<>();
    private final JList<NotificationView> list = new JList<>(listModel);

    private final JLabel detailTitle = UiStyle.label(" ", Font.BOLD, 18, UiStyle.TEXT);
    private final JLabel detailTime = UiStyle.hint(" ");
    private final JTextArea detailText = new JTextArea();

    private final JPanel holdBox = new UiStyle.RoundPanel(new BorderLayout(16, 0), UiStyle.PRIMARY_SOFT, null, 14);
    private final JLabel seatLabel = UiStyle.label(" ", Font.BOLD, 22, UiStyle.TEXT);
    private final JLabel expiryLabel = UiStyle.hint(" ");
    private final JLabel countdownLabel = UiStyle.label("00:00", Font.BOLD, 36, UiStyle.PRIMARY);
    private final ProgressBar progress = new ProgressBar();
    private final JLabel holdStateLabel = UiStyle.label(" ", Font.BOLD, 13, UiStyle.MUTED);
    private final JButton acceptButton = UiStyle.primary("確認座位");
    private final JButton declineButton = UiStyle.danger("放棄保留");
    private final JPanel emptyState = UiStyle.clear(new GridBagLayout());
    private final JPanel detailBody = UiStyle.clear(new BorderLayout(0, 16));
    private static final String CARD_DETAIL = "detail";
    private static final String CARD_EMPTY = "empty";
    private final CardLayout detailLayout = new CardLayout();
    private final JPanel detailCards = new JPanel(detailLayout);

    /** 每秒更新倒數；保留到期時自動重新整理。 */
    private final Timer countdownTimer = new Timer(1000, e -> tick());

    public NotificationPanel(WaitlistService service, String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 16));
        this.service = service;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setOpaque(false);

        JPanel header = UiStyle.clear(new BorderLayout(0, 4));
        header.add(UiStyle.title("候補通知"), BorderLayout.NORTH);
        header.add(UiStyle.hint("候補保留須於 15 分鐘內確認；確認後的報到期限依確認時間而定。"),
                BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        JPanel body = UiStyle.clear(new BorderLayout(16, 0));
        body.add(buildList(), BorderLayout.WEST);
        body.add(buildDetail(), BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        acceptButton.addActionListener(e -> accept());
        declineButton.addActionListener(e -> decline());
        countdownTimer.start();
    }

    private JComponent buildList() {
        JPanel card = UiStyle.card(new BorderLayout(0, 10));
        card.setPreferredSize(new Dimension(320, 0));
        card.add(UiStyle.heading("通知列表"), BorderLayout.NORTH);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new NotificationCell());
        list.setBackground(UiStyle.SURFACE);
        list.setFixedCellHeight(76);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showDetail(list.getSelectedValue());
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.getVerticalScrollBar().setUI(new UiStyle.FlatScrollBarUI());
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(UiStyle.SURFACE);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private JComponent buildDetail() {
        JPanel card = UiStyle.card(new BorderLayout());

        JPanel head = UiStyle.clear(new BorderLayout(0, 4));
        head.add(detailTitle, BorderLayout.NORTH);
        head.add(detailTime, BorderLayout.SOUTH);
        detailBody.add(head, BorderLayout.NORTH);

        detailText.setEditable(false);
        detailText.setLineWrap(true);
        detailText.setWrapStyleWord(true);
        detailText.setOpaque(false);
        detailText.setFont(UiStyle.font(Font.PLAIN, 14));
        detailText.setForeground(UiStyle.TEXT);
        detailText.setBorder(BorderFactory.createEmptyBorder());
        detailBody.add(detailText, BorderLayout.CENTER);

        detailBody.add(buildHoldBox(), BorderLayout.SOUTH);

        JPanel emptyText = UiStyle.clear(new BorderLayout(0, 6));
        emptyText.add(UiStyle.label("目前沒有通知", Font.BOLD, 16, UiStyle.MUTED), BorderLayout.NORTH);
        emptyText.add(UiStyle.hint("有座位保留給您時，會在這裡顯示。"), BorderLayout.SOUTH);
        emptyState.add(emptyText);

        detailCards.setOpaque(false);
        detailCards.add(detailBody, CARD_DETAIL);
        detailCards.add(emptyState, CARD_EMPTY);
        card.add(detailCards, BorderLayout.CENTER);
        return card;
    }

    private JComponent buildHoldBox() {
        holdBox.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        JPanel leftInfo = UiStyle.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        c.gridy = 0; leftInfo.add(UiStyle.label("保留座位", Font.BOLD, 12, UiStyle.MUTED), c);
        c.gridy = 1; c.insets = new Insets(2, 0, 0, 0); leftInfo.add(seatLabel, c);
        c.gridy = 2; c.insets = new Insets(12, 0, 0, 0); leftInfo.add(progress, c);
        c.gridy = 3; c.insets = new Insets(6, 0, 0, 0); leftInfo.add(expiryLabel, c);
        holdBox.add(leftInfo, BorderLayout.CENTER);

        JPanel right = UiStyle.clear(new BorderLayout(0, 6));
        JPanel timer = UiStyle.clear(new BorderLayout());
        JLabel caption = UiStyle.label("剩餘確認時間", Font.BOLD, 12, UiStyle.MUTED);
        caption.setHorizontalAlignment(JLabel.RIGHT);
        countdownLabel.setHorizontalAlignment(JLabel.RIGHT);
        timer.add(caption, BorderLayout.NORTH);
        timer.add(countdownLabel, BorderLayout.CENTER);
        right.add(timer, BorderLayout.NORTH);
        JPanel buttons = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(declineButton);
        buttons.add(acceptButton);
        right.add(buttons, BorderLayout.SOUTH);
        holdBox.add(right, BorderLayout.EAST);

        holdStateLabel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        JPanel wrap = UiStyle.clear(new BorderLayout());
        wrap.add(holdBox, BorderLayout.CENTER);
        wrap.add(holdStateLabel, BorderLayout.SOUTH);
        return wrap;
    }

    /** 重新讀取通知，盡量保留原本選取的項目。 */
    public void refresh() {
        NotificationView selected = list.getSelectedValue();
        Long selectedId = selected == null ? null : selected.notificationId();

        List<NotificationView> items = service.getNotifications(studentId);
        listModel.clear();
        items.forEach(listModel::addElement);

        int index = 0;
        for (int i = 0; i < items.size(); i++) {
            if (selectedId != null && items.get(i).notificationId() == selectedId) {
                index = i;
                break;
            }
        }
        if (!items.isEmpty()) {
            list.setSelectedIndex(index);
        }
        showDetail(list.getSelectedValue());
    }

    /** 目前仍可確認的候補保留數量（用於選單徽章）。 */
    public int pendingHoldCount() {
        int count = 0;
        for (int i = 0; i < listModel.size(); i++) {
            if (listModel.get(i).actionable()) {
                count++;
            }
        }
        return count;
    }

    public void stopTimer() {
        countdownTimer.stop();
    }

    private void showDetail(NotificationView n) {
        if (n == null) {
            detailLayout.show(detailCards, CARD_EMPTY);
            return;
        }
        detailLayout.show(detailCards, CARD_DETAIL);
        detailTitle.setText(n.title());
        detailTime.setText("通知時間：" + UiStyle.fmt(n.createdAt()));
        detailText.setText(n.message());
        detailText.setCaretPosition(0);

        boolean isHold = n.holdId() != null;
        holdBox.setVisible(isHold);
        holdStateLabel.setVisible(isHold);
        if (isHold) {
            seatLabel.setText(n.seatLabel());
            expiryLabel.setText("確認期限：" + UiStyle.DATE_TIME_SEC.format(n.holdExpirationTime()));
            acceptButton.setEnabled(n.actionable());
            declineButton.setEnabled(n.actionable());
        }
        updateCountdown(n);
    }

    private void tick() {
        NotificationView n = list.getSelectedValue();
        if (n != null && n.actionable() && !service.now().isBefore(n.holdExpirationTime())) {
            // 保留剛到期 → 重新整理，讓按鈕停用、狀態更新
            onDataChanged.run();
            return;
        }
        updateCountdown(n);
        list.repaint();
    }

    private void updateCountdown(NotificationView n) {
        if (n == null || n.holdId() == null) {
            return;
        }
        if (!n.actionable()) {
            countdownLabel.setText("--:--");
            countdownLabel.setForeground(UiStyle.MUTED);
            progress.setFraction(0, UiStyle.MUTED);
            holdStateLabel.setText("此保留已處理或已失效。");
            holdStateLabel.setForeground(UiStyle.MUTED);
            return;
        }
        Duration left = Duration.between(service.now(), n.holdExpirationTime());
        if (left.isNegative()) {
            left = Duration.ZERO;
        }
        boolean urgent = left.toMinutes() < 3;
        Color color = urgent ? UiStyle.DANGER : UiStyle.PRIMARY;
        countdownLabel.setText(String.format("%02d:%02d", left.toMinutes(), left.toSecondsPart()));
        countdownLabel.setForeground(color);
        progress.setFraction(Math.min(1.0, left.toSeconds() / (double) HOLD_WINDOW_SECONDS), color);
        holdStateLabel.setText(urgent ? "即將到期，請盡快確認！逾時將提供給下一位候補者。"
                : "時段已開始：確認後 10 分鐘內報到；時段未開始：開始後 15 分鐘內報到。");
        holdStateLabel.setForeground(urgent ? UiStyle.DANGER : UiStyle.MUTED);
    }

    private void accept() {
        NotificationView n = list.getSelectedValue();
        if (n == null || n.holdId() == null) {
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this,
                "確認接受座位 " + n.seatLabel() + "？\n報到期限：時段已開始則確認後 10 分鐘內，時段未開始則開始後 15 分鐘內。",
                "確認候補座位", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        // 服務端會再檢查確認期限與資格（C29），畫面上的倒數只是提示
        UiTasks.run(this, () -> service.acceptWaitlistOffer(studentId, n.holdId()), r -> {
            JOptionPane.showMessageDialog(this, r.message(), "確認候補座位",
                    r.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            onDataChanged.run();
        });
    }

    private void decline() {
        NotificationView n = list.getSelectedValue();
        if (n == null || n.entryId() == null) {
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this,
                "確定要放棄座位 " + n.seatLabel() + " 的保留嗎？\n放棄後此筆候補將被取消。",
                "放棄保留", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        UiTasks.run(this, () -> service.cancelWaitlist(studentId, n.entryId()), r -> {
            JOptionPane.showMessageDialog(this, r.message(), "放棄保留",
                    r.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            onDataChanged.run();
        });
    }

    /** 圓角進度條（剩餘確認時間比例）。 */
    private static final class ProgressBar extends JComponent {
        private double fraction;
        private Color color = UiStyle.PRIMARY;

        ProgressBar() {
            setPreferredSize(new Dimension(200, 8));
        }

        void setFraction(double fraction, Color color) {
            this.fraction = fraction;
            this.color = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiStyle.antialias(g2);
            int h = getHeight();
            g2.setColor(new Color(255, 255, 255, 200));
            g2.fillRoundRect(0, 0, getWidth(), h, h, h);
            g2.setColor(color);
            g2.fillRoundRect(0, 0, (int) Math.round(getWidth() * fraction), h, h, h);
            g2.dispose();
        }
    }

    /** 列表項目：待確認的保留以左側色條與「待確認」標籤標示。 */
    private static final class NotificationCell extends JPanel implements ListCellRenderer<NotificationView> {
        private final JLabel title = UiStyle.label("", Font.BOLD, 14, UiStyle.TEXT);
        private final JLabel time = UiStyle.hint("");
        private final UiStyle.Pill tag = new UiStyle.Pill("", UiStyle.WARNING_SOFT, UiStyle.WARNING);
        private boolean selected;
        private boolean actionable;

        NotificationCell() {
            super(new BorderLayout(8, 4));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 12));
            JPanel top = UiStyle.clear(new BorderLayout(8, 0));
            top.add(title, BorderLayout.CENTER);
            top.add(tag, BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            add(time, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends NotificationView> l, NotificationView n,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            selected = isSelected;
            actionable = n.actionable();
            title.setText(n.title());
            title.setForeground(isSelected ? UiStyle.PRIMARY : UiStyle.TEXT);
            time.setText(UiStyle.fmt(n.createdAt()));
            tag.setText(actionable ? "待確認" : "");
            tag.setVisible(actionable);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiStyle.antialias(g2);
            g2.setColor(selected ? UiStyle.PRIMARY_SOFT : UiStyle.SURFACE);
            g2.fillRoundRect(2, 3, getWidth() - 5, getHeight() - 7, 12, 12);
            if (actionable) {
                g2.setColor(UiStyle.WARNING);
                g2.fillRoundRect(2, 14, 4, getHeight() - 29, 4, 4);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}

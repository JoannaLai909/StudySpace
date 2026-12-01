package studyspace.ui;

import studyspace.ui.port.WaitlistService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.NotificationView;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.Duration;
import java.util.List;

/**
 * 候補通知畫面（組員 A）。
 *
 * <p>C11：學生登入後在系統內查看通知，不使用 Email／推播。
 * 收到候補保留時顯示 15 分鐘確認倒數（C09），可確認座位（Accept Waitlist Offer）或放棄保留（C21）。
 */
public final class NotificationPanel extends JPanel {

    private final WaitlistService service;
    private final String studentId;
    private final Runnable onDataChanged;

    private final DefaultListModel<NotificationView> listModel = new DefaultListModel<>();
    private final JList<NotificationView> list = new JList<>(listModel);

    private final JLabel detailTitle = new JLabel(" ");
    private final JTextArea detailText = new JTextArea();
    private final JLabel countdownLabel = new JLabel(" ");
    private final JButton acceptButton = UiStyle.primary("確認座位");
    private final JButton declineButton = new JButton("放棄保留");

    /** 每秒更新倒數；保留到期時自動重新整理。 */
    private final Timer countdownTimer = new Timer(1000, e -> tick());

    public NotificationPanel(WaitlistService service, String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 8));
        this.service = service;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setBorder(UiStyle.padding(12));

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new NotificationRenderer());
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showDetail(list.getSelectedValue());
            }
        });

        JScrollPane listScroll = new JScrollPane(list);
        listScroll.setBorder(BorderFactory.createTitledBorder("通知列表"));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, buildDetail());
        split.setResizeWeight(0.4);
        split.setDividerLocation(320);
        add(split, BorderLayout.CENTER);
        add(UiStyle.hint("通知只在登入系統後顯示（C11）。候補保留須於 15 分鐘內確認（C09），"
                + "確認後須於 10 分鐘內報到（C16）。"), BorderLayout.SOUTH);

        acceptButton.addActionListener(e -> accept());
        declineButton.addActionListener(e -> decline());
        countdownTimer.start();
    }

    private JPanel buildDetail() {
        JPanel detail = new JPanel(new BorderLayout(0, 10));
        detail.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("通知內容"), UiStyle.padding(8)));

        detailTitle.setFont(detailTitle.getFont().deriveFont(Font.BOLD, 16f));
        detail.add(detailTitle, BorderLayout.NORTH);

        detailText.setEditable(false);
        detailText.setLineWrap(true);
        detailText.setWrapStyleWord(true);
        detailText.setOpaque(false);
        detail.add(new JScrollPane(detailText), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        countdownLabel.setFont(countdownLabel.getFont().deriveFont(Font.BOLD, 15f));
        bottom.add(countdownLabel, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(declineButton);
        buttons.add(acceptButton);
        bottom.add(buttons, BorderLayout.SOUTH);
        detail.add(bottom, BorderLayout.SOUTH);
        return detail;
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

    /** 目前仍可確認的候補保留數量（用於分頁標題提示）。 */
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
            detailTitle.setText("目前沒有通知");
            detailText.setText("");
            countdownLabel.setText(" ");
            acceptButton.setVisible(false);
            declineButton.setVisible(false);
            return;
        }
        detailTitle.setText(n.title());
        detailText.setText("通知時間：" + UiStyle.fmt(n.createdAt()) + "\n\n" + n.message());
        detailText.setCaretPosition(0);
        boolean isHold = n.holdId() != null;
        acceptButton.setVisible(isHold);
        declineButton.setVisible(isHold);
        acceptButton.setEnabled(n.actionable());
        declineButton.setEnabled(n.actionable());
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
            countdownLabel.setText(" ");
            return;
        }
        if (!n.actionable()) {
            countdownLabel.setText("此保留已處理或已失效。");
            countdownLabel.setForeground(UiStyle.MUTED);
            return;
        }
        Duration left = Duration.between(service.now(), n.holdExpirationTime());
        if (left.isNegative()) {
            left = Duration.ZERO;
        }
        countdownLabel.setText(String.format("保留座位 %s，剩餘確認時間 %02d:%02d（到期 %s）",
                n.seatLabel(), left.toMinutes(), left.toSecondsPart(),
                UiStyle.DATE_TIME_SEC.format(n.holdExpirationTime())));
        countdownLabel.setForeground(left.toMinutes() < 3 ? UiStyle.DANGER : UiStyle.PRIMARY);
    }

    private void accept() {
        NotificationView n = list.getSelectedValue();
        if (n == null || n.holdId() == null) {
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this,
                "確認接受座位 " + n.seatLabel() + "？\n確認後須於 10 分鐘內完成報到。",
                "確認候補座位", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        // 服務端會再檢查確認期限與資格（C29），畫面上的倒數只是提示
        ActionResult r = service.acceptWaitlistOffer(studentId, n.holdId());
        JOptionPane.showMessageDialog(this, r.message(), "確認候補座位",
                r.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        onDataChanged.run();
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
        ActionResult r = service.cancelWaitlist(studentId, n.entryId());
        JOptionPane.showMessageDialog(this, r.message(), "放棄保留",
                r.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        onDataChanged.run();
    }

    /** 列表的顯示樣式：待確認的保留以紅點標示。 */
    private final class NotificationRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> l, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            NotificationView n = (NotificationView) value;
            String mark = n.actionable() ? "<font color='#C62828'>● 待確認</font> " : "";
            String timeColor = isSelected ? "#E5E7EB" : "#6B7280";
            String text = "<html><b>" + mark + escape(n.title()) + "</b><br><font color='" + timeColor + "'>"
                    + UiStyle.fmt(n.createdAt()) + "</font></html>";
            JLabel label = (JLabel) super.getListCellRendererComponent(l, text, index, isSelected, cellHasFocus);
            label.setBorder(UiStyle.padding(6));
            return label;
        }

        private String escape(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}

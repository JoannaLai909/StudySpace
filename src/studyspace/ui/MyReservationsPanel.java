package studyspace.ui;

import studyspace.ui.port.ReservationService;
import studyspace.ui.port.ReservationService.ReservationView;
import studyspace.ui.port.WaitlistService.ActionResult;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 我的預約畫面（組員 B）：View Reservation Record 與 Cancel Reservation（學生）。
 * C19：只能在時段開始前取消。組員 E 加入 Check In（C54）：時段開始後、報到期限前可按「報到」。
 */
public final class MyReservationsPanel extends JPanel {

    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)");

    private final ReservationService service;
    private final String studentId;
    private final Runnable onDataChanged;

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"編號", "自習室", "座位", "日期", "時段", "報到期限", "狀態"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false; // 表格只能看不能改
        }
    };
    private final JTable table = new JTable(tableModel);
    private final JButton cancelButton = UiStyle.danger("取消選取的預約");
    private final JButton checkInButton = UiStyle.primary("報到");
    private final JLabel countLabel = UiStyle.hint("");
    private List<ReservationView> current = new ArrayList<>();
    /** 下一個會改變按鈕狀態的時間點（時段開始、報到期限、時段結束）；到了就自動重新整理。 */
    private java.time.LocalDateTime nextBoundary;
    private final javax.swing.Timer boundaryTimer = new javax.swing.Timer(1000, e -> refreshIfBoundaryPassed());

    public MyReservationsPanel(ReservationService service, String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 16));
        this.service = service;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setOpaque(false);

        JPanel header = UiStyle.clear(new BorderLayout(0, 4));
        header.add(UiStyle.title("我的預約"), BorderLayout.NORTH);
        header.add(UiStyle.hint("查看預約紀錄；時段開始前可以取消。時段開始後、報到期限前，選取預約並按「報到」。"),
                BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);

        cancelButton.addActionListener(e -> cancelSelected());
        checkInButton.addActionListener(e -> checkInSelected());
        table.getSelectionModel().addListSelectionListener(e -> updateCancelButton());
        refresh();
        boundaryTimer.start();
    }

    /** 停留在這一頁時，跨過時段開始／報到期限／時段結束就重新讀取，讓「報到」「取消」按鈕跟著時間更新。 */
    private void refreshIfBoundaryPassed() {
        if (nextBoundary != null && !service.now().isBefore(nextBoundary)) {
            refresh();
        }
    }

    /** 登出時停止計時器。 */
    public void stopTimer() {
        boundaryTimer.stop();
    }

    private JComponent buildTable() {
        JPanel card = UiStyle.card(new BorderLayout(0, 12));
        JPanel head = UiStyle.clear(new BorderLayout());
        head.add(UiStyle.heading("預約紀錄"), BorderLayout.WEST);
        head.add(countLabel, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        WaitlistPanel.styleTable(table); // 沿用組員 A 的表格樣式
        int[] widths = {50, 120, 70, 140, 150, 110, 100};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        JScrollPane scroll = UiStyle.scroll(table);
        card.add(scroll, BorderLayout.CENTER);

        JPanel actions = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.add(checkInButton);
        actions.add(cancelButton);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    /** 重新讀取預約紀錄。 */
    public void refresh() {
        // 重新整理後保留原本選取的那筆預約
        ReservationView before = selected();
        Long keepId = before == null ? null : before.reservationId();
        // 先記下查詢前的時間：若查詢途中剛好跨過時段開始等時間點，下一次更新點會落在這個時間之後，
        // 計時器下一秒就會再重新整理一次，不會漏掉。
        java.time.LocalDateTime asOf = service.now();
        current = service.getMyReservations(studentId);
        tableModel.setRowCount(0);
        for (ReservationView r : current) {
            tableModel.addRow(new Object[]{
                    r.reservationId(), r.roomName(), r.seatLabel(), DATE_LABEL.format(r.date()),
                    r.slot().toString(), UiStyle.fmt(r.checkInDeadline()), r.statusText()
            });
        }
        // C28／C38：有效預約 = 尚未報到的有效預約 + 已報到但時段尚未結束（結束後會轉為「已結束」）
        long active = current.stream()
                .filter(r -> "有效預約".equals(r.statusText()) || "已報到".equals(r.statusText()))
                .count();
        countLabel.setText("共 " + current.size() + " 筆，有效預約 " + active + " 筆（上限 3 筆，已報到也計入）");
        if (keepId != null) {
            for (int i = 0; i < current.size(); i++) {
                if (current.get(i).reservationId() == keepId) {
                    int view = table.convertRowIndexToView(i);
                    table.setRowSelectionInterval(view, view);
                    break;
                }
            }
        }
        nextBoundary = computeNextBoundary(asOf);
        updateCancelButton();
    }

    /** 從目前所有預約中，找出 asOf（查詢前的時間）之後最近的一個時間點（時段開始、報到期限、時段結束）。 */
    private java.time.LocalDateTime computeNextBoundary(java.time.LocalDateTime now) {
        java.time.LocalDateTime next = null;
        for (ReservationView r : current) {
            for (java.time.LocalDateTime t : new java.time.LocalDateTime[]{
                    r.date().atTime(r.slot().start()), r.checkInDeadline(), r.date().atTime(r.slot().end())}) {
                if (t != null && t.isAfter(now) && (next == null || t.isBefore(next))) {
                    next = t;
                }
            }
        }
        return next;
    }

    private void cancelSelected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        ReservationView r = current.get(table.convertRowIndexToModel(row));
        int ok = JOptionPane.showConfirmDialog(this,
                "確定要取消這筆預約嗎？\n\n" + r.roomName() + "  座位 " + r.seatLabel()
                        + "\n" + DATE_LABEL.format(r.date()) + "  " + r.slot()
                        + "\n\n取消後座位會釋出，無法復原。",
                "取消預約", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        UiTasks.run(this, () -> service.cancelReservation(studentId, r.reservationId()),
                result -> showResult(result, "取消預約"));
    }

    /** Check In（C54）。介面只是第一層判斷，報到時間由服務端重新檢查（C15／C37／C45／C55）。 */
    private void checkInSelected() {
        ReservationView r = selected();
        if (r == null) {
            return;
        }
        UiTasks.run(this, () -> service.checkIn(studentId, r.reservationId()),
                result -> showResult(result, "報到"));
    }

    private ReservationView selected() {
        int row = table.getSelectedRow();
        return row < 0 || row >= current.size() ? null : current.get(table.convertRowIndexToModel(row));
    }

    private void showResult(ActionResult result, String title) {
        JOptionPane.showMessageDialog(this, result.message(), title,
                result.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        onDataChanged.run();
    }

    /** 只有「可取消」的那一列才能按取消；只有在報到時間內的那一列才能按報到。 */
    private void updateCancelButton() {
        ReservationView r = selected();
        cancelButton.setEnabled(r != null && r.cancellable());
        checkInButton.setEnabled(r != null && r.checkInAllowed());
    }
}

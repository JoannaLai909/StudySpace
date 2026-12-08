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

    public MyReservationsPanel(ReservationService service, String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 16));
        this.service = service;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setOpaque(false);

        JPanel header = UiStyle.clear(new BorderLayout(0, 4));
        header.add(UiStyle.title("我的預約"), BorderLayout.NORTH);
        header.add(UiStyle.hint("查看預約紀錄；時段開始前可以取消（C19）。時段開始後、報到期限前選取預約按「報到」（C54）。"),
                BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);

        cancelButton.addActionListener(e -> cancelSelected());
        checkInButton.addActionListener(e -> checkInSelected());
        table.getSelectionModel().addListSelectionListener(e -> updateCancelButton());
        refresh();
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
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiStyle.BORDER));
        scroll.getViewport().setBackground(UiStyle.SURFACE);
        card.add(scroll, BorderLayout.CENTER);

        JPanel actions = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.add(checkInButton);
        actions.add(cancelButton);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    /** 重新讀取預約紀錄。 */
    public void refresh() {
        current = service.getMyReservations(studentId);
        tableModel.setRowCount(0);
        for (ReservationView r : current) {
            tableModel.addRow(new Object[]{
                    r.reservationId(), r.roomName(), r.seatLabel(), DATE_LABEL.format(r.date()),
                    r.slot().toString(), UiStyle.fmt(r.checkInDeadline()), r.statusText()
            });
        }
        long active = current.stream().filter(r -> "有效預約".equals(r.statusText())).count();
        countLabel.setText("共 " + current.size() + " 筆，有效預約 " + active + " 筆（上限 3 筆）");
        updateCancelButton();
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

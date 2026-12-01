package studyspace.ui;

import studyspace.ui.port.WaitlistService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.StudyRoomView;
import studyspace.ui.port.WaitlistService.TimeSlotView;
import studyspace.ui.port.WaitlistService.WaitlistEntryView;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 候補登記畫面（組員 A）。
 *
 * <p>C08：候補以「自習室＋日期＋時段」為單位，不指定座位。
 * 上半部登記新候補，下半部顯示自己的候補紀錄與順位（C32），並可取消（C21）。
 */
public final class WaitlistPanel extends JPanel {

    /** C36：日期選單顯示今天起 7 天（含當天）。 */
    private static final int DATE_RANGE_DAYS = WaitlistService.BOOKING_WINDOW_DAYS;

    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)");
    private static final int COL_STATUS = 6;

    /** 目前在表單中選擇的自習室、日期、時段。 */
    public record Selection(String roomId, LocalDate date, int slotNo) { }

    private final WaitlistService service;
    private final String studentId;
    private final Runnable onDataChanged;

    private final JComboBox<DateOption> dateBox = new JComboBox<>();
    private final JComboBox<StudyRoomView> roomBox = new JComboBox<>();
    private final JComboBox<TimeSlotView> slotBox = new JComboBox<>();
    private final UiStyle.Pill availabilityPill = new UiStyle.Pill(" ", UiStyle.SUCCESS_SOFT, UiStyle.SUCCESS);
    private final JButton registerButton = UiStyle.primary("登記候補");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"編號", "自習室", "日期", "時段", "登記時間", "候補順位", "狀態"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private final JButton cancelButton = UiStyle.danger("取消選取的候補");
    private final JLabel countLabel = UiStyle.hint("");
    private List<WaitlistEntryView> currentEntries = new ArrayList<>();

    public WaitlistPanel(WaitlistService service, String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 16));
        this.service = service;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setOpaque(false);

        JPanel top = UiStyle.clear(new BorderLayout(0, 16));
        top.add(buildHeader(), BorderLayout.NORTH);
        top.add(buildForm(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);

        LocalDate today = service.now().toLocalDate();
        for (int i = 0; i < DATE_RANGE_DAYS; i++) {
            dateBox.addItem(new DateOption(today.plusDays(i)));
        }
        service.getStudyRooms().forEach(roomBox::addItem);
        service.getTimeSlots().forEach(slotBox::addItem);
        if (dateBox.getItemCount() > 1) {
            dateBox.setSelectedIndex(1); // 預設明天
        }

        dateBox.addActionListener(e -> updateAvailability());
        roomBox.addActionListener(e -> updateAvailability());
        slotBox.addActionListener(e -> updateAvailability());
        registerButton.addActionListener(e -> register());
        cancelButton.addActionListener(e -> cancelSelected());
        updateAvailability();
    }

    private JComponent buildHeader() {
        JPanel header = UiStyle.clear(new BorderLayout(0, 4));
        header.add(UiStyle.title("候補登記"), BorderLayout.NORTH);
        header.add(UiStyle.hint("依自習室、日期與時段登記候補（時段開始前皆可登記）；候補不指定座位，有座位釋出時依順位保留給您。"),
                BorderLayout.SOUTH);
        return header;
    }

    private JComponent buildForm() {
        JPanel card = UiStyle.card(new BorderLayout(0, 14));

        JPanel fields = UiStyle.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 0, 14);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.gridy = 0;
        c.gridx = 0; fields.add(field("日期", dateBox), c);
        c.gridx = 1; fields.add(field("自習室", roomBox), c);
        c.gridx = 2; fields.add(field("時段", slotBox), c);
        c.gridx = 3; c.weightx = 0; c.insets = new Insets(0, 0, 0, 0);
        c.anchor = GridBagConstraints.SOUTH; c.fill = GridBagConstraints.NONE;
        registerButton.setPreferredSize(new Dimension(130, 40));
        fields.add(registerButton, c);
        card.add(fields, BorderLayout.CENTER);

        JPanel status = UiStyle.clear(new BorderLayout());
        status.add(availabilityPill, BorderLayout.WEST);
        status.add(UiStyle.hint("可登記今天起 " + DATE_RANGE_DAYS + " 天內、尚未開始的時段；每人最多 3 筆有效候補"),
                BorderLayout.EAST);
        card.add(status, BorderLayout.SOUTH);
        return card;
    }

    private JComponent field(String label, JComboBox<?> box) {
        JPanel p = UiStyle.clear(new BorderLayout(0, 6));
        p.add(UiStyle.label(label, Font.BOLD, 13, UiStyle.MUTED), BorderLayout.NORTH);
        UiStyle.styleCombo(box);
        box.setPreferredSize(new Dimension(180, 40));
        p.add(box, BorderLayout.CENTER);
        return p;
    }

    private JComponent buildTable() {
        JPanel card = UiStyle.card(new BorderLayout(0, 12));

        JPanel head = UiStyle.clear(new BorderLayout());
        head.add(UiStyle.heading("我的候補紀錄"), BorderLayout.WEST);
        head.add(countLabel, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        styleTable(table);
        int[] widths = {50, 120, 150, 150, 100, 90, 170};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getColumnModel().getColumn(5).setCellRenderer(new PositionRenderer());
        table.getColumnModel().getColumn(COL_STATUS).setCellRenderer(new StatusRenderer());
        table.getSelectionModel().addListSelectionListener(e -> updateCancelButton());

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiStyle.BORDER));
        scroll.getViewport().setBackground(UiStyle.SURFACE);
        card.add(scroll, BorderLayout.CENTER);

        JPanel actions = UiStyle.clear(new BorderLayout());
        actions.add(UiStyle.hint("候補順位依登記時間排序（C32）；等待中或保留期間都可以取消（C21）"), BorderLayout.WEST);
        JPanel right = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.add(cancelButton);
        actions.add(right, BorderLayout.EAST);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    static void styleTable(JTable t) {
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setRowHeight(40);
        t.setShowVerticalLines(false);
        t.setShowHorizontalLines(true);
        t.setGridColor(UiStyle.BORDER);
        t.setIntercellSpacing(new Dimension(0, 1));
        t.setFont(UiStyle.font(Font.PLAIN, 14));
        t.setForeground(UiStyle.TEXT);
        t.setSelectionBackground(UiStyle.PRIMARY_SOFT);
        t.setSelectionForeground(UiStyle.TEXT);
        t.setFillsViewportHeight(true);
        t.setBackground(UiStyle.SURFACE);

        JTableHeader header = t.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 38));
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, false, false, row, column);
                l.setFont(UiStyle.font(Font.BOLD, 13));
                l.setForeground(UiStyle.MUTED);
                l.setBackground(new Color(0xF9FAFB));
                l.setOpaque(true);
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                        BorderFactory.createEmptyBorder(0, 12, 0, 8)));
                return l;
            }
        });

        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
                l.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 8));
                return l;
            }
        });
    }

    /** 重新讀取候補紀錄與座位狀態。 */
    public void refresh() {
        updateAvailability();
        currentEntries = service.getMyWaitlistEntries(studentId);
        tableModel.setRowCount(0);
        for (WaitlistEntryView e : currentEntries) {
            tableModel.addRow(new Object[]{
                    e.entryId(),
                    e.roomName(),
                    DATE_LABEL.format(e.date()),
                    e.slot().toString(),
                    UiStyle.fmt(e.registeredAt()),
                    e.position() == null ? "—" : "第 " + e.position() + " 位",
                    e.statusText()
            });
        }
        long active = currentEntries.stream().filter(WaitlistEntryView::cancellable).count();
        countLabel.setText("共 " + currentEntries.size() + " 筆，進行中 " + active + " 筆");
        updateCancelButton();
    }

    public Selection currentSelection() {
        DateOption d = (DateOption) dateBox.getSelectedItem();
        StudyRoomView r = (StudyRoomView) roomBox.getSelectedItem();
        TimeSlotView s = (TimeSlotView) slotBox.getSelectedItem();
        return new Selection(r.roomId(), d.date(), s.slotNo());
    }

    private void updateAvailability() {
        if (dateBox.getSelectedItem() == null || roomBox.getSelectedItem() == null
                || slotBox.getSelectedItem() == null) {
            return;
        }
        Selection s = currentSelection();
        TimeSlotView slot = (TimeSlotView) slotBox.getSelectedItem();
        // C35：時段開始後不可登記候補（介面先擋，服務端也會再檢查）
        if (!service.now().isBefore(s.date().atTime(slot.start()))) {
            availabilityPill.setText("● 此時段已經開始，無法登記候補");
            availabilityPill.setColors(new Color(0xF3F4F6), UiStyle.MUTED);
            registerButton.setEnabled(false);
            return;
        }
        int available = service.getAvailableSeatCount(s.roomId(), s.date(), s.slotNo());
        if (available > 0) {
            // C39：不須等到額滿即可登記候補
            availabilityPill.setText("● 尚有 " + available + " 個可預約座位（可直接預約，也可登記候補）");
            availabilityPill.setColors(UiStyle.SUCCESS_SOFT, UiStyle.SUCCESS);
            registerButton.setEnabled(true);
        } else {
            availabilityPill.setText("● 此時段已額滿，可以登記候補");
            availabilityPill.setColors(UiStyle.DANGER_SOFT, UiStyle.DANGER);
            registerButton.setEnabled(true);
        }
    }

    private void register() {
        Selection s = currentSelection();
        int available = service.getAvailableSeatCount(s.roomId(), s.date(), s.slotNo());
        String seatNote = available > 0
                ? "\n\n提醒：此時段目前仍有 " + available + " 個可預約座位，直接預約可以馬上取得座位；"
                + "候補只有在有人取消或逾時時才會依順位保留座位給您。"
                : "";
        int ok = JOptionPane.showConfirmDialog(this,
                "確定要登記候補嗎？" + seatNote + "\n\n自習室：" + roomBox.getSelectedItem()
                        + "\n日期：" + DATE_LABEL.format(s.date())
                        + "\n時段：" + slotBox.getSelectedItem()
                        + "\n\n候補不指定座位；取得保留後須於 15 分鐘內確認。",
                "確認登記候補", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        // 介面只是第一層檢查，真正的資格與衝突檢查在服務端重新執行
        ActionResult result = service.registerWaitlist(studentId, s.roomId(), s.date(), s.slotNo());
        showResult(result, "登記候補");
        onDataChanged.run();
    }

    private void cancelSelected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        WaitlistEntryView entry = currentEntries.get(table.convertRowIndexToModel(row));
        int ok = JOptionPane.showConfirmDialog(this,
                "確定要取消這筆候補嗎？\n" + entry.roomName() + "  " + entry.date() + "  " + entry.slot()
                        + "\n\n取消後若要再候補，需重新登記並重新排序。",
                "取消候補", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        showResult(service.cancelWaitlist(studentId, entry.entryId()), "取消候補");
        onDataChanged.run();
    }

    private void updateCancelButton() {
        int row = table.getSelectedRow();
        cancelButton.setEnabled(row >= 0 && row < currentEntries.size()
                && currentEntries.get(table.convertRowIndexToModel(row)).cancellable());
    }

    private void showResult(ActionResult result, String title) {
        JOptionPane.showMessageDialog(this, result.message(), title,
                result.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    /** 候補順位：粗體主色。 */
    private static final class PositionRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
            l.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 8));
            boolean ranked = value != null && !"—".equals(value);
            l.setFont(UiStyle.font(ranked ? Font.BOLD : Font.PLAIN, 14));
            l.setForeground(ranked ? UiStyle.PRIMARY : UiStyle.MUTED);
            return l;
        }
    }

    /** 狀態欄：依狀態顯示不同顏色的膠囊標籤。 */
    private static final class StatusRenderer implements javax.swing.table.TableCellRenderer {
        private final UiStyle.Pill pill = new UiStyle.Pill("", null, UiStyle.TEXT);
        private final JPanel cell = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 9));

        StatusRenderer() {
            cell.add(pill);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            String text = value == null ? "" : value.toString();
            pill.setText(text);
            if (text.contains("待確認")) {
                pill.setColors(UiStyle.WARNING_SOFT, UiStyle.WARNING);
            } else if (text.contains("等待")) {
                pill.setColors(UiStyle.PRIMARY_SOFT, UiStyle.PRIMARY);
            } else if (text.contains("已確認")) {
                pill.setColors(UiStyle.SUCCESS_SOFT, UiStyle.SUCCESS);
            } else {
                pill.setColors(new Color(0xF3F4F6), UiStyle.MUTED);
            }
            cell.setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
            return cell;
        }
    }

    /** 日期下拉選單的選項。 */
    private record DateOption(LocalDate date) {
        @Override
        public String toString() {
            return DATE_LABEL.format(date);
        }
    }
}

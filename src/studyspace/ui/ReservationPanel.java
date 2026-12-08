package studyspace.ui;

import studyspace.ui.port.ReservationService;
import studyspace.ui.port.ReservationService.SeatView;
import studyspace.ui.port.WaitlistService;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.StudyRoomView;
import studyspace.ui.port.WaitlistService.TimeSlotView;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 座位查詢與預約畫面（組員 B）。核心用例 Make Reservation。
 *
 * <p>流程：選日期／自習室／時段（Search Seats）→ 點一個可預約座位 → 確認 → 建立預約。
 * 該時段額滿時，提供登記候補（Join Waitlist &lt;&lt;extend&gt;&gt; Make Reservation，C39）。
 */
public final class ReservationPanel extends JPanel {

    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)");

    private final ReservationService reservationService;
    private final WaitlistService waitlistService;
    private final String studentId;
    private final Runnable onDataChanged;

    private final JComboBox<DateOption> dateBox = new JComboBox<>();
    private final JComboBox<StudyRoomView> roomBox = new JComboBox<>();
    private final JComboBox<TimeSlotView> slotBox = new JComboBox<>();
    private final UiStyle.Pill statusPill = new UiStyle.Pill(" ", UiStyle.SUCCESS_SOFT, UiStyle.SUCCESS);
    private final JButton waitlistButton = UiStyle.primary("登記候補");
    private final JPanel seatGrid = new JPanel(new GridLayout(0, 5, 10, 10));

    public ReservationPanel(ReservationService reservationService, WaitlistService waitlistService,
                            String studentId, Runnable onDataChanged) {
        super(new BorderLayout(0, 16));
        this.reservationService = reservationService;
        this.waitlistService = waitlistService;
        this.studentId = studentId;
        this.onDataChanged = onDataChanged;
        setOpaque(false);

        JPanel top = UiStyle.clear(new BorderLayout(0, 16));
        top.add(buildHeader(), BorderLayout.NORTH);
        top.add(buildForm(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(buildSeatArea(), BorderLayout.CENTER);

        // C36：日期只列今天起 7 天（含當天）
        LocalDate today = waitlistService.now().toLocalDate();
        for (int i = 0; i < WaitlistService.BOOKING_WINDOW_DAYS; i++) {
            dateBox.addItem(new DateOption(today.plusDays(i)));
        }
        waitlistService.getStudyRooms().forEach(roomBox::addItem);
        waitlistService.getTimeSlots().forEach(slotBox::addItem);
        if (dateBox.getItemCount() > 1) {
            dateBox.setSelectedIndex(1); // 預設明天
        }

        // 下拉選單一改變就重新查詢座位（Search Seats）
        dateBox.addActionListener(e -> refresh());
        roomBox.addActionListener(e -> refresh());
        slotBox.addActionListener(e -> refresh());
        waitlistButton.addActionListener(e -> joinWaitlist());
        refresh();
    }

    // ===== 畫面組裝 =====

    private JComponent buildHeader() {
        JPanel header = UiStyle.clear(new BorderLayout(0, 4));
        header.add(UiStyle.title("座位預約"), BorderLayout.NORTH);
        header.add(UiStyle.hint("選擇日期、自習室與時段後，點選一個綠色座位即可預約；每筆預約只能選一個座位。"),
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
        c.gridx = 2; c.insets = new Insets(0, 0, 0, 0); fields.add(field("時段", slotBox), c);
        card.add(fields, BorderLayout.CENTER);

        JPanel status = UiStyle.clear(new BorderLayout());
        status.add(statusPill, BorderLayout.WEST);
        JPanel right = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.add(waitlistButton);
        status.add(right, BorderLayout.EAST);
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

    private JComponent buildSeatArea() {
        JPanel card = UiStyle.card(new BorderLayout(0, 12));
        JPanel head = UiStyle.clear(new BorderLayout());
        head.add(UiStyle.heading("座位狀況"), BorderLayout.WEST);
        JPanel legend = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 16, 0));
        legend.add(UiStyle.legend("可預約", UiStyle.SUCCESS_SOFT, new Color(0x86EFAC)));
        legend.add(UiStyle.legend("我的預約", UiStyle.PRIMARY_SOFT, new Color(0xA5B4FC)));
        legend.add(UiStyle.legend("已被預約／不可預約", new Color(0xF3F4F6), new Color(0xD1D5DB)));
        head.add(legend, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        seatGrid.setOpaque(false);
        JPanel holder = UiStyle.clear(new BorderLayout());
        holder.add(seatGrid, BorderLayout.NORTH); // 放 NORTH，座位按鈕才不會被拉得很高
        JScrollPane scroll = new JScrollPane(holder);
        scroll.getVerticalScrollBar().setUI(new UiStyle.FlatScrollBarUI());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    // ===== 資料 =====

    /** Search Seats：依目前選擇重新查詢座位，並重畫座位格子。 */
    public void refresh() {
        DateOption d = (DateOption) dateBox.getSelectedItem();
        StudyRoomView room = (StudyRoomView) roomBox.getSelectedItem();
        TimeSlotView slot = (TimeSlotView) slotBox.getSelectedItem();
        if (d == null || room == null || slot == null) {
            return; // 建構途中下拉選單還沒填完
        }

        seatGrid.removeAll();
        // C35：時段開始後不可預約、不可候補（介面先擋，服務端也會再檢查）
        boolean started = !waitlistService.now().isBefore(d.date().atTime(slot.start()));
        List<SeatView> seats = reservationService.searchSeats(room.roomId(), d.date(), slot.slotNo());
        long free = seats.stream().filter(SeatView::available).count();
        // 自己在這個時段已預約的座位另外標示
        java.util.Set<String> mine = new java.util.HashSet<>();
        for (ReservationService.ReservationView r : reservationService.getMyReservations(studentId)) {
            if (r.date().equals(d.date()) && r.slot().slotNo() == slot.slotNo() && r.roomName().equals(room.name())
                    && ("有效預約".equals(r.statusText()) || "已報到".equals(r.statusText()))) {
                mine.add(r.seatLabel());
            }
        }

        for (SeatView seat : seats) {
            seatGrid.add(seatButton(seat, !started && seat.available(), mine.contains(seat.seatLabel())));
        }

        if (started) {
            statusPill.setText("● 此時段已經開始，無法預約");
            statusPill.setColors(new Color(0xF3F4F6), UiStyle.MUTED);
            waitlistButton.setVisible(false);
        } else if (free > 0) {
            statusPill.setText("● 可預約 " + free + " / 共 " + seats.size() + " 個座位");
            statusPill.setColors(UiStyle.SUCCESS_SOFT, UiStyle.SUCCESS);
            waitlistButton.setVisible(false);
        } else {
            // C39：額滿時才提供登記候補
            statusPill.setText("● 此時段已額滿");
            statusPill.setColors(UiStyle.DANGER_SOFT, UiStyle.DANGER);
            waitlistButton.setVisible(true);
        }
        seatGrid.revalidate();
        seatGrid.repaint();
    }

    private JButton seatButton(SeatView seat, boolean clickable, boolean mine) {
        JButton b;
        if (clickable) {
            b = new UiStyle.RoundButton(seat.seatLabel(), UiStyle.SUCCESS_SOFT, new Color(0xBBF7D0),
                    UiStyle.SUCCESS, new Color(0x86EFAC));
            b.setToolTipText("預約座位 " + seat.seatLabel());
            b.addActionListener(e -> reserve(seat.seatLabel()));
        } else if (mine) {
            b = new UiStyle.RoundButton(seat.seatLabel() + "（我的預約）", UiStyle.PRIMARY_SOFT, UiStyle.PRIMARY_SOFT,
                    UiStyle.PRIMARY, new Color(0xA5B4FC));
            b.setFocusable(false);
        } else {
            b = new UiStyle.RoundButton(seat.seatLabel(), new Color(0xF3F4F6), new Color(0xF3F4F6),
                    UiStyle.MUTED, null);
            b.setEnabled(false);
        }
        b.setPreferredSize(new Dimension(100, 52));
        return b;
    }

    // ===== 動作 =====

    /** Make Reservation。 */
    private void reserve(String seatLabel) {
        DateOption d = (DateOption) dateBox.getSelectedItem();
        StudyRoomView room = (StudyRoomView) roomBox.getSelectedItem();
        TimeSlotView slot = (TimeSlotView) slotBox.getSelectedItem();

        String msg = "確定要預約這個座位嗎？\n\n自習室：" + room.name()
                + "\n座位：" + seatLabel
                + "\n日期：" + d
                + "\n時段：" + slot
                + "\n\n請於時段開始後 15 分鐘內登入並按「報到」，時段開始前不可報到。";
        // C43：此時段有自己的有效候補 → 先提醒
        if (reservationService.hasActiveWaitlistAt(studentId, d.date(), slot.slotNo())) {
            msg += "\n\n⚠ 您在此時段有候補，預約成功後將自動取消該候補。";
        }
        int ok = JOptionPane.showConfirmDialog(this, msg, "確認預約", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        // 介面只是第一層檢查，真正的資格與衝突檢查在服務端重新執行
        UiTasks.run(this, () -> reservationService.makeReservation(
                studentId, room.roomId(), d.date(), slot.slotNo(), seatLabel), result -> {
            showResult(result, "預約座位");
            onDataChanged.run();
        });
    }

    /** Join Waitlist（&lt;&lt;extend&gt;&gt; Make Reservation，條件：該時段無可預約座位）。 */
    private void joinWaitlist() {
        DateOption d = (DateOption) dateBox.getSelectedItem();
        StudyRoomView room = (StudyRoomView) roomBox.getSelectedItem();
        TimeSlotView slot = (TimeSlotView) slotBox.getSelectedItem();
        int ok = JOptionPane.showConfirmDialog(this,
                "此時段已額滿，要登記候補嗎？\n\n自習室：" + room.name() + "\n日期：" + d + "\n時段：" + slot
                        + "\n\n候補不指定座位；有座位釋出時依順位保留給您，須於 15 分鐘內確認。",
                "登記候補", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        UiTasks.run(this, () -> waitlistService.registerWaitlist(studentId, room.roomId(), d.date(), slot.slotNo()),
                result -> {
                    showResult(result, "登記候補");
                    onDataChanged.run();
                });
    }

    private void showResult(ActionResult result, String title) {
        JOptionPane.showMessageDialog(this, result.message(), title,
                result.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    /** 日期下拉選單的選項。 */
    private record DateOption(LocalDate date) {
        @Override
        public String toString() {
            return DATE_LABEL.format(date);
        }
    }
}

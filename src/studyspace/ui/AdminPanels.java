package studyspace.ui;

import studyspace.ui.port.AdminService;
import studyspace.ui.port.AdminService.AdminActionView;
import studyspace.ui.port.AdminService.ReservationAdminView;
import studyspace.ui.port.AdminService.SeatAdminView;
import studyspace.ui.port.AdminService.StudentAccountView;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.StudyRoomView;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/** 管理員主畫面的各分頁（組員 E）。資料一律透過 {@link AdminService} 取得與修改。 */
final class AdminPanels {

    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)");

    private AdminPanels() { }

    /** 共用版面：標題、說明、上方篩選列、表格、下方按鈕列。 */
    abstract static class TablePage<T> extends JPanel {
        final AdminService service;
        final String adminId;
        final DefaultTableModel model;
        final JTable table;
        final JPanel filters = UiStyle.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        final JPanel actions = UiStyle.clear(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        final JLabel countLabel = UiStyle.hint("");
        final List<JButton> rowButtons = new ArrayList<>();
        List<T> rows = new ArrayList<>();

        TablePage(AdminService service, String adminId, String title, String hint, String[] columns, int[] widths) {
            super(new BorderLayout(0, 16));
            this.service = service;
            this.adminId = adminId;
            setOpaque(false);
            model = new DefaultTableModel(columns, 0) {
                @Override
                public boolean isCellEditable(int row, int column) { return false; }
            };
            table = new JTable(model);

            JPanel header = UiStyle.clear(new BorderLayout(0, 4));
            header.add(UiStyle.title(title), BorderLayout.NORTH);
            header.add(UiStyle.hint(hint), BorderLayout.SOUTH);
            add(header, BorderLayout.NORTH);

            JPanel card = UiStyle.card(new BorderLayout(0, 12));
            JPanel head = UiStyle.clear(new BorderLayout());
            head.add(filters, BorderLayout.WEST);
            head.add(countLabel, BorderLayout.EAST);
            card.add(head, BorderLayout.NORTH);
            WaitlistPanel.styleTable(table);
            for (int i = 0; i < widths.length; i++) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            }
            JScrollPane scroll = UiStyle.scroll(table);
            card.add(scroll, BorderLayout.CENTER);
            card.add(actions, BorderLayout.SOUTH);
            add(card, BorderLayout.CENTER);
            table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        }

        abstract List<T> load();

        abstract Object[] toRow(T item);

        /** 依選取的資料列決定各按鈕是否可按。 */
        void updateButtons() { }

        final void refresh() {
            rows = load();
            model.setRowCount(0);
            rows.forEach(r -> model.addRow(toRow(r)));
            countLabel.setText("共 " + rows.size() + " 筆");
            updateButtons();
        }

        final T selected() {
            int row = table.getSelectedRow();
            return row < 0 || row >= rows.size() ? null : rows.get(table.convertRowIndexToModel(row));
        }

        final JButton button(JButton b, Runnable action) {
            b.addActionListener(e -> action.run());
            actions.add(b);
            return b;
        }

        /** 在背景執行操作，完成後顯示結果並重新整理。 */
        final void perform(String title, Supplier<ActionResult> work) {
            UiTasks.run(this, work::get, result -> {
                JOptionPane.showMessageDialog(this, result.message(), title,
                        result.success() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                refresh();
            });
        }

        final String ask(String message, String title) {
            String s = JOptionPane.showInputDialog(this, message, title, JOptionPane.QUESTION_MESSAGE);
            return s == null ? null : s.strip();
        }
    }

    // ===== Manage Seats（C23、C34、C49、C57、C58） =====

    static final class SeatsPage extends TablePage<SeatAdminView> {
        private final JComboBox<StudyRoomView> roomBox = new JComboBox<>();
        private final JButton rename;
        private final JButton disable;
        private final JButton enable;

        SeatsPage(AdminService service, String adminId) {
            super(service, adminId, "座位管理",
                    "新增、修改、停用座位。停用前須先取消該座位所有尚未結束的有效預約（含使用中）；新增或啟用座位時，會依順位保留給候補者。",
                    new String[]{"座位編號", "自習室", "狀態", "未結束有效預約"}, new int[]{120, 160, 100, 120});
            UiStyle.styleCombo(roomBox);
            service.getStudyRooms().forEach(roomBox::addItem);
            roomBox.addActionListener(e -> refresh());
            filters.add(UiStyle.label("自習室", java.awt.Font.BOLD, 13, UiStyle.MUTED));
            filters.add(roomBox);
            button(UiStyle.primary("新增座位"), this::add);
            rename = button(UiStyle.secondary("修改編號"), this::rename);
            enable = button(UiStyle.secondary("啟用座位"), this::enableSelected);
            disable = button(UiStyle.danger("停用座位"), this::disableSelected);
            refresh();
        }

        private String roomId() {
            StudyRoomView r = (StudyRoomView) roomBox.getSelectedItem();
            return r == null ? null : r.roomId();
        }

        @Override
        List<SeatAdminView> load() {
            return roomId() == null ? List.of() : service.getSeats(adminId, roomId());
        }

        @Override
        Object[] toRow(SeatAdminView s) {
            return new Object[]{s.seatLabel(), s.roomName(), s.enabled() ? "啟用" : "停用", s.activeReservations()};
        }

        @Override
        void updateButtons() {
            SeatAdminView s = selected();
            rename.setEnabled(s != null);
            enable.setEnabled(s != null && !s.enabled());
            disable.setEnabled(s != null && s.enabled());
        }

        private void add() {
            String room = roomId();
            String label = ask("新座位編號（例如 " + room + "-11）：", "新增座位");
            if (room != null && label != null && !label.isEmpty()) {
                perform("新增座位", () -> service.addSeat(adminId, room, label));
            }
        }

        private void rename() {
            SeatAdminView s = selected();
            if (s == null) return;
            String label = ask("座位 " + s.seatLabel() + " 的新編號：", "修改座位");
            if (label != null && !label.isEmpty()) {
                perform("修改座位", () -> service.renameSeat(adminId, s.seatId(), label));
            }
        }

        private void enableSelected() {
            SeatAdminView s = selected();
            if (s != null) perform("啟用座位", () -> service.enableSeat(adminId, s.seatId()));
        }

        private void disableSelected() {
            SeatAdminView s = selected();
            if (s == null) return;
            // C49：還有尚未結束的有效預約（含使用中）時先提示，不必先填原因（服務端仍會再檢查一次）
            if (s.activeReservations() > 0) {
                JOptionPane.showMessageDialog(this, "座位 " + s.seatLabel() + " 還有 " + s.activeReservations()
                        + " 筆尚未結束的有效預約（含正在使用中），請先在「所有預約」取消後再停用。", "停用座位", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String reason = ask("停用座位 " + s.seatLabel() + " 的原因（可留空）：\n歷史預約紀錄不會刪除。", "停用座位");
            if (reason != null) perform("停用座位", () -> service.disableSeat(adminId, s.seatId(), reason));
        }
    }

    // ===== View All Reservations／Cancel Reservation（C23、C33、C48、C51） =====

    static final class ReservationsPage extends TablePage<ReservationAdminView> {
        private final JComboBox<Object> dateBox = new JComboBox<>();
        private final JButton cancel;

        ReservationsPage(AdminService service, String adminId) {
            super(service, adminId, "所有預約",
                    "查看所有學生的預約。取消有效預約時必須填寫原因，系統會通知學生並留下操作紀錄。",
                    new String[]{"編號", "學生", "自習室", "座位", "日期", "時段", "報到期限", "狀態"},
                    new int[]{40, 115, 125, 55, 150, 160, 95, 80});
            UiStyle.styleCombo(dateBox);
            dateBox.addItem("全部日期");
            LocalDate today = service.now().toLocalDate();
            for (int i = -7; i < 7; i++) {
                dateBox.addItem(new DateOption(today.plusDays(i)));
            }
            dateBox.setSelectedIndex(8); // 今天
            dateBox.addActionListener(e -> refresh());
            filters.add(UiStyle.label("日期", java.awt.Font.BOLD, 13, UiStyle.MUTED));
            filters.add(dateBox);
            cancel = button(UiStyle.danger("取消選取的預約"), this::cancel);
            refresh();
        }

        @Override
        List<ReservationAdminView> load() {
            Object d = dateBox.getSelectedItem();
            return service.getAllReservations(adminId, d instanceof DateOption o ? o.date() : null);
        }

        @Override
        Object[] toRow(ReservationAdminView r) {
            return new Object[]{r.reservationId(), r.studentName() + "（" + r.studentId() + "）", r.roomName(),
                    r.seatLabel(), DATE_LABEL.format(r.date()), r.slot().toString(),
                    UiStyle.fmt(r.checkInDeadline()), r.statusText()};
        }

        @Override
        void updateButtons() {
            ReservationAdminView r = selected();
            cancel.setEnabled(r != null && r.cancellable());
        }

        private void cancel() {
            ReservationAdminView r = selected();
            if (r == null) return;
            String reason = ask("取消 " + r.studentName() + " 的預約（" + r.roomName() + " " + r.seatLabel() + "，"
                    + DATE_LABEL.format(r.date()) + " " + r.slot() + "）\n\n取消原因（必填）：", "管理員取消預約");
            if (reason == null) return;
            if (reason.isEmpty()) {
                JOptionPane.showMessageDialog(this, "管理員取消預約必須填寫原因。", "管理員取消預約",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            perform("管理員取消預約", () -> service.cancelReservation(adminId, r.reservationId(), reason));
        }
    }

    // ===== Manage Student Accounts（C23、C50、C53） =====

    static final class StudentsPage extends TablePage<StudentAccountView> {
        private final JButton rename;
        private final JButton reset;
        private final JButton disable;
        private final JButton enable;

        StudentsPage(AdminService service, String adminId) {
            super(service, adminId, "學生帳號",
                    "新增、修改、停用帳號及重設密碼。停用後無法登入，未來的有效預約與候補一併取消，紀錄保留。",
                    new String[]{"學號／帳號", "姓名", "狀態"}, new int[]{160, 200, 100});
            button(UiStyle.primary("新增學生"), this::create);
            rename = button(UiStyle.secondary("修改姓名"), this::rename);
            reset = button(UiStyle.secondary("重設密碼"), this::reset);
            enable = button(UiStyle.secondary("啟用帳號"), this::enableSelected);
            disable = button(UiStyle.danger("停用帳號"), this::disableSelected);
            refresh();
        }

        @Override
        List<StudentAccountView> load() { return service.getStudents(adminId); }

        @Override
        Object[] toRow(StudentAccountView s) {
            return new Object[]{s.account(), s.displayName(), s.enabled() ? "啟用" : "停用"};
        }

        @Override
        void updateButtons() {
            StudentAccountView s = selected();
            rename.setEnabled(s != null);
            reset.setEnabled(s != null);
            enable.setEnabled(s != null && !s.enabled());
            disable.setEnabled(s != null && s.enabled());
        }

        private void create() {
            JTextField account = new JTextField(16);
            JTextField name = new JTextField(16);
            JPasswordField password = new JPasswordField(16);
            JPanel form = new JPanel(new GridLayout(0, 1, 0, 4));
            form.add(new JLabel("帳號（學號）"));
            form.add(account);
            form.add(new JLabel("姓名"));
            form.add(name);
            form.add(new JLabel("初始密碼"));
            form.add(password);
            int ok = JOptionPane.showConfirmDialog(this, form, "新增學生", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            char[] pw = password.getPassword();
            password.setText("");
            if (ok != JOptionPane.OK_OPTION) {
                Arrays.fill(pw, '\0');
                return;
            }
            String acc = account.getText();
            String display = name.getText();
            perform("新增學生", () -> {
                try {
                    return service.createStudent(adminId, acc, display, pw);
                } finally {
                    Arrays.fill(pw, '\0');
                }
            });
        }

        private void rename() {
            StudentAccountView s = selected();
            if (s == null) return;
            String name = ask("學生 " + s.account() + " 的新姓名：", "修改姓名");
            if (name != null && !name.isEmpty()) perform("修改姓名", () -> service.updateStudentName(adminId, s.userId(), name));
        }

        private void reset() {
            StudentAccountView s = selected();
            if (s == null) return;
            JPasswordField password = new JPasswordField(16);
            JPanel form = new JPanel(new GridLayout(0, 1, 0, 4));
            form.add(new JLabel("學生 " + s.account() + " 的新密碼"));
            form.add(password);
            int ok = JOptionPane.showConfirmDialog(this, form, "重設密碼", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            char[] pw = password.getPassword();
            password.setText("");
            if (ok != JOptionPane.OK_OPTION) {
                Arrays.fill(pw, '\0');
                return;
            }
            perform("重設密碼", () -> {
                try {
                    return service.resetPassword(adminId, s.userId(), pw);
                } finally {
                    Arrays.fill(pw, '\0');
                }
            });
        }

        private void enableSelected() {
            StudentAccountView s = selected();
            if (s != null) perform("啟用帳號", () -> service.enableStudent(adminId, s.userId()));
        }

        private void disableSelected() {
            StudentAccountView s = selected();
            if (s == null) return;
            String reason = ask("停用 " + s.displayName() + "（" + s.account() + "）\n"
                    + "此學生未來的有效預約與候補將一併取消。\n\n停用原因（可留空）：", "停用帳號");
            if (reason != null) perform("停用帳號", () -> service.disableStudent(adminId, s.userId(), reason));
        }
    }

    // ===== 管理員操作紀錄（C33） =====

    static final class ActionsPage extends TablePage<AdminActionView> {
        ActionsPage(AdminService service, String adminId) {
            super(service, adminId, "操作紀錄",
                    "所有管理員操作都會留下紀錄以供追查。",
                    new String[]{"時間", "管理員", "操作", "對象", "原因／說明"}, new int[]{130, 90, 150, 140, 300});
            JButton reload = UiStyle.secondary("重新整理");
            reload.addActionListener(e -> refresh());
            filters.add(reload);
            refresh();
        }

        @Override
        List<AdminActionView> load() { return service.getAdminActions(adminId); }

        @Override
        Object[] toRow(AdminActionView a) {
            return new Object[]{UiStyle.fmt(a.createdAt()), a.adminId(), actionLabel(a.action()),
                    targetLabel(a.targetType()) + a.targetId(), a.reason()};
        }

        private static String targetLabel(String type) {
            return switch (type == null ? "" : type) {
                case "SEAT" -> "座位 #";
                case "RESERVATION" -> "預約 #";
                case "ACCOUNT" -> "帳號 ";
                default -> type + " ";
            };
        }

        private static String actionLabel(String action) {
            return switch (action) {
                case "ADD_SEAT" -> "新增座位";
                case "RENAME_SEAT" -> "修改座位";
                case "DISABLE_SEAT" -> "停用座位";
                case "ENABLE_SEAT" -> "啟用座位";
                case "CANCEL_RESERVATION" -> "取消預約";
                case "CREATE_STUDENT" -> "新增學生";
                case "UPDATE_STUDENT" -> "修改學生";
                case "RESET_PASSWORD" -> "重設密碼";
                case "DISABLE_STUDENT" -> "停用帳號";
                case "ENABLE_STUDENT" -> "啟用帳號";
                default -> action;
            };
        }
    }

    private record DateOption(LocalDate date) {
        @Override
        public String toString() { return DATE_LABEL.format(date); }
    }

}

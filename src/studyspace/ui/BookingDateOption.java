package studyspace.ui;

import studyspace.ui.port.WaitlistService;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** 共用的預約與候補日期選項（C36）。 */
record BookingDateOption(LocalDate date) {
    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)");

    static void refreshOptions(JComboBox<BookingDateOption> dateBox, LocalDate today) {
        BookingDateOption first = dateBox.getItemAt(0);
        if (first != null && first.date().equals(today)) {
            return;
        }

        BookingDateOption selected = (BookingDateOption) dateBox.getSelectedItem();
        if (selected == null) {
            selected = new BookingDateOption(today.plusDays(1)); // 初次開啟預設明天
        }

        DefaultComboBoxModel<BookingDateOption> model = new DefaultComboBoxModel<>();
        for (int i = 0; i < WaitlistService.BOOKING_WINDOW_DAYS; i++) {
            model.addElement(new BookingDateOption(today.plusDays(i)));
        }
        if (model.getIndexOf(selected) >= 0) {
            model.setSelectedItem(selected);
        }
        dateBox.setModel(model);
    }

    @Override
    public String toString() {
        return LABEL.format(date);
    }
}

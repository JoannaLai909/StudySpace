package studyspace.ui.port;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 候補登記畫面與候補通知畫面所需的服務介面。
 *
 * <p>這裡的 record 只是「畫面要顯示的資料」，不是正式的 Class Diagram 設計。
 * 正式類別由組員 C（CRC / Class Diagram）決定，之後只需提供這個介面的實作即可接上 UI。
 * 候補分配、保留逾時與遞補的處理邏輯屬於組員 D 的範圍。
 */
public interface WaitlistService {

    /** 組內決議（2026-12-01）：可預約或登記候補今天起幾天內（含當天）的時段。 */
    int BOOKING_WINDOW_DAYS = 7;

    /** 自習室（StudyRoom）。 */
    record StudyRoomView(String roomId, String name, int seatCount) {
        @Override
        public String toString() {
            return name + "（" + seatCount + " 座）";
        }
    }

    /** 預約時段（TimeSlot），README §4.2。 */
    record TimeSlotView(int slotNo, LocalTime start, LocalTime end) {
        @Override
        public String toString() {
            return "Slot " + slotNo + "  " + start + "–" + end;
        }
    }

    /** 學生自己的一筆候補紀錄（Waitlist Entry）。position 為 null 表示目前不在排隊中。 */
    record WaitlistEntryView(long entryId, String roomName, LocalDate date, TimeSlotView slot,
                             LocalDateTime registeredAt, Integer position, String statusText,
                             boolean cancellable) { }

    /**
     * 系統通知（Notification），C11：學生登入後在系統內查看。
     * 若為候補保留通知，holdId / holdExpirationTime / seatLabel 不為 null。
     */
    record NotificationView(long notificationId, LocalDateTime createdAt, String title, String message,
                            Long holdId, Long entryId, String seatLabel,
                            LocalDateTime holdExpirationTime, boolean actionable) { }

    /** 操作結果。 */
    record ActionResult(boolean success, String message) {
        public static ActionResult ok(String message) { return new ActionResult(true, message); }
        public static ActionResult fail(String message) { return new ActionResult(false, message); }
    }

    /** 系統目前時間。UI 的倒數計時使用此時間，方便測試時替換時鐘。 */
    LocalDateTime now();

    List<StudyRoomView> getStudyRooms();

    List<TimeSlotView> getTimeSlots();

    /** 指定自習室、日期、時段目前可預約的座位數。 */
    int getAvailableSeatCount(String roomId, LocalDate date, int slotNo);

    /** 登記候補（C08：以自習室＋日期＋時段為單位，不指定座位）。 */
    ActionResult registerWaitlist(String studentId, String roomId, LocalDate date, int slotNo);

    List<WaitlistEntryView> getMyWaitlistEntries(String studentId);

    /** 取消候補（C21：等待中或保留期間皆可取消）。 */
    ActionResult cancelWaitlist(String studentId, long entryId);

    List<NotificationView> getNotifications(String studentId);

    /** 候補確認（Accept Waitlist Offer），C09 / C16 / C17 / C29。 */
    ActionResult acceptWaitlistOffer(String studentId, long holdId);
}

package studyspace.ui.port;

import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.TimeSlotView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 座位查詢、預約、取消預約畫面所需的服務介面（組員 B）。
 *
 * <p>這裡的 record 只是「畫面要顯示的資料」，不是正式的 Class Diagram 設計。
 * 正式類別與 SQLite 由組員 C 完成後，提供這個介面的實作即可接上 UI。
 */
public interface ReservationService {

    /** 某自習室＋日期＋時段中，一個座位的狀態。 */
    record SeatView(String seatLabel, boolean available) { }

    /** 學生自己的一筆預約（Reservation Record）。 */
    record ReservationView(long reservationId, String roomName, String seatLabel, LocalDate date,
                           TimeSlotView slot, LocalDateTime checkInDeadline,
                           String statusText, boolean cancellable, boolean checkInAllowed) { }

    /** 目前時間（與後端使用同一個時鐘），畫面用來判斷何時需要重新整理，例如跨過時段開始或報到期限。 */
    default LocalDateTime now() { return LocalDateTime.now(); }
    /** Search Seats：列出該自習室所有座位，並標示是否可預約。 */
    List<SeatView> searchSeats(String roomId, LocalDate date, int slotNo);

    /** C43：學生在此日期＋時段是否有自己的有效候補（預約前先提醒用）。 */
    boolean hasActiveWaitlistAt(String studentId, LocalDate date, int slotNo);

    /** Make Reservation（核心用例）。 */
    ActionResult makeReservation(String studentId, String roomId, LocalDate date, int slotNo, String seatLabel);

    /** View Reservation Record：學生自己的所有預約（含已取消，C44 精神保留紀錄）。 */
    List<ReservationView> getMyReservations(String studentId);

    /** Cancel Reservation（學生）：C19 只能在時段開始前取消。 */
    ActionResult cancelReservation(String studentId, long reservationId);

    /** Check In（C54）：學生登入後在自己的預約上按「報到」；依 C15／C16／C37／C45／C55 檢查報到時間。 */
    ActionResult checkIn(String studentId, long reservationId);
}

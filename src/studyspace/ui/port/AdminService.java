package studyspace.ui.port;

import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.StudyRoomView;
import studyspace.ui.port.WaitlistService.TimeSlotView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理員畫面所需的服務介面（組員 E）。
 *
 * <p>對應 Use Case：Manage Seats、View All Reservations、Cancel Reservation（Admin）、
 * Manage Student Accounts（C23、C33、C48–C51、C53、C57、C58）。
 * record 只是畫面要顯示的資料，不是正式 Class Diagram 設計。所有方法都以 adminId 驗證管理員身分。
 */
public interface AdminService {

    /** 座位（管理用）。activeReservations：尚未結束的有效預約數（C49 停用前須為 0）。 */
    record SeatAdminView(long seatId, String roomId, String roomName, String seatLabel,
                         boolean enabled, int activeReservations) { }

    /** 任一學生的一筆預約。cancellable：仍為有效預約（RESERVED／CHECKED_IN），管理員可隨時取消（C48）。 */
    record ReservationAdminView(long reservationId, String studentId, String studentName, String roomName,
                                String seatLabel, LocalDate date, TimeSlotView slot,
                                LocalDateTime checkInDeadline, String statusText, boolean cancellable) { }

    /** 學生帳號（不含密碼）。 */
    record StudentAccountView(String userId, String account, String displayName, boolean enabled) { }

    /** 管理員操作紀錄（C33）。 */
    record AdminActionView(long actionId, String adminId, String action, String targetType,
                           String targetId, String reason, LocalDateTime createdAt) { }

    LocalDateTime now();

    List<StudyRoomView> getStudyRooms();

    List<TimeSlotView> getTimeSlots();

    // ===== Manage Seats（C23、C34、C49、C57、C58） =====

    List<SeatAdminView> getSeats(String adminId, String roomId);

    /** C58：新增座位視同座位釋出，優先保留給合格候補者（C22、C30）。 */
    ActionResult addSeat(String adminId, String roomId, String seatLabel);

    ActionResult renameSeat(String adminId, long seatId, String newLabel);

    /** C49：須先取消該座位所有尚未結束的有效預約（含正在使用中的已報到預約）；C57：取消其未確認保留，候補者恢復等待並保留原順位。 */
    ActionResult disableSeat(String adminId, long seatId, String reason);

    /** 重新啟用座位，視同座位釋出（比照 C58）。 */
    ActionResult enableSeat(String adminId, long seatId);

    // ===== View All Reservations／Cancel Reservation（C23、C33、C48、C51） =====

    /** date 為 null 時列出全部。 */
    List<ReservationAdminView> getAllReservations(String adminId, LocalDate date);

    /** C48：不受 C19 限制；C51：原因必填、記錄於操作紀錄並通知學生；include Release Seat。 */
    ActionResult cancelReservation(String adminId, long reservationId, String reason);

    // ===== Manage Student Accounts（C23、C50、C53） =====

    List<StudentAccountView> getStudents(String adminId);

    /** @param password 呼叫端用完後會清空此陣列 */
    ActionResult createStudent(String adminId, String account, String displayName, char[] password);

    ActionResult updateStudentName(String adminId, String userId, String displayName);

    /** @param newPassword 呼叫端用完後會清空此陣列 */
    ActionResult resetPassword(String adminId, String userId, char[] newPassword);

    /** C53：停用時取消其未來有效預約與有效候補並釋出座位，紀錄保留。 */
    ActionResult disableStudent(String adminId, String userId, String reason);

    ActionResult enableStudent(String adminId, String userId);

    // ===== 操作紀錄（C33） =====

    List<AdminActionView> getAdminActions(String adminId);
}

package studyspace.ui.demo;

import studyspace.ui.port.AuthService;
import studyspace.ui.port.ReservationService;
import studyspace.ui.port.WaitlistService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DEMO ONLY — 記憶體內的假資料後端，只用來讓登入、候補登記、通知畫面可以獨立執行與展示。
 *
 * <p>正式版本會由組員 C 的類別與 SQLite 存取、組員 D 的候補分配邏輯取代。
 * 本類別中的資料與流程不代表正式 Class Diagram 或 State-chart 設計。
 *
 * <p>已套用的已確認規則：C08、C09、C16、C17、C18、C20、C21、C24、C25、C27、C29、C30、C32、C35、C36、C39、
 * C42、C44、C45、C46、C47、C52、C53、C55。
 */
public final class DemoBackend implements AuthService, WaitlistService, ReservationService, DemoControls {

    // ===== 已確認規則中的時間常數（README §6.4：三種時間不可混用）=====
    /** C09：候補保留確認期限。 */
    private static final Duration HOLD_CONFIRM_WINDOW = Duration.ofMinutes(15);
    /** C16：候補確認成功後的報到期限。 */
    private static final Duration WAITLIST_CHECK_IN_WINDOW = Duration.ofMinutes(10);
    /** C15：一般預約於時段開始後的報到期限（C55：時段開始前確認的候補也適用）。 */
    private static final Duration GENERAL_CHECK_IN_WINDOW = Duration.ofMinutes(15);
    /** C12 / C30：建立新候補保留時，距離時段結束至少剩餘的時間。 */
    private static final Duration MIN_REMAINING_FOR_NEW_HOLD = Duration.ofMinutes(25);
    /** C18：每位學生最多持有的有效預約數。 */
    private static final int MAX_ACTIVE_RESERVATIONS = 3;
    /** C52：每位學生同時最多持有的有效候補數。 */
    private static final int MAX_ACTIVE_WAITLIST_ENTRIES = 3;

    private final Clock clock;

    private final List<StudyRoomView> rooms = List.of(       // C24
            new StudyRoomView("A", "Study Room A", 10),
            new StudyRoomView("B", "Study Room B", 15),
            new StudyRoomView("C", "Study Room C", 20));

    private final List<TimeSlotView> slots = new ArrayList<>(); // C25

    private final Map<String, DemoAccount> accounts = new LinkedHashMap<>();
    private final List<DemoReservation> reservations = new ArrayList<>();
    private final List<DemoWaitlistEntry> entries = new ArrayList<>();
    private final List<DemoHold> holds = new ArrayList<>();
    private final List<DemoNotification> notifications = new ArrayList<>();

    private long nextEntryId = 1;
    private long nextHoldId = 1;
    private long nextNotificationId = 1;
    private long nextReservationId = 1;

    public DemoBackend() {
        this(Clock.systemDefaultZone());
    }

    public DemoBackend(Clock clock) {
        this.clock = clock;
        for (int i = 0; i < 7; i++) {
            LocalTime start = LocalTime.of(8 + i * 2, 0);
            slots.add(new TimeSlotView(i + 1, start, start.plusHours(2)));
        }
        seedDemoData();
    }

    // =====================================================================
    // AuthService
    // =====================================================================

    @Override
    public LoginResult login(String account, char[] password) {
        if (account == null || account.isBlank() || password == null || password.length == 0) {
            return LoginResult.fail("請輸入帳號與密碼");
        }
        DemoAccount acc = accounts.get(account.trim().toLowerCase());
        if (acc == null || !acc.passwordHash.equals(hash(acc.salt, password))) {
            // 不透露是帳號還是密碼錯誤
            return LoginResult.fail("帳號或密碼錯誤");
        }
        // C53：停用的帳號無法登入（密碼正確才告知已停用，避免洩漏帳號是否存在）
        if (!acc.enabled) {
            return LoginResult.fail("此帳號已停用，請洽管理員");
        }
        return LoginResult.ok(acc.userId, acc.displayName, acc.role);
    }

    // =====================================================================
    // WaitlistService
    // =====================================================================

    @Override
    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    @Override
    public List<StudyRoomView> getStudyRooms() {
        return rooms;
    }

    @Override
    public List<TimeSlotView> getTimeSlots() {
        return List.copyOf(slots);
    }

    @Override
    public int getAvailableSeatCount(String roomId, LocalDate date, int slotNo) {
        StudyRoomView room = room(roomId);
        long occupied = reservations.stream()
                .filter(r -> r.active && r.roomId.equals(roomId) && r.date.equals(date) && r.slotNo == slotNo)
                .count();
        long held = holds.stream()
                .filter(h -> h.isPending(now()) && h.entry.roomId.equals(roomId)
                        && h.entry.date.equals(date) && h.entry.slotNo == slotNo)
                .count();
        return (int) Math.max(0, room.seatCount() - occupied - held);
    }

    @Override
    public ActionResult registerWaitlist(String studentId, String roomId, LocalDate date, int slotNo) {
        processExpiredRecords(); // C26：操作時檢查逾時資料
        // C35：時段開始後不可預約，也不可登記候補
        LocalDateTime slotStart = date.atTime(slot(slotNo).start());
        if (!now().isBefore(slotStart)) {
            return ActionResult.fail("此時段已經開始，無法登記候補。");
        }
        // C36：只能預約或候補今天起 7 天內（含當天）的時段
        LocalDate today = now().toLocalDate();
        if (date.isBefore(today) || !date.isBefore(today.plusDays(BOOKING_WINDOW_DAYS))) {
            return ActionResult.fail("只能登記今天起 " + BOOKING_WINDOW_DAYS + " 天內的時段。");
        }
        // C52：每位學生同時最多 3 筆有效候補
        long activeEntries = entries.stream().filter(e -> e.studentId.equals(studentId) && e.isActive()).count();
        if (activeEntries >= MAX_ACTIVE_WAITLIST_ENTRIES) {
            return ActionResult.fail("您已有 " + MAX_ACTIVE_WAITLIST_ENTRIES + " 筆有效候補，已達上限（C52）。");
        }
        // C20：同一學生的候補時段不可重疊（固定 2 小時時段 → 同日同時段即重疊）
        boolean overlapWaitlist = entries.stream()
                .anyMatch(e -> e.studentId.equals(studentId) && e.isActive()
                        && e.date.equals(date) && e.slotNo == slotNo);
        if (overlapWaitlist) {
            return ActionResult.fail("您在 " + date + " Slot " + slotNo + " 已有候補，時段不可重疊（C20）。");
        }
        // C27：有效預約與有效候補不得重疊
        boolean overlapReservation = reservations.stream()
                .anyMatch(r -> r.studentId.equals(studentId) && r.active
                        && r.date.equals(date) && r.slotNo == slotNo);
        if (overlapReservation) {
            return ActionResult.fail("您在 " + date + " Slot " + slotNo + " 已有有效預約，不可再登記重疊時段的候補（C27）。");
        }
        // C39（v3.9 修改）：該時段已無可預約座位時才可登記候補；候補不指定座位（C08）
        if (getAvailableSeatCount(roomId, date, slotNo) > 0) {
            return ActionResult.fail("此時段仍有可預約座位，請直接預約；額滿時才可登記候補（C39）。");
        }
        DemoWaitlistEntry entry = new DemoWaitlistEntry(nextEntryId++, studentId, roomId, date, slotNo, now());
        entries.add(entry);
        int position = positionOf(entry);
        return ActionResult.ok("候補登記成功！目前順位：第 " + position + " 位。\n"
                + "有座位釋出時，請登入系統查看通知，並於 15 分鐘內確認。");
    }

    @Override
    public List<WaitlistEntryView> getMyWaitlistEntries(String studentId) {
        processExpiredRecords();
        return entries.stream()
                .filter(e -> e.studentId.equals(studentId))
                .sorted(Comparator.comparing((DemoWaitlistEntry e) -> e.date)
                        .thenComparingInt(e -> e.slotNo)
                        .thenComparingLong(e -> e.entryId))
                .map(e -> new WaitlistEntryView(e.entryId, room(e.roomId).name(), e.date, slot(e.slotNo),
                        e.registeredAt,
                        e.status == EntryStatus.WAITING ? positionOf(e) : null,
                        e.status.label,
                        e.isActive()))
                .toList();
    }

    @Override
    public ActionResult cancelWaitlist(String studentId, long entryId) {
        processExpiredRecords();
        DemoWaitlistEntry entry = entries.stream()
                .filter(e -> e.entryId == entryId && e.studentId.equals(studentId))
                .findFirst().orElse(null);
        if (entry == null) {
            return ActionResult.fail("找不到此候補紀錄。");
        }
        if (!entry.isActive()) {
            return ActionResult.fail("此候補目前狀態為「" + entry.status.label + "」，無法取消。");
        }
        // C21：候補等待或保留期間都可以取消
        if (entry.status == EntryStatus.HOLD_OFFERED) {
            holds.stream().filter(h -> h.entry == entry && h.isPending(now()))
                    .forEach(h -> h.state = HoldState.CANCELLED);
            // 釋出的座位要交給下一位候補者（C10 / C22）屬於組員 D 的候補處理程式，DEMO 不處理。
        }
        entry.status = EntryStatus.CANCELLED;
        return ActionResult.ok("已取消候補。");
    }

    @Override
    public List<NotificationView> getNotifications(String studentId) {
        processExpiredRecords();
        LocalDateTime now = now();
        return notifications.stream()
                .filter(n -> n.studentId.equals(studentId))
                .sorted(Comparator.comparing((DemoNotification n) -> n.createdAt).reversed())
                .map(n -> {
                    DemoHold h = n.hold;
                    boolean actionable = h != null && h.isPending(now);
                    return new NotificationView(n.id, n.createdAt, n.title, n.message,
                            h == null ? null : h.holdId,
                            h == null ? null : h.entry.entryId,
                            h == null ? null : h.seatLabel,
                            h == null ? null : h.expirationTime,
                            actionable);
                })
                .toList();
    }

    @Override
    public ActionResult acceptWaitlistOffer(String studentId, long holdId) {
        processExpiredRecords();
        LocalDateTime now = now();
        DemoHold hold = holds.stream()
                .filter(h -> h.holdId == holdId && h.entry.studentId.equals(studentId))
                .findFirst().orElse(null);
        if (hold == null) {
            return ActionResult.fail("找不到此候補保留。");
        }
        if (hold.state != HoldState.PENDING) {
            return ActionResult.fail("此保留已" + hold.state.label + "，無法確認。");
        }
        // C09：15 分鐘確認期限；C45：到達期限的當下即視為逾時；C46：精確到秒
        if (!now.isBefore(hold.expirationTime)) {
            hold.state = HoldState.EXPIRED;
            hold.entry.status = EntryStatus.HOLD_EXPIRED;
            return ActionResult.fail("已超過確認期限（" + fmt(hold.expirationTime) + "），保留已失效。");
        }
        DemoWaitlistEntry e = hold.entry;
        // C29：確認候補時須重新檢查資格
        String reason = ineligibilityReason(studentId, e.date, e.slotNo);
        if (reason != null) {
            // C42：資格不符 → 該筆候補失效，座位依順位處理下一位（遞補由組員 D 實作，DEMO 不處理）
            hold.state = HoldState.CANCELLED;
            e.status = EntryStatus.INELIGIBLE;
            return ActionResult.fail(reason + "\n依規定（C42），這筆候補已失效，座位將提供給下一位候補者。");
        }

        // C55：時段開始前確認 → 視同一般預約，時段開始後 15 分鐘內報到（C15、C37）；
        //      時段開始後確認 → 確認後 10 分鐘內報到（C13、C16），且不超過時段結束時間（C17）
        LocalDateTime slotStart = e.date.atTime(slot(e.slotNo).start());
        LocalDateTime slotEnd = e.date.atTime(slot(e.slotNo).end());
        LocalDateTime checkInDeadline;
        String deadlineRule;
        if (now.isBefore(slotStart)) {
            checkInDeadline = slotStart.plus(GENERAL_CHECK_IN_WINDOW);
            deadlineRule = "C55：時段開始前確認，依一般預約於開始後 15 分鐘內報到";
        } else {
            checkInDeadline = now.plus(WAITLIST_CHECK_IN_WINDOW);
            if (checkInDeadline.isAfter(slotEnd)) {
                checkInDeadline = slotEnd;
            }
            deadlineRule = "C16：確認後 10 分鐘內";
        }
        hold.state = HoldState.ACCEPTED;
        e.status = EntryStatus.CONFIRMED;
        reservations.add(new DemoReservation(nextReservationId++, studentId, e.roomId, e.date, e.slotNo,
                hold.seatLabel, checkInDeadline));
        addNotification(studentId, null, "候補確認成功",
                room(e.roomId).name() + " 座位 " + hold.seatLabel + "（" + e.date + " Slot " + e.slotNo + "）已轉為預約。\n"
                        + "請於 " + fmt(checkInDeadline) + " 前完成報到。");
        return ActionResult.ok("候補確認成功！\n座位：" + room(e.roomId).name() + " " + hold.seatLabel
                + "\n請於 " + fmt(checkInDeadline) + " 前完成報到（" + deadlineRule + "）。");
    }

    // =====================================================================
    // ReservationService（組員 B：座位查詢、預約、取消預約）
    // =====================================================================

    @Override
    public List<SeatView> searchSeats(String roomId, LocalDate date, int slotNo) {
        processExpiredRecords(); // C26：操作時檢查逾時資料
        StudyRoomView room = room(roomId);
        List<SeatView> result = new ArrayList<>();
        for (int i = 1; i <= room.seatCount(); i++) {
            String label = seatLabel(roomId, i);
            result.add(new SeatView(label, isSeatFree(roomId, date, slotNo, label)));
        }
        return result;
    }

    @Override
    public boolean hasActiveWaitlistAt(String studentId, LocalDate date, int slotNo) {
        return entries.stream().anyMatch(e -> e.studentId.equals(studentId) && e.isActive()
                && e.date.equals(date) && e.slotNo == slotNo);
    }

    @Override
    public ActionResult makeReservation(String studentId, String roomId, LocalDate date, int slotNo,
                                        String seatLabel) {
        processExpiredRecords(); // C26
        LocalDateTime now = now();
        LocalDateTime slotStart = date.atTime(slot(slotNo).start());

        // C35：時段開始後不可預約（C46：精確到秒，開始的那一秒就不行）
        if (!now.isBefore(slotStart)) {
            return ActionResult.fail("此時段已開始，無法預約（C35）。");
        }
        // C36：只能預約今天起 7 天內（含當天）
        LocalDate today = now.toLocalDate();
        if (date.isBefore(today) || !date.isBefore(today.plusDays(BOOKING_WINDOW_DAYS))) {
            return ActionResult.fail("只能預約今天起 " + BOOKING_WINDOW_DAYS + " 天內的時段（C36）。");
        }
        // §13.5：畫面上的狀態可能已過時，寫入前再檢查一次座位
        if (!isSeatFree(roomId, date, slotNo, seatLabel)) {
            return ActionResult.fail("此座位已無法預約，請重新選擇。");
        }
        // C18 / C27 / C28 / C38：時段重疊與 3 筆有效預約上限（沿用組員 A 寫好的檢查）
        String reason = ineligibilityReason(studentId, date, slotNo);
        if (reason != null) {
            return ActionResult.fail(reason);
        }

        // C15：一般預約的報到期限 = 時段開始 + 15 分鐘
        LocalDateTime deadline = slotStart.plus(GENERAL_CHECK_IN_WINDOW);
        reservations.add(new DemoReservation(nextReservationId++, studentId, roomId, date, slotNo,
                seatLabel, deadline));

        // C43：預約成功後自動取消自己同時段的候補（C44：只改狀態，不刪除紀錄）
        String extra = "";
        for (DemoWaitlistEntry e : entries) {
            if (e.studentId.equals(studentId) && e.isActive() && e.date.equals(date) && e.slotNo == slotNo) {
                holds.stream().filter(h -> h.entry == e && h.state == HoldState.PENDING)
                        .forEach(h -> h.state = HoldState.CANCELLED);
                // TODO(組員 D)：若取消的是「保留中」的候補，被保留的座位要交給下一位候補者
                e.status = EntryStatus.CANCELLED;
                extra = "\n\n您在此時段的候補已自動取消（C43）。";
            }
        }
        return ActionResult.ok("預約成功！\n\n" + room(roomId).name() + "  座位 " + seatLabel
                + "\n" + date + "  " + slot(slotNo)
                + "\n\n請於 " + fmt(deadline) + " 前登入並按「報到」（時段開始前不可報到）。" + extra);
    }

    @Override
    public List<ReservationView> getMyReservations(String studentId) {
        processExpiredRecords();
        LocalDateTime now = now();
        return reservations.stream()
                .filter(r -> r.studentId.equals(studentId))
                .sorted(Comparator.comparing((DemoReservation r) -> r.date).thenComparingInt(r -> r.slotNo))
                .map(r -> {
                    LocalDateTime start = r.date.atTime(slot(r.slotNo).start());
                    LocalDateTime end = r.date.atTime(slot(r.slotNo).end());
                    String status;
                    if (r.cancelled) {
                        status = "已取消";
                    } else if (!r.active) {
                        status = "已失效";
                    } else if (!now.isBefore(end)) {
                        status = "已結束";        // C41：時段結束自動完成
                    } else if (r.checkedIn) {
                        status = "已報到";
                    } else if (!now.isBefore(r.checkInDeadline)) {
                        status = "逾時未報到";
                    } else {
                        status = "有效預約";
                    }
                    boolean cancellable = r.active && !r.checkedIn && now.isBefore(start); // C19
                    boolean checkInAllowed = r.active && !r.checkedIn && !now.isBefore(start)
                            && now.isBefore(r.checkInDeadline) && now.isBefore(end);
                    return new ReservationView(r.id, room(r.roomId).name(), r.seatLabel, r.date,
                            slot(r.slotNo), r.checkInDeadline, status, cancellable, checkInAllowed);
                })
                .toList();
    }

    @Override
    public ActionResult cancelReservation(String studentId, long reservationId) {
        processExpiredRecords();
        DemoReservation r = reservations.stream()
                .filter(x -> x.id == reservationId && x.studentId.equals(studentId))
                .findFirst().orElse(null);
        if (r == null) {
            return ActionResult.fail("找不到此預約。");
        }
        if (!r.active) {
            return ActionResult.fail("此預約已不是有效預約，無法取消。");
        }
        // C19：學生只能在時段開始前取消
        if (!now().isBefore(r.date.atTime(slot(r.slotNo).start()))) {
            return ActionResult.fail("時段已開始，無法取消預約（C19）。");
        }
        r.active = false;
        r.cancelled = true;   // 紀錄保留，只改狀態
        releaseSeat(r);       // Cancel Reservation <<include>> Release Seat
        return ActionResult.ok("已取消預約：" + room(r.roomId).name() + " " + r.seatLabel
                + "（" + r.date + " Slot " + r.slotNo + "）。");
    }

    /** Check In（C54，DEMO ONLY）：C37 不可提前、C45 期限當下即逾時。 */
    @Override
    public ActionResult checkIn(String studentId, long reservationId) {
        processExpiredRecords();
        DemoReservation r = reservations.stream()
                .filter(x -> x.id == reservationId && x.studentId.equals(studentId))
                .findFirst().orElse(null);
        if (r == null || !r.active) {
            return ActionResult.fail("找不到可報到的預約。");
        }
        if (r.checkedIn) {
            return ActionResult.fail("此預約已完成報到。");
        }
        LocalDateTime now = now();
        if (now.isBefore(r.date.atTime(slot(r.slotNo).start()))) {
            return ActionResult.fail("時段尚未開始，不可提前報到（C37）。");
        }
        if (!now.isBefore(r.checkInDeadline) || !now.isBefore(r.date.atTime(slot(r.slotNo).end()))) {
            return ActionResult.fail("已超過報到期限（C15／C45）。");
        }
        r.checkedIn = true;
        return ActionResult.ok("報到成功！" + room(r.roomId).name() + " " + r.seatLabel);
    }

    /**
     * Release Seat。C22：有合格候補者時，釋出的座位先保留給候補者；沒有才開放一般預約。
     * TODO(組員 D)：候補保留與遞補邏輯（C10、C22、C30、C42、C56）由組員 D 實作。
     * 目前 DEMO 不做任何事 → 座位直接回到可預約狀態。
     */
    private void releaseSeat(DemoReservation released) {
        // 交給組員 D
    }

    /** 座位在此時段沒有有效預約、也沒有候補保留，才算可預約。 */
    private boolean isSeatFree(String roomId, LocalDate date, int slotNo, String seatLabel) {
        LocalDateTime now = now();
        boolean reserved = reservations.stream().anyMatch(r -> r.active && r.roomId.equals(roomId)
                && r.date.equals(date) && r.slotNo == slotNo && r.seatLabel.equals(seatLabel));
        boolean held = holds.stream().anyMatch(h -> h.isPending(now) && h.entry.roomId.equals(roomId)
                && h.entry.date.equals(date) && h.entry.slotNo == slotNo && h.seatLabel.equals(seatLabel));
        return !reserved && !held;
    }

    /** 座位顯示編號，例如 A-01（格式待組員 C 決定，README §7.5）。 */
    private static String seatLabel(String roomId, int no) {
        return String.format("%s-%02d", roomId, no);
    }

    // =====================================================================
    // DemoControls（只供展示用）
    // =====================================================================

    @Override
    public String simulateSeatRelease(String roomId, LocalDate date, int slotNo) {
        processExpiredRecords();
        LocalDateTime now = now();
        LocalDateTime slotEnd = date.atTime(slot(slotNo).end());
        // C30：建立新候補保留時，距離時段結束至少需剩餘 25 分鐘
        if (Duration.between(now, slotEnd).compareTo(MIN_REMAINING_FOR_NEW_HOLD) < 0) {
            return "距離時段結束不足 25 分鐘，不建立新的候補保留（C30）。";
        }
        // C29 / C42：依順位找第一位資格符合的候補者；資格不符者的候補失效
        List<DemoWaitlistEntry> queue = entries.stream()
                .filter(e -> e.status == EntryStatus.WAITING && e.roomId.equals(roomId)
                        && e.date.equals(date) && e.slotNo == slotNo)
                .sorted(WAITLIST_ORDER)
                .toList();
        Optional<DemoWaitlistEntry> first = Optional.empty();
        for (DemoWaitlistEntry candidate : queue) {
            if (ineligibilityReason(candidate.studentId, date, slotNo) == null) {
                first = Optional.of(candidate);
                break;
            }
            candidate.status = EntryStatus.INELIGIBLE;
        }
        if (first.isEmpty()) {
            return "此時段沒有資格符合的候補者。";
        }
        // 釋出一個被佔用的座位，保留給第一順位候補者（C32 排序）
        DemoReservation released = reservations.stream()
                .filter(r -> r.active && r.roomId.equals(roomId) && r.date.equals(date) && r.slotNo == slotNo
                        && r.studentId.startsWith("demo-occupant"))
                .findFirst().orElse(null);
        if (released == null) {
            return "沒有可模擬釋出的座位。";
        }
        released.active = false;
        DemoHold hold = createHold(first.get(), released.seatLabel);
        return "已模擬釋出座位 " + hold.seatLabel + "，保留給學生 " + first.get().studentId + "。";
    }

    // =====================================================================
    // 內部處理
    // =====================================================================

    /** C32：依登記時間排序，相同時間依唯一編號。 */
    private static final Comparator<DemoWaitlistEntry> WAITLIST_ORDER =
            Comparator.comparing((DemoWaitlistEntry e) -> e.registeredAt).thenComparingLong(e -> e.entryId);

    private int positionOf(DemoWaitlistEntry target) {
        List<DemoWaitlistEntry> queue = entries.stream()
                .filter(e -> e.status == EntryStatus.WAITING && e.roomId.equals(target.roomId)
                        && e.date.equals(target.date) && e.slotNo == target.slotNo)
                .sorted(WAITLIST_ORDER)
                .toList();
        return queue.indexOf(target) + 1;
    }

    /**
     * C26：啟動、登入或操作時檢查逾時資料。
     * <ul>
     *   <li>已過確認期限的保留 → 逾時（C09、C45）</li>
     *   <li>C47：時段結束時，未確認的保留與仍在等待的候補一律失效</li>
     * </ul>
     * 紀錄只改狀態、不刪除（C44）。遞補下一位（C10）屬於組員 D 的範圍，DEMO 不處理。
     */
    private void processExpiredRecords() {
        LocalDateTime now = now();
        for (DemoHold h : holds) {
            if (h.state == HoldState.PENDING && !now.isBefore(h.expirationTime)) {
                h.state = HoldState.EXPIRED;
                h.entry.status = EntryStatus.HOLD_EXPIRED;
            }
        }
        for (DemoWaitlistEntry e : entries) {
            if (e.isActive() && !now.isBefore(e.date.atTime(slot(e.slotNo).end()))) {
                holds.stream().filter(h -> h.entry == e && h.state == HoldState.PENDING)
                        .forEach(h -> h.state = HoldState.EXPIRED);
                e.status = EntryStatus.SLOT_ENDED;
            }
        }
    }

    /**
     * C29：檢查候補者是否符合資格。符合時回傳 null，否則回傳原因。
     * 條件：此時段沒有其他有效預約（C27），且有效預約未達 3 筆（C18、C28、C38）。
     */
    private String ineligibilityReason(String studentId, LocalDate date, int slotNo) {
        LocalDateTime now = now();
        boolean overlap = reservations.stream()
                .anyMatch(r -> r.studentId.equals(studentId) && r.active
                        && r.date.equals(date) && r.slotNo == slotNo);
        if (overlap) {
            return "您在此時段已有其他有效預約（C27）。";
        }
        long activeCount = reservations.stream()
                .filter(r -> r.studentId.equals(studentId) && r.active
                        && now.isBefore(r.date.atTime(slot(r.slotNo).end())))
                .count();
        if (activeCount >= MAX_ACTIVE_RESERVATIONS) {
            return "您已持有 " + MAX_ACTIVE_RESERVATIONS + " 筆有效預約（C18）。";
        }
        return null;
    }

    private DemoHold createHold(DemoWaitlistEntry entry, String seatLabel) {
        LocalDateTime start = now();
        DemoHold hold = new DemoHold(nextHoldId++, entry, seatLabel, start, start.plus(HOLD_CONFIRM_WINDOW));
        holds.add(hold);
        entry.status = EntryStatus.HOLD_OFFERED;
        addNotification(entry.studentId, hold, "候補座位保留通知",
                "您候補的 " + room(entry.roomId).name() + "（" + entry.date + " Slot " + entry.slotNo + "）有座位釋出。\n"
                        + "系統已為您暫時保留座位 " + seatLabel + "，請於 " + fmt(hold.expirationTime)
                        + " 前確認（15 分鐘內），逾時將提供給下一位候補者。");
        return hold;
    }

    private void addNotification(String studentId, DemoHold hold, String title, String message) {
        notifications.add(new DemoNotification(nextNotificationId++, studentId, now(), title, message, hold));
    }

    private StudyRoomView room(String roomId) {
        return rooms.stream().filter(r -> r.roomId().equals(roomId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown room: " + roomId));
    }

    private TimeSlotView slot(int slotNo) {
        return slots.get(slotNo - 1);
    }

    private static String fmt(LocalDateTime t) {
        return String.format("%02d/%02d %02d:%02d", t.getMonthValue(), t.getDayOfMonth(), t.getHour(), t.getMinute());
    }

    // =====================================================================
    // DEMO ONLY 假資料
    // =====================================================================

    private void seedDemoData() {
        // TEST ONLY 測試帳號：僅存雜湊值；明文密碼只寫在 docs/member-A-ui.md 供組員測試
        addAccount("s001", "測試學生甲", Role.STUDENT, "test123");
        addAccount("s002", "測試學生乙", Role.STUDENT, "test123");
        addAccount("admin", "測試管理員", Role.ADMIN, "admin123");
        addAccount("s003", "已停用學生", Role.STUDENT, "test123");
        accounts.put("s003", accounts.get("s003").disabled()); // C53：測試停用帳號無法登入

        LocalDate today = LocalDate.now(clock);
        LocalDate tomorrow = today.plusDays(1);

        // 明天 Study Room A Slot 3 坐滿 → 可示範候補登記
        fillRoom("A", tomorrow, 3);
        // 明天 Study Room B Slot 5 坐滿
        fillRoom("B", tomorrow, 5);

        // s001 在明天 Slot 4 有一筆有效預約 → 可示範 C27 重疊檢查
        reservations.add(new DemoReservation(nextReservationId++, "s001", "C", tomorrow, 4, "C-07",
                tomorrow.atTime(slot(4).start()).plusMinutes(15)));

        // 找一個距離結束至少 25 分鐘的時段，建立一筆候補保留給 s001 → 可示範通知與確認
        LocalDateTime now = now();
        LocalDate holdDate = today;
        int holdSlot = -1;
        for (TimeSlotView s : slots) {
            if (Duration.between(now, today.atTime(s.end())).compareTo(MIN_REMAINING_FOR_NEW_HOLD) >= 0) {
                holdSlot = s.slotNo();
                break;
            }
        }
        if (holdSlot == -1) {
            holdDate = tomorrow;
            holdSlot = 1;
        }
        fillRoom("A", holdDate, holdSlot);
        // 候補只能在時段開始前登記 → 假資料的登記時間也要早於時段開始
        LocalDateTime holdSlotStart = holdDate.atTime(slot(holdSlot).start());
        LocalDateTime registeredBase = now.isBefore(holdSlotStart) ? now : holdSlotStart;
        DemoWaitlistEntry s001Entry = new DemoWaitlistEntry(nextEntryId++, "s001", "A", holdDate, holdSlot,
                registeredBase.minusMinutes(40));
        DemoWaitlistEntry s002Entry = new DemoWaitlistEntry(nextEntryId++, "s002", "A", holdDate, holdSlot,
                registeredBase.minusMinutes(30));
        entries.add(s001Entry);
        entries.add(s002Entry);
        DemoReservation released = reservations.stream()
                .filter(r -> r.roomId.equals("A") && r.date.equals(s001Entry.date) && r.slotNo == s001Entry.slotNo)
                .findFirst().orElseThrow();
        released.active = false;
        createHold(s001Entry, released.seatLabel);
    }

    private void fillRoom(String roomId, LocalDate date, int slotNo) {
        StudyRoomView room = room(roomId);
        for (int i = 1; i <= room.seatCount(); i++) {
            String seat = String.format("%s-%02d", roomId, i);
            reservations.add(new DemoReservation(nextReservationId++, "demo-occupant-" + i, roomId, date, slotNo,
                    seat, date.atTime(slot(slotNo).start()).plusMinutes(15)));
        }
    }

    private void addAccount(String account, String name, Role role, String rawPassword) {
        String salt = account + "-demo-salt";
        char[] pw = rawPassword.toCharArray();
        accounts.put(account, new DemoAccount(account, name, role, salt, hash(salt, pw), true));
        Arrays.fill(pw, '\0');
    }

    private static String hash(String salt, char[] password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            md.update(new String(password).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ===== 內部資料（DEMO ONLY，非正式類別設計）=====

    private record DemoAccount(String userId, String displayName, Role role, String salt, String passwordHash,
                               boolean enabled) {
        DemoAccount disabled() {
            return new DemoAccount(userId, displayName, role, salt, passwordHash, false);
        }
    }

    private enum EntryStatus {
        WAITING("候補等待中"), HOLD_OFFERED("已保留座位，待確認"), CONFIRMED("已確認，轉為預約"),
        HOLD_EXPIRED("保留逾時"), CANCELLED("已取消"),
        INELIGIBLE("資格不符，候補失效"), SLOT_ENDED("時段結束，候補失效");

        final String label;

        EntryStatus(String label) { this.label = label; }
    }

    private enum HoldState {
        PENDING("等待確認"), ACCEPTED("確認"), EXPIRED("逾時"), CANCELLED("取消");

        final String label;

        HoldState(String label) { this.label = label; }
    }

    private static final class DemoWaitlistEntry {
        final long entryId;
        final String studentId;
        final String roomId;
        final LocalDate date;
        final int slotNo;
        final LocalDateTime registeredAt;
        EntryStatus status = EntryStatus.WAITING;

        DemoWaitlistEntry(long entryId, String studentId, String roomId, LocalDate date, int slotNo,
                          LocalDateTime registeredAt) {
            this.entryId = entryId;
            this.studentId = studentId;
            this.roomId = roomId;
            this.date = date;
            this.slotNo = slotNo;
            this.registeredAt = registeredAt;
        }

        boolean isActive() {
            return status == EntryStatus.WAITING || status == EntryStatus.HOLD_OFFERED;
        }
    }

    private static final class DemoHold {
        final long holdId;
        final DemoWaitlistEntry entry;
        final String seatLabel;
        final LocalDateTime holdStartTime;
        final LocalDateTime expirationTime;
        HoldState state = HoldState.PENDING;

        DemoHold(long holdId, DemoWaitlistEntry entry, String seatLabel, LocalDateTime holdStartTime,
                 LocalDateTime expirationTime) {
            this.holdId = holdId;
            this.entry = entry;
            this.seatLabel = seatLabel;
            this.holdStartTime = holdStartTime;
            this.expirationTime = expirationTime;
        }

        boolean isPending(LocalDateTime now) {
            return state == HoldState.PENDING && now.isBefore(expirationTime);
        }
    }

    private static final class DemoReservation {
        final long id;
        final String studentId;
        final String roomId;
        final LocalDate date;
        final int slotNo;
        final String seatLabel;
        final LocalDateTime checkInDeadline;
        boolean active = true;
        /** 組員 B：學生主動取消（用來和其他原因的失效區分顯示）。 */
        boolean cancelled = false;
        /** C54：已報到。 */
        boolean checkedIn = false;

        DemoReservation(long id, String studentId, String roomId, LocalDate date, int slotNo, String seatLabel,
                        LocalDateTime checkInDeadline) {
            this.id = id;
            this.studentId = studentId;
            this.roomId = roomId;
            this.date = date;
            this.slotNo = slotNo;
            this.seatLabel = seatLabel;
            this.checkInDeadline = checkInDeadline;
        }
    }

    private record DemoNotification(long id, String studentId, LocalDateTime createdAt, String title,
                                    String message, DemoHold hold) { }
}

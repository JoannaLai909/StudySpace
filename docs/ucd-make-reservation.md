# Use Case Description — Make Reservation（預約座位）

| Field | Content |
|---|---|
| **Use Case Name** | Make Reservation（預約座位） |
| **ID** | UC-01 |
| **Importance Level** | High (core use case, C40)（高：核心用例） |
| **Primary Actor** | Student（學生） |
| **Use Case Type** | Detail, Essential |

## Stakeholders and Interests

- **Student（學生）**: wants to reserve an available seat for a chosen time slot and know the check-in deadline. (希望在選定的時段預約到可用座位，並清楚知道報到期限。)
- **Admin（管理員）**: wants seats to be used fairly and the reservation rules (limit, no overlap) to be enforced. (希望座位被公平使用，並確實執行預約規則，例如筆數上限與時段不可重疊。)

## Brief Description

This use case describes how a student searches seats in a study room for a date and time slot, selects an available seat, and creates a reservation. If no seat is available, the student may join the waitlist instead.

(本使用案例描述學生依自習室、日期與時段查詢座位，選擇一個可預約座位並建立預約的流程。若該時段沒有可預約座位，學生可以改為登記候補。)

## Trigger

A student wants to reserve a seat in a study room. (學生想要預約自習室的座位。)

**Type:** External

## Preconditions

- The student has an active (not disabled) account (C53). (學生帳號為啟用狀態，未被停用。)

## Postconditions

- On success, a new active Reservation is created with a Check-in Deadline, and it counts toward the student's active reservation limit (C28). (預約成功後，系統建立一筆附有報到期限的有效預約，並計入學生的有效預約筆數。)
- If the student had an active Waitlist Entry in the same time slot, that entry is cancelled, and its record is kept (C43, C44). (若學生在同時段有有效候補，該候補會被取消，但紀錄保留。)

## Relationships

- **Association:** Student（學生）
- **Include:** Log In（登入）, Search Seats（查詢座位）
- **Extend:** Join Waitlist（登記候補）(extension condition: no available seat in the selected time slot, C39)（延伸條件：所選時段沒有可預約座位）
- **Generalization:** none（無）

## Normal Flow of Events

1. The Student logs in to the system (include: Log In). (學生登入系統。)
2. The Student selects a study room, a date within 7 days from today, and a time slot (C36). (學生選擇自習室、今天起 7 天內的日期，以及預約時段。)
3. The System searches the seats and displays the status of each seat (include: Search Seats). (系統查詢座位，並顯示每個座位的狀態。)
4. The Student selects an available seat. (學生選擇一個可預約的座位。)
5. If the Student has an active Waitlist Entry in the same time slot, the S-1 sub-flow is performed. (若學生在同時段已有有效候補，執行子流程 S-1。)
6. The Student confirms the reservation. (學生確認預約。)
7. The System rechecks that the selected seat is still available. (系統再次確認所選座位仍可預約。)
8. The System checks the Student's reservation eligibility: the account is still enabled, and the Student has fewer than 3 active reservations and no overlapping reservation (C18, C28, C38, C53). (系統檢查學生的預約資格：帳號仍為啟用、有效預約未滿 3 筆、且沒有時段重疊的預約。)
9. The System creates the Reservation. The Check-in Deadline is set to 15 minutes after the time slot starts (C15). (系統建立預約，報到期限為時段開始後 15 分鐘。)
10. If the Student has an active Waitlist Entry in the same time slot, the S-2 sub-flow is performed. (若學生在同時段已有有效候補，執行子流程 S-2。)
11. The System displays the reservation details and the Check-in Deadline. (系統顯示預約資訊與報到期限。)

## Sub-flows

**S-1: Remind Waitlist Auto-Cancellation（提醒候補將自動取消）**

1. The System reminds the Student that the Waitlist Entry in the same time slot will be cancelled automatically after the reservation is created (C43). (系統提醒學生：預約成功後，同時段的候補會自動取消。)

**S-2: Cancel Own Waitlist Entry（取消自己的同時段候補）**

1. The System cancels the Student's Waitlist Entry in the same time slot. The record is kept and marked as cancelled (C43, C44). (系統取消學生在同時段的候補，紀錄保留並標示為已取消。)

## Alternate / Exceptional Flows

**3a. The time slot has started（時段已開始）**

1. The System shows a "Time Slot Has Started" message (C35). (系統顯示「時段已開始」訊息。)
2. The use case ends. (本使用案例結束。)

**3b. The time slot has not started, but no seat is available（時段尚未開始，但沒有可預約座位）**

1. The System offers the waitlist option (C39). (系統提供登記候補的選項。)
2. If the Student declines, the use case ends. (若學生不登記候補，本使用案例結束。)
3. If the Student chooses to join the waitlist, the Join Waitlist use case is performed (extend), and then this use case ends. (若學生選擇登記候補，則執行 Join Waitlist 使用案例，之後本使用案例結束。)

**7a. The time slot has started, or the seat is no longer available（時段已開始，或座位已無法預約）**

This happens when the Student confirms after the time slot has started (for example, the confirmation dialog was left open across the start time), or another student took the seat first. (例如確認視窗停留到時段開始後才按確認，或座位已被其他人先預約。)

1. The System rejects the reservation and shows the failure message (C35). (系統拒絕預約並顯示失敗訊息。)
2. The flow returns to step 3, so the Student can select another seat. If the time slot has started, step 3 follows 3a and the use case ends. (流程回到步驟 3 讓學生重新選擇座位；若時段已開始，步驟 3 會走 3a，本使用案例結束。)

**8a. The account has been disabled, the Student already has 3 active reservations, or has another reservation that overlaps the time slot（帳號已停用、已有 3 筆有效預約，或時段重疊）**

1. The System shows the rejection reason (C18, C28, C53). (系統顯示拒絕原因。)
2. The use case ends. (本使用案例結束。)

---

## Traceability to the Activity Diagram

Activity diagram: [uml/activity-make-reservation.png](uml/activity-make-reservation.png)

| UCD step | Activity diagram |
|---|---|
| Normal 1–3 | Log In → Select Study Room, Date and Time Slot → (merge) → Search Seats |
| Normal 4 | `[not started, available seat exists]` → Select an Available Seat |
| Normal 5 / S-1 | `[has own active Waitlist Entry in same time slot]` → Remind Waitlist Auto-Cancellation |
| Normal 6–7 | Confirm Reservation → Recheck Seat Availability |
| Normal 8 | `[seat available]` → Check Reservation Eligibility |
| Normal 9 | `[eligible]` → Create Reservation |
| Normal 10 / S-2 | `[has own active Waitlist Entry in same time slot]` → Cancel Own Waitlist Entry |
| Normal 11 | Display Reservation Details and Check-in Deadline |
| 3a | `[time slot has started]` → Show "Time Slot Has Started" Message |
| 3b | `[not started, no available seat]` → Offer Waitlist Option → `[decline]` / `[join waitlist]` → Join Waitlist |
| 7a | `[time slot has started or seat no longer available]` → Show Failure Message（顯示實際拒絕原因：時段已開始，或座位已無法預約）→ back to Search Seats（若時段已開始，Search Seats 走 3a） |
| 8a | `[account disabled, 3 active reservations or overlapping time slot]` → Show Rejection Reason |

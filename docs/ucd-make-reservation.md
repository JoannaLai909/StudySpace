# Use Case Description — Make Reservation

| Field | Content |
|---|---|
| **Use Case Name** | Make Reservation |
| **ID** | UC-01 |
| **Importance Level** | High (core use case, C40) |
| **Primary Actor** | Student |
| **Use Case Type** | Detail, Essential |

## Stakeholders and Interests

- **Student**: wants to reserve an available seat for a chosen time slot and know the check-in deadline.
- **Admin**: wants seats to be used fairly and the reservation rules (limit, no overlap) to be enforced.

## Brief Description

This use case describes how a student searches seats in a study room for a date and time slot, selects an available seat, and creates a reservation. If no seat is available, the student may join the waitlist instead.

## Trigger

A student wants to reserve a seat in a study room.

**Type:** External

## Preconditions

- The student has an active (not disabled) account (C53).

## Postconditions

- On success, a new active Reservation is created with a Check-in Deadline, and it counts toward the student's active reservation limit (C28).
- If the student had an active Waitlist Entry in the same time slot, that entry is cancelled, and its record is kept (C43, C44).

## Relationships

- **Association:** Student
- **Include:** Log In, Search Seats
- **Extend:** Join Waitlist (extension condition: no available seat in the selected time slot, C39)
- **Generalization:** none

## Normal Flow of Events

1. The Student logs in to the system (include: Log In).
2. The Student selects a study room, a date within 7 days from today, and a time slot (C36).
3. The System searches the seats and displays the status of each seat (include: Search Seats).
4. The Student selects an available seat.
5. If the Student has an active Waitlist Entry in the same time slot, the S-1 sub-flow is performed.
6. The Student confirms the reservation.
7. The System rechecks that the selected seat is still available.
8. The System checks the Student's reservation eligibility (C18, C28, C38).
9. The System creates the Reservation. The Check-in Deadline is set to 15 minutes after the time slot starts (C15).
10. If the Student has an active Waitlist Entry in the same time slot, the S-2 sub-flow is performed.
11. The System displays the reservation details and the Check-in Deadline.

## Sub-flows

**S-1: Remind Waitlist Auto-Cancellation**

1. The System reminds the Student that the Waitlist Entry in the same time slot will be cancelled automatically after the reservation is created (C43).

**S-2: Cancel Own Waitlist Entry**

1. The System cancels the Student's Waitlist Entry in the same time slot. The record is kept and marked as cancelled (C43, C44).

## Alternate / Exceptional Flows

**3a. The time slot has started**

1. The System shows a "Time Slot Has Started" message (C35).
2. The use case ends.

**3b. No seat is available in the time slot**

1. The System offers the waitlist option (C39).
2. If the Student declines, the use case ends.
3. If the Student chooses to join the waitlist, the Join Waitlist use case is performed (extend), and then this use case ends.

**7a. The seat is no longer available**

1. The System shows a "Seat Unavailable" message.
2. The flow returns to step 3, so the Student can select another seat.

**8a. The Student already has 3 active reservations, or has another reservation that overlaps the time slot**

1. The System shows the rejection reason (C18).
2. The use case ends.

---

## Traceability to the Activity Diagram

Activity diagram: [uml/activity-make-reservation.png](uml/activity-make-reservation.png)

| UCD step | Activity diagram |
|---|---|
| Normal 1–3 | Log In → Select Study Room, Date and Time Slot → (merge) → Search Seats |
| Normal 4 | `[available seat exists]` → Select an Available Seat |
| Normal 5 / S-1 | `[has own active Waitlist Entry in same time slot]` → Remind Waitlist Auto-Cancellation |
| Normal 6–7 | Confirm Reservation → Recheck Seat Availability |
| Normal 8 | `[seat available]` → Check Reservation Eligibility |
| Normal 9 | `[eligible]` → Create Reservation |
| Normal 10 / S-2 | `[has own active Waitlist Entry in same time slot]` → Cancel Own Waitlist Entry |
| Normal 11 | Display Reservation Details and Check-in Deadline |
| 3a | `[time slot has started]` → Show "Time Slot Has Started" Message |
| 3b | `[no available seat]` → Offer Waitlist Option → `[decline]` / `[join waitlist]` → Join Waitlist |
| 7a | `[seat no longer available]` → Show "Seat Unavailable" Message → back to Search Seats |
| 8a | `[3 active reservations or overlapping time slot]` → Show Rejection Reason |

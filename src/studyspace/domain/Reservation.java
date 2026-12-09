package studyspace.domain;

import java.time.*;
import java.util.*;

public final class Reservation {
    private final long reservationId;
    private final Student student;
    private final Seat seat;
    private final TimeSlot timeSlot;
    private final LocalDate date;
    private final LocalDateTime createdAt,checkInDeadline;
    private LocalDateTime checkedInAt;
    private ReservationStatus status;
    public Reservation(long reservationId,Student student,Seat seat,TimeSlot timeSlot,LocalDate date,
                       LocalDateTime createdAt,LocalDateTime checkInDeadline,LocalDateTime checkedInAt,ReservationStatus status){
        this.reservationId=reservationId;this.student=Objects.requireNonNull(student);this.seat=Objects.requireNonNull(seat);
        this.timeSlot=Objects.requireNonNull(timeSlot);this.date=Objects.requireNonNull(date);this.createdAt=Objects.requireNonNull(createdAt);
        this.checkInDeadline=Objects.requireNonNull(checkInDeadline);this.checkedInAt=checkedInAt;this.status=Objects.requireNonNull(status);
        student.attach(this);seat.attach(this);
    }
    /** 建立新預約（Sequence Diagram 的 <<create>> Reservation）：狀態為 RESERVED，報到期限由 calculateCheckInDeadline() 計算。 */
    public Reservation(Student student,Seat seat,TimeSlot timeSlot,LocalDate date,LocalDateTime createdAt){
        this(0,student,seat,timeSlot,date,createdAt,ordinaryDeadline(date,timeSlot),null,ReservationStatus.RESERVED);
    }
    public long getReservationId(){return reservationId;}
    public Student getStudent(){return student;}
    public Seat getSeat(){return seat;}
    public TimeSlot getTimeSlot(){return timeSlot;}
    public LocalDate getDate(){return date;}
    public LocalDateTime getCreatedAt(){return createdAt;}
    public LocalDateTime getCheckedInAt(){return checkedInAt;}
    public ReservationStatus getStatus(){return status;}
    public LocalDateTime getCheckInDeadline(){return checkInDeadline;}
    public LocalDateTime calculateCheckInDeadline(){return ordinaryDeadline(date,timeSlot);}
    public static LocalDateTime ordinaryDeadline(LocalDate date,TimeSlot slot){return earlier(slot.getStartDateTime(date).plusMinutes(15),slot.getEndDateTime(date));}
    public LocalDateTime calculateHoldCheckInDeadline(LocalDateTime confirmedAt){
        LocalDateTime start=timeSlot.getStartDateTime(date), end=timeSlot.getEndDateTime(date);
        // C55：確認時間恰好等於時段開始，視為時段開始後確認（確認後 10 分鐘），與 SqliteLifecycle、DemoBackend 一致
        if(!confirmedAt.isBefore(end))throw new IllegalArgumentException("Slot ended");
        return confirmedAt.isBefore(start)?calculateCheckInDeadline():earlier(confirmedAt.plusMinutes(10),end);
    }
    private static LocalDateTime earlier(LocalDateTime a,LocalDateTime b){return a.isBefore(b)?a:b;}
    boolean blocksSeat(){return status==ReservationStatus.RESERVED||status==ReservationStatus.CHECKED_IN;}
    public boolean isActive(LocalDateTime now){return blocksSeat()&&!timeSlot.hasEnded(date,now)&&!isExpired(now);}
    public boolean overlaps(LocalDate otherDate,TimeSlot slot){return timeSlot.overlaps(date,otherDate,slot);}
    public boolean canCheckIn(LocalDateTime now){return status==ReservationStatus.RESERVED&&student.isEnabled()&&timeSlot.hasStarted(date,now)&&!timeSlot.hasEnded(date,now)&&now.isBefore(checkInDeadline);}
    public boolean canCancel(LocalDateTime now){return status==ReservationStatus.RESERVED&&student.isEnabled()&&!timeSlot.hasStarted(date,now);}
    public boolean isExpired(LocalDateTime now){return status==ReservationStatus.RESERVED&&(!now.isBefore(checkInDeadline)||timeSlot.hasEnded(date,now));}
    /** Object state only; caller owns allowed transitions and persistence. */
    public void updateStatus(ReservationStatus status){this.status=Objects.requireNonNull(status);}
    public void checkIn(LocalDateTime now){if(!canCheckIn(now))throw new IllegalStateException("Cannot check in");checkedInAt=now;status=ReservationStatus.CHECKED_IN;}
}

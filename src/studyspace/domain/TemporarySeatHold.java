package studyspace.domain;

import java.time.*;
import java.util.*;

public final class TemporarySeatHold {
    private final long holdId;
    private final WaitlistEntry waitlistEntry;
    private final Seat seat;
    private final LocalDateTime holdStartTime,expirationTime;
    private HoldStatus status;
    public TemporarySeatHold(long holdId,WaitlistEntry waitlistEntry,Seat seat,LocalDateTime holdStartTime,LocalDateTime expirationTime,HoldStatus status){
        this.holdId=holdId;this.waitlistEntry=Objects.requireNonNull(waitlistEntry);this.seat=Objects.requireNonNull(seat);
        this.holdStartTime=Objects.requireNonNull(holdStartTime);this.expirationTime=Objects.requireNonNull(expirationTime);this.status=Objects.requireNonNull(status);
        if(!expirationTime.isAfter(holdStartTime)||!seat.getStudyRoom().getRoomId().equals(waitlistEntry.getStudyRoom().getRoomId()))throw new IllegalArgumentException("Invalid hold");
        if(status==HoldStatus.PENDING&&waitlistEntry.getTemporaryHolds().stream().anyMatch(h->h.getStatus()==HoldStatus.PENDING))throw new IllegalArgumentException("Entry already has a pending hold");
        waitlistEntry.attach(this);seat.attach(this);
    }
    public long getHoldId(){return holdId;}
    public WaitlistEntry getWaitlistEntry(){return waitlistEntry;}
    public Seat getSeat(){return seat;}
    public LocalDateTime getHoldStartTime(){return holdStartTime;}
    public LocalDateTime getExpirationTime(){return expirationTime;}
    public HoldStatus getStatus(){return status;}
    public boolean isExpired(LocalDateTime now){return status==HoldStatus.EXPIRED||(status==HoldStatus.PENDING&&!now.isBefore(expirationTime));}
    public boolean isPending(LocalDateTime now){return status==HoldStatus.PENDING&&now.isBefore(expirationTime)&&!waitlistEntry.getTimeSlot().hasEnded(waitlistEntry.getDate(),now);}
    public void updateStatus(HoldStatus status){Objects.requireNonNull(status);if(status==HoldStatus.PENDING&&this.status!=HoldStatus.PENDING)throw new IllegalStateException("Create a new hold instead");this.status=status;}
}

package studyspace.domain;

import java.time.*;
import java.util.*;

public final class Seat {
    private final long seatId;
    private final String seatLabel;
    private final StudyRoom studyRoom;
    private boolean enabled;
    private final List<Reservation> reservations=new ArrayList<>();
    private final List<TemporarySeatHold> temporaryHolds=new ArrayList<>();
    public Seat(long seatId,String seatLabel,StudyRoom studyRoom,boolean enabled){
        this.seatId=seatId;this.seatLabel=Objects.requireNonNull(seatLabel);this.studyRoom=Objects.requireNonNull(studyRoom);this.enabled=enabled;studyRoom.attach(this);
    }
    public long getSeatId(){return seatId;}
    public String getSeatLabel(){return seatLabel;}
    public StudyRoom getStudyRoom(){return studyRoom;}
    public boolean isEnabled(){return enabled;}
    public List<Reservation> getReservations(){return List.copyOf(reservations);}
    public List<TemporarySeatHold> getTemporaryHolds(){return List.copyOf(temporaryHolds);}
    void attach(Reservation r){reservations.add(r);}
    void attach(TemporarySeatHold h){temporaryHolds.add(h);}
    // Conservative: unresolved stored states block the seat until lifecycle processing commits.
    // This is physical occupancy only; ordinary booking also needs C35/C36 and release priority.
    public boolean isAvailable(LocalDate date,TimeSlot slot,LocalDateTime now){
        return enabled && reservations.stream().noneMatch(r->r.blocksSeat()&&r.overlaps(date,slot))
            && temporaryHolds.stream().noneMatch(h->h.getStatus()==HoldStatus.PENDING&&h.getWaitlistEntry().getTimeSlot().overlaps(h.getWaitlistEntry().getDate(),date,slot));
    }
    /** Local object update only. Admin workflow must enforce C49/C57 in one transaction. */
    public void setEnabled(boolean enabled){this.enabled=enabled;}
}

package studyspace.domain;

import java.time.*;
import java.util.*;

public final class WaitlistEntry {
    private final long entryId;
    private final Student student;
    private final Waitlist waitlist;
    private final LocalDateTime registeredAt;
    private WaitlistEntryStatus status;
    private final List<TemporarySeatHold> temporaryHolds=new ArrayList<>();
    public WaitlistEntry(long entryId,Student student,Waitlist waitlist,LocalDateTime registeredAt,WaitlistEntryStatus status){
        this.entryId=entryId;this.student=Objects.requireNonNull(student);this.waitlist=Objects.requireNonNull(waitlist);
        this.registeredAt=Objects.requireNonNull(registeredAt);this.status=Objects.requireNonNull(status);student.attach(this);waitlist.addEntry(this);
    }
    public long getEntryId(){return entryId;}
    public Student getStudent(){return student;}
    public Waitlist getWaitlist(){return waitlist;}
    public StudyRoom getStudyRoom(){return waitlist.getStudyRoom();}
    public LocalDate getDate(){return waitlist.getDate();}
    public TimeSlot getTimeSlot(){return waitlist.getTimeSlot();}
    public LocalDateTime getRegisteredAt(){return registeredAt;}
    public WaitlistEntryStatus getStatus(){return status;}
    public List<TemporarySeatHold> getTemporaryHolds(){return List.copyOf(temporaryHolds);}
    void attach(TemporarySeatHold h){temporaryHolds.add(h);}
    public Optional<TemporarySeatHold> getCurrentHold(LocalDateTime now){return temporaryHolds.stream().filter(h->h.isPending(now)).findFirst();}
    // Active status is evaluated after lifecycle reconciliation; an expired offered hold is inactive.
    public boolean isActive(LocalDateTime now){return !getTimeSlot().hasEnded(getDate(),now)&&(status==WaitlistEntryStatus.WAITING||(status==WaitlistEntryStatus.HOLD_OFFERED&&getCurrentHold(now).isPresent()));}
    public void updateStatus(WaitlistEntryStatus status){this.status=Objects.requireNonNull(status);}
}

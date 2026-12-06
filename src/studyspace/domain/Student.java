package studyspace.domain;

import java.time.*;
import java.util.*;

public final class Student {
    private final String studentId, name;
    private final boolean enabled;
    private final List<Reservation> reservations=new ArrayList<>();
    private final List<WaitlistEntry> waitlistEntries=new ArrayList<>();
    public Student(String studentId,String name,boolean enabled){
        this.studentId=Objects.requireNonNull(studentId); this.name=Objects.requireNonNull(name); this.enabled=enabled;
    }
    public String getStudentId(){return studentId;}
    public String getName(){return name;}
    public boolean isEnabled(){return enabled;}
    public List<Reservation> getReservations(){return List.copyOf(reservations);}
    public List<WaitlistEntry> getWaitlistEntries(){return List.copyOf(waitlistEntries);}
    void attach(Reservation r){reservations.add(r);}
    void attach(WaitlistEntry e){waitlistEntries.add(e);}
    public int countActiveReservations(LocalDateTime now){return (int)reservations.stream().filter(r->r.isActive(now)).count();}
    public int countActiveWaitlistEntries(LocalDateTime now){return (int)waitlistEntries.stream().filter(e->e.isActive(now)).count();}
    public boolean hasReservationConflict(LocalDate date,TimeSlot slot,LocalDateTime now){return reservations.stream().anyMatch(r->r.isActive(now)&&r.overlaps(date,slot));}
    public boolean hasWaitlistConflict(LocalDate date,TimeSlot slot,LocalDateTime now){return waitlistEntries.stream().anyMatch(e->e.isActive(now)&&e.getTimeSlot().overlaps(e.getDate(),date,slot));}
}

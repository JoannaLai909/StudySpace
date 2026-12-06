package studyspace.domain;

import java.time.*;
import java.util.*;

public final class Waitlist {
    private final StudyRoom studyRoom;
    private final LocalDate date;
    private final TimeSlot timeSlot;
    private final List<WaitlistEntry> entries=new ArrayList<>();
    public Waitlist(StudyRoom studyRoom,LocalDate date,TimeSlot timeSlot){this.studyRoom=Objects.requireNonNull(studyRoom);this.date=Objects.requireNonNull(date);this.timeSlot=Objects.requireNonNull(timeSlot);}
    public StudyRoom getStudyRoom(){return studyRoom;}
    public LocalDate getDate(){return date;}
    public TimeSlot getTimeSlot(){return timeSlot;}
    public List<WaitlistEntry> getEntries(){return List.copyOf(entries);}
    public void addEntry(WaitlistEntry entry){if(entry.getWaitlist()!=this)throw new IllegalArgumentException("Different queue");if(!entries.contains(entry))entries.add(entry);}
    public List<WaitlistEntry> getWaitingEntriesInOrder(LocalDateTime now){return entries.stream().filter(e->e.getStatus()==WaitlistEntryStatus.WAITING&&e.isActive(now)).sorted(Comparator.comparing(WaitlistEntry::getRegisteredAt).thenComparingLong(WaitlistEntry::getEntryId)).toList();}
    // 0 is the internal sentinel for not waiting; UI should display no position.
    public int getPosition(WaitlistEntry entry,LocalDateTime now){return getWaitingEntriesInOrder(now).indexOf(entry)+1;}
    public Optional<WaitlistEntry> getNextEntry(LocalDateTime now){return getWaitingEntriesInOrder(now).stream().findFirst();}
    public boolean isEmpty(LocalDateTime now){return getWaitingEntriesInOrder(now).isEmpty();}
}

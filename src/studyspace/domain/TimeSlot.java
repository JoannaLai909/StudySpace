package studyspace.domain;

import java.time.*;
import java.util.*;

public final class TimeSlot {
    private final int slotNo;
    private final LocalTime startTime, endTime;
    public TimeSlot(int slotNo, LocalTime startTime, LocalTime endTime) {
        this.slotNo = slotNo;
        this.startTime = Objects.requireNonNull(startTime);
        this.endTime = Objects.requireNonNull(endTime);
        if (slotNo <= 0 || !startTime.isBefore(endTime)) throw new IllegalArgumentException("Invalid slot");
    }
    public int getSlotNo(){ return slotNo; }
    public LocalTime getStartTime(){ return startTime; }
    public LocalTime getEndTime(){ return endTime; }
    public Duration getDuration(){ return Duration.between(startTime,endTime); }
    public LocalDateTime getStartDateTime(LocalDate date){ return date.atTime(startTime); }
    public LocalDateTime getEndDateTime(LocalDate date){ return date.atTime(endTime); }
    public boolean hasStarted(LocalDate date, LocalDateTime now){ return !now.isBefore(getStartDateTime(date)); }
    public boolean hasEnded(LocalDate date, LocalDateTime now){ return !now.isBefore(getEndDateTime(date)); }
    public Duration getRemainingTime(LocalDate date, LocalDateTime now){
        Duration d=Duration.between(now,getEndDateTime(date)); return d.isNegative()?Duration.ZERO:d;
    }
    public boolean overlaps(LocalDate date, LocalDate otherDate, TimeSlot otherSlot){
        return getStartDateTime(date).isBefore(otherSlot.getEndDateTime(otherDate))
            && otherSlot.getStartDateTime(otherDate).isBefore(getEndDateTime(date));
    }
    public boolean isBookable(LocalDate date, LocalDateTime now){
        return date!=null && !date.isBefore(now.toLocalDate()) && date.isBefore(now.toLocalDate().plusDays(7)) && !hasStarted(date,now);
    }
}

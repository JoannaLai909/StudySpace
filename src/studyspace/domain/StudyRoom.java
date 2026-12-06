package studyspace.domain;

import java.time.*;
import java.util.*;

public final class StudyRoom {
    private final String roomId,name;
    private final List<Seat> seats=new ArrayList<>();
    public StudyRoom(String roomId,String name){this.roomId=Objects.requireNonNull(roomId);this.name=Objects.requireNonNull(name);}
    public String getRoomId(){return roomId;}
    public String getName(){return name;}
    public List<Seat> getSeats(){return List.copyOf(seats);}
    void attach(Seat seat){seats.add(seat);}
    public int countTotalSeats(){return seats.size();}
    public List<Seat> getAvailableSeats(LocalDate date,TimeSlot slot,LocalDateTime now){return seats.stream().filter(s->s.isAvailable(date,slot,now)).toList();}
    public int countAvailableSeats(LocalDate date,TimeSlot slot,LocalDateTime now){return getAvailableSeats(date,slot,now).size();}
    public boolean isFull(LocalDate date,TimeSlot slot,LocalDateTime now){return countAvailableSeats(date,slot,now)==0;}
}

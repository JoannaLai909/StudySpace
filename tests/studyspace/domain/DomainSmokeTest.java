package studyspace.domain;
import java.time.*;
public final class DomainSmokeTest {
    private static void ok(boolean v,String label){if(!v)throw new AssertionError(label);}
    public static void main(String[] args){
        LocalDate d=LocalDate.of(2026,12,7); LocalDateTime now=d.atTime(7,30);
        TimeSlot t=new TimeSlot(1,LocalTime.of(8,0),LocalTime.of(10,0));
        TimeSlot t2=new TimeSlot(2,LocalTime.of(10,0),LocalTime.NOON);
        ok(t.isBookable(d,now)&&!t.isBookable(d.plusDays(7),now)&&!t.isBookable(d,d.atTime(8,0)),"C35/C36");
        ok(!t.overlaps(d,d,t2)&&!t.overlaps(d,d.plusDays(1),t),"adjacent/date overlap");
        StudyRoom room=new StudyRoom("A","Room A"); Seat a=new Seat(1,"A-01",room,true),b=new Seat(2,"A-02",room,true);
        Student s=new Student("s001","Student 1",true),s2=new Student("s002","Student 2",true);
        Reservation r=new Reservation(1,s,a,t,d,now,Reservation.ordinaryDeadline(d,t),null,ReservationStatus.RESERVED);
        ok(room.countAvailableSeats(d,t,now)==1&&s.countActiveReservations(now)==1&&s.hasReservationConflict(d,t,now),"availability and count");
        ok(!r.canCheckIn(now)&&r.canCheckIn(d.atTime(8,0))&&!r.canCheckIn(d.atTime(8,15)),"check-in boundaries");
        ok(r.calculateHoldCheckInDeadline(now).equals(d.atTime(8,15))&&r.calculateHoldCheckInDeadline(d.atTime(8,20)).equals(d.atTime(8,30))&&r.calculateHoldCheckInDeadline(d.atTime(9,55)).equals(d.atTime(10,0)),"C55/C17");
        try{r.calculateHoldCheckInDeadline(d.atTime(8,0));throw new AssertionError("unresolved boundary");}catch(IllegalArgumentException expected){}
        r.checkIn(d.atTime(8,0));ok(r.isActive(d.atTime(9,0))&&!r.isActive(d.atTime(10,0)),"C38/C41");
        Student s3=new Student("s003","Student 3",true);
        // Synthetic queue fixture exercises ordering, not admission.
        Waitlist w=new Waitlist(room,d,t); WaitlistEntry e2=new WaitlistEntry(2,s3,w,now,WaitlistEntryStatus.WAITING),e1=new WaitlistEntry(1,s2,w,now,WaitlistEntryStatus.WAITING);
        ok(w.getPosition(e1,now)==1&&w.getNextEntry(now).orElseThrow()==e1&&s2.countActiveWaitlistEntries(now)==1,"C32");
        TemporarySeatHold h1=new TemporarySeatHold(1,e1,b,now,now.plusMinutes(15),HoldStatus.PENDING);e1.updateStatus(WaitlistEntryStatus.HOLD_OFFERED);
        ok(!b.isAvailable(d,t,now)&&h1.isPending(now)&&!h1.isPending(now.plusMinutes(15)),"C45");
        ok(!b.isAvailable(d,t,now.plusMinutes(15)),"unreconciled hold remains blocked");
        h1.updateStatus(HoldStatus.CANCELLED);e1.updateStatus(WaitlistEntryStatus.WAITING);
        ok(w.getPosition(e1,now)==1,"C57 original priority");
        TemporarySeatHold h2=new TemporarySeatHold(2,e1,b,now,now.plusMinutes(15),HoldStatus.PENDING);e1.updateStatus(WaitlistEntryStatus.HOLD_OFFERED);
        Notification n=new Notification(1,s2,"Offer","Seat held",now,h2);
        ok(e1.getTemporaryHolds().size()==2&&n.isActionable(now)&&!n.isActionable(now.plusMinutes(15)),"history/notification");
        ok(!new Notification(2,s2,"Notice","No hold",now,null).isActionable(now),"optional hold");
        System.out.println("PASS: domain time rules, check-in, availability, queue ordering, hold history, notifications");
    }
}

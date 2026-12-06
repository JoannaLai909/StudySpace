package studyspace.controller;
import studyspace.ui.port.WaitlistService;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Join Waitlist, notification display and cancellation; allocation/accept delegated to member D. */
public final class WaitlistController implements WaitlistService {
    private final BackendContext x;
    public WaitlistController(BackendContext context){x=Objects.requireNonNull(context);}
    @Override public LocalDateTime now(){return x.now();}
    @Override public List<StudyRoomView> getStudyRooms(){try{return x.run((c,t)->x.catalog.rooms(c).stream().map(r->new StudyRoomView(r.id(),r.name(),r.seatCount())).toList());}catch(SQLException ex){throw new IllegalStateException("Room query failed",ex);}}
    @Override public List<TimeSlotView> getTimeSlots(){try{return x.run((c,t)->x.catalog.slots(c).stream().map(BackendContext::slotView).toList());}catch(SQLException ex){throw new IllegalStateException("Slot query failed",ex);}}
    @Override public int getAvailableSeatCount(String roomId,LocalDate date,int slotNo){
        if(date==null)return 0;
        try{return x.run((c,t)->{
            var s=x.catalog.slot(c,slotNo).orElse(null);if(s==null||!BackendContext.bookable(date,s,t))return 0;
            return (int)x.catalog.seats(c,roomId,date,slotNo).stream().filter(seat->seat.free()).count();
        });}catch(SQLException ex){throw new IllegalStateException("Availability query failed",ex);}
    }
    @Override public ActionResult registerWaitlist(String studentId,String roomId,LocalDate date,int slotNo){
        try{return x.run((c,t)->{
            if(!x.accounts.enabledStudent(c,studentId))return ActionResult.fail("學生帳號無效或已停用");
            var s=x.catalog.slot(c,slotNo).orElse(null);
            if(s==null||!x.catalog.roomExists(c,roomId)||!BackendContext.bookable(date,s,t))return ActionResult.fail("自習室或時段不符合登記條件（C35/C36）");
            if(x.entries.countActive(c,studentId)>=3)return ActionResult.fail("已達有效候補上限（C52）");
            if(!x.entries.activeAt(c,studentId,date,slotNo).isEmpty())return ActionResult.fail("已有重疊候補（C20）");
            if(x.reservations.hasActiveAt(c,studentId,date,slotNo))return ActionResult.fail("已有重疊預約（C27）");
            if(x.catalog.seats(c,roomId,date,slotNo).stream().anyMatch(seat->seat.free()))return ActionResult.fail("仍有座位，請直接預約（C39）");
            long id=x.entries.insert(c,studentId,roomId,date,slotNo,t);
            var e=x.entries.findOwned(c,studentId,id).orElseThrow();
            return ActionResult.ok("候補登記成功！目前順位：第 "+x.entries.position(c,e)+" 位。");
        });}catch(SQLException ex){return ActionResult.fail("候補登記未完成，資料庫交易已取消。");}
    }
    @Override public List<WaitlistEntryView> getMyWaitlistEntries(String studentId){
        try{return x.run((c,t)->{
            if(!x.accounts.enabledStudent(c,studentId))return List.of();
            List<WaitlistEntryView> out=new ArrayList<>();
            for(var e:x.entries.findByStudent(c,studentId)){
                var s=x.catalog.slot(c,e.slotNo()).orElseThrow();
                out.add(new WaitlistEntryView(e.id(),e.roomName(),e.date(),BackendContext.slotView(s),e.registeredAt(),"WAITING".equals(e.status())?x.entries.position(c,e):null,BackendContext.entryLabel(e.status()),BackendContext.activeEntry(e.status())));
            }return out;
        });}catch(SQLException ex){throw new IllegalStateException("Waitlist query failed",ex);}
    }
    @Override public ActionResult cancelWaitlist(String studentId,long entryId){
        try{return x.run((c,t)->{
            if(!x.accounts.enabledStudent(c,studentId))return ActionResult.fail("學生帳號無效或已停用");
            var e=x.entries.findOwned(c,studentId,entryId).orElse(null);
            if(e==null||!BackendContext.activeEntry(e.status()))return ActionResult.fail("找不到可取消的候補");
            var seats=x.holds.cancelPendingForEntry(c,e.id());
            if(!x.entries.cancel(c,e.id()))throw new SQLException("Waitlist state changed");
            for(long sid:seats)x.lifecycle.releaseSeat(c,sid,e.date(),e.slotNo(),t);
            return ActionResult.ok("已取消候補。");
        });}catch(SQLException ex){return ActionResult.fail("取消候補未完成，資料庫交易已取消。");}
    }
    @Override public List<NotificationView> getNotifications(String studentId){
        try{return x.run((c,t)->{
            if(!x.accounts.enabledStudent(c,studentId))return List.of();
            return x.notifications.findByStudent(c,studentId).stream().map(n->new NotificationView(n.id(),n.createdAt(),n.title(),n.message(),n.holdId(),n.entryId(),n.seatLabel(),n.expires(),n.pending()&&n.expires()!=null&&t.isBefore(n.expires()))).toList();
        });}catch(SQLException ex){throw new IllegalStateException("Notification query failed",ex);}
    }
    @Override public ActionResult acceptWaitlistOffer(String studentId,long holdId){
        try{return x.run((c,t)->{
            if(!x.accounts.enabledStudent(c,studentId))return ActionResult.fail("學生帳號無效或已停用");
            return x.lifecycle.acceptWaitlistOffer(c,studentId,holdId,t);
        });}catch(SQLException ex){return ActionResult.fail("候補確認未完成，資料庫交易已取消。");}
    }
}

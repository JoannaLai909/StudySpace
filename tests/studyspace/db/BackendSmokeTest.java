package studyspace.db;

import studyspace.controller.*;
import studyspace.dao.ReservationDao;
import studyspace.db.Database;
import studyspace.db.TestAccounts;
import studyspace.db.Transactions;
import studyspace.ui.port.WaitlistService.ActionResult;
import java.nio.file.*;
import java.time.*;
import java.sql.*;
import java.util.Arrays;

/** Fixed-clock smoke tests. Lifecycle double is TEST ONLY, never use it for a live UI. */
public final class BackendSmokeTest {
    private static final Clock CLOCK=Clock.fixed(Instant.parse("2026-12-05T00:00:00Z"),ZoneId.of("Asia/Taipei"));
    private static final LocalDate DATE=LocalDate.of(2026,12,6);
    private static class TestLifecycle implements Lifecycle {
        boolean failRelease=false;
        @Override public void processExpired(Connection c,LocalDateTime now) { /* all fixtures are in the future */ }
        @Override public void releaseSeat(Connection c,long seat,LocalDate date,int slot,LocalDateTime now)throws SQLException {
            if(failRelease)throw new SQLException("Intentional rollback test");
            // Never allocate in this test double. Only use with a queue that has no remaining candidate.
        }
        @Override public ActionResult acceptWaitlistOffer(Connection c,String id,long hold,LocalDateTime now){throw new UnsupportedOperationException("Member D is not part of this test");}
    }
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("studyspace-backend-");Path path=dir.resolve("test.db");
        try {
            Database db=new Database(path);db.initialize();TestAccounts.seed(db);
            TestLifecycle life=new TestLifecycle();BackendContext x=new BackendContext(db,life,CLOCK);
            AuthenticationController auth=new AuthenticationController(db,life,CLOCK);
            ReservationController r=new ReservationController(x);WaitlistController w=new WaitlistController(x);
            char[] good="test123".toCharArray(),bad="wrong".toCharArray();
            try {
                check(auth.login("s001",good).success(),"student login");
                check(!auth.login("s001",bad).success(),"wrong password");
                check(!auth.login("s003",good).success(),"disabled account");
            }finally{Arrays.fill(good,'\0');Arrays.fill(bad,'\0');}
            check(w.getStudyRooms().size()==3 && w.getTimeSlots().size()==7,"catalog");
            check(r.searchSeats("A",DATE,1).stream().filter(s->s.available()).count()==10,"available seats");
            check(!w.registerWaitlist("s001","A",DATE,1).success(),"C39: no waitlist if seats available");
            check(!r.makeReservation("s001","A",DATE.plusDays(7),1,"A-01").success(),"C36: out of window");
            check(!r.makeReservation("s001","A",DATE,1,"NOT-A-SEAT").success(),"invalid seat");
            check(r.makeReservation("s001","A",DATE,1,"A-01").success(),"create reservation");
            check(!r.makeReservation("s002","A",DATE,1,"A-01").success(),"same seat blocked");
            check(!r.makeReservation("s001","B",DATE,1,"B-01").success(),"overlapping reservation blocked");
            check(r.makeReservation("s001","A",DATE,2,"A-01").success(),"second reservation");
            check(r.makeReservation("s001","A",DATE,3,"A-01").success(),"third reservation");
            check(!r.makeReservation("s001","A",DATE,4,"A-01").success(),"fourth reservation blocked");
            var first=r.getMyReservations("s001").get(0);
            check(first.checkInDeadline().equals(DATE.atTime(8,15)),"C15 deadline");
            life.failRelease=true;check(!r.cancelReservation("s001",first.reservationId()).success(),"rollback on release failure");
            check(r.getMyReservations("s001").get(0).cancellable(),"rollback restored active reservation");
            life.failRelease=false;check(r.cancelReservation("s001",first.reservationId()).success(),"cancel reservation");
            check(!r.getMyReservations("s001").get(0).cancellable(),"history retained");
            check(r.makeReservation("s002","A",DATE,1,"A-01").success(),"rebook released seat");
            // Full-room fixture: create nine additional fake students (not login accounts for actual users).
            Transactions.write(db,c->{
                try(PreparedStatement p=c.prepareStatement("INSERT INTO accounts(user_id,account,display_name,role,password_hash,password_salt,password_iterations,enabled) SELECT ?,?,?,'STUDENT',password_hash,password_salt,password_iterations,1 FROM accounts WHERE user_id='s002'")){
                    for(int i=2;i<=10;i++){String id="test-occupant-"+i;p.setString(1,id);p.setString(2,id);p.setString(3,id);p.executeUpdate();}
                }return null;
            });
            for(int i=2;i<=10;i++)check(r.makeReservation("test-occupant-"+i,"A",DATE,1,String.format(java.util.Locale.ROOT,"A-%02d",i)).success(),"fill seat "+i);
            check(w.getAvailableSeatCount("A",DATE,1)==0,"room full");
            check(w.registerWaitlist("s001","A",DATE,1).success(),"join waitlist");
            check(w.getMyWaitlistEntries("s001").get(0).position()==1,"queue position");
            check(r.hasActiveWaitlistAt("s001",DATE,1),"C43 pre-confirm reminder query");
            check(r.makeReservation("s001","B",DATE,1,"B-01").success(),"ordinary reservation with same-time waitlist");
            check(!r.hasActiveWaitlistAt("s001",DATE,1),"C43 auto-cancel");
            check(w.getMyWaitlistEntries("s001").get(0).statusText().equals("已取消"),"C44 history retained");
            db.initialize();
            ReservationController reopened=new ReservationController(new BackendContext(new Database(path),life,CLOCK));
            check(reopened.getMyReservations("s001").size()==4,"restart persistence");
            System.out.println("PASS: login, catalog, booking limits, seat conflicts, cancellation rollback, waitlist and C43, persistence");
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(dir);}
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}

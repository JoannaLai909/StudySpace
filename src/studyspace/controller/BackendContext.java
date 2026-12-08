package studyspace.controller;
import studyspace.dao.*;
import studyspace.db.*;
import studyspace.domain.TimeSlot;

import java.sql.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import studyspace.ui.port.WaitlistService.TimeSlotView;

/** Shared transaction, clock and DAO context; not a formal UML class prescription. */
public final class BackendContext {
    final Database db;
    final Lifecycle lifecycle;
    final Clock clock;
    final AccountDao accounts=new AccountDao();
    final CatalogDao catalog=new CatalogDao();
    final ReservationDao reservations=new ReservationDao();
    final WaitlistEntryDao entries=new WaitlistEntryDao();
    final TemporarySeatHoldDao holds=new TemporarySeatHoldDao();
    final NotificationDao notifications=new NotificationDao();
    public BackendContext(Database db,Lifecycle lifecycle,Clock clock){this.db=Objects.requireNonNull(db);this.lifecycle=Objects.requireNonNull(lifecycle);this.clock=Objects.requireNonNull(clock);}
    public LocalDateTime now(){return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);}
    @FunctionalInterface interface Operation<T>{T run(Connection c,LocalDateTime now)throws SQLException;}
    <T>T run(Operation<T> op)throws SQLException {return Transactions.write(db,c->{LocalDateTime t=now();lifecycle.processExpired(c,t);return op.run(c,t);});}
    static boolean bookable(LocalDate date, CatalogDao.SlotRow slot, LocalDateTime now) {return domainSlot(slot).isBookable(date, now);}
    static TimeSlot domainSlot(CatalogDao.SlotRow s) {return new TimeSlot(s.no(), s.start(), s.end());}
    static TimeSlotView slotView(CatalogDao.SlotRow s){return new TimeSlotView(s.no(),s.start(),s.end());}
    private static final java.time.format.DateTimeFormatter DISPLAY_MIN=java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm",java.util.Locale.ROOT);
    private static final java.time.format.DateTimeFormatter DISPLAY_SEC=java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT);
    /** Human-readable time for messages shown to users; seconds are kept only when non-zero (C46). */
    static String display(LocalDateTime t){return t==null?"":t.format(t.getSecond()==0?DISPLAY_MIN:DISPLAY_SEC);}
    static String roomName(Connection c,CatalogDao catalog,String roomId)throws SQLException{return catalog.rooms(c).stream().filter(r->r.id().equals(roomId)).map(CatalogDao.RoomRow::name).findFirst().orElse(roomId);}
    static boolean activeEntry(String status){return "WAITING".equals(status)||"HOLD_OFFERED".equals(status);}
    static String reservationLabel(String status){return switch(status){case "RESERVED"->"有效預約";case "CHECKED_IN"->"已報到";case "CANCELLED"->"已取消";case "NO_SHOW"->"逾時未報到";case "COMPLETED"->"已結束";default->"已失效";};}
    static String entryLabel(String status){return switch(status){case "WAITING"->"候補等待中";case "HOLD_OFFERED"->"已保留座位，待確認";case "CONFIRMED"->"已確認，轉為預約";case "HOLD_EXPIRED"->"保留逾時";case "CANCELLED"->"已取消";case "INELIGIBLE"->"資格不符，候補失效";default->"時段結束，候補失效";};}
}

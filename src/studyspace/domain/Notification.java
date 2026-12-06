package studyspace.domain;

import java.time.*;
import java.util.*;

public final class Notification {
    private final long notificationId;
    private final Student recipient;
    private final String title,message;
    private final LocalDateTime createdAt;
    private final TemporarySeatHold temporaryHold;
    public Notification(long notificationId,Student recipient,String title,String message,LocalDateTime createdAt,TemporarySeatHold temporaryHold){
        this.notificationId=notificationId;this.recipient=Objects.requireNonNull(recipient);this.title=Objects.requireNonNull(title);this.message=Objects.requireNonNull(message);this.createdAt=Objects.requireNonNull(createdAt);this.temporaryHold=temporaryHold;
        if(temporaryHold!=null&&!recipient.getStudentId().equals(temporaryHold.getWaitlistEntry().getStudent().getStudentId()))throw new IllegalArgumentException("Wrong recipient");
    }
    public long getNotificationId(){return notificationId;}
    public Student getRecipient(){return recipient;}
    public String getTitle(){return title;}
    public String getMessage(){return message;}
    public LocalDateTime getCreatedAt(){return createdAt;}
    public TemporarySeatHold getTemporaryHold(){return temporaryHold;}
    public boolean hasTemporaryHold(){return temporaryHold!=null;}
    public boolean isActionable(LocalDateTime now){return recipient.isEnabled()&&hasTemporaryHold()&&temporaryHold.isPending(now);}
}

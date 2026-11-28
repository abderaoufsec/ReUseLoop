package com.reuseloop.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import com.reuseloop.dao.JdbcNotificationDao;
import com.reuseloop.dao.NotificationDao;
import com.reuseloop.model.Notification;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;

/** Access rules for a user's notification inbox. */
public final class NotificationService {
    private final NotificationDao dao; private final Clock clock;
    public NotificationService(NotificationDao dao, Clock clock){this.dao=Objects.requireNonNull(dao);this.clock=Objects.requireNonNull(clock);}
    public static NotificationService createDefault(){return new NotificationService(new JdbcNotificationDao(Database.getDataSource()),Clock.systemUTC());}
    public List<Notification> list(User user){return dao.findByUser(user.id(),100);}
    public long unreadCount(User user){return dao.countUnread(user.id());}
    public boolean markRead(long id,User user){if(id<=0)throw new ValidationException("id","Invalid notification.");return dao.markRead(id,user.id(),clock.instant());}
}

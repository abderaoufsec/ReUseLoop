package com.reuseloop.service;

import java.time.Clock;
import java.util.List;

import com.reuseloop.dao.JdbcNotificationDao;
import com.reuseloop.dao.NotificationDao;
import com.reuseloop.model.Notification;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;

/**
 * Reads and updates the notification inbox of one user.
 */
public class NotificationService {

    private static final int INBOX_LIMIT = 100;

    private final NotificationDao notificationDao;
    private final Clock clock;

    public NotificationService(NotificationDao notificationDao, Clock clock) {
        this.notificationDao = notificationDao;
        this.clock = clock;
    }

    public static NotificationService createDefault() {
        return new NotificationService(
                new JdbcNotificationDao(Database.getDataSource()),
                Clock.systemUTC());
    }

    public List<Notification> list(User user) {
        return notificationDao.findByUser(user.id(), INBOX_LIMIT);
    }

    public long unreadCount(User user) {
        return notificationDao.countUnread(user.id());
    }

    /** Marks one of the user's notifications as read. */
    public boolean markRead(long notificationId, User user) {
        if (notificationId <= 0) {
            throw new ValidationException("id", "Invalid notification.");
        }
        return notificationDao.markRead(notificationId, user.id(), clock.instant());
    }
}

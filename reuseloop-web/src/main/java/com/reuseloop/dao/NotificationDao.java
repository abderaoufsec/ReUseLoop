package com.reuseloop.dao;

import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import com.reuseloop.model.Notification;

/** Persistence boundary for a user's notification inbox. */
public interface NotificationDao {
    Notification insert(Connection connection, long userId, Long itemId, Long reservationId,
            String type, String title, String body, Instant createdAt) throws java.sql.SQLException;
    List<Notification> findByUser(long userId, int limit);
    long countUnread(long userId);
    boolean markRead(long id, long userId, Instant readAt);
}

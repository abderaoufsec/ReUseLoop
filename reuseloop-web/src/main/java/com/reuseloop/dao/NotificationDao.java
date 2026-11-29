package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import com.reuseloop.model.Notification;

/**
 * Database operations for the notification inbox.
 */
public interface NotificationDao {

    Notification insert(Connection connection, long userId, Long itemId,
            Long reservationId, String type, String title, String body,
            Instant createdAt) throws SQLException;

    List<Notification> findByUser(long userId, int limit);

    long countUnread(long userId);

    boolean markRead(long notificationId, long userId, Instant readAt);
}

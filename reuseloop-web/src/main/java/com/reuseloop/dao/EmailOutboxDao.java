package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

import com.reuseloop.model.EmailOutboxMessage;

/**
 * Transactional outbox for Brevo email notifications.
 */
public interface EmailOutboxDao {

    /**
     * Queues delivery in the same transaction as the in-app notification.
     */
    void enqueue(Connection connection, long notificationId, Instant createdAt)
            throws SQLException;

    /**
     * Atomically leases the next due message and increments its attempt count.
     */
    Optional<EmailOutboxMessage> claimNext(Instant now, Instant lockedUntil);

    void markSent(long id, Instant sentAt);

    /**
     * Records a failure. A null deadAt means the message may be retried later.
     */
    void markFailed(long id, String error, Instant nextAttemptAt, Instant deadAt);
}

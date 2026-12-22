package com.reuseloop.model;

/**
 * A claimed transactional email ready to be delivered outside the database
 * transaction that created its related in-app notification.
 */
public record EmailOutboxMessage(
        long id,
        int attemptCount,
        String recipientEmail,
        String recipientName,
        String subject,
        String body) {
}

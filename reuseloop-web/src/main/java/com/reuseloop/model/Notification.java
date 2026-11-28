package com.reuseloop.model;

import java.time.Instant;
import java.util.Objects;

/** A user-facing domain event kept in the application's notification inbox. */
public record Notification(long id, long userId, Long itemId, Long reservationId,
        String type, String title, String body, Instant readAt, Instant createdAt) {
    public Notification {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(body, "body");
    }
    public long getId() { return id; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public boolean isUnread() { return readAt == null; }
}

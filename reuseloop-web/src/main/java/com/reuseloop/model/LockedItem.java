package com.reuseloop.model;

import java.time.Instant;

/**
 * Minimal item snapshot read with {@code SELECT ... FOR UPDATE} while a
 * borrowing transaction is in progress.
 */
public record LockedItem(
        long id,
        long ownerId,
        String title,
        String status,
        Instant availableFrom,
        String ownerDepartment) {

    public long getId() {
        return id;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public String getTitle() {
        return title;
    }

    public String getStatus() {
        return status;
    }

    public Instant getAvailableFrom() {
        return availableFrom;
    }

    public String getOwnerDepartment() {
        return ownerDepartment;
    }
}

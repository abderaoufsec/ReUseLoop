package com.reuseloop.model;

import java.time.Instant;

/**
 * The few item fields needed while a reservation transaction holds the row
 * lock.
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

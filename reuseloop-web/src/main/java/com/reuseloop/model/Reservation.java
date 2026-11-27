package com.reuseloop.model;

import java.time.Instant;
import java.util.Objects;

/**
 * An active or historical hold on a resource.
 *
 * <p>{@code itemTitle}, {@code ownerId} and {@code claimantName} are read-side
 * enrichments populated by joined queries.</p>
 */
public record Reservation(
        long id,
        long itemId,
        long userId,
        Long claimId,
        ReservationStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt,
        String itemTitle,
        Long ownerId,
        String claimantName,
        String pickupCodeHash,
        Instant pickupCodeExpiresAt,
        int pickupCodeAttempts,
        Instant pickupConfirmedAt) {

    public Reservation {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    // Explicit getters keep JSP/EL access straightforward.

    public long getId() {
        return id;
    }

    public long getItemId() {
        return itemId;
    }

    public long getUserId() {
        return userId;
    }

    public Long getClaimId() {
        return claimId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public String getStatusValue() {
        return status.databaseValue();
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getItemTitle() {
        return itemTitle;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getClaimantName() {
        return claimantName;
    }

    public String getPickupCodeHash() {
        return pickupCodeHash;
    }

    public Instant getPickupCodeExpiresAt() {
        return pickupCodeExpiresAt;
    }

    public int getPickupCodeAttempts() {
        return pickupCodeAttempts;
    }

    public Instant getPickupConfirmedAt() {
        return pickupConfirmedAt;
    }

    public boolean isPickupCodeSet() {
        return pickupCodeHash != null;
    }

    public boolean isActive() {
        return status == ReservationStatus.ACTIVE;
    }

    public boolean isFulfilled() {
        return status == ReservationStatus.FULFILLED;
    }

    public boolean isCancelled() {
        return status == ReservationStatus.CANCELLED;
    }

    public boolean isExpired() {
        return status == ReservationStatus.EXPIRED;
    }
}

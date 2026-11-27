package com.reuseloop.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Immutable record of a completed pickup or handover.
 *
 * <p>{@code itemTitle}, {@code ownerName} and {@code recipientName} are
 * read-side enrichments populated by joined queries.</p>
 */
public record ExchangeHistory(
        long id,
        long itemId,
        long reservationId,
        long ownerId,
        long recipientId,
        String exchangeType,
        boolean pickupCodeVerified,
        String notes,
        Instant exchangedAt,
        Instant createdAt,
        String itemTitle,
        String ownerName,
        String recipientName) {

    public ExchangeHistory {
        Objects.requireNonNull(exchangeType, "exchangeType");
        Objects.requireNonNull(exchangedAt, "exchangedAt");
    }

    // Explicit getters keep JSP/EL access straightforward.

    public long getId() {
        return id;
    }

    public long getItemId() {
        return itemId;
    }

    public long getReservationId() {
        return reservationId;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public long getRecipientId() {
        return recipientId;
    }

    public String getExchangeType() {
        return exchangeType;
    }

    public boolean isPickupCodeVerified() {
        return pickupCodeVerified;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getExchangedAt() {
        return exchangedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getItemTitle() {
        return itemTitle;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public boolean isPickup() {
        return "pickup".equals(exchangeType);
    }
}

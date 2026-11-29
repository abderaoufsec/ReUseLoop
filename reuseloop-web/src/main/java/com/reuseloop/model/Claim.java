package com.reuseloop.model;

import java.time.Instant;

/**
 * A request for a resource. Pending claims form the first-come,
 * first-served waiting list.
 */
public record Claim(
        long id,
        long itemId,
        long claimantId,
        ClaimStatus status,
        String message,
        Instant decidedAt,
        Long decidedById,
        Instant createdAt,
        Instant updatedAt,
        String itemTitle,
        String claimantName) {

    public Claim {
    }

    // Explicit getters keep JSP/EL access straightforward.

    public long getId() {
        return id;
    }

    public long getItemId() {
        return itemId;
    }

    public long getClaimantId() {
        return claimantId;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public String getStatusValue() {
        return status.databaseValue();
    }

    public String getMessage() {
        return message;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Long getDecidedById() {
        return decidedById;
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

    public String getClaimantName() {
        return claimantName;
    }

    public boolean isPending() {
        return status == ClaimStatus.PENDING;
    }

    public boolean isApproved() {
        return status == ClaimStatus.APPROVED;
    }

    public boolean isRejected() {
        return status == ClaimStatus.REJECTED;
    }

    public boolean isCancelled() {
        return status == ClaimStatus.CANCELLED;
    }

    public boolean isExpired() {
        return status == ClaimStatus.EXPIRED;
    }

    public boolean isFulfilled() {
        return status == ClaimStatus.FULFILLED;
    }
}

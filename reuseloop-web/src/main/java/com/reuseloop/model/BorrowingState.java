package com.reuseloop.model;

/**
 * Read-only borrowing summary for a resource detail page.
 */
public record BorrowingState(
        Reservation activeReservation,
        Reservation myReservation,
        Claim myPendingClaim,
        long pendingCount,
        int queuePosition) {

    public Reservation getActiveReservation() {
        return activeReservation;
    }

    public Reservation getMyReservation() {
        return myReservation;
    }

    public Claim getMyPendingClaim() {
        return myPendingClaim;
    }

    public long getPendingCount() {
        return pendingCount;
    }

    public int getQueuePosition() {
        return queuePosition;
    }

    public boolean isAvailable() {
        return activeReservation == null;
    }
}

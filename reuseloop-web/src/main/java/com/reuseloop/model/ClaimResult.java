package com.reuseloop.model;

/**
 * Outcome of a claim request: either an immediate reservation or a pending
 * waiting-list claim.
 */
public record ClaimResult(Claim claim, Reservation reservation) {

    public Claim getClaim() {
        return claim;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public boolean isReserved() {
        return reservation != null;
    }

    public boolean isWaiting() {
        return reservation == null;
    }
}

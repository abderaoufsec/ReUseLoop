package com.reuseloop.model;

/**
 * Outcome of a claim request: either an immediate reservation or a pending
 * waiting-list claim.
 *
 * <p>{@code pickupCode} is the plaintext one-time code, returned only once
 * when a reservation is created. It is stored in the database only as a
 * hash.</p>
 */
public record ClaimResult(Claim claim, Reservation reservation, String pickupCode) {

    public Claim getClaim() {
        return claim;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public String getPickupCode() {
        return pickupCode;
    }

    public boolean isReserved() {
        return reservation != null;
    }

    public boolean isWaiting() {
        return reservation == null;
    }
}

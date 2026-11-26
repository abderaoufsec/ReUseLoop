package com.reuseloop.model;

/**
 * Lifecycle states for a reservation (active hold).
 */
public enum ReservationStatus {
    ACTIVE("active"),
    FULFILLED("fulfilled"),
    CANCELLED("cancelled"),
    EXPIRED("expired");

    private final String databaseValue;

    ReservationStatus(String databaseValue) {
        this.databaseValue = databaseValue;
    }

    public String databaseValue() {
        return databaseValue;
    }

    public static ReservationStatus fromDatabase(String value) {
        for (ReservationStatus status : values()) {
            if (status.databaseValue.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown reservation status: " + value);
    }

    @Override
    public String toString() {
        return databaseValue;
    }
}

package com.reuseloop.model;

/**
 * Lifecycle states for a claim (waiting-list request).
 */
public enum ClaimStatus {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    CANCELLED("cancelled"),
    EXPIRED("expired"),
    FULFILLED("fulfilled");

    private final String databaseValue;

    ClaimStatus(String databaseValue) {
        this.databaseValue = databaseValue;
    }

    public String databaseValue() {
        return databaseValue;
    }

    public static ClaimStatus fromDatabase(String value) {
        for (ClaimStatus status : values()) {
            if (status.databaseValue.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown claim status: " + value);
    }

    @Override
    public String toString() {
        return databaseValue;
    }
}

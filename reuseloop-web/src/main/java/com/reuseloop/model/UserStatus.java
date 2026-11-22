package com.reuseloop.model;

/**
 * Account status values stored in {@code users.status}.
 */
public enum UserStatus {

    ACTIVE("active"),
    SUSPENDED("suspended"),
    DELETED("deleted");

    private final String databaseValue;

    UserStatus(String databaseValue) {
        this.databaseValue = databaseValue;
    }

    public String getDatabaseValue() {
        return databaseValue;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public static UserStatus fromDatabase(String value) {
        if (value != null) {
            for (UserStatus status : values()) {
                if (status.databaseValue.equals(value)) {
                    return status;
                }
            }
        }
        throw new IllegalArgumentException("Unknown user status: " + value);
    }
}

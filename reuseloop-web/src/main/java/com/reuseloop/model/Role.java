package com.reuseloop.model;

/**
 * Application roles. The database stores lower-case values, while the Java
 * enum uses upper-case constants for type safety.
 *
 * <p>The role is always read from the database. It is never accepted from a
 * registration form or any other browser-supplied value.</p>
 */
public enum Role {

    STUDENT("student", "Student"),
    STAFF("department_staff", "Department staff"),
    ADMIN("admin", "Administrator");

    private final String databaseValue;
    private final String label;

    Role(String databaseValue, String label) {
        this.databaseValue = databaseValue;
        this.label = label;
    }

    public String getDatabaseValue() {
        return databaseValue;
    }

    public String getLabel() {
        return label;
    }

    public static Role fromDatabase(String value) {
        if (value != null) {
            for (Role role : values()) {
                if (role.databaseValue.equals(value)) {
                    return role;
                }
            }
        }
        throw new IllegalArgumentException("Unknown role: " + value);
    }
}

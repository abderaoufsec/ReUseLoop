package com.reuseloop.model;

/**
 * The three account roles. The role always comes from the database, never
 * from a form.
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

package com.reuseloop.model;

import java.time.Instant;

/**
 * The logged-in user. This object is stored in the session and contains no
 * password hash.
 */
public record User(
        long id,
        String email,
        String fullName,
        Role role,
        UserStatus status,
        String department,
        Instant createdAt) {

    public User {
    }

    // Explicit getters keep JSP/EL access straightforward while preserving
    // the immutable record model.

    public long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public String getDepartment() {
        return department;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isStaff() {
        return role == Role.STAFF;
    }

    public boolean isStaffOrAdmin() {
        return role == Role.STAFF || role == Role.ADMIN;
    }
}

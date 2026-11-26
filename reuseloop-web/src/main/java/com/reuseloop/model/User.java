package com.reuseloop.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Safe, password-free representation of a registered user.
 *
 * <p>Only this object is placed in the HTTP session. Password hashes never
 * leave the DAO/service boundary.</p>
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
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(status, "status");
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

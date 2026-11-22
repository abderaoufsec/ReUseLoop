package com.reuseloop.model;

import java.util.Objects;

/**
 * Internal authentication result: the safe user plus the stored password
 * hash. It never leaves the service layer and masks the hash in
 * {@link #toString()}.
 */
public record UserCredentials(User user, String passwordHash) {

    public UserCredentials {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(passwordHash, "passwordHash");
    }

    @Override
    public String toString() {
        return "UserCredentials[user=" + user.id() + ", passwordHash=***]";
    }
}

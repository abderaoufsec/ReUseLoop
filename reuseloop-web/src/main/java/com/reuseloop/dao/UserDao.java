package com.reuseloop.dao;

import java.util.Optional;
import java.util.List;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;

/**
 * Persistence boundary for user accounts.
 */
public interface UserDao {

    /**
     * Looks up credentials by normalized (lower-case) e-mail.
     */
    Optional<UserCredentials> findCredentialsByEmail(String email);

    Optional<User> findById(long id);

    /**
     * Inserts a new account. The role is chosen by trusted server code only.
     *
     * @throws DuplicateEmailException if the e-mail already exists
     */
    User insert(String email, String passwordHash, String fullName, Role role);

    default List<User> findPage(String query, int offset, int limit) {
        throw new UnsupportedOperationException("User listing is not available.");
    }

    default long count(String query) {
        throw new UnsupportedOperationException("User counting is not available.");
    }

    default boolean updateRole(long id, Role role) {
        throw new UnsupportedOperationException("User update is not available.");
    }

    default boolean updateStatus(long id, com.reuseloop.model.UserStatus status) {
        throw new UnsupportedOperationException("User update is not available.");
    }
}

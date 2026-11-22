package com.reuseloop.dao;

import java.util.Optional;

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
}

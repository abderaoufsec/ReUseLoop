package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.DuplicateEmailException;
import com.reuseloop.dao.UserDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.PasswordHasher;

class AuthServiceTest {

    private static final String PASSWORD = "StudentPass123";
    private static final PasswordHasher HASHER = new PasswordHasher(10_000);

    private final FakeUserDao userDao = new FakeUserDao();
    private final AuthService service = new AuthService(userDao, HASHER);

    @Test
    void registrationAlwaysCreatesAStudentWithAPasswordHash() {
        User user = service.register(
                "  Ada Student  ",
                "  ADA@Example.EDU ",
                PASSWORD,
                PASSWORD);

        assertEquals(Role.STUDENT, user.role());
        assertEquals(Role.STUDENT, userDao.lastRole,
                "Registration must not accept a role from the request");
        assertEquals("ada@example.edu", user.email());
        assertEquals("Ada Student", user.fullName());

        String storedHash = userDao.lastHash;
        assertNotEquals(PASSWORD, storedHash);
        assertTrue(storedHash.startsWith("pbkdf2-sha256$"));
        assertTrue(HASHER.verify(PASSWORD, storedHash));
    }

    @Test
    void registrationRejectsMissingAndInvalidFields() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.register("", "not-an-email", "short", "different"));

        Map<String, String> errors = exception.getErrors();
        assertTrue(errors.containsKey("fullName"));
        assertTrue(errors.containsKey("email"));
        assertTrue(errors.containsKey("password"));
        assertTrue(errors.containsKey("confirmPassword"));
    }

    @Test
    void registrationRejectsPasswordWithoutLetterOrDigit() {
        ValidationException lettersOnly = assertThrows(
                ValidationException.class,
                () -> service.register(
                        "Ada Student", "ada@example.edu",
                        "onlyletters", "onlyletters"));
        assertTrue(lettersOnly.getErrors().containsKey("password"));

        ValidationException digitsOnly = assertThrows(
                ValidationException.class,
                () -> service.register(
                        "Ada Student", "ada@example.edu",
                        "1234567890", "1234567890"));
        assertTrue(digitsOnly.getErrors().containsKey("password"));
    }

    @Test
    void registrationRejectsDuplicateEmail() {
        service.register("Ada Student", "ada@example.edu", PASSWORD, PASSWORD);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.register(
                        "Another Ada", "ADA@example.edu", PASSWORD, PASSWORD));

        assertTrue(exception.getErrors().containsKey("email"));
    }

    @Test
    void loginAcceptsCorrectCredentialsAndNormalizesEmail() {
        User registered = service.register(
                "Ada Student", "ada@example.edu", PASSWORD, PASSWORD);

        User user = service.login("  ADA@example.edu  ", PASSWORD);

        assertEquals(registered.id(), user.id());
    }

    @Test
    void loginRejectsWrongUnknownAndSuspendedAccountsIdentically() {
        service.register("Ada Student", "ada@example.edu", PASSWORD, PASSWORD);

        AuthenticationException wrong = assertThrows(
                AuthenticationException.class,
                () -> service.login("ada@example.edu", "WrongPass123"));
        AuthenticationException unknown = assertThrows(
                AuthenticationException.class,
                () -> service.login("nobody@example.edu", PASSWORD));

        assertEquals(wrong.getMessage(), unknown.getMessage());
        assertFalse(wrong.getMessage().contains("ada@example.edu"));

        userDao.addUser(new User(
                99L, "suspended@example.edu", "Suspended Student",
                Role.STUDENT, UserStatus.SUSPENDED, null, Instant.now()),
                HASHER.hash(PASSWORD));

        assertThrows(AuthenticationException.class,
                () -> service.login("suspended@example.edu", PASSWORD));
    }

    @Test
    void loginRejectsEmptyCredentials() {
        assertThrows(AuthenticationException.class,
                () -> service.login(null, PASSWORD));
        assertThrows(AuthenticationException.class,
                () -> service.login("ada@example.edu", ""));
    }

    private static final class FakeUserDao implements UserDao {

        private final Map<String, UserCredentials> accounts = new HashMap<>();
        private long nextId = 1;
        private String lastHash;
        private Role lastRole;

        void addUser(User user, String passwordHash) {
            accounts.put(user.email(), new UserCredentials(user, passwordHash));
        }

        @Override
        public Optional<UserCredentials> findCredentialsByEmail(String email) {
            return Optional.ofNullable(accounts.get(email));
        }

        @Override
        public Optional<User> findById(long id) {
            return accounts.values().stream()
                    .map(UserCredentials::user)
                    .filter(user -> user.id() == id)
                    .findFirst();
        }

        @Override
        public User insert(
                String email, String passwordHash, String fullName, Role role) {

            if (accounts.containsKey(email)) {
                throw new DuplicateEmailException(
                        new SQLException("duplicate", "23505"));
            }

            lastHash = passwordHash;
            lastRole = role;

            User user = new User(
                    nextId++,
                    email,
                    fullName,
                    role,
                    UserStatus.ACTIVE,
                    null,
                    Instant.now());

            accounts.put(email, new UserCredentials(user, passwordHash));
            return user;
        }
    }
}

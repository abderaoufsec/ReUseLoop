package com.reuseloop.service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import com.reuseloop.dao.DuplicateEmailException;
import com.reuseloop.dao.JdbcUserDao;
import com.reuseloop.dao.UserDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.util.Database;
import com.reuseloop.util.PasswordHasher;

/**
 * Registration and authentication rules.
 *
 * <p>Registration can only create {@link Role#STUDENT} accounts. Elevating a
 * user to staff or administrator is an administrative database operation, not
 * an HTTP input. Login treats every failure identically and always performs a
 * PBKDF2 verification, including for unknown e-mail addresses, to reduce
 * user-enumeration timing differences.</p>
 */
public class AuthService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private static final int MIN_PASSWORD_LENGTH = 10;
    private static final int MAX_PASSWORD_LENGTH = 128;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MIN_NAME_LENGTH = 2;
    private static final int MAX_NAME_LENGTH = 120;

    private final UserDao userDao;
    private final PasswordHasher passwordHasher;
    private final String dummyHash;

    public AuthService(UserDao userDao) {
        this(userDao, new PasswordHasher());
    }

    public AuthService(UserDao userDao, PasswordHasher passwordHasher) {
        this.userDao = Objects.requireNonNull(userDao, "userDao");
        this.passwordHasher = Objects.requireNonNull(
                passwordHasher, "passwordHasher");
        this.dummyHash = passwordHasher.hash(UUID.randomUUID().toString());
    }

    /**
     * Creates the production service against the configured database.
     */
    public static AuthService createDefault() {
        return new AuthService(new JdbcUserDao(Database.getDataSource()));
    }

    public User register(
            String fullName,
            String email,
            String password,
            String confirmPassword) {

        Map<String, String> errors = new LinkedHashMap<>();

        String cleanName = fullName == null ? "" : fullName.trim();
        if (cleanName.isEmpty()) {
            errors.put("fullName", "Full name is required.");
        } else if (cleanName.length() < MIN_NAME_LENGTH
                || cleanName.length() > MAX_NAME_LENGTH) {
            errors.put("fullName", "Full name must be between 2 and 120 characters.");
        }

        String cleanEmail = normalizeEmail(email);
        if (cleanEmail.isEmpty()) {
            errors.put("email", "E-mail address is required.");
        } else if (cleanEmail.length() > MAX_EMAIL_LENGTH
                || !EMAIL_PATTERN.matcher(cleanEmail).matches()) {
            errors.put("email", "Enter a valid e-mail address.");
        }

        validatePassword(password, errors);

        if (password != null && !password.equals(confirmPassword)) {
            errors.put("confirmPassword", "Passwords do not match.");
        }

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        String passwordHash = passwordHasher.hash(password);

        try {
            // Role.STUDENT is a server-side constant. No request value can
            // influence it.
            return userDao.insert(
                    cleanEmail, passwordHash, cleanName, Role.STUDENT);
        } catch (DuplicateEmailException exception) {
            throw new ValidationException(
                    "email", "An account with this e-mail address already exists.");
        }
    }

    public User login(String email, String password) {
        String cleanEmail = normalizeEmail(email);

        if (cleanEmail.isEmpty() || password == null || password.isEmpty()) {
            throw new AuthenticationException();
        }

        Optional<UserCredentials> found =
                userDao.findCredentialsByEmail(cleanEmail);

        String encodedHash = found
                .map(UserCredentials::passwordHash)
                .orElse(dummyHash);

        boolean passwordMatches = passwordHasher.verify(password, encodedHash);

        if (found.isEmpty() || !passwordMatches) {
            throw new AuthenticationException();
        }

        User user = found.get().user();
        if (!user.status().isActive()) {
            throw new AuthenticationException();
        }

        return user;
    }

    public static String normalizeEmail(String email) {
        return email == null
                ? ""
                : email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validatePassword(
            String password, Map<String, String> errors) {

        if (password == null || password.isEmpty()) {
            errors.put("password", "Password is required.");
            return;
        }

        if (password.length() < MIN_PASSWORD_LENGTH
                || password.length() > MAX_PASSWORD_LENGTH) {
            errors.put("password",
                    "Password must be between 10 and 128 characters.");
            return;
        }

        boolean hasLetter = false;
        boolean hasDigit = false;

        for (int index = 0; index < password.length(); index++) {
            char character = password.charAt(index);
            hasLetter |= Character.isLetter(character);
            hasDigit |= Character.isDigit(character);
        }

        if (!hasLetter || !hasDigit) {
            errors.put("password",
                    "Password must contain at least one letter and one digit.");
        }
    }
}

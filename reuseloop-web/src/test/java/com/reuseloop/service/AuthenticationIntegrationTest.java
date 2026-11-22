package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;
import com.reuseloop.util.DatabaseConfig;

/**
 * Real-database authentication test. It inserts a uniquely named user and
 * removes it again in a {@code finally} block, leaving the schema unchanged.
 */
@EnabledIfEnvironmentVariable(named = DatabaseConfig.ENV_URL, matches = ".+")
class AuthenticationIntegrationTest {

    private static final String PASSWORD = "IntegrationPass123";

    @Test
    void registrationStoresOnlyAHashAndLoginSucceeds() throws Exception {
        String email = uniqueEmail();
        AuthService service = AuthService.createDefault();

        try {
            User registered = service.register(
                    "Integration Student", email, PASSWORD, PASSWORD);

            assertEquals(Role.STUDENT, registered.role());
            assertEquals(email, registered.email());

            User authenticated = service.login(email, PASSWORD);
            assertEquals(registered.id(), authenticated.id());

            String storedHash = passwordHashFor(email);
            assertNotEquals(PASSWORD, storedHash);
            assertTrue(storedHash.startsWith("pbkdf2-sha256$"));
        } finally {
            deleteUser(email);
        }
    }

    @Test
    void duplicateRegistrationIsRejectedByTheDatabaseConstraint() {
        String email = uniqueEmail();
        AuthService service = AuthService.createDefault();

        try {
            service.register("Integration Student", email, PASSWORD, PASSWORD);

            ValidationException exception = assertThrows(
                    ValidationException.class,
                    () -> service.register(
                            "Other Student", email, PASSWORD, PASSWORD));

            assertTrue(exception.getErrors().containsKey("email"));
        } finally {
            deleteUser(email);
        }
    }

    private static String uniqueEmail() {
        return "auth-it-" + UUID.randomUUID() + "@example.test";
    }

    private static String passwordHashFor(String email) throws Exception {
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT password_hash FROM users WHERE email = ?")) {

            statement.setString(1, email);

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next(), "Expected the registered user to exist");
                return result.getString("password_hash");
            }
        }
    }

    private static void deleteUser(String email) {
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM users WHERE email = ?")) {

            statement.setString(1, email);
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Could not clean up integration test user", exception);
        }
    }
}

package com.reuseloop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

    private static final String VALID_URL =
            "jdbc:postgresql://localhost:5432/reuseloop";
    private static final String VALID_USER = "reuseloop_app";
    private static final String VALID_PASSWORD = "not-a-real-password";

    @Test
    void readsValidConfiguration() {
        DatabaseConfig config = DatabaseConfig.from(environment(
                VALID_URL, VALID_USER, VALID_PASSWORD));

        assertEquals(VALID_URL, config.url());
        assertEquals(VALID_USER, config.username());
        assertEquals(VALID_PASSWORD, config.password());
    }

    @Test
    void rejectsMissingUrl() {
        Map<String, String> environment = environment(null, VALID_USER, VALID_PASSWORD);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseConfig.from(environment));

        assertEquals(
                DatabaseConfig.ENV_URL + " must be set to a non-blank value",
                exception.getMessage());
    }

    @Test
    void rejectsNonPostgreSqlUrl() {
        Map<String, String> environment = environment(
                "jdbc:mysql://localhost:3306/reuseloop",
                VALID_USER,
                VALID_PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseConfig.from(environment));
    }

    @Test
    void rejectsMissingUsername() {
        Map<String, String> environment = environment(VALID_URL, "  ", VALID_PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseConfig.from(environment));
    }

    @Test
    void rejectsMissingPassword() {
        Map<String, String> environment = environment(VALID_URL, VALID_USER, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseConfig.from(environment));
    }

    @Test
    void masksPasswordInToString() {
        DatabaseConfig config = DatabaseConfig.from(environment(
                VALID_URL, VALID_USER, VALID_PASSWORD));

        String rendered = config.toString();

        assertFalse(rendered.contains(VALID_PASSWORD));
        assertFalse(rendered.contains("password=" + VALID_PASSWORD));
    }

    private static Map<String, String> environment(
            String url, String username, String password) {
        Map<String, String> environment = new HashMap<>();
        environment.put(DatabaseConfig.ENV_URL, url);
        environment.put(DatabaseConfig.ENV_USER, username);
        environment.put(DatabaseConfig.ENV_PASSWORD, password);
        return environment;
    }
}

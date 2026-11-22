package com.reuseloop.util;

import java.util.Map;
import java.util.Objects;

/**
 * Immutable database configuration read from process environment variables.
 *
 * <p>Credentials must never be committed to the repository. The application
 * reads them at runtime from the environment, which works for Maven, Eclipse,
 * VS Code and Tomcat without changing source code.</p>
 */
public record DatabaseConfig(String url, String username, String password) {

    public static final String ENV_URL = "REUSELOOP_DB_URL";
    public static final String ENV_USER = "REUSELOOP_DB_USER";
    public static final String ENV_PASSWORD = "REUSELOOP_DB_PASSWORD";

    public DatabaseConfig {
        url = requireText(url, ENV_URL).trim();
        username = requireText(username, ENV_USER).trim();

        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException(
                    ENV_PASSWORD + " must be set to a non-blank value");
        }

        if (!url.startsWith("jdbc:postgresql://")) {
            throw new IllegalArgumentException(
                    ENV_URL + " must start with jdbc:postgresql://");
        }
    }

    /**
     * Reads the three required environment variables.
     *
     * @throws IllegalArgumentException if a variable is missing or invalid
     */
    public static DatabaseConfig fromEnvironment() {
        return from(System.getenv());
    }

    static DatabaseConfig from(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment");

        return new DatabaseConfig(
                environment.get(ENV_URL),
                environment.get(ENV_USER),
                environment.get(ENV_PASSWORD));
    }

    private static String requireText(String value, String variableName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    variableName + " must be set to a non-blank value");
        }
        return value;
    }

    /**
     * Avoids exposing the password if a configuration object is ever logged.
     */
    @Override
    public String toString() {
        return "DatabaseConfig[url=" + url + ", username=" + username + ", password=***]";
    }
}

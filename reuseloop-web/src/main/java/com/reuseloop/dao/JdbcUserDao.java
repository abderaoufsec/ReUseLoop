package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import javax.sql.DataSource;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.model.UserStatus;

/**
 * JDBC implementation of {@link UserDao}.
 *
 * <p>All statements use bound parameters, which prevents SQL injection. Each
 * operation uses a short-lived connection from the application
 * {@link DataSource}.</p>
 */
public final class JdbcUserDao implements UserDao {

    private static final String USER_COLUMNS =
            "id, email, full_name, role, status, department, created_at";

    private final DataSource dataSource;

    public JdbcUserDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public Optional<UserCredentials> findCredentialsByEmail(String email) {
        String sql = """
                SELECT %s, password_hash
                FROM users
                WHERE email = ?
                """.formatted(USER_COLUMNS);

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }

                User user = mapUser(result);
                return Optional.of(new UserCredentials(
                        user, result.getString("password_hash")));
            }
        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Could not look up the user account", exception);
        }
    }

    @Override
    public Optional<User> findById(long id) {
        String sql = "SELECT " + USER_COLUMNS + " FROM users WHERE id = ?";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                return result.next()
                        ? Optional.of(mapUser(result))
                        : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException(
                    "Could not look up the user account", exception);
        }
    }

    @Override
    public User insert(
            String email, String passwordHash, String fullName, Role role) {

        String sql = """
                INSERT INTO users (email, password_hash, full_name, role)
                VALUES (?, ?, ?, ?)
                RETURNING %s
                """.formatted(USER_COLUMNS);

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);
            statement.setString(2, passwordHash);
            statement.setString(3, fullName);
            statement.setString(4, role.getDatabaseValue());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DataAccessException(
                            "User insert returned no row", null);
                }
                return mapUser(result);
            }
        } catch (SQLException exception) {
            if (isDuplicateEmail(exception)) {
                throw new DuplicateEmailException(exception);
            }
            throw new DataAccessException("Could not create the user account",
                    exception);
        }
    }

    private static boolean isDuplicateEmail(SQLException exception) {
        return "23505".equals(exception.getSQLState())
                && exception.getMessage() != null
                && exception.getMessage().contains("uq_users_email");
    }

    private static User mapUser(ResultSet result) throws SQLException {
        Timestamp createdAt = result.getTimestamp("created_at");
        Instant created = createdAt == null ? null : createdAt.toInstant();

        return new User(
                result.getLong("id"),
                result.getString("email"),
                result.getString("full_name"),
                Role.fromDatabase(result.getString("role")),
                UserStatus.fromDatabase(result.getString("status")),
                result.getString("department"),
                created);
    }
}

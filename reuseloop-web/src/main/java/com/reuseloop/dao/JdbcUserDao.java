package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.model.UserStatus;

/**
 * Reads and writes the users table.
 */
public class JdbcUserDao implements UserDao {

    private static final String USER_COLUMNS =
            "id, email, full_name, role, status, department, created_at";

    private final DataSource dataSource;

    public JdbcUserDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<UserCredentials> findCredentialsByEmail(String email) {
        String sql = "SELECT " + USER_COLUMNS + ", password_hash "
                + "FROM users WHERE email = ?";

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
    public User insert(String email, String passwordHash, String fullName,
            Role role) {

        String sql = "INSERT INTO users (email, password_hash, full_name, role) "
                + "VALUES (?, ?, ?, ?) RETURNING " + USER_COLUMNS;

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);
            statement.setString(2, passwordHash);
            statement.setString(3, fullName);
            statement.setString(4, role.getDatabaseValue());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DataAccessException("User insert returned no row", null);
                }
                return mapUser(result);
            }
        } catch (SQLException exception) {
            if (isDuplicateEmail(exception)) {
                throw new DuplicateEmailException(exception);
            }
            throw new DataAccessException(
                    "Could not create the user account", exception);
        }
    }

    @Override
    public List<User> findPage(String query, int offset, int limit) {
        boolean searching = query != null && !query.isBlank();
        String where = searching
                ? " WHERE full_name ILIKE ? OR email ILIKE ?"
                : "";
        String sql = "SELECT " + USER_COLUMNS + " FROM users" + where
                + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            int index = 1;
            if (searching) {
                String term = likeTerm(query);
                statement.setString(index++, term);
                statement.setString(index++, term);
            }
            statement.setInt(index++, limit);
            statement.setInt(index, offset);

            try (ResultSet result = statement.executeQuery()) {
                List<User> users = new ArrayList<>();
                while (result.next()) {
                    users.add(mapUser(result));
                }
                return users;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load user accounts", exception);
        }
    }

    @Override
    public long count(String query) {
        boolean searching = query != null && !query.isBlank();
        String where = searching
                ? " WHERE full_name ILIKE ? OR email ILIKE ?"
                : "";
        String sql = "SELECT COUNT(*) FROM users" + where;

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            if (searching) {
                String term = likeTerm(query);
                statement.setString(1, term);
                statement.setString(2, term);
            }

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not count user accounts", exception);
        }
    }

    @Override
    public boolean updateRole(long id, Role role) {
        return update(id, "role", role.getDatabaseValue());
    }

    @Override
    public boolean updateStatus(long id, UserStatus status) {
        return update(id, "status", status.getDatabaseValue());
    }

    private boolean update(long id, String column, String value) {
        String sql = "UPDATE users SET " + column + " = ? WHERE id = ?";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, value);
            statement.setLong(2, id);
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            throw new DataAccessException("Could not update user account", exception);
        }
    }

    private static String likeTerm(String query) {
        return "%" + query.trim()
                .replace("%", "\\%")
                .replace("_", "\\_") + "%";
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

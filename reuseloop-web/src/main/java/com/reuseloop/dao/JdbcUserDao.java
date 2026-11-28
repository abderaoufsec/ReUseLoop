package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.List;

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

    @Override
    public List<User> findPage(String query, int offset, int limit) {
        String where = query == null || query.isBlank() ? "" : " WHERE full_name ILIKE ? OR email ILIKE ?";
        String sql = "SELECT " + USER_COLUMNS + " FROM users" + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
        try (Connection c = dataSource.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            int p = 1; if (!where.isEmpty()) { String term = "%" + query.trim().replace("%", "\\%").replace("_", "\\_") + "%"; s.setString(p++, term); s.setString(p++, term); }
            s.setInt(p++, limit); s.setInt(p, offset);
            try (ResultSet r = s.executeQuery()) { java.util.List<User> users = new java.util.ArrayList<>(); while (r.next()) users.add(mapUser(r)); return users; }
        } catch (SQLException e) { throw new DataAccessException("Could not load user accounts", e); }
    }

    @Override public long count(String query) {
        String where = query == null || query.isBlank() ? "" : " WHERE full_name ILIKE ? OR email ILIKE ?";
        try (Connection c = dataSource.getConnection(); PreparedStatement s = c.prepareStatement("SELECT COUNT(*) FROM users" + where)) {
            if (!where.isEmpty()) { String term = "%" + query.trim().replace("%", "\\%").replace("_", "\\_") + "%"; s.setString(1, term); s.setString(2, term); }
            try (ResultSet r = s.executeQuery()) { return r.next() ? r.getLong(1) : 0; }
        } catch (SQLException e) { throw new DataAccessException("Could not count user accounts", e); }
    }

    @Override public boolean updateRole(long id, Role role) { return update(id, "role", role.getDatabaseValue()); }
    @Override public boolean updateStatus(long id, UserStatus status) { return update(id, "status", status.getDatabaseValue()); }
    private boolean update(long id, String column, String value) {
        String sql = "UPDATE users SET " + column + " = ? WHERE id = ?";
        try (Connection c=dataSource.getConnection(); PreparedStatement s=c.prepareStatement(sql)) { s.setString(1,value);s.setLong(2,id);return s.executeUpdate()==1; } catch(SQLException e){throw new DataAccessException("Could not update user account",e);}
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

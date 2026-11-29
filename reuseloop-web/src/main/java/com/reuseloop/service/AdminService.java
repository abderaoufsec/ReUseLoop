package com.reuseloop.service;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.reuseloop.dao.DataAccessException;
import com.reuseloop.dao.JdbcUserDao;
import com.reuseloop.dao.UserDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.Database;

/**
 * Administrator operations: dashboard counts, user search and user updates.
 * Every action checks that the caller is an active administrator.
 */
public class AdminService {

    private final UserDao users;

    public AdminService(UserDao users) {
        this.users = users;
    }

    public static AdminService createDefault() {
        return new AdminService(new JdbcUserDao(Database.getDataSource()));
    }

    public List<User> users(String query) {
        return users.findPage(query, 0, 100);
    }

    /** Four numbers shown at the top of the admin dashboard. */
    public Map<String, Long> summary() {
        Map<String, String> queries = new LinkedHashMap<>();
        queries.put("users", "SELECT COUNT(*) FROM users");
        queries.put("items", "SELECT COUNT(*) FROM items");
        queries.put("activeReservations",
                "SELECT COUNT(*) FROM reservations WHERE status = 'active'");
        queries.put("exchanges", "SELECT COUNT(*) FROM exchange_history");

        Map<String, Long> summary = new LinkedHashMap<>();
        try (Connection connection = Database.getConnection()) {
            for (Map.Entry<String, String> entry : queries.entrySet()) {
                try (Statement statement = connection.createStatement();
                        ResultSet result = statement.executeQuery(entry.getValue())) {
                    result.next();
                    summary.put(entry.getKey(), result.getLong(1));
                }
            }
            return summary;
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load dashboard summary", exception);
        }
    }

    /** Changes a user's role or status. An admin cannot lock themselves out. */
    public void updateUser(long id, String role, String status, User actor) {
        requireAdmin(actor);

        if (id <= 0) {
            throw new ValidationException("id", "Invalid user.");
        }

        User target = users.findById(id)
                .orElseThrow(() -> new ValidationException("id", "User not found."));

        Role newRole = role == null || role.isBlank()
                ? target.role()
                : Role.fromDatabase(role);

        UserStatus newStatus = status == null || status.isBlank()
                ? target.status()
                : UserStatus.fromDatabase(status);

        boolean removingOwnAdminAccess = target.id() == actor.id()
                && (!newRole.equals(Role.ADMIN) || !newStatus.isActive());

        if (removingOwnAdminAccess) {
            throw new ValidationException("user",
                    "You cannot remove your own administrator access.");
        }

        users.updateRole(id, newRole);
        users.updateStatus(id, newStatus);
    }

    private static void requireAdmin(User user) {
        if (user == null || !user.isAdmin() || !user.status().isActive()) {
            throw new AuthorizationException("Administrator access is required.");
        }
    }
}

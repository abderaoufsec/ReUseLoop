package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import com.reuseloop.model.Notification;

/**
 * JDBC version of {@link NotificationDao}.
 */
public class JdbcNotificationDao implements NotificationDao {

    private static final String COLUMNS =
            "id, user_id, item_id, reservation_id, type, title, body, read_at, created_at";

    private final DataSource dataSource;

    public JdbcNotificationDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Notification insert(Connection connection, long userId, Long itemId,
            Long reservationId, String type, String title, String body,
            Instant createdAt) throws SQLException {

        String sql = "INSERT INTO notifications "
                + "(user_id, item_id, reservation_id, type, title, body, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING " + COLUMNS;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            setNullableLong(statement, 2, itemId);
            setNullableLong(statement, 3, reservationId);
            statement.setString(4, type);
            statement.setString(5, title);
            statement.setString(6, body);
            statement.setTimestamp(7, Timestamp.from(createdAt));

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Notification insert returned no row");
                }
                return mapRow(result);
            }
        }
    }

    @Override
    public List<Notification> findByUser(long userId, int limit) {
        String sql = "SELECT " + COLUMNS + " FROM notifications "
                + "WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT ?";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, userId);
            statement.setInt(2, limit);

            try (ResultSet result = statement.executeQuery()) {
                List<Notification> notifications = new ArrayList<>();
                while (result.next()) {
                    notifications.add(mapRow(result));
                }
                return notifications;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load notifications", exception);
        }
    }

    @Override
    public long countUnread(long userId) {
        String sql = "SELECT COUNT(*) FROM notifications "
                + "WHERE user_id = ? AND read_at IS NULL";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not count notifications", exception);
        }
    }

    @Override
    public boolean markRead(long notificationId, long userId, Instant readAt) {
        String sql = "UPDATE notifications SET read_at = ? "
                + "WHERE id = ? AND user_id = ? AND read_at IS NULL";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setTimestamp(1, Timestamp.from(readAt));
            statement.setLong(2, notificationId);
            statement.setLong(3, userId);
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            throw new DataAccessException("Could not update notification", exception);
        }
    }

    private static void setNullableLong(PreparedStatement statement, int index,
            Long value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }

    private static Notification mapRow(ResultSet result) throws SQLException {
        return new Notification(
                result.getLong("id"),
                result.getLong("user_id"),
                (Long) result.getObject("item_id"),
                (Long) result.getObject("reservation_id"),
                result.getString("type"),
                result.getString("title"),
                result.getString("body"),
                toInstant(result.getTimestamp("read_at")),
                toInstant(result.getTimestamp("created_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}

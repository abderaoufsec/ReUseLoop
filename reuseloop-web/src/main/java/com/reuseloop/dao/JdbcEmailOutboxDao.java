package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import javax.sql.DataSource;

import com.reuseloop.model.EmailOutboxMessage;

/**
 * PostgreSQL implementation of the transactional email outbox.
 *
 * Rows are claimed with SELECT FOR UPDATE SKIP LOCKED so multiple application
 * instances can run workers without sending the same pending row concurrently.
 */
public final class JdbcEmailOutboxDao implements EmailOutboxDao {

    private final DataSource dataSource;

    public JdbcEmailOutboxDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void enqueue(Connection connection, long notificationId, Instant createdAt)
            throws SQLException {
        String sql = "INSERT INTO email_outbox (notification_id, created_at, next_attempt_at) "
                + "VALUES (?, ?, ?) ON CONFLICT (notification_id) DO NOTHING";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, notificationId);
            statement.setTimestamp(2, Timestamp.from(createdAt));
            statement.setTimestamp(3, Timestamp.from(createdAt));
            statement.executeUpdate();
        }
    }

    @Override
    public Optional<EmailOutboxMessage> claimNext(Instant now, Instant lockedUntil) {
        String select = "SELECT e.id, e.attempt_count, u.email, u.full_name, "
                + "n.title, n.body "
                + "FROM email_outbox e "
                + "JOIN notifications n ON n.id = e.notification_id "
                + "JOIN users u ON u.id = n.user_id "
                + "WHERE e.sent_at IS NULL AND e.dead_at IS NULL "
                + "AND e.next_attempt_at <= ? "
                + "AND (e.locked_until IS NULL OR e.locked_until <= ?) "
                + "AND e.attempt_count < 5 "
                + "ORDER BY e.created_at, e.id "
                + "LIMIT 1 FOR UPDATE OF e SKIP LOCKED";
        String lease = "UPDATE email_outbox "
                + "SET attempt_count = attempt_count + 1, locked_until = ? "
                + "WHERE id = ?";

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String exhausted = "UPDATE email_outbox "
                        + "SET dead_at = ?, locked_until = NULL, "
                        + "last_error = COALESCE(last_error, 'Delivery attempts exhausted.') "
                        + "WHERE sent_at IS NULL AND dead_at IS NULL "
                        + "AND attempt_count >= 5 "
                        + "AND (locked_until IS NULL OR locked_until <= ?)";
                try (PreparedStatement statement = connection.prepareStatement(exhausted)) {
                    statement.setTimestamp(1, Timestamp.from(now));
                    statement.setTimestamp(2, Timestamp.from(now));
                    statement.executeUpdate();
                }

                EmailOutboxMessage message;
                try (PreparedStatement statement = connection.prepareStatement(select)) {
                    statement.setTimestamp(1, Timestamp.from(now));
                    statement.setTimestamp(2, Timestamp.from(now));
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            connection.commit();
                            return Optional.empty();
                        }
                        message = new EmailOutboxMessage(
                                result.getLong("id"),
                                result.getInt("attempt_count") + 1,
                                result.getString("email"),
                                result.getString("full_name"),
                                result.getString("title"),
                                result.getString("body"));
                    }
                }

                try (PreparedStatement statement = connection.prepareStatement(lease)) {
                    statement.setTimestamp(1, Timestamp.from(lockedUntil));
                    statement.setLong(2, message.id());
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Could not lease email outbox row");
                    }
                }

                connection.commit();
                return Optional.of(message);
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not claim an email outbox message", exception);
        }
    }

    @Override
    public void markSent(long id, Instant sentAt) {
        String sql = "UPDATE email_outbox SET sent_at = ?, locked_until = NULL, "
                + "last_error = NULL WHERE id = ? AND sent_at IS NULL";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(sentAt));
            statement.setLong(2, id);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new DataAccessException("Could not mark email as sent", exception);
        }
    }

    @Override
    public void markFailed(long id, String error, Instant nextAttemptAt, Instant deadAt) {
        String sql = "UPDATE email_outbox SET last_error = ?, next_attempt_at = ?, "
                + "dead_at = ?, locked_until = NULL WHERE id = ? AND sent_at IS NULL";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, truncate(error, 500));
            statement.setTimestamp(2, Timestamp.from(nextAttemptAt));
            if (deadAt == null) {
                statement.setTimestamp(3, null);
            } else {
                statement.setTimestamp(3, Timestamp.from(deadAt));
            }
            statement.setLong(4, id);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new DataAccessException("Could not record email delivery failure", exception);
        }
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return "Email delivery failed.";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}

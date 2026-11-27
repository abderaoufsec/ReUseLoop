package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import javax.sql.DataSource;

import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;

/**
 * JDBC implementation of {@link ReservationDao}. The item row lock used here
 * is the serialization point for all claim, cancel, expiry and delete
 * operations on one resource.
 */
public final class JdbcReservationDao implements ReservationDao {

    private static final String COLUMNS =
            "r.id, r.item_id, r.user_id, r.claim_id, r.status, r.expires_at, "
            + "r.created_at, r.updated_at, r.pickup_code_hash, "
            + "r.pickup_code_expires_at, r.pickup_code_attempts, "
            + "r.pickup_confirmed_at, i.title AS item_title, "
            + "i.owner_id, u.full_name AS claimant_name";

    private static final String FROM =
            " FROM reservations r "
            + "JOIN items i ON i.id = r.item_id "
            + "JOIN users u ON u.id = r.user_id";

    private final DataSource dataSource;

    public JdbcReservationDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public Reservation insert(Connection connection, long itemId, long userId,
            Long claimId, Instant createdAt, Instant expiresAt)
            throws SQLException {

        String sql = """
                INSERT INTO reservations
                    (item_id, user_id, claim_id, status, expires_at, created_at)
                VALUES (?, ?, ?, 'active', ?, ?)
                RETURNING id
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, userId);
            if (claimId == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, claimId);
            }
            statement.setTimestamp(4, Timestamp.from(expiresAt));
            statement.setTimestamp(5, Timestamp.from(createdAt));

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Reservation insert returned no id");
                }
                return findById(connection, result.getLong(1))
                        .orElseThrow(() -> new SQLException(
                                "Reservation could not be read after insert"));
            }
        }
    }

    @Override
    public Optional<Reservation> findById(long id) {
        try (Connection connection = dataSource.getConnection()) {
            return findById(connection, id);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load the reservation", exception);
        }
    }

    @Override
    public Optional<Reservation> findById(Connection connection, long id)
            throws SQLException {
        return findOne(connection, " WHERE r.id = ?", id, false);
    }

    @Override
    public Optional<Reservation> findByIdForUpdate(Connection connection, long id)
            throws SQLException {
        return findOne(connection, " WHERE r.id = ?", id, true);
    }

    @Override
    public Optional<Reservation> findActiveByItem(long itemId) {
        try (Connection connection = dataSource.getConnection()) {
            return findActiveByItem(connection, itemId, false);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load the active reservation",
                    exception);
        }
    }

    @Override
    public Optional<Reservation> findActiveByItemForUpdate(Connection connection,
            long itemId) throws SQLException {
        return findActiveByItem(connection, itemId, true);
    }

    @Override
    public Optional<Reservation> findActiveByItemAndUser(Connection connection,
            long itemId, long userId) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE r.item_id = ? AND r.user_id = ?"
                + " AND r.status = 'active'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, userId);
            return readOne(statement);
        }
    }

    @Override
    public List<Reservation> findByUser(long userId) {
        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE r.user_id = ?"
                + " ORDER BY CASE WHEN r.status = 'active' THEN 0 ELSE 1 END,"
                + " r.created_at DESC, r.id DESC";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load reservations", exception);
        }
    }

    @Override
    public List<Long> findDueActiveIds(Instant now, int limit) {
        String sql = """
                SELECT id FROM reservations
                WHERE status = 'active' AND expires_at <= ?
                ORDER BY expires_at, id
                LIMIT ?
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setInt(2, limit);

            try (ResultSet result = statement.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (result.next()) {
                    ids.add(result.getLong(1));
                }
                return ids;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load due reservations", exception);
        }
    }

    @Override
    public int markCancelled(Connection connection, long reservationId,
            Instant now) throws SQLException {

        String sql = """
                UPDATE reservations
                SET status = 'cancelled', cancelled_at = ?,
                    pickup_code_hash = NULL, pickup_code_expires_at = NULL,
                    pickup_code_attempts = 0
                WHERE id = ? AND status = 'active'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setLong(2, reservationId);
            return statement.executeUpdate();
        }
    }

    @Override
    public int markExpired(Connection connection, long reservationId,
            Instant now) throws SQLException {

        String sql = """
                UPDATE reservations
                SET status = 'expired', cancelled_at = NULL,
                    pickup_code_hash = NULL, pickup_code_expires_at = NULL,
                    pickup_code_attempts = 0
                WHERE id = ? AND status = 'active'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, reservationId);
            return statement.executeUpdate();
        }
    }

    @Override
    public int setPickupCode(Connection connection, long reservationId,
            String pickupCodeHash, Instant expiresAt, Instant now)
            throws SQLException {

        String sql = """
                UPDATE reservations
                SET pickup_code_hash = ?, pickup_code_expires_at = ?,
                    pickup_code_attempts = 0
                WHERE id = ? AND status = 'active'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pickupCodeHash);
            statement.setTimestamp(2, Timestamp.from(expiresAt));
            statement.setLong(3, reservationId);
            return statement.executeUpdate();
        }
    }

    @Override
    public int incrementPickupAttempts(Connection connection, long reservationId)
            throws SQLException {

        String sql = """
                UPDATE reservations
                SET pickup_code_attempts = pickup_code_attempts + 1
                WHERE id = ? AND status = 'active'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, reservationId);
            return statement.executeUpdate();
        }
    }

    @Override
    public int markFulfilled(Connection connection, long reservationId,
            Instant confirmedAt) throws SQLException {

        String sql = """
                UPDATE reservations
                SET status = 'fulfilled', pickup_confirmed_at = ?
                WHERE id = ? AND status = 'active'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(confirmedAt));
            statement.setLong(2, reservationId);
            return statement.executeUpdate();
        }
    }

    @Override
    public Optional<LockedItem> findItemForUpdate(Connection connection, long itemId)
            throws SQLException {

        String sql = """
                SELECT i.id, i.owner_id, i.title, i.status, i.available_from,
                       u.department AS owner_department
                FROM items i
                JOIN users u ON u.id = i.owner_id
                WHERE i.id = ?
                FOR UPDATE OF i
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new LockedItem(
                        result.getLong("id"),
                        result.getLong("owner_id"),
                        result.getString("title"),
                        result.getString("status"),
                        toInstant(result.getTimestamp("available_from")),
                        result.getString("owner_department")));
            }
        }
    }

    @Override
    public int updateItemStatus(Connection connection, long itemId, String status)
            throws SQLException {

        String sql = "UPDATE items SET status = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status);
            statement.setLong(2, itemId);
            return statement.executeUpdate();
        }
    }

    private Optional<Reservation> findActiveByItem(Connection connection,
            long itemId, boolean forUpdate) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE r.item_id = ? AND r.status = 'active'"
                + (forUpdate ? " FOR UPDATE OF r" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            return readOne(statement);
        }
    }

    private Optional<Reservation> findOne(Connection connection, String where,
            long id, boolean forUpdate) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM + where
                + (forUpdate ? " FOR UPDATE OF r" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            return readOne(statement);
        }
    }

    private static Optional<Reservation> readOne(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            return result.next() ? Optional.of(map(result)) : Optional.empty();
        }
    }

    private static List<Reservation> readMany(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            List<Reservation> reservations = new ArrayList<>();
            while (result.next()) {
                reservations.add(map(result));
            }
            return reservations;
        }
    }

    private static Reservation map(ResultSet result) throws SQLException {
        return new Reservation(
                result.getLong("id"),
                result.getLong("item_id"),
                result.getLong("user_id"),
                nullableLong(result, "claim_id"),
                ReservationStatus.fromDatabase(result.getString("status")),
                toInstant(result.getTimestamp("expires_at")),
                toInstant(result.getTimestamp("created_at")),
                toInstant(result.getTimestamp("updated_at")),
                result.getString("item_title"),
                nullableLong(result, "owner_id"),
                result.getString("claimant_name"),
                result.getString("pickup_code_hash"),
                toInstant(result.getTimestamp("pickup_code_expires_at")),
                result.getInt("pickup_code_attempts"),
                toInstant(result.getTimestamp("pickup_confirmed_at")));
    }

    private static Long nullableLong(ResultSet result, String column)
            throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}

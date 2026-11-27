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

import com.reuseloop.model.ExchangeHistory;

/**
 * JDBC implementation of {@link ExchangeHistoryDao}. Rows are immutable: the
 * API intentionally exposes insert and read operations only.
 */
public final class JdbcExchangeHistoryDao implements ExchangeHistoryDao {

    private static final String COLUMNS =
            "e.id, e.item_id, e.reservation_id, e.owner_id, e.recipient_id, "
            + "e.exchange_type, e.pickup_code_verified, e.notes, "
            + "e.exchanged_at, e.created_at, i.title AS item_title, "
            + "owner.full_name AS owner_name, "
            + "recipient.full_name AS recipient_name";

    private static final String FROM =
            " FROM exchange_history e "
            + "JOIN items i ON i.id = e.item_id "
            + "JOIN users owner ON owner.id = e.owner_id "
            + "JOIN users recipient ON recipient.id = e.recipient_id";

    private final DataSource dataSource;

    public JdbcExchangeHistoryDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public ExchangeHistory insert(Connection connection, long itemId,
            long reservationId, long ownerId, long recipientId,
            String exchangeType, boolean pickupCodeVerified, String notes,
            Instant exchangedAt) throws SQLException {

        String sql = """
                INSERT INTO exchange_history
                    (item_id, reservation_id, owner_id, recipient_id,
                     exchange_type, pickup_code_verified, notes, exchanged_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, reservationId);
            statement.setLong(3, ownerId);
            statement.setLong(4, recipientId);
            statement.setString(5, exchangeType);
            statement.setBoolean(6, pickupCodeVerified);
            statement.setString(7, notes);
            statement.setTimestamp(8, Timestamp.from(exchangedAt));

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException(
                            "Exchange-history insert returned no id");
                }
                return findById(connection, result.getLong(1))
                        .orElseThrow(() -> new SQLException(
                                "Exchange history could not be read after insert"));
            }
        }
    }

    @Override
    public Optional<ExchangeHistory> findById(long id) {
        try (Connection connection = dataSource.getConnection()) {
            return findById(connection, id);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load the exchange record",
                    exception);
        }
    }

    @Override
    public Optional<ExchangeHistory> findByReservation(long reservationId) {
        String sql = "SELECT " + COLUMNS + FROM + " WHERE e.reservation_id = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, reservationId);
            return readOne(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load the exchange record",
                    exception);
        }
    }

    @Override
    public List<ExchangeHistory> findByItem(long itemId) {
        String sql = "SELECT " + COLUMNS + FROM + " WHERE e.item_id = ?"
                + " ORDER BY e.exchanged_at DESC, e.id DESC";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load item exchanges",
                    exception);
        }
    }

    @Override
    public List<ExchangeHistory> findByUser(long userId) {
        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE e.owner_id = ? OR e.recipient_id = ?"
                + " ORDER BY e.exchanged_at DESC, e.id DESC";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, userId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load exchanges", exception);
        }
    }

    private Optional<ExchangeHistory> findById(Connection connection, long id)
            throws SQLException {
        String sql = "SELECT " + COLUMNS + FROM + " WHERE e.id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            return readOne(statement);
        }
    }

    private static Optional<ExchangeHistory> readOne(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            return result.next() ? Optional.of(map(result)) : Optional.empty();
        }
    }

    private static List<ExchangeHistory> readMany(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            List<ExchangeHistory> exchanges = new ArrayList<>();
            while (result.next()) {
                exchanges.add(map(result));
            }
            return exchanges;
        }
    }

    private static ExchangeHistory map(ResultSet result) throws SQLException {
        return new ExchangeHistory(
                result.getLong("id"),
                result.getLong("item_id"),
                result.getLong("reservation_id"),
                result.getLong("owner_id"),
                result.getLong("recipient_id"),
                result.getString("exchange_type"),
                result.getBoolean("pickup_code_verified"),
                result.getString("notes"),
                toInstant(result.getTimestamp("exchanged_at")),
                toInstant(result.getTimestamp("created_at")),
                result.getString("item_title"),
                result.getString("owner_name"),
                result.getString("recipient_name"));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}

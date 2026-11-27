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

import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimStatus;

/**
 * JDBC implementation of {@link ClaimDao}. All SQL uses bound parameters.
 */
public final class JdbcClaimDao implements ClaimDao {

    private static final String COLUMNS =
            "cl.id, cl.item_id, cl.claimant_id, cl.status, cl.message, "
            + "cl.decided_at, cl.decided_by_id, cl.created_at, cl.updated_at, "
            + "i.title AS item_title, u.full_name AS claimant_name";

    private static final String FROM =
            " FROM claims cl "
            + "JOIN items i ON i.id = cl.item_id "
            + "JOIN users u ON u.id = cl.claimant_id";

    private final DataSource dataSource;

    public JdbcClaimDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public Claim insertPending(Connection connection, long itemId,
            long claimantId, String message, Instant createdAt) throws SQLException {

        String sql = """
                INSERT INTO claims (item_id, claimant_id, status, message, created_at)
                VALUES (?, ?, 'pending', ?, ?)
                RETURNING id
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, claimantId);
            statement.setString(3, message);
            statement.setTimestamp(4, Timestamp.from(createdAt));

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Claim insert returned no id");
                }
                return findById(connection, result.getLong(1))
                        .orElseThrow(() -> new SQLException(
                                "Claim could not be read after insert"));
            }
        }
    }

    @Override
    public Optional<Claim> findById(long id) {
        try (Connection connection = dataSource.getConnection()) {
            return findById(connection, id);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load the claim", exception);
        }
    }

    @Override
    public Optional<Claim> findById(Connection connection, long id)
            throws SQLException {
        return findOne(connection, " WHERE cl.id = ?", id, false);
    }

    @Override
    public Optional<Claim> findByIdForUpdate(Connection connection, long id)
            throws SQLException {
        return findOne(connection, " WHERE cl.id = ?", id, true);
    }

    @Override
    public Optional<Claim> findPendingByClaimantAndItem(Connection connection,
            long itemId, long claimantId) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE cl.item_id = ? AND cl.claimant_id = ?"
                + " AND cl.status = 'pending'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, claimantId);
            return readOne(statement);
        }
    }

    @Override
    public Optional<Claim> findNextPendingForUpdate(Connection connection,
            long itemId) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE cl.item_id = ? AND cl.status = 'pending'"
                + " ORDER BY cl.created_at, cl.id"
                + " LIMIT 1 FOR UPDATE OF cl";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            return readOne(statement);
        }
    }

    @Override
    public List<Claim> findByClaimant(long claimantId) {
        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE cl.claimant_id = ?"
                + " ORDER BY cl.created_at DESC, cl.id DESC";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, claimantId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load claims", exception);
        }
    }

    @Override
    public List<Claim> findByItem(long itemId) {
        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE cl.item_id = ?"
                + " ORDER BY CASE WHEN cl.status = 'pending' THEN 0 ELSE 1 END,"
                + " cl.created_at, cl.id";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load item claims", exception);
        }
    }

    @Override
    public List<Claim> findPendingByItem(long itemId) {
        String sql = "SELECT " + COLUMNS + FROM
                + " WHERE cl.item_id = ? AND cl.status = 'pending'"
                + " ORDER BY cl.created_at, cl.id";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            return readMany(statement);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load waiting list", exception);
        }
    }

    @Override
    public int approve(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException {
        return transition(connection, claimId, ClaimStatus.APPROVED,
                decidedById, decidedAt);
    }

    @Override
    public int reject(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException {
        return transition(connection, claimId, ClaimStatus.REJECTED,
                decidedById, decidedAt);
    }

    @Override
    public int cancel(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException {
        return transition(connection, claimId, ClaimStatus.CANCELLED,
                decidedById, decidedAt);
    }

    @Override
    public int expire(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException {
        return transition(connection, claimId, ClaimStatus.EXPIRED,
                decidedById, decidedAt);
    }

    @Override
    public int fulfil(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException {

        String sql = """
                UPDATE claims
                SET status = 'fulfilled', decided_at = ?, decided_by_id = ?
                WHERE id = ? AND status = 'approved'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(decidedAt));
            if (decidedById == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, decidedById);
            }
            statement.setLong(3, claimId);
            return statement.executeUpdate();
        }
    }

    @Override
    public int expirePendingForItem(Connection connection, long itemId,
            Instant decidedAt) throws SQLException {

        String sql = """
                UPDATE claims
                SET status = 'expired', decided_at = ?, decided_by_id = NULL
                WHERE item_id = ? AND status = 'pending'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(decidedAt));
            statement.setLong(2, itemId);
            return statement.executeUpdate();
        }
    }

    @Override
    public long countPending(Connection connection, long itemId)
            throws SQLException {
        String sql = "SELECT COUNT(*) FROM claims"
                + " WHERE item_id = ? AND status = 'pending'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    @Override
    public long countPendingBefore(Connection connection, long itemId,
            long claimId) throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM claims c
                WHERE c.item_id = ?
                  AND c.status = 'pending'
                  AND (c.created_at, c.id) < (
                      SELECT created_at, id FROM claims WHERE id = ?
                  )
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setLong(2, claimId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    @Override
    public boolean isClaimantActive(Connection connection, long claimantId)
            throws SQLException {

        String sql = "SELECT 1 FROM users WHERE id = ? AND status = 'active'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, claimantId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private int transition(Connection connection, long claimId,
            ClaimStatus status, Long decidedById, Instant decidedAt)
            throws SQLException {

        String sql = """
                UPDATE claims
                SET status = ?, decided_at = ?, decided_by_id = ?
                WHERE id = ? AND status = 'pending'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status.databaseValue());
            statement.setTimestamp(2, Timestamp.from(decidedAt));
            if (decidedById == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, decidedById);
            }
            statement.setLong(4, claimId);
            return statement.executeUpdate();
        }
    }

    private Optional<Claim> findOne(Connection connection, String where,
            long id, boolean forUpdate) throws SQLException {

        String sql = "SELECT " + COLUMNS + FROM + where
                + (forUpdate ? " FOR UPDATE OF cl" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            return readOne(statement);
        }
    }

    private static Optional<Claim> readOne(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            return result.next() ? Optional.of(map(result)) : Optional.empty();
        }
    }

    private static List<Claim> readMany(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            List<Claim> claims = new ArrayList<>();
            while (result.next()) {
                claims.add(map(result));
            }
            return claims;
        }
    }

    private static Claim map(ResultSet result) throws SQLException {
        return new Claim(
                result.getLong("id"),
                result.getLong("item_id"),
                result.getLong("claimant_id"),
                ClaimStatus.fromDatabase(result.getString("status")),
                result.getString("message"),
                toInstant(result.getTimestamp("decided_at")),
                nullableLong(result, "decided_by_id"),
                toInstant(result.getTimestamp("created_at")),
                toInstant(result.getTimestamp("updated_at")),
                result.getString("item_title"),
                result.getString("claimant_name"));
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

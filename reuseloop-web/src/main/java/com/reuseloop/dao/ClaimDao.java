package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.reuseloop.model.Claim;

/**
 * Persistence boundary for FIFO claims.
 *
 * <p>Methods that participate in a reservation transaction accept the active
 * {@link Connection}; read-only convenience methods open their own connection.</p>
 */
public interface ClaimDao {

    Claim insertPending(Connection connection, long itemId, long claimantId,
            String message, Instant createdAt) throws SQLException;

    Optional<Claim> findById(long id);

    Optional<Claim> findById(Connection connection, long id) throws SQLException;

    Optional<Claim> findByIdForUpdate(Connection connection, long id)
            throws SQLException;

    Optional<Claim> findPendingByClaimantAndItem(Connection connection,
            long itemId, long claimantId) throws SQLException;

    Optional<Claim> findNextPendingForUpdate(Connection connection, long itemId)
            throws SQLException;

    List<Claim> findByClaimant(long claimantId);

    List<Claim> findByItem(long itemId);

    List<Claim> findPendingByItem(long itemId);

    int approve(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException;

    int reject(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException;

    int cancel(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException;

    int expire(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException;

    int fulfil(Connection connection, long claimId, Long decidedById,
            Instant decidedAt) throws SQLException;

    int expirePendingForItem(Connection connection, long itemId,
            Instant decidedAt) throws SQLException;

    long countPending(Connection connection, long itemId) throws SQLException;

    long countPendingBefore(Connection connection, long itemId, long claimId)
            throws SQLException;

    boolean isClaimantActive(Connection connection, long claimantId)
            throws SQLException;
}

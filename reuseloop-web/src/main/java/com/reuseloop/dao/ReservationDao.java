package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;

/**
 * Persistence boundary for reservations and the item lock used by the
 * borrowing workflow.
 */
public interface ReservationDao {

    Reservation insert(Connection connection, long itemId, long userId,
            Long claimId, Instant createdAt, Instant expiresAt)
            throws SQLException;

    Optional<Reservation> findById(long id);

    Optional<Reservation> findById(Connection connection, long id)
            throws SQLException;

    Optional<Reservation> findByIdForUpdate(Connection connection, long id)
            throws SQLException;

    Optional<Reservation> findActiveByItem(long itemId);

    Optional<Reservation> findActiveByItemForUpdate(Connection connection,
            long itemId) throws SQLException;

    Optional<Reservation> findActiveByItemAndUser(Connection connection,
            long itemId, long userId) throws SQLException;

    List<Reservation> findByUser(long userId);

    List<Long> findDueActiveIds(Instant now, int limit);

    int markCancelled(Connection connection, long reservationId, Instant now)
            throws SQLException;

    int markExpired(Connection connection, long reservationId, Instant now)
            throws SQLException;

    int setPickupCode(Connection connection, long reservationId,
            String pickupCodeHash, Instant expiresAt, Instant now)
            throws SQLException;

    int incrementPickupAttempts(Connection connection, long reservationId)
            throws SQLException;

    int markFulfilled(Connection connection, long reservationId,
            Instant confirmedAt) throws SQLException;

    Optional<LockedItem> findItemForUpdate(Connection connection, long itemId)
            throws SQLException;

    int updateItemStatus(Connection connection, long itemId, String status)
            throws SQLException;
}

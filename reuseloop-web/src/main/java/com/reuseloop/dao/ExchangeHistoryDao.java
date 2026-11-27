package com.reuseloop.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.reuseloop.model.ExchangeHistory;

/**
 * Persistence boundary for the immutable exchange-history audit trail.
 */
public interface ExchangeHistoryDao {

    ExchangeHistory insert(Connection connection, long itemId, long reservationId,
            long ownerId, long recipientId, String exchangeType,
            boolean pickupCodeVerified, String notes, Instant exchangedAt)
            throws SQLException;

    Optional<ExchangeHistory> findById(long id);

    Optional<ExchangeHistory> findByReservation(long reservationId);

    List<ExchangeHistory> findByItem(long itemId);

    List<ExchangeHistory> findByUser(long userId);
}

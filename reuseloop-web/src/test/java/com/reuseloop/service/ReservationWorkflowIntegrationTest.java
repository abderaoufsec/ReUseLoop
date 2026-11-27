package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reuseloop.dao.JdbcClaimDao;
import com.reuseloop.dao.JdbcExchangeHistoryDao;
import com.reuseloop.dao.JdbcReservationDao;
import com.reuseloop.dao.JdbcResourceDao;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.Database;
import com.reuseloop.util.DatabaseConfig;
import com.reuseloop.util.JdbcTransactionRunner;

/**
 * End-to-end reservation workflow against PostgreSQL. Enabled only when the
 * database environment variables are configured.
 */
@EnabledIfEnvironmentVariable(named = DatabaseConfig.ENV_URL, matches = ".+")
class ReservationWorkflowIntegrationTest {

    private DataSource dataSource;
    private ReservationService service;
    private ResourceDao resourceDao;

    @BeforeEach
    void setUp() {
        dataSource = Database.getDataSource();
        resourceDao = new JdbcResourceDao(dataSource);
        service = new ReservationService(
                new JdbcTransactionRunner(dataSource),
                resourceDao,
                new JdbcClaimDao(dataSource),
                new JdbcReservationDao(dataSource),
                new JdbcExchangeHistoryDao(dataSource),
                Clock.systemUTC());
    }

    @Test
    void availableItemIsReservedAndReleasedToNextClaimant() throws SQLException {
        Fixture fixture = fixture();
        try {
            ClaimResult aliceResult = service.requestResource(
                    fixture.itemId, "May I borrow this?", fixture.alice);
            assertTrue(aliceResult.isReserved());
            assertEquals(ClaimStatus.APPROVED, aliceResult.claim().status());
            assertEquals("reserved", itemStatus(fixture.itemId));

            ClaimResult bobResult = service.requestResource(
                    fixture.itemId, null, fixture.bob);
            assertTrue(bobResult.isWaiting());
            assertEquals(ClaimStatus.PENDING, bobResult.claim().status());
            assertEquals(1, claimCount(fixture.itemId, "pending"));

            service.cancelReservation(aliceResult.reservation().id(), fixture.alice);

            assertEquals("reserved", itemStatus(fixture.itemId));
            assertEquals(2, claimCount(fixture.itemId, "approved"));
            assertEquals(0, claimCount(fixture.itemId, "pending"));

            Reservation active = activeReservation(fixture.itemId).orElseThrow();
            assertEquals(fixture.bob.id(), active.userId());
            assertEquals(ReservationStatus.ACTIVE, active.status());
        } finally {
            cleanup(fixture);
        }
    }

    @Test
    void expiredReservationPromotesNextClaimant() throws SQLException {
        Fixture fixture = fixture();
        try {
            ClaimResult aliceResult = service.requestResource(
                    fixture.itemId, null, fixture.alice);
            service.requestResource(fixture.itemId, null, fixture.bob);

            try (Connection connection = dataSource.getConnection();
                    PreparedStatement statement = connection.prepareStatement(
                            "UPDATE reservations SET created_at = now() - interval '2 hours', "
                            + "expires_at = now() - interval '1 minute' WHERE id = ?")) {
                statement.setLong(1, aliceResult.reservation().id());
                statement.executeUpdate();
            }

            assertTrue(service.expireDueReservations() >= 1);

            Reservation active = activeReservation(fixture.itemId).orElseThrow();
            assertEquals(fixture.bob.id(), active.userId());
            assertEquals("reserved", itemStatus(fixture.itemId));
        } finally {
            cleanup(fixture);
        }
    }

    @Test
    void pickupCodeFulfilsReservationAndWritesExchangeHistory() throws SQLException {
        Fixture fixture = fixture();
        try {
            ClaimResult result = service.requestResource(fixture.itemId,
                    "Please", fixture.alice);
            assertTrue(result.isReserved());
            assertNotNull(result.pickupCode());

            String storedHash = pickupCodeHash(result.reservation().id());
            assertFalse(result.pickupCode().equals(storedHash));

            assertThrows(PickupCodeException.class,
                    () -> service.fulfilReservation(
                            result.reservation().id(), "WRONG-CODE", null,
                            fixture.owner));
            assertEquals(1, pickupAttempts(result.reservation().id()));

            var exchange = service.fulfilReservation(
                    result.reservation().id(), result.pickupCode(),
                    "Handed over", fixture.owner);

            assertEquals(fixture.itemId, exchange.itemId());
            assertEquals(fixture.owner.id(), exchange.ownerId());
            assertEquals(fixture.alice.id(), exchange.recipientId());
            assertTrue(exchange.isPickupCodeVerified());
            assertEquals(1, exchangeCount(fixture.itemId));

            assertEquals("fulfilled", reservationStatus(result.reservation().id()));
            assertEquals("claimed", itemStatus(fixture.itemId));
            assertEquals(1, claimCount(fixture.itemId, "fulfilled"));
        } finally {
            cleanup(fixture);
        }
    }

    @Test
    void duplicatePendingClaimIsRejected() throws SQLException {
        Fixture fixture = fixture();
        try {
            service.requestResource(fixture.itemId, null, fixture.alice);
            service.requestResource(fixture.itemId, null, fixture.bob);

            assertThrows(ClaimConflictException.class,
                    () -> service.requestResource(fixture.itemId, null, fixture.bob));
            assertEquals(1, claimCount(fixture.itemId, "pending"));
        } finally {
            cleanup(fixture);
        }
    }

    @Test
    void pendingClaimBlocksResourceDeletion() throws SQLException {
        Fixture fixture = fixture();
        try {
            service.requestResource(fixture.itemId, null, fixture.alice);
            service.requestResource(fixture.itemId, null, fixture.bob);

            assertFalse(resourceDao.deleteById(fixture.itemId));
            assertNotNull(resourceDao.findById(fixture.itemId).orElse(null));
        } finally {
            cleanup(fixture);
        }
    }

    @Test
    void ownerCannotReserveOwnItem() throws SQLException {
        Fixture fixture = fixture();
        try {
            assertThrows(ReservationNotAllowedException.class,
                    () -> service.requestResource(fixture.itemId, null, fixture.owner));
            assertEquals(0, claimCount(fixture.itemId, "pending"));
        } finally {
            cleanup(fixture);
        }
    }

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private Fixture fixture() throws SQLException {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        long ownerId = insertUser("res-owner-" + suffix, "Owner",
                Role.STUDENT, "Computer Science");
        long aliceId = insertUser("res-alice-" + suffix, "Alice",
                Role.STUDENT, "Computer Science");
        long bobId = insertUser("res-bob-" + suffix, "Bob",
                Role.STUDENT, "Physics");
        long categoryId = insertCategory("Reservation Test " + suffix,
                "reservation-test-" + suffix);
        long itemId = insertItem(ownerId, categoryId, "Reservable item " + suffix);

        Instant now = Instant.now();
        return new Fixture(
                itemId,
                categoryId,
                new long[] { ownerId, aliceId, bobId },
                new User(ownerId, "res-owner-" + suffix + "@example.test",
                        "Owner", Role.STUDENT, UserStatus.ACTIVE,
                        "Computer Science", now),
                new User(aliceId, "res-alice-" + suffix + "@example.test",
                        "Alice", Role.STUDENT, UserStatus.ACTIVE,
                        "Computer Science", now),
                new User(bobId, "res-bob-" + suffix + "@example.test",
                        "Bob", Role.STUDENT, UserStatus.ACTIVE,
                        "Physics", now));
    }

    private long insertUser(String localPart, String name, Role role,
            String department) throws SQLException {

        String sql = """
                INSERT INTO users (email, password_hash, full_name, role, status, department)
                VALUES (?, 'test-hash', ?, ?, 'active', ?)
                RETURNING id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, localPart + "@example.test");
            statement.setString(2, name);
            statement.setString(3, role.name().toLowerCase());
            statement.setString(4, department);
            return returningId(statement);
        }
    }

    private long insertCategory(String name, String slug) throws SQLException {
        String sql = "INSERT INTO categories (name, slug) VALUES (?, ?) RETURNING id";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, slug);
            return returningId(statement);
        }
    }

    private long insertItem(long ownerId, long categoryId, String title)
            throws SQLException {

        String sql = """
                INSERT INTO items (owner_id, category_id, title, description,
                    item_condition, status, location, quantity)
                VALUES (?, ?, ?, 'Integration test item', 'good', 'available',
                    'Test lab', 1)
                RETURNING id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ownerId);
            statement.setLong(2, categoryId);
            statement.setString(3, title);
            return returningId(statement);
        }
    }

    private String itemStatus(long itemId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT status FROM items WHERE id = ?")) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    fail("Item not found: " + itemId);
                }
                return result.getString(1);
            }
        }
    }

    private long claimCount(long itemId, String status) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT COUNT(*) FROM claims WHERE item_id = ? AND status = ?")) {
            statement.setLong(1, itemId);
            statement.setString(2, status);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    private String pickupCodeHash(long reservationId) throws SQLException {
        return singleValue(
                "SELECT pickup_code_hash FROM reservations WHERE id = ?",
                reservationId, result -> result.getString(1));
    }

    private int pickupAttempts(long reservationId) throws SQLException {
        return singleValue(
                "SELECT pickup_code_attempts FROM reservations WHERE id = ?",
                reservationId, result -> result.getInt(1));
    }

    private String reservationStatus(long reservationId) throws SQLException {
        return singleValue(
                "SELECT status FROM reservations WHERE id = ?",
                reservationId, result -> result.getString(1));
    }

    private long exchangeCount(long itemId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT COUNT(*) FROM exchange_history WHERE item_id = ?")) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    private <T> T singleValue(String sql, long id,
            SqlReader<T> reader) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    fail("Expected a row for id " + id);
                }
                return reader.read(result);
            }
        }
    }

    @FunctionalInterface
    private interface SqlReader<T> {
        T read(ResultSet result) throws SQLException;
    }

    private java.util.Optional<Reservation> activeReservation(long itemId)
            throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT id FROM reservations WHERE item_id = ? AND status = 'active'")) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next()
                        ? new JdbcReservationDao(dataSource)
                                .findById(result.getLong(1))
                        : java.util.Optional.empty();
            }
        }
    }

    private static long returningId(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            if (!result.next()) {
                fail("INSERT ... RETURNING id produced no row");
            }
            return result.getLong(1);
        }
    }

    private void cleanup(Fixture fixture) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                execute(connection, "DELETE FROM exchange_history WHERE item_id = ?",
                        fixture.itemId);
                execute(connection, "DELETE FROM notifications WHERE item_id = ?",
                        fixture.itemId);
                execute(connection, "DELETE FROM reservations WHERE item_id = ?",
                        fixture.itemId);
                execute(connection, "DELETE FROM claims WHERE item_id = ?",
                        fixture.itemId);
                execute(connection, "DELETE FROM items WHERE id = ?",
                        fixture.itemId);
                execute(connection, "DELETE FROM categories WHERE id = ?",
                        fixture.categoryId);
                for (long userId : fixture.userIds) {
                    execute(connection, "DELETE FROM users WHERE id = ?", userId);
                }
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static void execute(Connection connection, String sql, long id)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    private record Fixture(long itemId, long categoryId, long[] userIds,
            User owner, User alice, User bob) {
    }
}

package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reuseloop.dao.JdbcClaimDao;
import com.reuseloop.dao.JdbcExchangeHistoryDao;
import com.reuseloop.dao.JdbcReservationDao;
import com.reuseloop.dao.JdbcResourceDao;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.Database;
import com.reuseloop.util.DatabaseConfig;
import com.reuseloop.util.JdbcTransactionRunner;

/**
 * Concurrency tests proving that the item row lock and partial unique index
 * allow exactly one active reservation.
 */
@EnabledIfEnvironmentVariable(named = DatabaseConfig.ENV_URL, matches = ".+")
class ReservationConcurrencyTest {

    private static final int CLAIMANTS = 8;

    private DataSource dataSource;
    private ReservationService service;

    @BeforeEach
    void setUp() {
        dataSource = Database.getDataSource();
        service = new ReservationService(
                new JdbcTransactionRunner(dataSource),
                new JdbcResourceDao(dataSource),
                new JdbcClaimDao(dataSource),
                new JdbcReservationDao(dataSource),
                new JdbcExchangeHistoryDao(dataSource),
                Clock.systemUTC());
    }

    @Test
    void concurrentClaimsProduceOneReservationAndFifoWaiters() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        long ownerId = insertUser("con-owner-" + suffix, "Owner");
        List<Long> claimantIds = new ArrayList<>();
        List<User> claimants = new ArrayList<>();
        for (int i = 0; i < CLAIMANTS; i++) {
            long id = insertUser("con-user-" + i + "-" + suffix, "User " + i);
            claimantIds.add(id);
            claimants.add(user(id, "con-user-" + i + "-" + suffix, "User " + i));
        }
        long categoryId = insertCategory("Concurrency " + suffix,
                "concurrency-" + suffix);
        long itemId = insertItem(ownerId, categoryId, "Concurrent item " + suffix);

        try {
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch ready = new CountDownLatch(CLAIMANTS);
            ExecutorService pool = Executors.newFixedThreadPool(CLAIMANTS);
            List<Future<ClaimResult>> futures = new ArrayList<>();
            AtomicInteger unexpected = new AtomicInteger();

            for (User claimant : claimants) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return service.requestResource(itemId, null, claimant);
                    } catch (RuntimeException exception) {
                        unexpected.incrementAndGet();
                        throw exception;
                    }
                }));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int reserved = 0;
            int waiting = 0;
            for (Future<ClaimResult> future : futures) {
                ClaimResult result = future.get(30, TimeUnit.SECONDS);
                if (result.isReserved()) {
                    reserved++;
                } else {
                    waiting++;
                }
            }
            pool.shutdownNow();

            assertEquals(0, unexpected.get());
            assertEquals(1, reserved);
            assertEquals(CLAIMANTS - 1, waiting);
            assertEquals(1, count(itemId, "reservations", "active"));
            assertEquals(1, count(itemId, "claims", "approved"));
            assertEquals(CLAIMANTS - 1, count(itemId, "claims", "pending"));
            assertEquals("reserved", itemStatus(itemId));
        } finally {
            cleanup(ownerId, claimantIds, categoryId, itemId);
        }
    }

    @Test
    void concurrentDuplicateClaimsBySameUserDoNotCreateDuplicates() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        long ownerId = insertUser("con-dup-owner-" + suffix, "Owner");
        long userId = insertUser("con-dup-user-" + suffix, "User");
        User user = user(userId, "con-dup-user-" + suffix, "User");
        long categoryId = insertCategory("Duplicate " + suffix,
                "duplicate-" + suffix);
        long itemId = insertItem(ownerId, categoryId, "Duplicate item " + suffix);

        try {
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(CLAIMANTS);
            List<Future<?>> futures = new ArrayList<>();

            for (int i = 0; i < CLAIMANTS; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        service.requestResource(itemId, null, user);
                    } catch (ReservationConflictException
                            | ClaimConflictException expected) {
                        // One request wins; the rest are rejected as duplicates.
                    }
                    return null;
                }));
            }

            start.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
            pool.shutdownNow();

            assertEquals(1, count(itemId, "reservations", "active"));
            assertEquals(0, count(itemId, "claims", "pending"));
            assertEquals(1, count(itemId, "claims", "approved"));
        } finally {
            cleanup(ownerId, List.of(userId), categoryId, itemId);
        }
    }

    private User user(long id, String localPart, String name) {
        return new User(id, localPart + "@example.test", name, Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", Instant.now());
    }

    private long insertUser(String localPart, String name) throws SQLException {
        String sql = """
                INSERT INTO users (email, password_hash, full_name, role, status, department)
                VALUES (?, 'test-hash', ?, 'student', 'active', 'Computer Science')
                RETURNING id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, localPart + "@example.test");
            statement.setString(2, name);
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
                VALUES (?, ?, ?, 'Concurrency test item', 'good', 'available',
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

    private long count(long itemId, String table, String status)
            throws SQLException {
        if (!"reservations".equals(table) && !"claims".equals(table)) {
            throw new IllegalArgumentException("Unsupported table: " + table);
        }
        String sql = "SELECT COUNT(*) FROM " + table
                + " WHERE item_id = ? AND status = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            statement.setString(2, status);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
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

    private static long returningId(PreparedStatement statement)
            throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            if (!result.next()) {
                fail("INSERT ... RETURNING id produced no row");
            }
            return result.getLong(1);
        }
    }

    private void cleanup(long ownerId, List<Long> claimantIds, long categoryId,
            long itemId) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                execute(connection, "DELETE FROM exchange_history WHERE item_id = ?", itemId);
                execute(connection, "DELETE FROM notifications WHERE item_id = ?", itemId);
                execute(connection, "DELETE FROM reservations WHERE item_id = ?", itemId);
                execute(connection, "DELETE FROM claims WHERE item_id = ?", itemId);
                execute(connection, "DELETE FROM items WHERE id = ?", itemId);
                execute(connection, "DELETE FROM categories WHERE id = ?", categoryId);
                execute(connection, "DELETE FROM users WHERE id = ?", ownerId);
                for (long id : claimantIds) {
                    execute(connection, "DELETE FROM users WHERE id = ?", id);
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
}

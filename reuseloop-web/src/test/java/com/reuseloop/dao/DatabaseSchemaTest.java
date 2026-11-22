package com.reuseloop.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reuseloop.util.Database;
import com.reuseloop.util.DatabaseConfig;

/**
 * Integration tests against the configured PostgreSQL database.
 *
 * <p>They are enabled only when {@code REUSELOOP_DB_URL} is present. The schema
 * must have been applied with {@code database/01_schema.sql}. They never
 * modify persistent data: the reservation test uses a transaction that is
 * always rolled back.</p>
 */
@EnabledIfEnvironmentVariable(named = DatabaseConfig.ENV_URL, matches = ".+")
class DatabaseSchemaTest {

    private static final Set<String> REQUIRED_TABLES = Set.of(
            "users",
            "categories",
            "items",
            "claims",
            "reservations",
            "notifications",
            "exchange_history");

    private static final Set<String> REQUIRED_FOREIGN_KEYS = Set.of(
            "fk_items_owner",
            "fk_items_category",
            "fk_claims_item",
            "fk_claims_claimant",
            "fk_claims_decided_by",
            "fk_reservations_item",
            "fk_reservations_user",
            "fk_reservations_claim",
            "fk_exchange_item",
            "fk_exchange_reservation",
            "fk_exchange_owner",
            "fk_exchange_recipient",
            "fk_notifications_user",
            "fk_notifications_item",
            "fk_notifications_reservation");

    @Test
    void connectsToPostgreSql() throws SQLException {
        try (Connection connection = Database.getConnection()) {
            assertTrue(connection.isValid(5));
            assertEquals("PostgreSQL",
                    connection.getMetaData().getDatabaseProductName());
            assertEquals("reuseloop", connection.getCatalog());
        }
    }

    @Test
    void schemaContainsRequiredTables() throws SQLException {
        Set<String> actual = new HashSet<>();

        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_type = 'BASE TABLE'
                        """);
                ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                actual.add(result.getString("table_name"));
            }
        }

        Set<String> missing = new HashSet<>(REQUIRED_TABLES);
        missing.removeAll(actual);

        assertTrue(missing.isEmpty(), () -> "Missing tables: " + missing);
    }

    @Test
    void schemaContainsExpectedForeignKeys() throws SQLException {
        Set<String> actual = new HashSet<>();

        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT conname
                        FROM pg_constraint
                        WHERE connamespace = 'public'::regnamespace
                          AND contype = 'f'
                        """);
                ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                actual.add(result.getString("conname"));
            }
        }

        Set<String> missing = new HashSet<>(REQUIRED_FOREIGN_KEYS);
        missing.removeAll(actual);

        assertTrue(missing.isEmpty(), () -> "Missing foreign keys: " + missing);
    }

    @Test
    void criticalPartialIndexesExist() throws SQLException {
        String activeReservationIndex = indexDefinition(
                "ux_reservations_one_active_per_item");
        String pendingClaimIndex = indexDefinition(
                "ux_claims_pending_item_claimant");
        String fifoIndex = indexDefinition("ix_claims_item_fifo");

        assertNotNull(activeReservationIndex);
        assertTrue(activeReservationIndex.startsWith("CREATE UNIQUE INDEX"));
        assertTrue(activeReservationIndex.contains("WHERE"));
        assertTrue(activeReservationIndex.contains("'active'"));

        assertNotNull(pendingClaimIndex);
        assertTrue(pendingClaimIndex.startsWith("CREATE UNIQUE INDEX"));
        assertTrue(pendingClaimIndex.contains("WHERE"));
        assertTrue(pendingClaimIndex.contains("'pending'"));

        assertNotNull(fifoIndex);
        assertTrue(fifoIndex.contains("created_at"));
    }

    @Test
    void oneActiveReservationPerItemIsEnforcedByDatabase() throws SQLException {
        UUID suffix = UUID.randomUUID();
        String email = "schema-test-" + suffix + "@example.test";
        String categoryName = "Schema Test " + suffix;
        String categorySlug = "schema-test-" + suffix;

        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long ownerId = insertReturningId(
                        connection,
                        """
                        INSERT INTO users (email, password_hash, full_name)
                        VALUES (?, 'test-hash', 'Schema Test Owner')
                        RETURNING id
                        """,
                        email);

                long categoryId = insertReturningId(
                        connection,
                        """
                        INSERT INTO categories (name, slug)
                        VALUES (?, ?)
                        RETURNING id
                        """,
                        categoryName,
                        categorySlug);

                long itemId = insertReturningId(
                        connection,
                        """
                        INSERT INTO items (owner_id, category_id, title, description)
                        VALUES (?, ?, 'Schema Test Item', 'Transaction-only test item')
                        RETURNING id
                        """,
                        ownerId,
                        categoryId);

                insertReservation(connection, itemId, ownerId);

                SQLException conflict = assertThrows(
                        SQLException.class,
                        () -> insertReservation(connection, itemId, ownerId));

                assertEquals("23505", conflict.getSQLState());
                assertTrue(conflict.getMessage()
                        .contains("ux_reservations_one_active_per_item"));
            } finally {
                connection.rollback();
            }
        }
    }

    private static void insertReservation(
            Connection connection, long itemId, long userId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                """
                INSERT INTO reservations (item_id, user_id, status)
                VALUES (?, ?, 'active')
                """)) {
            statement.setLong(1, itemId);
            statement.setLong(2, userId);
            statement.executeUpdate();
        }
    }

    private static long insertReturningId(
            Connection connection, String sql, Object... parameters)
            throws SQLException {

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next(), "INSERT ... RETURNING id produced no row");
                return result.getLong(1);
            }
        }
    }

    private static String indexDefinition(String indexName) throws SQLException {
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT indexdef
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname = ?
                        """)) {
            statement.setString(1, indexName);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getString("indexdef") : null;
            }
        }
    }
}

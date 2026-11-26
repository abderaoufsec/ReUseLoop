package com.reuseloop.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.util.Database;
import com.reuseloop.util.DatabaseConfig;

/**
 * Integration tests for {@link JdbcResourceDao} against the configured
 * PostgreSQL database. Enabled only when {@code REUSELOOP_DB_URL} is present.
 * Each test cleans up the rows it inserts.
 */
@EnabledIfEnvironmentVariable(named = DatabaseConfig.ENV_URL, matches = ".+")
class JdbcResourceDaoIntegrationTest {

    private ResourceDao dao;

    @BeforeEach
    void setUp() {
        dao = new JdbcResourceDao(Database.getDataSource());
    }

    @Test
    void insertAndFindByIdRoundTrip() throws SQLException {
        long ownerId = insertUser("dao-owner-" + uuid(), "DAO Owner", "student",
                "Computer Science");
        long categoryId = insertCategory("DAO Category " + uuid(),
                "dao-category-" + uuid());

        Resource resource = new Resource(0, ownerId, categoryId, "DAO Title",
                "DAO description", "good", "available", "Room 101", 3, null,
                null, null, null, null);

        Resource created = dao.insert(resource);

        assertNotNull(created.id());
        assertEquals("available", created.status());

        Resource found = dao.findById(created.id()).orElseThrow();
        assertEquals("DAO Title", found.title());
        assertEquals(3, found.quantity());
        assertEquals("Computer Science", found.ownerDepartment());
        assertNotNull(found.categoryName());

        cleanup(new long[] { ownerId }, new long[] { created.id() }, categoryId);
    }

    @Test
    void updateAndDelete() throws SQLException {
        long ownerId = insertUser("dao-updater-" + uuid(), "DAO Updater",
                "student", "Computer Science");
        long categoryId = insertCategory("DAO Cat " + uuid(), "dao-cat");

        Resource created = dao.insert(new Resource(0, ownerId, categoryId, "V1",
                "Desc", "good", "available", "Loc", 1, null, null, null, null,
                null));

        Resource updated = new Resource(created.id(), ownerId, categoryId, "V2",
                "Desc two", "like_new", "available", "Loc two", 7, null,
                created.createdAt(), created.updatedAt(), "Books",
                "Computer Science");
        assertEquals(1, dao.update(updated));

        Resource found = dao.findById(created.id()).orElseThrow();
        assertEquals("V2", found.title());
        assertEquals(7, found.quantity());

        assertTrue(dao.deleteById(created.id()));
        assertNull(dao.findById(created.id()).orElse(null));

        cleanup(new long[] { ownerId }, new long[] { created.id() }, categoryId);
    }

    @Test
    void deleteRejectedWithActiveReservation() throws SQLException {
        long ownerId = insertUser("dao-res-" + uuid(), "DAO Res", "student",
                "Computer Science");
        long categoryId = insertCategory("DAO Cat R" + uuid(), "dao-cat-r");

        Resource created = dao.insert(new Resource(0, ownerId, categoryId, "R",
                "Desc", "good", "available", "Loc", 1, null, null, null, null,
                null));

        insertReservation(created.id(), ownerId);

        assertFalse(dao.deleteById(created.id()));
        assertNotNull(dao.findById(created.id()).orElse(null));

        cleanup(new long[] { ownerId }, new long[] { created.id() }, categoryId);
    }

    @Test
    void deleteRejectedWithExchangeHistory() throws SQLException {
        long ownerId = insertUser("dao-ex-" + uuid(), "DAO Ex", "student",
                "Computer Science");
        long recipientId = insertUser("dao-ex-recipient-" + uuid(), "DAO Recipient",
                "student", "Physics");
        long categoryId = insertCategory("DAO Cat E" + uuid(), "dao-cat-e");

        Resource created = dao.insert(new Resource(0, ownerId, categoryId, "E",
                "Desc", "good", "available", "Loc", 1, null, null, null, null,
                null));

        long reservationId = insertReservation(created.id(), ownerId);
        insertExchangeHistory(created.id(), reservationId, ownerId, recipientId);

        assertFalse(dao.deleteById(created.id()));
        assertNotNull(dao.findById(created.id()).orElse(null));

        cleanup(new long[] { ownerId, recipientId }, new long[] { created.id() },
                categoryId);
    }

    @Test
    void findByOwnerAndCountAndPage() throws SQLException {
        long ownerId = insertUser("dao-page-" + uuid(), "DAO Page", "student",
                "Computer Science");
        long otherId = insertUser("dao-other-" + uuid(), "DAO Other", "student",
                "Physics");
        long categoryId = insertCategory("DAO Cat P" + uuid(), "dao-cat-p");

        Resource alpha = dao.insert(new Resource(0, ownerId, categoryId, "Alpha Item",
                "Books description", "good", "available", "Loc", 1, null,
                null, null, null, null));
        Resource beta = dao.insert(new Resource(0, ownerId, categoryId, "Beta Item",
                "Electronics description", "like_new", "available", "Loc", 2,
                null, null, null, null, null));
        dao.insert(new Resource(0, otherId, categoryId, "Other Item", "Desc",
                "good", "available", "Loc", 1, null, null, null, null, null));

        assertEquals(2, dao.count(countAll(null, null, null, null, ownerId)));
        assertEquals(1, dao.count(countAll(null, null, null, null, otherId)));

        List<Resource> page = dao.findPage(countAll("Alpha", null, null, null,
                ownerId, 0, 10));
        assertEquals(1, page.size());
        assertEquals("Alpha Item", page.get(0).title());

        cleanup(new long[] { ownerId, otherId },
                new long[] { alpha.id(), beta.id() }, categoryId);
    }

    @Test
    void searchFiltersAcrossCategoryConditionStatusAndDepartment() throws SQLException {
        String department = "DAO Department " + uuid();
        long staffDeptOwner = insertUser("dao-filter-cs-" + uuid(), "CS Owner",
                "student", department);
        long physicsOwner = insertUser("dao-filter-phy-" + uuid(), "Physics Owner",
                "student", department);
        long catA = insertCategory("DAO Filter A " + uuid(), "dao-filter-a");
        long catB = insertCategory("DAO Filter B " + uuid(), "dao-filter-b");

        Resource laptop = dao.insert(new Resource(0, staffDeptOwner, catA,
                "Alpha Laptop", "A fast laptop", "good", "available", "Lab", 1,
                null, null, null, null, null));
        Resource cotton = dao.insert(new Resource(0, staffDeptOwner, catA,
                "100% Cotton", "Literal percent sign", "good", "available", "Lab",
                1, null, null, null, null, null));
        Resource otherCotton = dao.insert(new Resource(0, physicsOwner, catB,
                "100X Cotton", "Should not match a literal percent search", "good",
                "available", "Lab", 1, null, null, null, null, null));
        Resource beta = dao.insert(new Resource(0, physicsOwner, catB,
                "Beta Chair", "A chair", "good", "available", "Hall", 1,
                null, null, null, null, null));

        dao.update(new Resource(beta.id(), physicsOwner, catB, beta.title(),
                beta.description(), beta.itemCondition(), "withdrawn", beta.location(),
                beta.quantity(), null, beta.createdAt(), beta.updatedAt(),
                "DAO Filter B", department));

        try {
            assertEquals(2, dao.count(new ResourceCriteria(
                    null, catA, null, null, null, null, 0, 100)));
            assertEquals(2, dao.count(new ResourceCriteria(
                    null, null, "good", null, null, staffDeptOwner, 0, 100)));
            assertEquals(1, dao.count(new ResourceCriteria(
                    null, null, null, "withdrawn", null, physicsOwner, 0, 100)));
            assertEquals(4, dao.count(new ResourceCriteria(
                    null, null, null, null, department, null, 0, 100)));

            // The percent sign must be treated literally, not as a wildcard.
            List<Resource> literalPercent = dao.findPage(new ResourceCriteria(
                    "100%", null, null, null, null, null, 0, 100));
            assertEquals(1, literalPercent.size());
            assertEquals("100% Cotton", literalPercent.get(0).title());

            // Offset paging over a deterministic newest-first ordering.
            List<Resource> firstPage = dao.findPage(new ResourceCriteria(
                    null, catA, null, null, null, null, 0, 1));
            List<Resource> secondPage = dao.findPage(new ResourceCriteria(
                    null, catA, null, null, null, null, 1, 1));
            assertEquals(1, firstPage.size());
            assertEquals(1, secondPage.size());
            assertFalse(firstPage.get(0).id() == secondPage.get(0).id());
        } finally {
            cleanup(new long[] { staffDeptOwner, physicsOwner },
                    new long[] { laptop.id(), cotton.id(), otherCotton.id(), beta.id() },
                    catA);
            cleanup(new long[] {}, new long[] {}, catB);
        }
    }

    @Test
    void categoryExists() throws SQLException {
        long categoryId = insertCategory("DAO Exists" + uuid(),
                "dao-exists-" + uuid());

        assertTrue(dao.categoryExists(categoryId));
        assertFalse(dao.categoryExists(999999L));

        cleanup(new long[] {}, new long[] {}, categoryId);
    }

    @Test
    void findAllCategories() throws SQLException {
        List<Category> categories = dao.findAllCategories();
        assertFalse(categories.isEmpty());
        assertTrue(categories.stream().anyMatch(c -> "Books".equals(c.name())));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static long insertUser(String email, String fullName, String role,
            String department) throws SQLException {

        if (!email.contains("@")) {
            email = email + "@example.test";
        }
        String sql = """
                INSERT INTO users (email, password_hash, full_name, role, status, department)
                VALUES (?, 'hash', ?, ?, 'active', ?)
                RETURNING id
                """;
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);
            statement.setString(2, fullName);
            statement.setString(3, role);
            statement.setString(4, department);

            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    fail("INSERT RETURNING id produced no row");
                }
                return result.getLong(1);
            }
        }
    }

    private static long insertCategory(String name, String slug)
            throws SQLException {

        slug = slug + "-" + uuid();
        String sql = """
                INSERT INTO categories (name, slug)
                VALUES (?, ?)
                RETURNING id
                """;
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, name);
            statement.setString(2, slug);

            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    fail("INSERT RETURNING id produced no row");
                }
                return result.getLong(1);
            }
        }
    }

    private static long insertReservation(long itemId, long userId)
            throws SQLException {

        String sql = """
                INSERT INTO reservations (item_id, user_id, status)
                VALUES (?, ?, 'active')
                RETURNING id
                """;
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, itemId);
            statement.setLong(2, userId);

            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    fail("INSERT RETURNING id produced no row");
                }
                return result.getLong(1);
            }
        }
    }

    private static void insertExchangeHistory(long itemId, long reservationId,
            long ownerId, long recipientId) throws SQLException {

        String sql = """
                INSERT INTO exchange_history (item_id, reservation_id, owner_id, recipient_id)
                VALUES (?, ?, ?, ?)
                """;
        try (Connection connection = Database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, itemId);
            statement.setLong(2, reservationId);
            statement.setLong(3, ownerId);
            statement.setLong(4, recipientId);
            statement.executeUpdate();
        }
    }

    private static ResourceCriteria countAll(String keyword, Long categoryId,
            String condition, String status, Long ownerId) {
        return countAll(keyword, categoryId, condition, status, ownerId, 0, 100);
    }

    private static ResourceCriteria countAll(String keyword, Long categoryId,
            String condition, String status, Long ownerId, int offset, int limit) {

        return new ResourceCriteria(keyword, categoryId, condition, status,
                null, ownerId, offset, limit);
    }

    private static void cleanup(long[] userIds, long[] itemIds, long categoryId)
            throws SQLException {

        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                for (long itemId : itemIds) {
                    if (itemId <= 0) {
                        continue;
                    }
                    // exchange_history references reservations (RESTRICT), so
                    // remove it before the reservation.
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM exchange_history WHERE item_id = ?")) {
                        statement.setLong(1, itemId);
                        statement.executeUpdate();
                    }
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM reservations WHERE item_id = ?")) {
                        statement.setLong(1, itemId);
                        statement.executeUpdate();
                    }
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM items WHERE id = ?")) {
                        statement.setLong(1, itemId);
                        statement.executeUpdate();
                    }
                }
                // Remove any remaining items owned by the test users so the
                // users themselves can be deleted (owner FK is RESTRICT).
                for (long ownerId : userIds) {
                    if (ownerId <= 0) {
                        continue;
                    }
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM items WHERE owner_id = ?")) {
                        statement.setLong(1, ownerId);
                        statement.executeUpdate();
                    }
                }
                if (categoryId > 0) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM categories WHERE id = ?")) {
                        statement.setLong(1, categoryId);
                        statement.executeUpdate();
                    }
                }
                for (long ownerId : userIds) {
                    if (ownerId <= 0) {
                        continue;
                    }
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM users WHERE id = ?")) {
                        statement.setLong(1, ownerId);
                        statement.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static String uuid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}

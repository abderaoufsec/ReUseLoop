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

import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;

/**
 * JDBC implementation of {@link ResourceDao}.
 *
 * <p>Every statement uses bound parameters, which prevents SQL injection.
 * Each operation obtains a short-lived connection from the application
 * {@link DataSource}. The dynamic search query builds its {@code WHERE} clause
 * from trusted, service-supplied criteria only; raw user input is bound as a
 * parameter, never interpolated into SQL.</p>
 */
public final class JdbcResourceDao implements ResourceDao {

    private static final String BASE_COLUMNS =
            "i.id, i.owner_id, i.category_id, i.title, i.description, "
            + "i.item_condition, i.status, i.location, i.quantity, i.image_url, "
            + "i.created_at, i.updated_at";

    private static final String RETURNING_COLUMNS =
            "id, owner_id, category_id, title, description, item_condition, "
            + "status, location, quantity, image_url, created_at, updated_at";

    private static final String FULL_COLUMNS =
            BASE_COLUMNS + ", c.name AS category_name, u.department AS owner_department";

    private static final String FROM =
            "FROM items i "
            + "JOIN categories c ON c.id = i.category_id "
            + "JOIN users u ON u.id = i.owner_id";

    private final DataSource dataSource;

    public JdbcResourceDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public Resource insert(Resource resource) {
        Objects.requireNonNull(resource, "resource");

        String sql = """
                INSERT INTO items
                    (owner_id, category_id, title, description, item_condition,
                     status, location, quantity, image_url)
                VALUES (?, ?, ?, ?, ?, 'available', ?, ?, ?)
                RETURNING %s
                """.formatted(RETURNING_COLUMNS);

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            bindResource(statement, resource);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DataAccessException("Resource insert returned no row", null);
                }
                return mapBase(result);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not create the resource", exception);
        }
    }

    @Override
    public Optional<Resource> findById(long id) {
        String sql = "SELECT " + FULL_COLUMNS + " " + FROM + " WHERE i.id = ?";

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(mapFull(result)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not look up the resource", exception);
        }
    }

    @Override
    public int update(Resource resource) {
        Objects.requireNonNull(resource, "resource");

        String sql = """
                UPDATE items
                SET category_id = ?, title = ?, description = ?,
                    item_condition = ?, status = ?, location = ?,
                    quantity = ?, image_url = ?
                WHERE id = ?
                """;

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, resource.categoryId());
            statement.setString(2, resource.title());
            statement.setString(3, resource.description());
            statement.setString(4, resource.itemCondition());
            statement.setString(5, resource.status());
            statement.setString(6, resource.location());
            statement.setInt(7, resource.quantity());
            statement.setString(8, resource.imageUrl());
            statement.setLong(9, resource.id());

            return statement.executeUpdate();
        } catch (SQLException exception) {
            throw new DataAccessException("Could not update the resource", exception);
        }
    }

    @Override
    public boolean deleteById(long id) {
        try (Connection connection = dataSource.getConnection()) {

            // Lock the item row so a concurrent reservation or exchange cannot
            // be created between the safety check and the deletion.
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement lock = connection.prepareStatement(
                        "SELECT id FROM items WHERE id = ? FOR UPDATE")) {
                    lock.setLong(1, id);
                    if (!lock.executeQuery().next()) {
                        connection.rollback();
                        return false;
                    }
                }

                long reservations = countActiveReservations(connection, id);
                long pendingClaims = countPendingClaims(connection, id);
                long exchanges = countExchangeHistory(connection, id);

                if (reservations > 0 || pendingClaims > 0 || exchanges > 0) {
                    connection.rollback();
                    return false;
                }

                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM items WHERE id = ?")) {
                    delete.setLong(1, id);
                    delete.executeUpdate();
                }

                connection.commit();
                return true;
            } catch (RuntimeException | SQLException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                throw exception;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not delete the resource", exception);
        }
    }

    @Override
    public List<Resource> findByOwner(long ownerId) {
        ResourceCriteria criteria = new ResourceCriteria(
                null, null, null, null, null, ownerId, 0, 1000);
        return findPage(criteria);
    }

    @Override
    public long count(ResourceCriteria criteria) {
        Objects.requireNonNull(criteria, "criteria");

        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) " + FROM + " WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendWhere(sql, criteria, parameters);

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql.toString())) {

            bindParameters(statement, parameters);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not count resources", exception);
        }
    }

    @Override
    public List<Resource> findPage(ResourceCriteria criteria) {
        Objects.requireNonNull(criteria, "criteria");

        StringBuilder sql = new StringBuilder(
                "SELECT " + FULL_COLUMNS + " " + FROM + " WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendWhere(sql, criteria, parameters);

        sql.append(" ORDER BY i.created_at DESC, i.id DESC");
        sql.append(" LIMIT ? OFFSET ?");
        parameters.add(criteria.limit());
        parameters.add(criteria.offset());

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql.toString())) {

            bindParameters(statement, parameters);

            try (ResultSet result = statement.executeQuery()) {
                List<Resource> resources = new ArrayList<>();
                while (result.next()) {
                    resources.add(mapFull(result));
                }
                return resources;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load resources", exception);
        }
    }

    @Override
    public long countActiveReservations(long itemId) {
        try (Connection connection = dataSource.getConnection()) {
            return countActiveReservations(connection, itemId);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not count active reservations", exception);
        }
    }

    long countActiveReservations(Connection connection, long itemId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM reservations WHERE item_id = ? AND status = 'active'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    @Override
    public long countExchangeHistory(long itemId) {
        try (Connection connection = dataSource.getConnection()) {
            return countExchangeHistory(connection, itemId);
        } catch (SQLException exception) {
            throw new DataAccessException("Could not count exchange history", exception);
        }
    }

    long countPendingClaims(Connection connection, long itemId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM claims WHERE item_id = ? AND status = 'pending'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    long countExchangeHistory(Connection connection, long itemId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM exchange_history WHERE item_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, itemId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : 0L;
            }
        }
    }

    @Override
    public boolean categoryExists(long categoryId) {
        String sql = "SELECT COUNT(*) FROM categories WHERE id = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, categoryId);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getLong(1) > 0;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not look up the category", exception);
        }
    }

    @Override
    public List<Category> findAllCategories() {
        String sql = "SELECT id, name, slug FROM categories ORDER BY name";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {

            List<Category> categories = new ArrayList<>();
            while (result.next()) {
                categories.add(new Category(
                        result.getLong("id"),
                        result.getString("name"),
                        result.getString("slug")));
            }
            return categories;
        } catch (SQLException exception) {
            throw new DataAccessException("Could not load categories", exception);
        }
    }

    private static void appendWhere(
            StringBuilder sql, ResourceCriteria criteria, List<Object> parameters) {

        if (criteria.keyword() != null && !criteria.keyword().isBlank()) {
            String like = "%" + escapeLike(criteria.keyword()) + "%";
            sql.append(" AND (i.title ILIKE ? ESCAPE '\\' OR i.description ILIKE ? ESCAPE '\\')");
            parameters.add(like);
            parameters.add(like);
        }
        if (criteria.categoryId() != null) {
            sql.append(" AND i.category_id = ?");
            parameters.add(criteria.categoryId());
        }
        if (criteria.condition() != null && !criteria.condition().isBlank()) {
            sql.append(" AND i.item_condition = ?");
            parameters.add(criteria.condition());
        }
        if (criteria.status() != null && !criteria.status().isBlank()) {
            sql.append(" AND i.status = ?");
            parameters.add(criteria.status());
        }
        if (criteria.department() != null && !criteria.department().isBlank()) {
            sql.append(" AND u.department = ?");
            parameters.add(criteria.department());
        }
        if (criteria.ownerId() != null) {
            sql.append(" AND i.owner_id = ?");
            parameters.add(criteria.ownerId());
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static void bindParameters(PreparedStatement statement, List<Object> parameters)
            throws SQLException {

        for (int index = 0; index < parameters.size(); index++) {
            statement.setObject(index + 1, parameters.get(index));
        }
    }

    private static void bindResource(PreparedStatement statement, Resource resource)
            throws SQLException {

        statement.setLong(1, resource.ownerId());
        statement.setLong(2, resource.categoryId());
        statement.setString(3, resource.title());
        statement.setString(4, resource.description());
        statement.setString(5, resource.itemCondition());
        statement.setString(6, resource.location());
        statement.setInt(7, resource.quantity());
        statement.setString(8, resource.imageUrl());
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Resource mapBase(ResultSet result) throws SQLException {
        return new Resource(
                result.getLong("id"),
                result.getLong("owner_id"),
                result.getLong("category_id"),
                result.getString("title"),
                result.getString("description"),
                result.getString("item_condition"),
                result.getString("status"),
                result.getString("location"),
                result.getInt("quantity"),
                result.getString("image_url"),
                toInstant(result.getTimestamp("created_at")),
                toInstant(result.getTimestamp("updated_at")),
                null,
                null);
    }

    private static Resource mapFull(ResultSet result) throws SQLException {
        Resource base = mapBase(result);
        return new Resource(
                base.id(), base.ownerId(), base.categoryId(), base.title(),
                base.description(), base.itemCondition(), base.status(),
                base.location(), base.quantity(), base.imageUrl(),
                base.createdAt(), base.updatedAt(),
                result.getString("category_name"),
                result.getString("owner_department"));
    }

}

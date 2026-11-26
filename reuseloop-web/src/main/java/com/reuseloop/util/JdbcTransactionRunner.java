package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

import javax.sql.DataSource;

import com.reuseloop.dao.DataAccessException;

/**
 * JDBC transaction runner using the application {@link DataSource}.
 *
 * <p>Spring-style data access is deliberately avoided; the assignment requires
 * explicit JDBC transaction boundaries. Callers run at PostgreSQL's default
 * READ COMMITTED isolation unless they explicitly change it; the reservation
 * workflow relies on {@code SELECT ... FOR UPDATE} instead of a wider
 * isolation level.</p>
 */
public final class JdbcTransactionRunner implements TransactionRunner {

    private final DataSource dataSource;

    public JdbcTransactionRunner(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public <T> T inTransaction(TransactionWork<T> work) {
        Objects.requireNonNull(work, "work");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } catch (SQLException exception) {
                rollback(connection, exception);
                throw new DataAccessException("The database transaction failed", exception);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("Could not open a database transaction", exception);
        }
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
        }
    }
}

package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import com.reuseloop.dao.DataAccessException;

/**
 * Runs a block of database work in one transaction: commit on success,
 * rollback on failure.
 */
public class JdbcTransactionRunner implements TransactionRunner {

    private final DataSource dataSource;

    public JdbcTransactionRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public <T> T inTransaction(TransactionWork<T> work) {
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

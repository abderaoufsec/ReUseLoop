package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

/**
 * Gives the rest of the application one shared connection pool.
 * The pool is created the first time it is needed.
 */
public final class Database {

    private static DataSource dataSource;

    private Database() {
    }

    public static synchronized DataSource getDataSource() {
        if (dataSource == null) {
            dataSource = createDataSource();
        }
        return dataSource;
    }

    public static Connection getConnection() throws SQLException {
        return getDataSource().getConnection();
    }

    private static DataSource createDataSource() {
        try {
            DatabaseConfig config = DatabaseConfig.fromEnvironment();
            return DataSourceFactory.create(config);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Database is not configured: " + exception.getMessage(),
                    exception);
        }
    }
}

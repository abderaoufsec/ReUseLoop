package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

/**
 * Lazy application-wide access point for the configured {@link DataSource}.
 *
 * <p>DAOs will depend on {@link DataSource} or obtain connections through this
 * class, so the underlying implementation can be swapped for a pooled
 * DataSource without touching business code.</p>
 */
public final class Database {

    private static final Object LOCK = new Object();

    private static volatile DataSource dataSource;

    private Database() {
    }

    public static DataSource getDataSource() {
        DataSource current = dataSource;
        if (current == null) {
            synchronized (LOCK) {
                current = dataSource;
                if (current == null) {
                    current = createDataSource();
                    dataSource = current;
                }
            }
        }
        return current;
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

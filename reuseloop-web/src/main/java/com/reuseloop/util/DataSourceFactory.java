package com.reuseloop.util;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Creates the shared HikariCP connection pool. Reusing a small pool is much
 * faster than opening a new database connection for every request.
 */
public final class DataSourceFactory {

    private static final int CONNECT_TIMEOUT_SECONDS = 5;
    private static final int SOCKET_TIMEOUT_SECONDS = 30;

    private DataSourceFactory() {
    }

    public static DataSource create(DatabaseConfig config) {
        HikariConfig pool = new HikariConfig();
        pool.setJdbcUrl(config.url());
        // Explicit loading is required when the PostgreSQL driver lives in a
        // Tomcat web-application class loader rather than the common loader.
        pool.setDriverClassName("org.postgresql.Driver");
        pool.setUsername(config.username());
        pool.setPassword(config.password());
        pool.setPoolName("reuseloop-db");
        pool.setMaximumPoolSize(10);
        pool.setMinimumIdle(1);
        pool.setConnectionTimeout(CONNECT_TIMEOUT_SECONDS * 1_000L);
        pool.setValidationTimeout(CONNECT_TIMEOUT_SECONDS * 1_000L);
        pool.setKeepaliveTime(120_000L);
        pool.addDataSourceProperty("ApplicationName", "reuseloop");
        pool.addDataSourceProperty("currentSchema", "public");
        pool.addDataSourceProperty("connectTimeout", CONNECT_TIMEOUT_SECONDS);
        pool.addDataSourceProperty("socketTimeout", SOCKET_TIMEOUT_SECONDS);
        return new HikariDataSource(pool);
    }
}

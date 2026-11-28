package com.reuseloop.util;

import java.util.Objects;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Creates the application's {@link DataSource}.
 *
 * <p>A bounded HikariCP pool makes connection reuse safe under concurrent
 * servlet traffic while keeping the DAO contract as plain {@link DataSource}.</p>
 */
public final class DataSourceFactory {

    private static final int CONNECT_TIMEOUT_SECONDS = 5;
    private static final int SOCKET_TIMEOUT_SECONDS = 30;

    private DataSourceFactory() {
    }

    public static DataSource create(DatabaseConfig config) {
        Objects.requireNonNull(config, "config");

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

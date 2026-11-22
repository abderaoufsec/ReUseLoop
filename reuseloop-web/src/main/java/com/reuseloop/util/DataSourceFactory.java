package com.reuseloop.util;

import java.util.Objects;

import javax.sql.DataSource;

import org.postgresql.ds.PGSimpleDataSource;

/**
 * Creates the application's {@link DataSource}.
 *
 * <p>The PostgreSQL driver's {@code PGSimpleDataSource} is used deliberately
 * for this milestone: it is a standard {@link DataSource} implementation with
 * no extra dependency. A pooling DataSource can replace it later without
 * changing DAO code, because every DAO depends only on {@link DataSource}.</p>
 */
public final class DataSourceFactory {

    private static final int CONNECT_TIMEOUT_SECONDS = 5;
    private static final int SOCKET_TIMEOUT_SECONDS = 30;

    private DataSourceFactory() {
    }

    public static DataSource create(DatabaseConfig config) {
        Objects.requireNonNull(config, "config");

        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(config.url());
        dataSource.setUser(config.username());
        dataSource.setPassword(config.password());
        dataSource.setApplicationName("reuseloop");
        dataSource.setCurrentSchema("public");
        dataSource.setConnectTimeout(CONNECT_TIMEOUT_SECONDS);
        dataSource.setSocketTimeout(SOCKET_TIMEOUT_SECONDS);

        return dataSource;
    }
}

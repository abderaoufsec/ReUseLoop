package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Work executed inside a single JDBC transaction.
 */
@FunctionalInterface
public interface TransactionWork<T> {

    T execute(Connection connection) throws SQLException;
}

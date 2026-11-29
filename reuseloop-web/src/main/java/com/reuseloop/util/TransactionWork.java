package com.reuseloop.util;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * The database work to run inside one transaction.
 */
@FunctionalInterface
public interface TransactionWork<T> {

    T execute(Connection connection) throws SQLException;
}

package com.reuseloop.util;

/**
 * Small abstraction over transaction boundaries. Services own transactions;
 * DAOs receive the active connection.
 */
public interface TransactionRunner {

    <T> T inTransaction(TransactionWork<T> work);
}

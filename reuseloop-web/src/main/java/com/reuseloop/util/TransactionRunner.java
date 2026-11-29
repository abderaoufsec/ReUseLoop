package com.reuseloop.util;

/**
 * Lets a service run several DAO calls as one transaction.
 */
public interface TransactionRunner {

    <T> T inTransaction(TransactionWork<T> work);
}

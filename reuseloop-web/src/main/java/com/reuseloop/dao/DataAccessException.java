package com.reuseloop.dao;

/**
 * Unchecked exception for unexpected persistence failures. The message is
 * intentionally generic; the SQL cause stays available for server-side logs.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}

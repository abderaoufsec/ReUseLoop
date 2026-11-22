package com.reuseloop.dao;

/**
 * Raised when a registration attempts to reuse an existing e-mail address.
 */
public class DuplicateEmailException extends DataAccessException {

    private static final long serialVersionUID = 1L;

    public DuplicateEmailException(Throwable cause) {
        super("An account with this e-mail address already exists", cause);
    }
}

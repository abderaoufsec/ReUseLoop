package com.reuseloop.service;

/**
 * Thrown when a claim does not exist.
 */
public class ClaimNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ClaimNotFoundException(String message) {
        super(message);
    }
}

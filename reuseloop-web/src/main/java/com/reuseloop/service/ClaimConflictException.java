package com.reuseloop.service;

/**
 * Thrown when a claim is missing or no longer pending.
 */
public class ClaimConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ClaimConflictException(String message) {
        super(message);
    }
}

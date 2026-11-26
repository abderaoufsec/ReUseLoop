package com.reuseloop.service;

/**
 * Thrown when a claim or reservation cannot be created or changed because of
 * an existing active hold or a terminal state.
 */
public class ReservationConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReservationConflictException(String message) {
        super(message);
    }
}

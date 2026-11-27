package com.reuseloop.service;

/**
 * Thrown when a pickup code is missing, expired, exhausted or does not match
 * the active reservation.
 */
public class PickupCodeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PickupCodeException(String message) {
        super(message);
    }
}

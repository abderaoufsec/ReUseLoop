package com.reuseloop.service;

/**
 * Thrown when a reservation does not exist.
 */
public class ReservationNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReservationNotFoundException(String message) {
        super(message);
    }
}

package com.reuseloop.service;

/**
 * Thrown when an item may not currently be claimed or reserved.
 */
public class ReservationNotAllowedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReservationNotAllowedException(String message) {
        super(message);
    }
}

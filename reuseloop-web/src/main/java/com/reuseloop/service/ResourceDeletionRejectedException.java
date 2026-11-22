package com.reuseloop.service;

/**
 * Thrown when a resource cannot be deleted because it has active
 * reservations or exchange history. The safe business rule preserves records
 * that are referenced by completed or in-progress exchanges.
 */
public class ResourceDeletionRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ResourceDeletionRejectedException(String message) {
        super(message);
    }
}

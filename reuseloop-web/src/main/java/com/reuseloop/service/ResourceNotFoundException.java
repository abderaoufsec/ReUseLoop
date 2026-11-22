package com.reuseloop.service;

/**
 * Thrown when a requested resource does not exist. Controllers map this to an
 * HTTP 404 response.
 */
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException(String message) {
        super(message);
    }
}

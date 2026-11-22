package com.reuseloop.service;

/**
 * Thrown when the current user is not permitted to perform a resource
 * operation. Controllers map this to an HTTP 403 response. The decision is
 * always based on the server-side session user, never on browser input.
 */
public class AuthorizationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AuthorizationException(String message) {
        super(message);
    }
}

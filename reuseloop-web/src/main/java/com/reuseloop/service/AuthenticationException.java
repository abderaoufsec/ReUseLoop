package com.reuseloop.service;

/**
 * Generic authentication failure. The message deliberately does not reveal
 * whether the e-mail exists, whether the password was wrong, or whether the
 * account is suspended.
 */
public class AuthenticationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AuthenticationException() {
        super("Invalid e-mail address or password");
    }
}

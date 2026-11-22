package com.reuseloop.util;

import java.util.Objects;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import com.reuseloop.model.User;

/**
 * Centralized session handling for authentication.
 *
 * <p>Login always discards the pre-authentication session and creates a new
 * one. This prevents session fixation, because any identifier known before
 * login is no longer valid afterwards.</p>
 */
public final class AuthSession {

    public static final String USER_ATTRIBUTE = "authUser";
    public static final int MAX_INACTIVE_SECONDS = 30 * 60;

    private AuthSession() {
    }

    public static void login(HttpServletRequest request, User user) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(user, "user");

        HttpSession existing = request.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }

        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval(MAX_INACTIVE_SECONDS);
        session.setAttribute(USER_ATTRIBUTE, user);
        CsrfToken.getOrCreate(session);
    }

    public static Optional<User> currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }

        Object value = session.getAttribute(USER_ATTRIBUTE);
        if (value instanceof User user && user.status().isActive()) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public static boolean isAuthenticated(HttpServletRequest request) {
        return currentUser(request).isPresent();
    }

    public static void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}

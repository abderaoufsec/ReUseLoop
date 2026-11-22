package com.reuseloop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.support.TestHttp;

class AuthSessionTest {

    @Test
    void loginInvalidatesOldSessionAndStoresUserInFreshSession() {
        AtomicBoolean oldInvalidated = new AtomicBoolean();
        Map<String, Object> oldAttributes = new HashMap<>();
        oldAttributes.put(AuthSession.USER_ATTRIBUTE, "attacker-controlled");
        HttpSession oldSession = TestHttp.session(
                oldAttributes, oldInvalidated, new AtomicInteger());

        Map<String, Object> newAttributes = new HashMap<>();
        AtomicInteger maxInactive = new AtomicInteger();
        HttpSession newSession = TestHttp.session(
                newAttributes, new AtomicBoolean(), maxInactive);

        HttpServletRequest request = TestHttp.proxy(
                HttpServletRequest.class, (proxy, method, args) -> {
                    if ("getSession".equals(method.getName())) {
                        boolean create = (Boolean) args[0];
                        return create ? newSession : oldSession;
                    }
                    return TestHttp.defaultValue(method.getReturnType());
                });

        User user = user(UserStatus.ACTIVE);

        AuthSession.login(request, user);

        assertTrue(oldInvalidated.get(),
                "The pre-login session must be invalidated");
        assertEquals(user, newAttributes.get(AuthSession.USER_ATTRIBUTE));
        assertEquals(AuthSession.MAX_INACTIVE_SECONDS, maxInactive.get());
        assertNotNull(newAttributes.get(CsrfToken.SESSION_ATTRIBUTE),
                "A new CSRF token must be created for the fresh session");
        assertNotEquals("attacker-controlled",
                newAttributes.get(AuthSession.USER_ATTRIBUTE));
    }

    @Test
    void currentUserIsEmptyWithoutSessionOrForSuspendedUser() {
        HttpServletRequest noSession = TestHttp.request(
                null, Map.of());
        assertFalse(AuthSession.isAuthenticated(noSession));

        Map<String, Object> attributes = new HashMap<>();
        attributes.put(AuthSession.USER_ATTRIBUTE, user(UserStatus.SUSPENDED));
        HttpServletRequest suspended = TestHttp.request(
                TestHttp.session(attributes), Map.of());

        assertFalse(AuthSession.isAuthenticated(suspended));
        assertTrue(AuthSession.currentUser(suspended).isEmpty());
    }

    @Test
    void currentUserReturnsActiveSessionUser() {
        User user = user(UserStatus.ACTIVE);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(AuthSession.USER_ATTRIBUTE, user);

        HttpServletRequest request = TestHttp.request(
                TestHttp.session(attributes), Map.of());

        assertTrue(AuthSession.isAuthenticated(request));
        assertEquals(user, AuthSession.currentUser(request).orElseThrow());
    }

    @Test
    void logoutInvalidatesTheSession() {
        AtomicBoolean invalidated = new AtomicBoolean();
        HttpSession session = TestHttp.session(
                new HashMap<>(), invalidated, new AtomicInteger());

        HttpServletRequest request = TestHttp.request(session, Map.of());

        AuthSession.logout(request);

        assertTrue(invalidated.get());
    }

    static User user(UserStatus status) {
        return new User(
                1L,
                "student@example.test",
                "Test Student",
                Role.STUDENT,
                status,
                null,
                null);
    }
}

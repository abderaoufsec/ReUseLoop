package com.reuseloop.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;

class AuthenticationFilterTest {

    private final AuthenticationFilter filter = new AuthenticationFilter();

    @Test
    void unauthenticatedRequestIsRedirectedToLoginWithNext() throws Exception {
        AtomicReference<String> redirect = new AtomicReference<>();
        AtomicInteger status = new AtomicInteger();
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                TestHttp.request(null, Map.of(), "/reuseloop", "/reuseloop/home"),
                TestHttp.response(redirect, status),
                TestHttp.chain(chained));

        assertEquals("/reuseloop/login?next=%2Fhome", redirect.get());
        assertFalse(chained.get());
    }

    @Test
    void publicRoutesPassThrough() throws Exception {
        for (String path : new String[] {
                "/reuseloop/", "/reuseloop/login", "/reuseloop/register",
                "/reuseloop/assets/css/app.css" }) {

            AtomicBoolean chained = new AtomicBoolean();

            filter.doFilter(
                    TestHttp.request(null, Map.of(), "/reuseloop", path),
                    TestHttp.response(new AtomicReference<>(), new AtomicInteger()),
                    TestHttp.chain(chained));

            assertTrue(chained.get(), "Expected public route: " + path);
        }
    }

    @Test
    void authenticatedActiveUserPassesThrough() throws Exception {
        HttpServletRequest request = authenticatedRequest(
                UserStatus.ACTIVE, "/reuseloop/home");
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                request,
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()),
                TestHttp.chain(chained));

        assertTrue(chained.get());
    }

    @Test
    void suspendedSessionUserIsTreatedAsUnauthenticated() throws Exception {
        AtomicReference<String> redirect = new AtomicReference<>();
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                authenticatedRequest(UserStatus.SUSPENDED, "/reuseloop/home"),
                TestHttp.response(redirect, new AtomicInteger()),
                TestHttp.chain(chained));

        assertFalse(chained.get());
        assertEquals("/reuseloop/login?next=%2Fhome", redirect.get());
    }

    static HttpServletRequest authenticatedRequest(UserStatus status, String uri) {
        User user = new User(
                1L, "student@example.test", "Test Student",
                Role.STUDENT, status, null, Instant.now());

        Map<String, Object> attributes = new HashMap<>();
        attributes.put(AuthSession.USER_ATTRIBUTE, user);

        return TestHttp.request(
                TestHttp.session(attributes), Map.of(), "/reuseloop", uri);
    }
}

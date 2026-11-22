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

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;

class AuthorizationFilterTest {

    private final AuthorizationFilter filter = new AuthorizationFilter();

    @Test
    void studentCannotOpenAdminArea() throws Exception {
        assertForbidden(Role.STUDENT, "/reuseloop/admin/dashboard");
    }

    @Test
    void studentCannotOpenStaffArea() throws Exception {
        assertForbidden(Role.STUDENT, "/reuseloop/staff/dashboard");
    }

    @Test
    void staffCanOpenStaffAreaButNotAdminArea() throws Exception {
        assertAllowed(Role.STAFF, "/reuseloop/staff/dashboard");
        assertForbidden(Role.STAFF, "/reuseloop/admin/dashboard");
    }

    @Test
    void adminCanOpenAdminAndStaffAreas() throws Exception {
        assertAllowed(Role.ADMIN, "/reuseloop/admin/dashboard");
        assertAllowed(Role.ADMIN, "/reuseloop/staff/dashboard");
    }

    @Test
    void missingSessionIsRedirectedToLogin() throws Exception {
        AtomicReference<String> redirect = new AtomicReference<>();
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                TestHttp.request(null, Map.of(),
                        "/reuseloop", "/reuseloop/admin/dashboard"),
                TestHttp.response(redirect, new AtomicInteger()),
                TestHttp.chain(chained));

        assertFalse(chained.get());
        assertEquals("/reuseloop/login", redirect.get());
    }

    @Test
    void unrelatedRoutePassesThrough() throws Exception {
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                TestHttp.request(null, Map.of(),
                        "/reuseloop", "/reuseloop/home"),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()),
                TestHttp.chain(chained));

        assertTrue(chained.get());
    }

    private void assertAllowed(Role role, String uri) throws Exception {
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                request(role, uri),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()),
                TestHttp.chain(chained));

        assertTrue(chained.get(), role + " should be allowed to " + uri);
    }

    private void assertForbidden(Role role, String uri) throws Exception {
        AtomicInteger status = new AtomicInteger();
        AtomicBoolean chained = new AtomicBoolean();

        filter.doFilter(
                request(role, uri),
                TestHttp.response(new AtomicReference<>(), status),
                TestHttp.chain(chained));

        assertFalse(chained.get());
        assertEquals(403, status.get());
    }

    private static HttpServletRequest request(Role role, String uri) {
        User user = new User(
                1L, "user@example.test", "Test User",
                role, UserStatus.ACTIVE, null, Instant.now());

        Map<String, Object> attributes = new HashMap<>();
        attributes.put(AuthSession.USER_ATTRIBUTE, user);

        return TestHttp.request(
                TestHttp.session(attributes), Map.of(), "/reuseloop", uri);
    }
}

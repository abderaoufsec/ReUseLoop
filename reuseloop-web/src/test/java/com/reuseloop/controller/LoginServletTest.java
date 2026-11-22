package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.UserDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthService;
import com.reuseloop.service.AuthenticationException;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.PasswordHasher;

class LoginServletTest {

    @Test
    void successfulLoginRotatesSessionAndRedirects() throws Exception {
        User user = user();
        StubAuthService service = new StubAuthService(user);

        AtomicBoolean oldInvalidated = new AtomicBoolean();
        Map<String, Object> oldAttributes = new HashMap<>();
        oldAttributes.put(CsrfToken.SESSION_ATTRIBUTE, "token");
        HttpSession oldSession = TestHttp.session(
                oldAttributes, oldInvalidated, new AtomicInteger());

        Map<String, Object> newAttributes = new HashMap<>();
        HttpSession newSession = TestHttp.session(newAttributes);

        Map<String, String> parameters = Map.of(
                CsrfToken.PARAMETER, "token",
                "email", "student@example.test",
                "password", "StudentPass123",
                "next", "/reuseloop/home");

        HttpServletRequest request = TestHttp.proxy(
                HttpServletRequest.class, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getSession":
                            return (Boolean) args[0] ? newSession : oldSession;
                        case "getParameter":
                            return parameters.get((String) args[0]);
                        case "getContextPath":
                            return "/reuseloop";
                        default:
                            return TestHttp.defaultValue(method.getReturnType());
                    }
                });

        AtomicReference<String> redirect = new AtomicReference<>();
        new LoginServlet(service).doPost(
                request, TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/home", redirect.get());
        assertTrue(oldInvalidated.get());
        assertEquals(user, newAttributes.get(AuthSession.USER_ATTRIBUTE));
        assertNotNull(newAttributes.get(CsrfToken.SESSION_ATTRIBUTE));
        assertTrue(service.loginCalled);
        assertEquals("student@example.test", service.lastEmail);
    }

    @Test
    void failedLoginRedisplaysFormWithoutLeakingCredentials() throws Exception {
        StubAuthService service = new StubAuthService(null);
        service.failure = new AuthenticationException();

        Map<String, Object> sessionAttributes = new HashMap<>();
        sessionAttributes.put(CsrfToken.SESSION_ATTRIBUTE, "token");
        HttpSession session = TestHttp.session(sessionAttributes);

        Map<String, Object> requestAttributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        HttpServletRequest request = TestHttp.request(
                session,
                Map.of(CsrfToken.PARAMETER, "token",
                        "email", "student@example.test",
                        "password", "WrongPass123"),
                "/reuseloop", "/reuseloop/login",
                requestAttributes, forward);

        new LoginServlet(service).doPost(
                request,
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/login.jsp", forward.get());
        assertEquals("Invalid e-mail address or password.",
                requestAttributes.get("error"));
        assertEquals("student@example.test", requestAttributes.get("email"));
        assertFalse(requestAttributes.containsKey("password"));
        assertFalse(String.valueOf(requestAttributes.get("error"))
                .contains("WrongPass123"));
    }

    @Test
    void missingOrMismatchedCsrfTokenIsRejected() throws Exception {
        StubAuthService service = new StubAuthService(user());
        AtomicInteger status = new AtomicInteger();

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "expected")));

        HttpServletRequest request = TestHttp.request(
                session,
                Map.of(CsrfToken.PARAMETER, "wrong",
                        "email", "student@example.test",
                        "password", "StudentPass123"));

        new LoginServlet(service).doPost(
                request, TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(service.loginCalled);
    }

    @Test
    void safeNextAllowsOnlyLocalAbsolutePaths() {
        String context = "/reuseloop";

        assertEquals("/reuseloop/home",
                LoginServlet.safeNext("/reuseloop/home", context));
        assertEquals("/reuseloop/admin/dashboard",
                LoginServlet.safeNext("/reuseloop/admin/dashboard", context));

        assertNull(LoginServlet.safeNext("https://evil.example", context));
        assertNull(LoginServlet.safeNext("//evil.example", context));
        assertNull(LoginServlet.safeNext("/home", context));
        assertNull(LoginServlet.safeNext("/reuseloop/../secret", context));
        assertNull(LoginServlet.safeNext("/reuseloop\\evil", context));
        assertNull(LoginServlet.safeNext(null, context));
        assertNull(LoginServlet.safeNext("", context));
        assertNotEquals("/reuseloop/home",
                LoginServlet.safeNext("https://evil.example", context));
    }

    private static User user() {
        return new User(
                7L, "student@example.test", "Test Student",
                Role.STUDENT, UserStatus.ACTIVE, null, Instant.now());
    }

    private static final class StubAuthService extends AuthService {

        private final User user;
        private RuntimeException failure;
        private boolean loginCalled;
        private String lastEmail;

        StubAuthService(User user) {
            super(new EmptyUserDao(), new PasswordHasher(1_000));
            this.user = user;
        }

        @Override
        public User login(String email, String password) {
            loginCalled = true;
            lastEmail = email;
            if (failure != null) {
                throw failure;
            }
            return user;
        }
    }

    private static final class EmptyUserDao implements UserDao {

        @Override
        public Optional<UserCredentials> findCredentialsByEmail(String email) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findById(long id) {
            return Optional.empty();
        }

        @Override
        public User insert(
                String email, String passwordHash, String fullName, Role role) {
            throw new UnsupportedOperationException();
        }
    }
}

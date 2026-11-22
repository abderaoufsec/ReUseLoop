package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.UserDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserCredentials;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthService;
import com.reuseloop.service.ValidationException;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.PasswordHasher;

class RegisterServletTest {

    @Test
    void successfulRegistrationRedirectsToLogin() throws Exception {
        StubAuthService service = new StubAuthService(user());
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token")));

        Map<String, String> parameters = Map.of(
                CsrfToken.PARAMETER, "token",
                "fullName", "Test Student",
                "email", "student@example.test",
                "password", "StudentPass123",
                "confirmPassword", "StudentPass123",
                // A hostile browser value must not influence the role.
                "role", "admin");

        AtomicReference<String> redirect = new AtomicReference<>();

        new RegisterServlet(service).doPost(
                TestHttp.request(session, parameters),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/login?registered=1", redirect.get());
        assertTrue(service.registerCalled);
        assertEquals("student@example.test", service.lastEmail);
    }

    @Test
    void validationErrorsAreRedisplayedWithoutPassword() throws Exception {
        StubAuthService service = new StubAuthService(null);
        service.failure = new ValidationException(
                Map.of("email", "An account with this e-mail address already exists."));

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token")));
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new RegisterServlet(service).doPost(
                TestHttp.request(
                        session,
                        Map.of(CsrfToken.PARAMETER, "token",
                                "fullName", "Test Student",
                                "email", "student@example.test",
                                "password", "StudentPass123",
                                "confirmPassword", "StudentPass123"),
                        "/reuseloop", "/reuseloop/register",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/register.jsp", forward.get());
        assertTrue(attributes.containsKey("errors"));
        assertEquals("Test Student", attributes.get("fullName"));
        assertEquals("student@example.test", attributes.get("email"));
        assertFalse(attributes.containsKey("password"));
        assertFalse(attributes.containsKey("confirmPassword"));
    }

    @Test
    void invalidCsrfTokenBlocksRegistration() throws Exception {
        StubAuthService service = new StubAuthService(user());
        AtomicInteger status = new AtomicInteger();

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "expected")));

        new RegisterServlet(service).doPost(
                TestHttp.request(session, Map.of(
                        CsrfToken.PARAMETER, "wrong",
                        "fullName", "Test Student",
                        "email", "student@example.test",
                        "password", "StudentPass123",
                        "confirmPassword", "StudentPass123")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(service.registerCalled);
    }

    private static User user() {
        return new User(
                7L, "student@example.test", "Test Student",
                Role.STUDENT, UserStatus.ACTIVE, null, Instant.now());
    }

    private static final class StubAuthService extends AuthService {

        private final User user;
        private RuntimeException failure;
        private boolean registerCalled;
        private String lastEmail;

        StubAuthService(User user) {
            super(new EmptyUserDao(), new PasswordHasher(1_000));
            this.user = user;
        }

        @Override
        public User register(
                String fullName, String email,
                String password, String confirmPassword) {
            registerCalled = true;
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

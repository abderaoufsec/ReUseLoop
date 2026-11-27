package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.ClaimDao;
import com.reuseloop.dao.ExchangeHistoryDao;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ReservationConflictException;
import com.reuseloop.service.ReservationNotFoundException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.TransactionRunner;
import com.reuseloop.util.TransactionWork;

/**
 * Tests the pickup-code issuance boundary: CSRF, one-time flash and errors.
 */
class ReservationPickupCodeServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User user() {
        return new User(1, "user@example.test", "User", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    private static HttpSession session() {
        return TestHttp.session(new HashMap<>(Map.of(
                CsrfToken.SESSION_ATTRIBUTE, "token",
                AuthSession.USER_ATTRIBUTE, user())));
    }

    @Test
    void invalidCsrfReturns400() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ReservationPickupCodeServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), Map.of("id", "3")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void missingIdReturns400() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ReservationPickupCodeServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void issuedCodeIsFlashedOnceAndRedirects() throws Exception {
        HttpSession session = session();
        AtomicReference<String> redirect = new AtomicReference<>();

        new ReservationPickupCodeServlet(new StubReservationService()).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "id", "3")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/reservations/mine?code=1", redirect.get());
        assertEquals("ABCD-EFGH-JK", session.getAttribute(
                ReservationPickupCodeServlet.FLASH_ATTRIBUTE));
    }

    @Test
    void conflictRedirectsWithMessage() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new ReservationConflictException(
                "This reservation has expired.");
        AtomicReference<String> redirect = new AtomicReference<>();

        new ReservationPickupCodeServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "3")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(redirect.get().startsWith(
                "/reuseloop/reservations/mine?error=This+reservation+has+expired"));
    }

    @Test
    void unknownReservationReturns404() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new ReservationNotFoundException("Reservation not found.");
        AtomicInteger status = new AtomicInteger();

        new ReservationPickupCodeServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "3")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(404, status.get());
    }

    @Test
    void nonHolderReturns403() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new AuthorizationException("Not the holder.");
        AtomicInteger status = new AtomicInteger();

        new ReservationPickupCodeServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "3")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
    }

    private static final class StubReservationService extends ReservationService {

        private RuntimeException failure;

        StubReservationService() {
            super(new DirectTransactionRunner(),
                    TestHttp.proxy(ResourceDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ClaimDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ReservationDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ExchangeHistoryDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    Clock.systemUTC());
        }

        @Override
        public String generatePickupCode(long reservationId, User actor) {
            if (failure != null) {
                throw failure;
            }
            return "ABCD-EFGH-JK";
        }
    }

    private static final class DirectTransactionRunner implements TransactionRunner {

        @Override
        public <T> T inTransaction(TransactionWork<T> work) {
            try {
                return work.execute(null);
            } catch (SQLException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}

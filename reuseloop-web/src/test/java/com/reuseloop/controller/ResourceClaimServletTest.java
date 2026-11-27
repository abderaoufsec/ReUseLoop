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
import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.ReservationConflictException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.TransactionRunner;
import com.reuseloop.util.TransactionWork;

/**
 * Tests the claim POST boundary: CSRF, redirects and conflict messages.
 */
class ResourceClaimServletTest {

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

        new ResourceClaimServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), Map.of("id", "7")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void immediateReservationRedirectsToDetail() throws Exception {
        StubReservationService service = new StubReservationService();
        service.reserved = true;
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceClaimServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7", "message", "Please")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/resources/detail?id=7&reserved=1", redirect.get());
    }

    @Test
    void waitingListRedirectsToDetail() throws Exception {
        StubReservationService service = new StubReservationService();
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceClaimServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/resources/detail?id=7&waitlisted=1", redirect.get());
    }

    @Test
    void conflictRedirectsWithMessage() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new ReservationConflictException("Already reserved.");
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceClaimServlet(service).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(redirect.get().startsWith(
                "/reuseloop/resources/detail?id=7&claimError=Already+reserved"));
    }

    private static final class StubReservationService extends ReservationService {

        private boolean reserved;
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
        public ClaimResult requestResource(long itemId, String message, User requester) {
            if (failure != null) {
                throw failure;
            }
            Claim claim = new Claim(1, itemId, requester.id(),
                    reserved ? ClaimStatus.APPROVED : ClaimStatus.PENDING,
                    message, null, null, NOW, NOW, "Item", requester.fullName());
            Reservation reservation = reserved
                    ? new Reservation(1, itemId, requester.id(), claim.id(),
                            ReservationStatus.ACTIVE, NOW.plusSeconds(3600),
                            NOW, NOW, "Item", 2L, requester.fullName(),
                            "hash", NOW.plusSeconds(1800), 0, null)
                    : null;
            return new ClaimResult(claim, reservation, null);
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

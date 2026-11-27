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
import com.reuseloop.model.ExchangeHistory;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.PickupCodeException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.TransactionRunner;
import com.reuseloop.util.TransactionWork;

/**
 * Tests the pickup-fulfilment boundary: CSRF, redirects and error mapping.
 */
class ExchangeFulfilServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User user() {
        return new User(2, "owner@example.test", "Owner", Role.STAFF,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    private static HttpSession session() {
        return TestHttp.session(new HashMap<>(Map.of(
                CsrfToken.SESSION_ATTRIBUTE, "token",
                AuthSession.USER_ATTRIBUTE, user())));
    }

    private static Map<String, String> parameters() {
        Map<String, String> values = new HashMap<>();
        values.put(CsrfToken.PARAMETER, "token");
        values.put("id", "3");
        values.put("itemId", "7");
        values.put("pickupCode", "ABCD-EFGH-JK");
        return values;
    }

    @Test
    void invalidCsrfReturns400() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ExchangeFulfilServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), Map.of("id", "3", "itemId", "7")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void missingIdsReturn400() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ExchangeFulfilServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), Map.of(CsrfToken.PARAMETER, "token")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void successfulFulfilmentRedirectsToDetail() throws Exception {
        AtomicReference<String> redirect = new AtomicReference<>();

        new ExchangeFulfilServlet(new StubReservationService()).doPost(
                TestHttp.request(session(), parameters()),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/resources/detail?id=7&fulfilled=1",
                redirect.get());
    }

    @Test
    void wrongCodeRedirectsWithMessage() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new PickupCodeException("Incorrect pickup code.");
        AtomicReference<String> redirect = new AtomicReference<>();

        new ExchangeFulfilServlet(service).doPost(
                TestHttp.request(session(), parameters()),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(redirect.get().startsWith(
                "/reuseloop/resources/detail?id=7&fulfilError=Incorrect+pickup+code"));
    }

    @Test
    void unauthorizedActorReturns403() throws Exception {
        StubReservationService service = new StubReservationService();
        service.failure = new AuthorizationException("Not allowed.");
        AtomicInteger status = new AtomicInteger();

        new ExchangeFulfilServlet(service).doPost(
                TestHttp.request(session(), parameters()),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
    }

    @Test
    void getIsNotAllowed() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ExchangeFulfilServlet(new StubReservationService()).doGet(
                TestHttp.request(session(), Map.of()),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(405, status.get());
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
        public ExchangeHistory fulfilReservation(long reservationId,
                String pickupCode, String notes, User actor) {
            if (failure != null) {
                throw failure;
            }
            return new ExchangeHistory(1, 7, reservationId, actor.id(), 3,
                    "pickup", true, notes, NOW, NOW, "Item", "Owner",
                    "Recipient");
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

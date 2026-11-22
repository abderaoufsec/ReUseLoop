package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.support.TestHttp;
import com.reuseloop.util.CsrfToken;

class LogoutServletTest {

    @Test
    void validLogoutInvalidatesSessionAndRedirects() throws Exception {
        AtomicBoolean invalidated = new AtomicBoolean();
        HttpSession session = TestHttp.session(
                new HashMap<>(Map.of(CsrfToken.SESSION_ATTRIBUTE, "token")),
                invalidated,
                new AtomicInteger());

        AtomicReference<String> redirect = new AtomicReference<>();

        new LogoutServlet().doPost(
                TestHttp.request(session,
                        Map.of(CsrfToken.PARAMETER, "token")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(invalidated.get());
        assertEquals("/reuseloop/login?loggedOut=1", redirect.get());
    }

    @Test
    void invalidTokenDoesNotInvalidateSession() throws Exception {
        AtomicBoolean invalidated = new AtomicBoolean();
        HttpSession session = TestHttp.session(
                new HashMap<>(Map.of(CsrfToken.SESSION_ATTRIBUTE, "expected")),
                invalidated,
                new AtomicInteger());

        AtomicInteger status = new AtomicInteger();

        new LogoutServlet().doPost(
                TestHttp.request(session,
                        Map.of(CsrfToken.PARAMETER, "wrong")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(invalidated.get());
    }

    @Test
    void getLogoutIsRejected() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new LogoutServlet().doGet(
                TestHttp.request(null, Map.of()),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(405, status.get());
    }
}

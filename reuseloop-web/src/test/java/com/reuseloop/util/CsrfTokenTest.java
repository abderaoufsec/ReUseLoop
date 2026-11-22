package com.reuseloop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.support.TestHttp;

class CsrfTokenTest {

    @Test
    void generatesTokenAndAcceptsMatchingSubmission() {
        Map<String, Object> attributes = new HashMap<>();
        HttpSession session = TestHttp.session(attributes);

        String token = CsrfToken.getOrCreate(session);

        assertNotNull(token);
        assertFalse(token.isBlank());
        assertEquals(token, attributes.get(CsrfToken.SESSION_ATTRIBUTE));
        assertEquals(token, CsrfToken.getOrCreate(session),
                "The same session must reuse its token");

        assertTrue(CsrfToken.isValid(TestHttp.request(
                session, Map.of(CsrfToken.PARAMETER, token))));
    }

    @Test
    void rejectsMissingMismatchedOrSessionlessTokens() {
        Map<String, Object> attributes = new HashMap<>();
        HttpSession session = TestHttp.session(attributes);
        String token = CsrfToken.getOrCreate(session);

        assertFalse(CsrfToken.isValid(TestHttp.request(session, Map.of())));
        assertFalse(CsrfToken.isValid(TestHttp.request(
                session, Map.of(CsrfToken.PARAMETER, token + "x"))));
        assertFalse(CsrfToken.isValid(TestHttp.request(null, Map.of(
                CsrfToken.PARAMETER, token))));
    }
}

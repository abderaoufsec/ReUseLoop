package com.reuseloop.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Per-session synchronizer token used to protect state-changing form posts.
 *
 * <p>The token is 256 bits from {@link SecureRandom}, stored in the session
 * and compared in constant time. Login rotates the session, so the token is
 * regenerated after authentication.</p>
 */
public final class CsrfToken {

    public static final String SESSION_ATTRIBUTE = "csrfToken";
    public static final String PARAMETER = "csrfToken";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER =
            Base64.getUrlEncoder().withoutPadding();

    private CsrfToken() {
    }

    public static String getOrCreate(HttpSession session) {
        if (session == null) {
            throw new IllegalArgumentException("Session is required");
        }

        synchronized (session) {
            Object existing = session.getAttribute(SESSION_ATTRIBUTE);
            if (existing instanceof String token && !token.isBlank()) {
                return token;
            }

            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String token = ENCODER.encodeToString(bytes);
            session.setAttribute(SESSION_ATTRIBUTE, token);
            return token;
        }
    }

    public static boolean isValid(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }

        Object expected = session.getAttribute(SESSION_ATTRIBUTE);
        String supplied = request.getParameter(PARAMETER);

        if (!(expected instanceof String expectedToken)
                || expectedToken.isEmpty()
                || supplied == null
                || supplied.isEmpty()) {
            return false;
        }

        return MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}

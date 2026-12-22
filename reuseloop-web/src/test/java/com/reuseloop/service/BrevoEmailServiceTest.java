package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpRequest;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.reuseloop.model.EmailOutboxMessage;

class BrevoEmailServiceTest {

    @Test
    void emptyEnvironmentDisablesEmailWithoutBreakingTheApplication() {
        BrevoEmailService.Config config = BrevoEmailService.Config.from(Map.of());

        assertFalse(config.isConfigured());
        assertTrue(config.toString().contains("apiKey=***"));
    }

    @Test
    void rejectsPartiallyConfiguredCredentials() {
        assertThrows(IllegalArgumentException.class,
                () -> BrevoEmailService.Config.from(Map.of(
                        "REUSELOOP_BREVO_API_KEY", "secret-key")));
    }

    @Test
    void rejectsInvalidSenderAddress() {
        assertThrows(IllegalArgumentException.class,
                () -> BrevoEmailService.Config.from(Map.of(
                        "REUSELOOP_BREVO_API_KEY", "secret-key",
                        "REUSELOOP_BREVO_SENDER_EMAIL", "not-an-email",
                        "REUSELOOP_BREVO_SENDER_NAME", "ReUseLoop")));
    }

    @Test
    void buildsAuthenticatedBrevoV3RequestWithoutExposingKeyInUri() {
        BrevoEmailService.Config config = BrevoEmailService.Config.from(Map.of(
                "REUSELOOP_BREVO_API_KEY", "test-secret-key",
                "REUSELOOP_BREVO_SENDER_EMAIL", "notifications@example.edu",
                "REUSELOOP_BREVO_SENDER_NAME", "ReUseLoop"));

        BrevoEmailService service = new BrevoEmailService(config);
        EmailOutboxMessage message = new EmailOutboxMessage(
                17, 1, "student@example.edu", "Student",
                "Reservation created", "Your reservation is active.");

        HttpRequest request = service.buildRequest(message);

        assertEquals("POST", request.method());
        assertEquals(BrevoEmailService.SEND_EMAIL_URI, request.uri());
        assertEquals("test-secret-key",
                request.headers().firstValue("api-key").orElseThrow());
        assertEquals("application/json",
                request.headers().firstValue("content-type").orElseThrow());
        assertFalse(request.uri().toString().contains("test-secret-key"));
    }
}

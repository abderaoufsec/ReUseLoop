package com.reuseloop.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.reuseloop.model.EmailOutboxMessage;

/**
 * Server-side client for Brevo's transactional email endpoint.
 *
 * The API key and verified sender are read from environment variables only.
 * This class never writes credentials or provider response bodies to logs.
 */
public final class BrevoEmailService implements TransactionalEmailSender {

    static final URI SEND_EMAIL_URI = URI.create(
            "https://api.brevo.com/v3/smtp/email");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private static final Gson JSON = new Gson();

    private final Config config;
    private final HttpClient httpClient;

    public BrevoEmailService(Config config) {
        this(config, HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }

    BrevoEmailService(Config config, HttpClient httpClient) {
        this.config = Objects.requireNonNull(config, "config");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
    }

    public static BrevoEmailService fromEnvironment() {
        return new BrevoEmailService(Config.fromEnvironment());
    }

    public boolean isConfigured() {
        return config.isConfigured();
    }

    /**
     * Sends one outbox message. The caller is responsible for retry handling.
     */
    public void send(EmailOutboxMessage message) {
        if (!isConfigured()) {
            throw new IllegalStateException("Brevo email delivery is not configured.");
        }

        HttpRequest request = buildRequest(message);
        try {
            HttpResponse<Void> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                throw new EmailDeliveryException(
                        "Brevo returned HTTP " + status + ".");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new EmailDeliveryException(
                    "Brevo email delivery was interrupted.", exception);
        } catch (IOException exception) {
            throw new EmailDeliveryException(
                    "Brevo could not be reached.", exception);
        }
    }

    HttpRequest buildRequest(EmailOutboxMessage message) {
        Objects.requireNonNull(message, "message");

        JsonObject sender = new JsonObject();
        sender.addProperty("name", config.senderName());
        sender.addProperty("email", config.senderEmail());

        JsonObject recipient = new JsonObject();
        recipient.addProperty("name", message.recipientName());
        recipient.addProperty("email", message.recipientEmail());

        JsonArray recipients = new JsonArray();
        recipients.add(recipient);

        JsonObject payload = new JsonObject();
        payload.add("sender", sender);
        payload.add("to", recipients);
        payload.addProperty("subject", safeSubject(message.subject()));
        payload.addProperty("textContent", textContent(message));
        payload.addProperty("htmlContent", htmlContent(message));

        JsonArray tags = new JsonArray();
        tags.add("reuseloop-notification");
        payload.add("tags", tags);

        return HttpRequest.newBuilder(SEND_EMAIL_URI)
                .timeout(REQUEST_TIMEOUT)
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("api-key", config.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(JSON.toJson(payload)))
                .build();
    }

    private static String safeSubject(String subject) {
        String clean = subject == null ? "Notification" : subject
                .replace("\\r", " ").replace("\\n", " ").trim();
        if (clean.isBlank()) {
            clean = "Notification";
        }
        return clean.length() > 160 ? clean.substring(0, 160) : clean;
    }

    private static String textContent(EmailOutboxMessage message) {
        String name = message.recipientName() == null
                ? "there" : message.recipientName().trim();
        return "Hello " + name + ",\\n\\n"
                + safeSubject(message.subject()) + "\\n\\n"
                + (message.body() == null ? "" : message.body().trim())
                + "\\n\\nReUseLoop";
    }

    private static String htmlContent(EmailOutboxMessage message) {
        String name = message.recipientName() == null
                ? "there" : message.recipientName();
        String body = message.body() == null ? "" : message.body();
        return "<!doctype html><html><body>"
                + "<p>Hello " + escapeHtml(name) + ",</p>"
                + "<h2>" + escapeHtml(safeSubject(message.subject())) + "</h2>"
                + "<p>" + escapeHtml(body).replace("\\n", "<br>") + "</p>"
                + "<hr><p>ReUseLoop</p>"
                + "</body></html>";
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * Environment-backed credentials. An entirely empty configuration
     * disables email delivery; a partially configured one is rejected.
     */
    public record Config(String apiKey, String senderEmail, String senderName) {

        public Config {
            apiKey = clean(apiKey);
            senderEmail = clean(senderEmail);
            senderName = clean(senderName);
        }

        public static Config fromEnvironment() {
            return from(System.getenv());
        }

        static Config from(Map<String, String> environment) {
            String key = environment.get("REUSELOOP_BREVO_API_KEY");
            String email = environment.get("REUSELOOP_BREVO_SENDER_EMAIL");
            String name = environment.get("REUSELOOP_BREVO_SENDER_NAME");

            boolean allMissing = isBlank(key) && isBlank(email) && isBlank(name);
            if (allMissing) {
                return new Config("", "", "");
            }
            if (isBlank(key) || isBlank(email) || isBlank(name)) {
                throw new IllegalArgumentException(
                        "Set REUSELOOP_BREVO_API_KEY, "
                        + "REUSELOOP_BREVO_SENDER_EMAIL and "
                        + "REUSELOOP_BREVO_SENDER_NAME together.");
            }
            if (!EMAIL_PATTERN.matcher(email.trim()).matches()) {
                throw new IllegalArgumentException(
                        "REUSELOOP_BREVO_SENDER_EMAIL must be a valid e-mail address.");
            }
            return new Config(key, email, name);
        }

        public boolean isConfigured() {
            return !apiKey.isBlank()
                    && !senderEmail.isBlank()
                    && !senderName.isBlank();
        }

        @Override
        public String toString() {
            return "Config[apiKey=***, senderEmail=" + senderEmail
                    + ", senderName=" + senderName + "]";
        }

        private static String clean(String value) {
            return value == null ? "" : value.trim();
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }
    }

    /** Provider failure with a sanitized message suitable for retry logs. */
    public static final class EmailDeliveryException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public EmailDeliveryException(String message) {
            super(message);
        }

        public EmailDeliveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

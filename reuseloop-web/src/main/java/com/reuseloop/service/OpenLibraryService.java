package com.reuseloop.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import com.reuseloop.model.BookMetadata;

/**
 * Server-side client for Open Library's Search API.
 *
 * Requests are made only after a signed-in user asks to look up a book.
 * Successful and empty results are cached for 24 hours to avoid unnecessary
 * traffic to the public service.
 */
public final class OpenLibraryService {

    private static final String SEARCH_URL = "https://openlibrary.org/search.json";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final String FIELDS =
            "title,author_name,first_publish_year,cover_i,key";

    private final HttpClient client;
    private final String userAgent;
    private final ConcurrentMap<String, CacheEntry> cache =
            new ConcurrentHashMap<>();
    private long lastRequestAtNanos;

    public OpenLibraryService() {
        this.client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.userAgent = buildUserAgent();
    }

    /**
     * Looks up one book by ISBN-10 or ISBN-13.
     *
     * @return an empty result when Open Library has no matching record
     * @throws IllegalArgumentException when the ISBN is malformed or invalid
     * @throws ExternalApiException when the remote service cannot be used
     */
    public synchronized Optional<BookMetadata> lookupByIsbn(String rawIsbn) {
        String isbn = normalizeIsbn(rawIsbn);
        Instant now = Instant.now();

        CacheEntry cached = cache.get(isbn);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.book();
        }
        if (cached != null) {
            cache.remove(isbn, cached);
        }

        URI uri = URI.create(SEARCH_URL
                + "?isbn=" + isbn
                + "&fields=" + FIELDS.replace(",", "%2C")
                + "&limit=1");

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("User-Agent", userAgent)
                .GET()
                .build();

        try {
            awaitRateLimit();
            HttpResponse<String> response = client.send(
                    request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new ExternalApiException(
                        "Open Library returned HTTP " + response.statusCode() + ".");
            }

            Optional<BookMetadata> result = parseFirstBook(response.body());
            cache.put(isbn, new CacheEntry(result, Instant.now().plus(CACHE_TTL)));
            return result;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ExternalApiException(
                    "The book lookup was interrupted.", exception);
        } catch (IOException | JsonParseException | IllegalStateException exception) {
            throw new ExternalApiException(
                    "Open Library could not be reached or returned invalid data.",
                    exception);
        }
    }

    /**
     * Open Library's default public limit is one request per second.
     * Synchronizing the lookup method ensures concurrent users share this
     * per-application-process limit and do not duplicate the same cache miss.
     */
    private void awaitRateLimit() throws InterruptedException {
        if (lastRequestAtNanos != 0L) {
            long elapsed = System.nanoTime() - lastRequestAtNanos;
            long remaining = Duration.ofSeconds(1).toNanos() - elapsed;
            if (remaining > 0L) {
                TimeUnit.NANOSECONDS.sleep(remaining);
            }
        }
        lastRequestAtNanos = System.nanoTime();
    }

    static String normalizeIsbn(String rawIsbn) {
        if (rawIsbn == null) {
            throw new IllegalArgumentException("Enter an ISBN.");
        }

        String isbn = rawIsbn.replaceAll("[\\s-]", "")
                .toUpperCase(Locale.ROOT);

        if (isbn.matches("[0-9]{13}") && isValidIsbn13(isbn)) {
            return isbn;
        }
        if (isbn.matches("[0-9]{9}[0-9X]") && isValidIsbn10(isbn)) {
            return isbn;
        }

        throw new IllegalArgumentException(
                "Enter a valid ISBN-10 or ISBN-13.");
    }

    private static boolean isValidIsbn13(String isbn) {
        int sum = 0;
        for (int index = 0; index < 13; index++) {
            int digit = isbn.charAt(index) - '0';
            sum += digit * (index % 2 == 0 ? 1 : 3);
        }
        return sum % 10 == 0;
    }

    private static boolean isValidIsbn10(String isbn) {
        int sum = 0;
        for (int index = 0; index < 10; index++) {
            char character = isbn.charAt(index);
            int digit = character == 'X' ? 10 : character - '0';
            sum += (10 - index) * digit;
        }
        return sum % 11 == 0;
    }

    private static Optional<BookMetadata> parseFirstBook(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonElement docsElement = root.get("docs");
        if (docsElement == null || !docsElement.isJsonArray()) {
            return Optional.empty();
        }

        JsonArray docs = docsElement.getAsJsonArray();
        if (docs.isEmpty() || !docs.get(0).isJsonObject()) {
            return Optional.empty();
        }

        JsonObject doc = docs.get(0).getAsJsonObject();
        String title = stringValue(doc, "title");
        if (title == null || title.isBlank()) {
            return Optional.empty();
        }

        List<String> authors = new ArrayList<>();
        JsonElement authorsElement = doc.get("author_name");
        if (authorsElement != null && authorsElement.isJsonArray()) {
            for (JsonElement author : authorsElement.getAsJsonArray()) {
                if (author != null && !author.isJsonNull()) {
                    String name = author.getAsString().trim();
                    if (!name.isBlank()) {
                        authors.add(name);
                    }
                }
            }
        }

        Integer year = integerValue(doc, "first_publish_year");
        Integer coverId = integerValue(doc, "cover_i");
        String coverUrl = coverId != null && coverId > 0
                ? "https://covers.openlibrary.org/b/id/" + coverId + "-M.jpg"
                : null;

        String key = stringValue(doc, "key");
        String openLibraryUrl = key != null && key.startsWith("/")
                ? "https://openlibrary.org" + key
                : null;

        return Optional.of(new BookMetadata(
                title, authors, year, coverUrl, openLibraryUrl));
    }

    private static String stringValue(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        try {
            return value.getAsString();
        } catch (IllegalStateException exception) {
            return null;
        }
    }

    private static Integer integerValue(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        try {
            return value.getAsInt();
        } catch (NumberFormatException | IllegalStateException exception) {
            return null;
        }
    }

    private static String buildUserAgent() {
        String contact = System.getenv("REUSELOOP_OPENLIBRARY_CONTACT");
        if (contact != null && !contact.isBlank()) {
            return "ReUseLoop/1.0 (" + contact.trim() + ")";
        }
        return "ReUseLoop/1.0 (+https://github.com/abderaoufsec/ReUseLoop)";
    }

    private record CacheEntry(Optional<BookMetadata> book, Instant expiresAt) {
    }

    /** Indicates an unavailable or unusable upstream book metadata service. */
    public static final class ExternalApiException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ExternalApiException(String message) {
            super(message);
        }

        public ExternalApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

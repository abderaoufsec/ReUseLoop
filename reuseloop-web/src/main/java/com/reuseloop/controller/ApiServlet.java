package com.reuseloop.controller;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import com.reuseloop.dao.PagedResult;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.model.BookMetadata;
import com.reuseloop.model.Claim;
import com.reuseloop.model.ExchangeHistory;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.service.OpenLibraryService;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Small read-only JSON API.
 *
 * It uses the normal login session and only supports GET, so the existing
 * CSRF-protected HTML forms remain the only way to change data.
 */
@WebServlet("/api/*")
public class ApiServlet extends HttpServlet {

    private static final Gson JSON = new GsonBuilder()
            .registerTypeAdapter(Instant.class,
                    (JsonSerializer<Instant>) (value, type, context) ->
                            new JsonPrimitive(value.toString()))
            .create();

    private ResourceService resourceService;
    private ReservationService reservationService;
    private OpenLibraryService openLibraryService;

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        User user = AuthSession.currentUser(request).orElse(null);
        if (user == null) {
            writeError(response, 401, "unauthenticated", "Sign in is required.");
            return;
        }

        String path = request.getPathInfo();

        try {
            if ("/books/lookup".equals(path)) {
                lookupBook(request, response);
                return;
            }
            if ("/resources".equals(path)) {
                showResources(request, response, user);
                return;
            }
            if (path != null && path.matches("/resources/[0-9]+")) {
                long id = Long.parseLong(path.substring("/resources/".length()));
                write(response, 200, resourceService().getResource(id, user));
                return;
            }
            if ("/categories".equals(path)) {
                write(response, 200, Map.of("items", resourceService().findAllCategories()));
                return;
            }
            if ("/claims".equals(path)) {
                List<Map<String, Object>> items = reservationService()
                        .listMyClaims(user).stream().map(ApiServlet::claim).toList();
                write(response, 200, Map.of("items", items));
                return;
            }
            if ("/reservations".equals(path)) {
                List<Map<String, Object>> items = reservationService()
                        .listMyReservations(user).stream()
                        .map(ApiServlet::reservation).toList();
                write(response, 200, Map.of("items", items));
                return;
            }
            if ("/exchanges".equals(path)) {
                List<Map<String, Object>> items = reservationService()
                        .listMyExchanges(user).stream()
                        .map(ApiServlet::exchange).toList();
                write(response, 200, Map.of("items", items));
                return;
            }

            writeError(response, 404, "not_found", "Endpoint not found.");
        } catch (OpenLibraryService.ExternalApiException exception) {
            writeError(response, 502, "upstream_unavailable",
                    "The book lookup service is temporarily unavailable.");
        } catch (ResourceNotFoundException exception) {
            writeError(response, 404, "not_found", exception.getMessage());
        } catch (IllegalArgumentException exception) {
            writeError(response, 400, "invalid_request", "Invalid request.");
        } catch (RuntimeException exception) {
            writeError(response, 500, "server_error",
                    "The request could not be completed.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        writeError(response, 405, "method_not_allowed", "This API is read-only.");
    }

    private void lookupBook(HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        String isbn = request.getParameter("isbn");
        if (isbn == null || isbn.isBlank()) {
            writeError(response, 400, "invalid_request", "An ISBN is required.");
            return;
        }

        Optional<BookMetadata> book = openLibraryService().lookupByIsbn(isbn);
        if (book.isEmpty()) {
            writeError(response, 404, "book_not_found",
                    "No book record was found for this ISBN.");
            return;
        }

        write(response, 200, Map.of("book", book.get()));
    }

    private void showResources(HttpServletRequest request,
            HttpServletResponse response, User user) throws IOException {

        int offset = readNumber(request.getParameter("offset"), 0, 0, 10_000);
        int limit = readNumber(request.getParameter("limit"), 20, 1, 100);

        ResourceCriteria criteria = new ResourceCriteria(
                request.getParameter("q"), null, null, null, null, null,
                offset, limit);

        PagedResult<Resource> page = resourceService().listResources(criteria, user);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", page.items());
        body.put("total", page.total());
        body.put("offset", page.offset());
        body.put("limit", page.limit());
        write(response, 200, body);
    }

    private static int readNumber(String value, int fallback, int min, int max) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        int number = Integer.parseInt(value);
        if (number < min || number > max) {
            throw new IllegalArgumentException("Number out of range");
        }
        return number;
    }

    private static Map<String, Object> claim(Claim claim) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", claim.id());
        out.put("itemId", claim.itemId());
        out.put("status", claim.status().databaseValue());
        out.put("message", claim.message());
        out.put("createdAt", claim.createdAt());
        out.put("decidedAt", claim.decidedAt());
        out.put("itemTitle", claim.itemTitle());
        return out;
    }

    private static Map<String, Object> reservation(Reservation reservation) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", reservation.id());
        out.put("itemId", reservation.itemId());
        out.put("claimId", reservation.claimId());
        out.put("status", reservation.status().databaseValue());
        out.put("expiresAt", reservation.expiresAt());
        out.put("createdAt", reservation.createdAt());
        out.put("itemTitle", reservation.itemTitle());
        out.put("pickupCodeSet", reservation.pickupCodeHash() != null);
        out.put("pickupCodeExpiresAt", reservation.pickupCodeExpiresAt());
        return out;
    }

    private static Map<String, Object> exchange(ExchangeHistory exchange) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", exchange.id());
        out.put("itemId", exchange.itemId());
        out.put("reservationId", exchange.reservationId());
        out.put("type", exchange.exchangeType());
        out.put("pickupCodeVerified", exchange.pickupCodeVerified());
        out.put("exchangedAt", exchange.exchangedAt());
        out.put("itemTitle", exchange.itemTitle());
        return out;
    }

    private static void writeError(HttpServletResponse response, int status,
            String code, String message) throws IOException {
        write(response, status, Map.of("error", Map.of(
                "code", code, "message", message)));
    }

    private static void write(HttpServletResponse response, int status,
            Object body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        JSON.toJson(body, response.getWriter());
    }

    private synchronized OpenLibraryService openLibraryService() {
        if (openLibraryService == null) {
            openLibraryService = new OpenLibraryService();
        }
        return openLibraryService;
    }

    private synchronized ResourceService resourceService() {
        if (resourceService == null) {
            resourceService = ResourceService.createDefault();
        }
        return resourceService;
    }

    private synchronized ReservationService reservationService() {
        if (reservationService == null) {
            reservationService = ReservationService.createDefault();
        }
        return reservationService;
    }
}

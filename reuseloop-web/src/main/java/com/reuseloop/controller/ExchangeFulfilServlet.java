package com.reuseloop.controller;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.User;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ClaimConflictException;
import com.reuseloop.service.PickupCodeException;
import com.reuseloop.service.ReservationConflictException;
import com.reuseloop.service.ReservationNotFoundException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ValidationException;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Verifies a pickup code and completes a pickup (POST + CSRF).
 */
@WebServlet("/exchanges/fulfil")
public class ExchangeFulfilServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient volatile ReservationService reservationService;

    public ExchangeFulfilServlet() {
    }

    ExchangeFulfilServlet(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Override
    protected void doPost(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        if (!CsrfToken.isValid(request)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));
        Long reservationId = parseId(request.getParameter("id"));
        Long itemId = parseId(request.getParameter("itemId"));
        if (reservationId == null || itemId == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        try {
            reservationService().fulfilReservation(reservationId,
                    request.getParameter("pickupCode"),
                    request.getParameter("notes"), user);
            response.sendRedirect(requestContextPath(request)
                    + "/resources/detail?id=" + itemId + "&fulfilled=1");
        } catch (ReservationNotFoundException | PickupCodeException
                | ReservationConflictException | ClaimConflictException
                | ValidationException exception) {
            redirectError(request, response, itemId, exception.getMessage());
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    }

    private static void redirectError(HttpServletRequest request,
            HttpServletResponse response, long itemId, String message)
            throws IOException {

        String encoded = URLEncoder.encode(
                message == null ? "The pickup could not be confirmed." : message,
                StandardCharsets.UTF_8);
        response.sendRedirect(requestContextPath(request)
                + "/resources/detail?id=" + itemId + "&fulfilError=" + encoded);
    }

    private static Long parseId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String requestContextPath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath == null || contextPath.isEmpty() ? "" : contextPath;
    }

    private ReservationService reservationService() {
        ReservationService current = reservationService;
        if (current == null) {
            synchronized (this) {
                current = reservationService;
                if (current == null) {
                    current = ReservationService.createDefault();
                    reservationService = current;
                }
            }
        }
        return current;
    }
}

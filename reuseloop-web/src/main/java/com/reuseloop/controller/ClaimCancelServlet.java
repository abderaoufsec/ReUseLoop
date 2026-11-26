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
import com.reuseloop.service.ClaimNotFoundException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Cancels the current user's pending claim (POST + CSRF).
 */
@WebServlet("/claims/cancel")
public class ClaimCancelServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient volatile ReservationService reservationService;

    public ClaimCancelServlet() {
    }

    ClaimCancelServlet(ReservationService reservationService) {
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
        Long id = parseId(request.getParameter("id"));
        if (id == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        try {
            reservationService().cancelClaim(id, user);
            response.sendRedirect(requestContextPath(request)
                    + "/claims/mine?cancelled=1");
        } catch (ClaimNotFoundException exception) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
        } catch (ClaimConflictException exception) {
            redirectError(request, response, exception.getMessage());
        }
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    }

    private static void redirectError(HttpServletRequest request,
            HttpServletResponse response, String message) throws IOException {
        String encoded = URLEncoder.encode(
                message == null ? "The claim could not be cancelled." : message,
                StandardCharsets.UTF_8);
        response.sendRedirect(requestContextPath(request)
                + "/claims/mine?error=" + encoded);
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

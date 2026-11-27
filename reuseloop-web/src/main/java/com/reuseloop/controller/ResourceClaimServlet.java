package com.reuseloop.controller;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.User;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ClaimConflictException;
import com.reuseloop.service.ReservationConflictException;
import com.reuseloop.service.ReservationNotAllowedException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ValidationException;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Claims an available item or joins its FIFO waiting list.
 */
@WebServlet("/resources/claim")
public class ResourceClaimServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient volatile ReservationService reservationService;

    public ResourceClaimServlet() {
    }

    ResourceClaimServlet(ReservationService reservationService) {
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

        User user = requireAuthenticated(request);
        Long itemId = parseId(request.getParameter("id"));
        if (itemId == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        String message = request.getParameter("message");

        try {
            ClaimResult result = reservationService()
                    .requestResource(itemId, message, user);
            String contextPath = requestContextPath(request);
            if (result.isReserved()) {
                if (result.pickupCode() != null) {
                    request.getSession(true).setAttribute(
                            ReservationPickupCodeServlet.FLASH_ATTRIBUTE,
                            result.pickupCode());
                }
                response.sendRedirect(contextPath + "/resources/detail?id="
                        + itemId + "&reserved=1");
            } else {
                response.sendRedirect(contextPath + "/resources/detail?id="
                        + itemId + "&waitlisted=1");
            }
        } catch (ResourceNotFoundException exception) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
        } catch (ValidationException exception) {
            redirectWithError(request, response, itemId,
                    firstValidationMessage(exception));
        } catch (ReservationNotAllowedException
                | ReservationConflictException
                | ClaimConflictException exception) {
            redirectWithError(request, response, itemId, exception.getMessage());
        }
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    }

    private void redirectWithError(HttpServletRequest request,
            HttpServletResponse response, long itemId, String message)
            throws IOException {

        String encoded = URLEncoder.encode(
                message == null ? "The request could not be completed." : message,
                StandardCharsets.UTF_8);
        response.sendRedirect(requestContextPath(request)
                + "/resources/detail?id=" + itemId + "&claimError=" + encoded);
    }

    private static String firstValidationMessage(ValidationException exception) {
        return exception.getErrors().values().stream()
                .findFirst()
                .orElse("The request could not be completed.");
    }

    private static User requireAuthenticated(HttpServletRequest request)
            throws ServletException {
        return AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));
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

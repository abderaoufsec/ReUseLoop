package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.BorrowingState;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Shows the details of a single resource. Any authenticated user may view a
 * resource.
 */
@WebServlet("/resources/detail")
public class ResourceDetailServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String DETAIL_VIEW = "/WEB-INF/views/resources/detail.jsp";

    private transient volatile ResourceService resourceService;
    private transient volatile ReservationService reservationService;

    public ResourceDetailServlet() {
    }

    ResourceDetailServlet(ResourceService resourceService) {
        this(resourceService, null);
    }

    ResourceDetailServlet(ResourceService resourceService,
            ReservationService reservationService) {
        this.resourceService = resourceService;
        this.reservationService = reservationService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));

        Long id = parseId(request.getParameter("id"));
        if (id == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        Resource resource;
        try {
            resource = resourceService().getResource(id, user);
        } catch (ResourceNotFoundException exception) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        BorrowingState borrowing = reservationService()
                .getBorrowingState(id, user);

        String contextPath = requestContextPath(request);
        request.setAttribute("resource", resource);
        request.setAttribute("imageUrl", imageUrl(contextPath, resource));
        request.setAttribute("activeReservation", borrowing.activeReservation());
        request.setAttribute("myReservation", borrowing.myReservation());
        request.setAttribute("myClaim", borrowing.myPendingClaim());
        request.setAttribute("pendingCount", borrowing.pendingCount());
        request.setAttribute("queuePosition", borrowing.queuePosition());
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    private String imageUrl(String contextPath, Resource resource) {
        String imageUrl = resource.imageUrl();
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        return contextPath + "/images/" + imageUrl;
    }

    private static String requestContextPath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath == null || contextPath.isEmpty() ? "" : contextPath;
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

    private ResourceService resourceService() {
        ResourceService current = resourceService;
        if (current == null) {
            synchronized (this) {
                current = resourceService;
                if (current == null) {
                    current = ResourceService.createDefault();
                    resourceService = current;
                }
            }
        }
        return current;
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

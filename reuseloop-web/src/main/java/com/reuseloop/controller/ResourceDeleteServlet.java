package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ResourceDeletionRejectedException;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Deletes a resource (POST only, CSRF protected). Only the owner, department
 * staff or an administrator may delete a resource, and only when it has no
 * active reservations, pending waitlist claims or completed exchange history.
 */
@WebServlet("/resources/delete")
public class ResourceDeleteServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient volatile ResourceService resourceService;

    public ResourceDeleteServlet() {
    }

    ResourceDeleteServlet(ResourceService resourceService) {
        this.resourceService = resourceService;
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

        Long id = parseId(request.getParameter("id"));
        if (id == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        Resource current;
        try {
            current = resourceService().getResource(id, user);
        } catch (ResourceNotFoundException exception) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        try {
            resourceService().ensureCanManage(current, user);
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String contextPath = requestContextPath(request);

        try {
            resourceService().deleteResource(id, user);
            response.sendRedirect(contextPath + "/resources?deleted=1");
            return;
        } catch (ResourceDeletionRejectedException exception) {
            response.sendRedirect(
                    contextPath + "/resources/detail?id=" + id + "&deleteRejected=1");
            return;
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    }

    private User requireAuthenticated(HttpServletRequest request) throws ServletException {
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

    private String requestContextPath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath == null || contextPath.isEmpty() ? "" : contextPath;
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
}

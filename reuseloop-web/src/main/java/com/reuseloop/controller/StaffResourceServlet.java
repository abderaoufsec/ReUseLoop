package com.reuseloop.controller;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.dao.PagedResult;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;

/**
 * Lists resources belonging to the authenticated staff member's department.
 * Administrators see all resources. Access is restricted to STAFF and ADMIN by
 * {@link com.reuseloop.filter.AuthorizationFilter}.
 */
@WebServlet("/staff/resources")
public class StaffResourceServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String LIST_VIEW = "/WEB-INF/views/staff/resources.jsp";
    private static final int DEFAULT_LIMIT = 12;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_PAGE = 100_000;

    private transient volatile ResourceService resourceService;

    public StaffResourceServlet() {
    }

    StaffResourceServlet(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));

        if (!user.isStaffOrAdmin()) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        int page = readPage(request.getParameter("page"));
        int limit = readLimit(request.getParameter("size"));

        // Staff may only manage their own department; administrators see all.
        String department = user.isAdmin()
                ? trimToNull(request.getParameter("department"))
                : trimToNull(user.department());

        PagedResult<Resource> pageResult;
        if (!user.isAdmin() && department == null) {
            // A staff account without a department has no department scope and
            // must not accidentally see every resource in this view.
            pageResult = new PagedResult<>(List.of(), 0, 0, limit);
        } else {
            ResourceCriteria criteria = new ResourceCriteria(
                    null, null, null, null, department, null,
                    (page - 1) * limit, limit);
            pageResult = resourceService().listResources(criteria, user);
        }

        request.setAttribute("resources", pageResult.items());
        request.setAttribute("total", pageResult.total());
        request.setAttribute("offset", pageResult.offset());
        request.setAttribute("limit", pageResult.limit());
        request.setAttribute("hasNext", pageResult.hasNext());
        request.setAttribute("hasPrevious", pageResult.hasPrevious());
        request.setAttribute("page", page);
        request.setAttribute("departmentView", true);
        request.setAttribute("department", department == null ? "" : department);
        request.setAttribute("isAdmin", user.isAdmin());
        request.setAttribute("csrfToken",
                com.reuseloop.util.CsrfToken.getOrCreate(request.getSession(true)));

        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static int readPage(String value) {
        int page = parseInt(value, 1);
        if (page < 1) {
            return 1;
        }
        return Math.min(page, MAX_PAGE);
    }

    private static int readLimit(String value) {
        int limit = parseInt(value, DEFAULT_LIMIT);
        if (limit < 1) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static int parseInt(String value, int defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return defaultValue;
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
}

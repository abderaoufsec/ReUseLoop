package com.reuseloop.controller;

import java.io.IOException;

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
import com.reuseloop.util.CsrfToken;

/**
 * Lists the resources owned by the authenticated user ("my resources").
 */
@WebServlet("/resources/mine")
public class ResourceMineServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String LIST_VIEW = "/WEB-INF/views/resources/list.jsp";
    private static final int DEFAULT_LIMIT = 12;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_PAGE = 100_000;

    private transient volatile ResourceService resourceService;

    public ResourceMineServlet() {
    }

    ResourceMineServlet(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));

        int page = readPage(request.getParameter("page"));
        int limit = readLimit(request.getParameter("size"));

        ResourceCriteria criteria = new ResourceCriteria(
                null, null, null, null, null, user.id(), (page - 1) * limit, limit);

        PagedResult<Resource> pageResult = resourceService().listResources(criteria, user);

        request.setAttribute("resources", pageResult.items());
        request.setAttribute("total", pageResult.total());
        request.setAttribute("offset", pageResult.offset());
        request.setAttribute("limit", pageResult.limit());
        request.setAttribute("hasNext", pageResult.hasNext());
        request.setAttribute("hasPrevious", pageResult.hasPrevious());
        request.setAttribute("page", page);
        request.setAttribute("mine", true);
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
        request.setAttribute("q", "");
        request.setAttribute("conditions",
                java.util.List.of("new", "like_new", "good", "fair", "poor"));
        request.setAttribute("statuses",
                java.util.List.of("available", "reserved", "claimed", "withdrawn"));

        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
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

package com.reuseloop.controller;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.PagedResult;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Lists resources with keyword search, category/condition/availability
 * filtering and pagination. Requires an authenticated session.
 */
@WebServlet("/resources")
public class ResourceListServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String LIST_VIEW = "/WEB-INF/views/resources/list.jsp";
    private static final int DEFAULT_LIMIT = 12;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_PAGE = 100_000;

    private transient volatile ResourceService resourceService;

    public ResourceListServlet() {
    }

    ResourceListServlet(ResourceService resourceService) {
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
                trim(request.getParameter("q")),
                parseLong(request.getParameter("category")),
                trim(request.getParameter("condition")),
                trim(request.getParameter("status")),
                trim(request.getParameter("department")),
                parseLong(request.getParameter("owner")),
                (page - 1) * limit,
                limit);

        PagedResult<Resource> pageResult = resourceService().listResources(criteria, user);

        List<Category> categories = resourceService().findAllCategories();

        request.setAttribute("resources", pageResult.items());
        request.setAttribute("total", pageResult.total());
        request.setAttribute("offset", pageResult.offset());
        request.setAttribute("limit", pageResult.limit());
        request.setAttribute("hasNext", pageResult.hasNext());
        request.setAttribute("hasPrevious", pageResult.hasPrevious());
        request.setAttribute("page", page);
        request.setAttribute("filterQuery", filterQuery(criteria));
        request.setAttribute("categories", categories);
        request.setAttribute("q", criteria.keyword() == null ? "" : criteria.keyword());
        request.setAttribute("category", criteria.categoryId() == null ? "" : criteria.categoryId());
        request.setAttribute("condition", criteria.condition() == null ? "" : criteria.condition());
        request.setAttribute("status", criteria.status() == null ? "" : criteria.status());
        request.setAttribute("department", criteria.department() == null ? "" : criteria.department());
        request.setAttribute("owner", criteria.ownerId() == null ? "" : criteria.ownerId());
        request.setAttribute("conditions",
                List.of("new", "like_new", "good", "fair", "poor"));
        request.setAttribute("statuses",
                List.of("available", "reserved", "claimed", "withdrawn"));
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));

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
            limit = DEFAULT_LIMIT;
        }
        if (limit > MAX_LIMIT) {
            limit = MAX_LIMIT;
        }
        return limit;
    }

    private static String filterQuery(ResourceCriteria criteria) {
        StringBuilder query = new StringBuilder();
        if (criteria.keyword() != null && !criteria.keyword().isBlank()) {
            append(query, "q", criteria.keyword());
        }
        if (criteria.categoryId() != null) {
            append(query, "category", criteria.categoryId().toString());
        }
        if (criteria.condition() != null && !criteria.condition().isBlank()) {
            append(query, "condition", criteria.condition());
        }
        if (criteria.status() != null && !criteria.status().isBlank()) {
            append(query, "status", criteria.status());
        }
        if (criteria.department() != null && !criteria.department().isBlank()) {
            append(query, "department", criteria.department());
        }
        if (criteria.ownerId() != null) {
            append(query, "owner", criteria.ownerId().toString());
        }
        return query.toString();
    }

    private static void append(StringBuilder query, String name, String value) {
        if (query.length() > 0) {
            query.append('&');
        }
        query.append(name).append('=').append(URLEncoder.encode(value, StandardCharsets.UTF_8));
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

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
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

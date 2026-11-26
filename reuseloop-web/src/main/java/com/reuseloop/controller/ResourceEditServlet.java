package com.reuseloop.controller;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.User;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.ImageStore;

/**
 * Edit resource form (GET) and submission (POST). Only the owner, department
 * staff or an administrator may edit a resource. Submission is protected by a
 * CSRF token and optional image upload validation.
 */
@WebServlet("/resources/edit")
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 6 * 1024 * 1024)
public class ResourceEditServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String FORM_VIEW = "/WEB-INF/views/resources/edit.jsp";
    private static final List<String> CONDITIONS =
            List.of("new", "like_new", "good", "fair", "poor");

    private transient volatile ResourceService resourceService;
    private transient volatile ImageStore imageStore;

    public ResourceEditServlet() {
    }

    ResourceEditServlet(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        User user = requireAuthenticated(request);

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

        try {
            resourceService().ensureCanManage(resource, user);
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        request.setAttribute("resource", resource);
        request.setAttribute("categories",
                resourceService().findAllCategories());
        request.setAttribute("conditions", CONDITIONS);
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
        request.setAttribute("title", resource.title());
        request.setAttribute("description", resource.description());
        request.setAttribute("categoryId", resource.categoryId());
        request.setAttribute("condition", resource.itemCondition());
        request.setAttribute("location", resource.location());
        request.setAttribute("quantity", resource.quantity());
        request.setAttribute("imageUrl", resource.imageUrl());
        request.setAttribute("currentImageUrl", resource.imageUrl());
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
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

        String title = request.getParameter("title");
        String description = request.getParameter("description");
        Long categoryId = parseLong(request.getParameter("categoryId"));
        String condition = request.getParameter("condition");
        String location = request.getParameter("location");
        int quantity = parseQuantity(request.getParameter("quantity"),
                current.quantity());

        String imageUrl = current.imageUrl();
        boolean imageSaved = false;
        try {
            Collection<Part> parts = request.getParts();
            if (parts != null) {
                for (Part part : parts) {
                    if ("image".equals(part.getName())
                            && part.getSubmittedFileName() != null
                            && !part.getSubmittedFileName().isBlank()) {
                        imageUrl = imageStore().savePart(part);
                        imageSaved = true;
                        break;
                    }
                }
            }
        } catch (IllegalArgumentException exception) {
            showForm(request, response, current, title, description, categoryId,
                    condition, location, quantity, current.imageUrl(),
                    exception.getMessage());
            return;
        } catch (IllegalStateException exception) {
            showForm(request, response, current, title, description, categoryId,
                    condition, location, quantity, current.imageUrl(),
                    "The uploaded file is too large. The maximum is 5 MB.");
            return;
        } catch (ServletException exception) {
            showForm(request, response, current, title, description, categoryId,
                    condition, location, quantity, current.imageUrl(),
                    "The upload could not be read. Please try again.");
            return;
        }

        ResourceInput input = new ResourceInput(
                title, description, categoryId == null ? 0 : categoryId,
                condition, location, quantity, imageUrl);

        try {
            resourceService().updateResource(id, input, user);
            response.sendRedirect(
                    request.getContextPath() + "/resources/detail?id=" + id);
            return;
        } catch (com.reuseloop.service.ValidationException exception) {
            if (imageSaved) {
                imageStore().delete(imageUrl);
                imageUrl = current.imageUrl();
            }
            showForm(request, response, current, title, description, categoryId,
                    condition, location, quantity, imageUrl,
                    null, exception.getErrors());
            return;
        } catch (RuntimeException exception) {
            if (imageSaved) {
                imageStore().delete(imageUrl);
            }
            throw exception;
        }
    }

    private void showForm(HttpServletRequest request,
            HttpServletResponse response,
            Resource resource,
            String title, String description, Long categoryId,
            String condition, String location, int quantity,
            String imageUrl, String error)
            throws ServletException, IOException {

        showForm(request, response, resource, title, description, categoryId,
                condition, location, quantity, imageUrl, error, null);
    }

    private void showForm(HttpServletRequest request,
            HttpServletResponse response,
            Resource resource,
            String title, String description, Long categoryId,
            String condition, String location, int quantity,
            String imageUrl, String error,
            Map<String, String> fieldErrors)
            throws ServletException, IOException {

        User user = requireAuthenticated(request);

        try {
            resourceService().ensureCanManage(resource, user);
        } catch (AuthorizationException exception) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        request.setAttribute("resource", resource);
        request.setAttribute("categories",
                resourceService().findAllCategories());
        request.setAttribute("conditions", CONDITIONS);
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
        request.setAttribute("title", title);
        request.setAttribute("description", description);
        request.setAttribute("categoryId", categoryId == null ? "" : categoryId);
        request.setAttribute("condition", condition == null ? "" : condition);
        request.setAttribute("location", location == null ? "" : location);
        request.setAttribute("quantity", quantity);
        request.setAttribute("imageUrl", imageUrl);
        request.setAttribute("currentImageUrl", resource.imageUrl());
        if (error != null) {
            request.setAttribute("error", error);
        }
        if (fieldErrors != null) {
            request.setAttribute("errors", fieldErrors);
        }
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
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

    private static int parseQuantity(String value, int defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return 0;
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

    private ImageStore imageStore() {
        ImageStore current = imageStore;
        if (current == null) {
            synchronized (this) {
                current = imageStore;
                if (current == null) {
                    current = new ImageStore(resolveBaseDir());
                    imageStore = current;
                }
            }
        }
        return current;
    }

    private Path resolveBaseDir() {
        String configured = System.getenv("REUSELOOP_UPLOAD_DIR");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String realPath = getServletContext().getRealPath("/");
        Path base = realPath == null
                ? Path.of(System.getProperty("java.io.tmpdir"))
                : Path.of(realPath);
        return base.resolve("reuseloop-uploads");
    }
}

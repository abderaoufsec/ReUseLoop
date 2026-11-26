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

import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.User;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.ImageStore;

/**
 * Publish resource form (GET) and submission (POST). Submission is a
 * state-changing operation protected by a CSRF token and optional image
 * upload validation.
 */
@WebServlet("/resources/publish")
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 6 * 1024 * 1024)
public class ResourcePublishServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String FORM_VIEW = "/WEB-INF/views/resources/publish.jsp";
    private static final List<String> CONDITIONS =
            List.of("new", "like_new", "good", "fair", "poor");

    private transient volatile ResourceService resourceService;
    private transient volatile ImageStore imageStore;

    public ResourcePublishServlet() {
    }

    ResourcePublishServlet(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        requireAuthenticated(request);

        request.setAttribute("categories",
                resourceService().findAllCategories());
        request.setAttribute("conditions", CONDITIONS);
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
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

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));

        String title = request.getParameter("title");
        String description = request.getParameter("description");
        Long categoryId = parseLong(request.getParameter("categoryId"));
        String condition = request.getParameter("condition");
        String location = request.getParameter("location");
        int quantity = parseQuantity(request.getParameter("quantity"), 1);

        String imageUrl = null;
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
            showForm(request, response, title, description, categoryId, condition,
                    location, quantity, null,
                    exception.getMessage());
            return;
        } catch (IllegalStateException exception) {
            // Thrown by the container when the upload exceeds @MultipartConfig.
            showForm(request, response, title, description, categoryId, condition,
                    location, quantity, null,
                    "The uploaded file is too large. The maximum is 5 MB.");
            return;
        } catch (ServletException exception) {
            showForm(request, response, title, description, categoryId, condition,
                    location, quantity, null,
                    "The upload could not be read. Please try again.");
            return;
        }

        ResourceInput input = new ResourceInput(
                title, description, categoryId == null ? 0 : categoryId,
                condition, location, quantity, imageUrl);

        try {
            Resource created = resourceService().createResource(input, user);
            response.sendRedirect(
                    request.getContextPath() + "/resources/detail?id=" + created.id());
            return;
        } catch (com.reuseloop.service.ValidationException exception) {
            if (imageSaved) {
                imageStore().delete(imageUrl);
                imageUrl = null;
            }
            showForm(request, response, title, description, categoryId, condition,
                    location, quantity, imageUrl,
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
            String title, String description, Long categoryId,
            String condition, String location, int quantity,
            String imageUrl, String error)
            throws ServletException, IOException {

        showForm(request, response, title, description, categoryId, condition,
                location, quantity, imageUrl, error, null);
    }

    private void showForm(HttpServletRequest request,
            HttpServletResponse response,
            String title, String description, Long categoryId,
            String condition, String location, int quantity,
            String imageUrl, String error,
            Map<String, String> fieldErrors)
            throws ServletException, IOException {

        requireAuthenticated(request);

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
        if (error != null) {
            request.setAttribute("error", error);
        }
        if (fieldErrors != null) {
            request.setAttribute("errors", fieldErrors);
        }
        request.getRequestDispatcher(FORM_VIEW).forward(request, response);
    }

    private void requireAuthenticated(HttpServletRequest request) throws ServletException {
        if (!AuthSession.isAuthenticated(request)) {
            throw new ServletException("User not authenticated");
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
            // Force a validation error rather than silently substituting a
            // value the user did not send.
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

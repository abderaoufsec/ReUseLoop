package com.reuseloop.controller;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.util.ImageStore;

/**
 * Serves privately uploaded resource images.
 *
 * <p>The {@link com.reuseloop.filter.AuthenticationFilter} maps
 * {@code /images/*} outside the public allow-list, so only authenticated users
 * can fetch images. File names are server-generated UUIDs and are validated by
 * {@link ImageStore} before being resolved, which prevents path traversal.</p>
 */
@WebServlet("/images/*")
public class ImageServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient volatile ImageStore imageStore;

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        String pathInfo = request.getPathInfo();
        if (pathInfo == null || pathInfo.length() <= 1) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        String fileName = pathInfo.substring(1);

        try {
            Path file = imageStore().pathOf(fileName);
            if (!Files.isRegularFile(file)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }

            String contentType = contentTypeOf(fileName);
            if (contentType != null) {
                response.setContentType(contentType);
            }
            response.setHeader("X-Content-Type-Options", "nosniff");

            try (InputStream input = Files.newInputStream(file)) {
                input.transferTo(response.getOutputStream());
            }
        } catch (IllegalArgumentException exception) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private static String contentTypeOf(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return null;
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

        ServletContext context = getServletContext();
        String realPath = context == null ? null : context.getRealPath("/");
        Path base = realPath == null
                ? Path.of(System.getProperty("java.io.tmpdir"))
                : Path.of(realPath);
        return base.resolve("reuseloop-uploads");
    }
}

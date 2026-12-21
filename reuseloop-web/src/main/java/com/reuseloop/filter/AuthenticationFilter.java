package com.reuseloop.filter;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.User;
import com.reuseloop.util.AuthSession;

/**
 * Protects every route except the public entry points.
 *
 * <p>Authentication is decided only from the server-side session. A role,
 * user id or e-mail parameter sent by the browser is never consulted.</p>
 */
public final class AuthenticationFilter implements Filter {

    @Override
    public void doFilter(
            ServletRequest servletRequest,
            ServletResponse servletResponse,
            FilterChain chain) throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        String path = request.getRequestURI()
                .substring(request.getContextPath().length());

        if (isPublic(path)) {
            chain.doFilter(request, response);
            return;
        }

        User user = AuthSession.currentUser(request).orElse(null);
        if (user != null) {
            chain.doFilter(request, response);
            return;
        }

        if ("/api".equals(path) || path.startsWith("/api/")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.setHeader("Cache-Control", "no-store");
            response.getWriter().write(
                    "{\"error\":{\"code\":\"unauthenticated\","
                    + "\"message\":\"Sign in is required.\"}}");
            return;
        }

        String next = URLEncoder.encode(path, StandardCharsets.UTF_8);
        response.sendRedirect(
                request.getContextPath() + "/login?next=" + next);
    }

    static boolean isPublic(String path) {
        return path.isEmpty()
                || "/".equals(path)
                || "/login".equals(path)
                || "/register".equals(path)
                || "/favicon.ico".equals(path)
                || path.startsWith("/assets/");
    }
}

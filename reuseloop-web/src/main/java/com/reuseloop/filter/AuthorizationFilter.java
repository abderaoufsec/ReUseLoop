package com.reuseloop.filter;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.util.AuthSession;

/**
 * Role-based authorization for administrative and staff areas.
 *
 * <p>The required role is derived from the server-side path and the user's
 * role is read from the session object that was loaded from the database at
 * login. It is never read from request parameters.</p>
 */
public final class AuthorizationFilter implements Filter {

    @Override
    public void doFilter(
            ServletRequest servletRequest,
            ServletResponse servletResponse,
            FilterChain chain) throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        String path = request.getRequestURI()
                .substring(request.getContextPath().length());

        boolean adminArea = path.startsWith("/admin");
        boolean staffArea = path.startsWith("/staff");

        if (!adminArea && !staffArea) {
            chain.doFilter(request, response);
            return;
        }

        User user = AuthSession.currentUser(request).orElse(null);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        boolean allowed = adminArea
                ? user.role() == Role.ADMIN
                : user.isStaffOrAdmin();

        if (!allowed) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        chain.doFilter(request, response);
    }
}

package com.reuseloop.controller;

import java.io.IOException;

import com.reuseloop.model.User;
import com.reuseloop.service.AdminService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Handles the admin form that changes a user's role or status.
 */
@WebServlet("/admin/users/update")
public class AdminUserServlet extends HttpServlet {

    private AdminService adminService;

    @Override
    protected void doPost(HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        if (!CsrfToken.isValid(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        try {
            User admin = AuthSession.currentUser(request).orElseThrow();
            long userId = Long.parseLong(request.getParameter("id"));
            adminService().updateUser(
                    userId,
                    request.getParameter("role"),
                    request.getParameter("status"),
                    admin);
            response.sendRedirect(request.getContextPath()
                    + "/admin/dashboard?updated=1");
        } catch (RuntimeException exception) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private synchronized AdminService adminService() {
        if (adminService == null) {
            adminService = AdminService.createDefault();
        }
        return adminService;
    }
}

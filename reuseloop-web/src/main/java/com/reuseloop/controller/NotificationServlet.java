package com.reuseloop.controller;

import java.io.IOException;

import com.reuseloop.model.User;
import com.reuseloop.service.NotificationService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Shows the current user's notifications and handles "mark as read".
 */
@WebServlet({"/notifications", "/notifications/read"})
public class NotificationServlet extends HttpServlet {

    private NotificationService notificationService;

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response) throws ServletException, IOException {

        User user = AuthSession.currentUser(request).orElseThrow();

        request.setAttribute("notifications", notificationService().list(user));
        request.setAttribute("unreadNotificationCount",
                notificationService().unreadCount(user));
        request.getRequestDispatcher("/WEB-INF/views/notifications/mine.jsp")
                .forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        String path = request.getRequestURI()
                .substring(request.getContextPath().length());

        if (!"/notifications/read".equals(path)) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }

        if (!CsrfToken.isValid(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        try {
            User user = AuthSession.currentUser(request).orElseThrow();
            long notificationId = Long.parseLong(request.getParameter("id"));
            notificationService().markRead(notificationId, user);
            response.sendRedirect(request.getContextPath() + "/notifications");
        } catch (RuntimeException exception) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private synchronized NotificationService notificationService() {
        if (notificationService == null) {
            notificationService = NotificationService.createDefault();
        }
        return notificationService;
    }
}

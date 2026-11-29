package com.reuseloop.filter;

import java.io.IOException;

import com.reuseloop.model.User;
import com.reuseloop.service.NotificationService;
import com.reuseloop.util.AuthSession;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Adds the unread notification count to every page, so the header can show it.
 */
@WebFilter("/*")
public class NotificationViewFilter implements Filter {

    private NotificationService notificationService;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
            FilterChain chain) throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;

        AuthSession.currentUser(httpRequest).ifPresent((User user) ->
                httpRequest.setAttribute("unreadNotificationCount",
                        notificationService().unreadCount(user)));

        chain.doFilter(request, response);
    }

    private synchronized NotificationService notificationService() {
        if (notificationService == null) {
            notificationService = NotificationService.createDefault();
        }
        return notificationService;
    }
}

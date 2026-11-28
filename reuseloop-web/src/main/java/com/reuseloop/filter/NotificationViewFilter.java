package com.reuseloop.filter;

import java.io.IOException;
import com.reuseloop.service.NotificationService;
import com.reuseloop.util.AuthSession;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;

/** Makes the unread inbox count available to shared JSP navigation. */
@WebFilter("/*")
public final class NotificationViewFilter implements Filter {
    private transient volatile NotificationService service;
    @Override public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest http=(HttpServletRequest)request;
        AuthSession.currentUser(http).ifPresent(user -> http.setAttribute("unreadNotificationCount", get().unreadCount(user)));
        chain.doFilter(request,response);
    }
    private NotificationService get(){NotificationService s=service;if(s==null){s=NotificationService.createDefault();service=s;}return s;}
}

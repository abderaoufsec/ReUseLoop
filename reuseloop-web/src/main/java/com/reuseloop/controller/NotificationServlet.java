package com.reuseloop.controller;

import java.io.IOException;
import com.reuseloop.model.User;
import com.reuseloop.service.NotificationService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

/** Notification inbox and its CSRF-protected read action. */
@WebServlet({"/notifications", "/notifications/read"})
public final class NotificationServlet extends HttpServlet {
    private transient volatile NotificationService service;
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse resp)throws ServletException,IOException { User u=AuthSession.currentUser(req).orElseThrow(); req.setAttribute("notifications",service().list(u)); req.setAttribute("unreadNotificationCount",service().unreadCount(u)); req.getRequestDispatcher("/WEB-INF/views/notifications/mine.jsp").forward(req,resp); }
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse resp)throws IOException { if(!"/notifications/read".equals(req.getRequestURI().substring(req.getContextPath().length()))){resp.sendError(405);return;} if(!CsrfToken.isValid(req)){resp.sendError(403);return;} try{service().markRead(Long.parseLong(req.getParameter("id")),AuthSession.currentUser(req).orElseThrow());resp.sendRedirect(req.getContextPath()+"/notifications");}catch(RuntimeException e){resp.sendError(400);} }
    private NotificationService service(){NotificationService s=service;if(s==null){s=NotificationService.createDefault();service=s;}return s;}
}

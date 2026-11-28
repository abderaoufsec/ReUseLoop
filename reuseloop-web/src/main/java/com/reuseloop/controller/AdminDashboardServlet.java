package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.reuseloop.service.AdminService;

/**
 * Administrator-only landing page. Access is enforced by
 * {@code AuthorizationFilter}, not by hiding links.
 */
@WebServlet("/admin/dashboard")
public class AdminDashboardServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private transient volatile AdminService adminService;

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        String query = request.getParameter("q");
        request.setAttribute("summary", service().summary());
        request.setAttribute("users", service().users(query));
        request.setAttribute("q", query == null ? "" : query);
        request.getRequestDispatcher("/WEB-INF/views/admin/dashboard.jsp")
                .forward(request, response);
    }
    private AdminService service(){ AdminService current=adminService; if(current==null){current=AdminService.createDefault();adminService=current;} return current; }
}

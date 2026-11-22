package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.dao.DataAccessException;
import com.reuseloop.service.AuthService;
import com.reuseloop.service.ValidationException;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Public student registration. The form has no role field and the service
 * always creates a student account.
 */
@WebServlet("/register")
public class RegisterServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String REGISTER_VIEW =
            "/WEB-INF/views/register.jsp";

    private transient volatile AuthService authService;

    public RegisterServlet() {
    }

    RegisterServlet(AuthService authService) {
        this.authService = authService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        if (AuthSession.isAuthenticated(request)) {
            response.sendRedirect(request.getContextPath() + "/home");
            return;
        }

        showForm(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        if (!CsrfToken.isValid(request)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        String fullName = request.getParameter("fullName");
        String email = request.getParameter("email");
        String password = request.getParameter("password");
        String confirmPassword = request.getParameter("confirmPassword");

        try {
            authService().register(
                    fullName, email, password, confirmPassword);

            response.sendRedirect(
                    request.getContextPath() + "/login?registered=1");
        } catch (ValidationException exception) {
            request.setAttribute("errors", exception.getErrors());
            request.setAttribute("fullName", fullName);
            request.setAttribute("email", email);
            showForm(request, response);
        } catch (DataAccessException exception) {
            log("Registration failed because of a database error", exception);
            request.setAttribute("error",
                    "Unable to create the account right now. Please try again later.");
            request.setAttribute("fullName", fullName);
            request.setAttribute("email", email);
            showForm(request, response);
        }
    }

    private void showForm(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));

        request.getRequestDispatcher(REGISTER_VIEW)
                .forward(request, response);
    }

    private AuthService authService() {
        AuthService current = authService;
        if (current == null) {
            synchronized (this) {
                current = authService;
                if (current == null) {
                    current = AuthService.createDefault();
                    authService = current;
                }
            }
        }
        return current;
    }
}

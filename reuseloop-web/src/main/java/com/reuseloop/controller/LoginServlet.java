package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.User;
import com.reuseloop.service.AuthService;
import com.reuseloop.service.AuthenticationException;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Login form and credential submission.
 */
@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String LOGIN_VIEW = "/WEB-INF/views/login.jsp";

    private transient volatile AuthService authService;

    public LoginServlet() {
    }

    LoginServlet(AuthService authService) {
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

        String email = request.getParameter("email");
        String password = request.getParameter("password");
        String next = safeNext(request.getParameter("next"),
                request.getContextPath());

        try {
            User user = authService().login(email, password);

            // Rotates the session: the pre-login identifier is invalidated.
            AuthSession.login(request, user);

            response.sendRedirect(next != null
                    ? next
                    : request.getContextPath() + "/home");
        } catch (AuthenticationException exception) {
            request.setAttribute("error",
                    "Invalid e-mail address or password.");
            showForm(request, response);
        } catch (RuntimeException exception) {
            log("Login failed because of a server-side error", exception);
            request.setAttribute("error",
                    "Unable to sign in right now. Please try again later.");
            showForm(request, response);
        }
    }

    private void showForm(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        String next = safeNext(request.getParameter("next"),
                request.getContextPath());

        request.setAttribute("next", next == null ? "" : next);
        request.setAttribute("email", request.getParameter("email"));
        request.setAttribute("registered",
                "1".equals(request.getParameter("registered")));
        request.setAttribute("loggedOut",
                "1".equals(request.getParameter("loggedOut")));
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));

        request.getRequestDispatcher(LOGIN_VIEW)
                .forward(request, response);
    }

    /**
     * Accepts only an absolute path inside this application. External URLs,
     * protocol-relative URLs and line breaks are rejected, preventing open
     * redirects.
     */
    static String safeNext(String candidate, String contextPath) {
        if (candidate == null || candidate.isBlank() || candidate.length() > 512) {
            return null;
        }

        String prefix = contextPath == null || contextPath.isEmpty()
                ? "/"
                : contextPath + "/";

        if (!candidate.startsWith(prefix)
                || candidate.startsWith("//")
                || candidate.contains("\\")
                || candidate.contains("..")
                || candidate.contains("\r")
                || candidate.contains("\n")) {
            return null;
        }

        return candidate;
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

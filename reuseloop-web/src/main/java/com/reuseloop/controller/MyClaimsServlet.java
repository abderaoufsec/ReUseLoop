package com.reuseloop.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.reuseloop.model.User;
import com.reuseloop.service.ReservationService;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Lists the current user's claims and waiting-list requests.
 */
@WebServlet("/claims/mine")
public class MyClaimsServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String VIEW = "/WEB-INF/views/claims/mine.jsp";

    private transient ReservationService reservationService;

    public MyClaimsServlet() {
    }

    MyClaimsServlet(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Override
    protected void doGet(HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        User user = AuthSession.currentUser(request)
                .orElseThrow(() -> new ServletException("User not authenticated"));

        request.setAttribute("claims", reservationService().listMyClaims(user));
        request.setAttribute("csrfToken",
                CsrfToken.getOrCreate(request.getSession(true)));
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    private synchronized ReservationService reservationService() {
        if (reservationService == null) {
            reservationService = ReservationService.createDefault();
        }
        return reservationService;
    }
}

package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

/**
 * Smoke test for the MVC request path.
 *
 * <p>It verifies that the home controller is mapped to {@code /home} and that
 * it forwards to the protected view under {@code WEB-INF}, rather than
 * exposing the JSP directly. The servlet API collaborators are lightweight
 * dynamic proxies so the test needs no mocking framework.</p>
 */
class HomeServletTest {

    private static final String HOME_VIEW = "/WEB-INF/views/home.jsp";

    @Test
    void servletIsMappedToHome() {
        WebServlet mapping = HomeServlet.class.getAnnotation(WebServlet.class);

        assertArrayEquals(new String[] { "/home" }, mapping.value());
    }

    @Test
    void doGetForwardsToProtectedHomeView()
            throws ServletException, IOException {

        AtomicReference<String> requestedPath = new AtomicReference<>();
        AtomicReference<Object[]> forwardedArguments = new AtomicReference<>();

        RequestDispatcher dispatcher = (RequestDispatcher) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] { RequestDispatcher.class },
                (proxy, method, args) -> {
                    if ("forward".equals(method.getName())) {
                        forwardedArguments.set(args);
                    }
                    return null;
                });

        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] { HttpServletRequest.class },
                (proxy, method, args) -> {
                    if ("getRequestDispatcher".equals(method.getName())) {
                        requestedPath.set((String) args[0]);
                        return dispatcher;
                    }
                    return null;
                });

        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] { HttpServletResponse.class },
                (proxy, method, args) -> null);

        new HomeServlet().doGet(request, response);

        assertEquals(HOME_VIEW, requestedPath.get(),
                "Controller must request the protected view");
        assertTrue(forwardedArguments.get() != null,
                "Controller must forward rather than expose the JSP");
        assertSame(request, forwardedArguments.get()[0]);
        assertSame(response, forwardedArguments.get()[1]);
    }
}

package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.annotation.WebServlet;

import org.junit.jupiter.api.Test;

import com.reuseloop.support.TestHttp;

class RootRedirectServletTest {

    @Test
    void servletIsMappedToContextRoot() {
        WebServlet mapping = RootRedirectServlet.class.getAnnotation(WebServlet.class);

        assertArrayEquals(new String[] { "" }, mapping.value());
    }

    @Test
    void rootRedirectsToProtectedHome() throws Exception {
        AtomicReference<String> redirect = new AtomicReference<>();

        new RootRedirectServlet().doGet(
                TestHttp.request(null, Map.of(), "/reuseloop", "/reuseloop/"),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/home", redirect.get());
    }
}

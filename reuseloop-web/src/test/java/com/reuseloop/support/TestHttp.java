package com.reuseloop.support;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Small dynamic-proxy helpers for servlet tests. They keep the test suite free
 * of a mocking framework and return sane defaults for unused methods.
 */
public final class TestHttp {

    private TestHttp() {
    }

    public static HttpSession session(Map<String, Object> attributes) {
        return session(attributes, new AtomicBoolean(), new AtomicInteger());
    }

    public static HttpSession session(
            Map<String, Object> attributes,
            AtomicBoolean invalidated,
            AtomicInteger maxInactiveSeconds) {

        Map<String, Object> values = attributes == null
                ? new HashMap<>()
                : attributes;

        return proxy(HttpSession.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getAttribute":
                    return values.get((String) args[0]);
                case "setAttribute":
                    values.put((String) args[0], args[1]);
                    return null;
                case "removeAttribute":
                    values.remove((String) args[0]);
                    return null;
                case "invalidate":
                    invalidated.set(true);
                    values.clear();
                    return null;
                case "setMaxInactiveInterval":
                    maxInactiveSeconds.set((Integer) args[0]);
                    return null;
                case "getId":
                    return "test-session";
                case "isNew":
                    return false;
                default:
                    return defaultValue(method.getReturnType());
            }
        });
    }

    public static HttpServletRequest request(
            HttpSession session, Map<String, String> parameters) {
        return request(session, parameters, "/reuseloop", "/reuseloop/home");
    }

    public static HttpServletRequest request(
            HttpSession session,
            Map<String, String> parameters,
            String contextPath,
            String requestUri) {

        return request(session, parameters, contextPath, requestUri,
                new HashMap<>(), new AtomicReference<>());
    }

    /**
     * Request proxy that also captures request attributes and the path passed
     * to {@code getRequestDispatcher()}.
     */
    public static HttpServletRequest request(
            HttpSession session,
            Map<String, String> parameters,
            String contextPath,
            String requestUri,
            Map<String, Object> requestAttributes,
            AtomicReference<String> forwardPath) {

        Map<String, String> values = parameters == null
                ? Map.of()
                : parameters;

        return proxy(HttpServletRequest.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getSession":
                    return session;
                case "getParameter":
                    return values.get((String) args[0]);
                case "getContextPath":
                    return contextPath;
                case "getRequestURI":
                    return requestUri;
                case "getMethod":
                    return "POST";
                case "setAttribute":
                    requestAttributes.put((String) args[0], args[1]);
                    return null;
                case "getAttribute":
                    return requestAttributes.get((String) args[0]);
                case "getRequestDispatcher":
                    forwardPath.set((String) args[0]);
                    return proxy(jakarta.servlet.RequestDispatcher.class,
                            (dispatcher, dispatcherMethod, dispatcherArgs) -> null);
                default:
                    return defaultValue(method.getReturnType());
            }
        });
    }

    public static HttpServletResponse response(
            AtomicReference<String> redirect,
            AtomicInteger errorStatus) {

        return proxy(HttpServletResponse.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "sendRedirect":
                    redirect.set((String) args[0]);
                    return null;
                case "sendError":
                    errorStatus.set((Integer) args[0]);
                    return null;
                case "setStatus":
                    errorStatus.set((Integer) args[0]);
                    return null;
                default:
                    return defaultValue(method.getReturnType());
            }
        });
    }

    public static FilterChain chain(AtomicBoolean invoked) {
        return proxy(FilterChain.class, (proxy, method, args) -> {
            if ("doFilter".equals(method.getName())) {
                invoked.set(true);
            }
            return null;
        });
    }

    public static <T> T proxy(
            Class<T> type,
            java.lang.reflect.InvocationHandler handler) {

        return type.cast(Proxy.newProxyInstance(
                TestHttp.class.getClassLoader(),
                new Class<?>[] { type },
                handler));
    }

    public static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return (char) 0;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0F;
        }
        if (type == double.class) {
            return 0D;
        }
        return null;
    }
}

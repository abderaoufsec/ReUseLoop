package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.model.Resource;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ResourceDeletionRejectedException;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Tests for {@link ResourceDeleteServlet}: CSRF protection, authorization and
 * the safe deletion rule.
 */
class ResourceDeleteServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User user() {
        return new User(1, "owner@example.test", "Owner", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    @Test
    void invalidCsrfBlocksDeletion() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "expected",
                        AuthSession.USER_ATTRIBUTE, user())));
        AtomicInteger status = new AtomicInteger();

        new ResourceDeleteServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "wrong",
                        "id", "7")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(service.deleteCalled);
    }

    @Test
    void validDeletionRedirectsToList() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, user())));
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceDeleteServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(service.deleteCalled);
        assertEquals(7L, service.lastId);
        assertEquals("/reuseloop/resources?deleted=1", redirect.get());
    }

    @Test
    void deletionRejectedRedirectsBackToDetail() throws Exception {
        StubResourceService service = new StubResourceService();
        service.failure = new ResourceDeletionRejectedException(
                "Cannot delete: active reservations or exchange history.");

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, user())));
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceDeleteServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertEquals("/reuseloop/resources/detail?id=7&deleteRejected=1", redirect.get());
    }

    @Test
    void notFoundReturns404() throws Exception {
        StubResourceService service = new StubResourceService();
        service.setNotFound(true);
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, user())));
        AtomicInteger status = new AtomicInteger();

        new ResourceDeleteServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "id", "999")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(404, status.get());
    }

    @Test
    void unauthorizedReturns403() throws Exception {
        StubResourceService service = new StubResourceService();
        // Resource owned by user 2; viewer is user 1 (student, not staff/admin).
        service.setResourceOwnerId(2L);
        service.failure = null;
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, user())));
        AtomicInteger status = new AtomicInteger();

        new ResourceDeleteServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "id", "7")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
    }

    private static final class StubResourceService extends ResourceService {

        private boolean deleteCalled;
        private long lastId;
        private boolean notFound;
        private Resource resource;
        private RuntimeException failure;

        StubResourceService() {
            super(new StubDao());
            resource = new Resource(7, 1L, 1L, "Title", "Description", "good",
                    "available", "Loc", 1, null, NOW, NOW, "Books", "Computer Science");
        }

        void setResourceOwnerId(long ownerId) {
            resource = new Resource(7, ownerId, 1L, "Title", "Description", "good",
                    "available", "Loc", 1, null, NOW, NOW, "Books", "Computer Science");
        }

        @Override
        public Resource getResource(long id, User viewer) {
            if (notFound) {
                throw new ResourceNotFoundException("Resource not found.");
            }
            return resource;
        }

        @Override
        public void deleteResource(long id, User owner) {
            deleteCalled = true;
            lastId = id;
            if (failure != null) {
                throw failure;
            }
        }

        void setNotFound(boolean notFound) {
            this.notFound = notFound;
        }
    }

    private static final class StubDao implements com.reuseloop.dao.ResourceDao {

        @Override
        public com.reuseloop.model.Resource insert(com.reuseloop.model.Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<com.reuseloop.model.Resource> findById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int update(com.reuseloop.model.Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deleteById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.List<com.reuseloop.model.Resource> findByOwner(long ownerId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long count(com.reuseloop.dao.ResourceCriteria criteria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.List<com.reuseloop.model.Resource> findPage(
                com.reuseloop.dao.ResourceCriteria criteria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long countActiveReservations(long itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long countExchangeHistory(long itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean categoryExists(long categoryId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.List<com.reuseloop.model.Category> findAllCategories() {
            throw new UnsupportedOperationException();
        }
    }
}

package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.dao.PagedResult;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.AuthorizationException;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.service.ValidationException;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Tests for {@link ResourcePublishServlet}: CSRF protection, successful
 * publication, and validation feedback.
 */
class ResourcePublishServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User owner() {
        return new User(1, "owner@example.test", "Owner", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    @Test
    void getPublishForwardsToForm() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(AuthSession.USER_ATTRIBUTE, owner())));

        AtomicReference<String> forward = new AtomicReference<>();
        Map<String, Object> attributes = new HashMap<>();

        new ResourcePublishServlet(service).doGet(
                TestHttp.request(session, null, "/reuseloop", "/reuseloop/resources/publish",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/publish.jsp", forward.get());
        assertTrue(attributes.containsKey("csrfToken"));
        assertTrue(attributes.containsKey("categories"));
    }

    @Test
    void invalidCsrfBlocksPublication() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "expected",
                        AuthSession.USER_ATTRIBUTE, owner())));
        AtomicInteger status = new AtomicInteger();

        new ResourcePublishServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "wrong",
                        "title", "T", "description", "D", "categoryId", "1",
                        "condition", "good", "quantity", "1")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(service.createCalled);
    }

    @Test
    void validPublicationCreatesResourceAndRedirects() throws Exception {
        StubResourceService service = new StubResourceService();
        Resource created = new Resource(7, 1L, 1L, "Title", "Description", "good",
                "available", "Loc", 2, null, NOW, NOW, "Books", "Computer Science");
        service.created = created;

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, owner())));
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourcePublishServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "title", "Title", "description", "Description",
                        "categoryId", "1", "condition", "good", "location", "Loc",
                        "quantity", "2")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(service.createCalled);
        assertEquals("/reuseloop/resources/detail?id=7", redirect.get());
        assertEquals("Title", service.lastInput.title());
        assertEquals(1L, service.lastInput.categoryId());
        assertEquals(2, service.lastInput.quantity());
    }

    @Test
    void validationErrorsRedisplayForm() throws Exception {
        StubResourceService service = new StubResourceService();
        service.failure = new ValidationException(Map.of("title", "Title is required."));

        HttpSession session = TestHttp.session(new HashMap<>(
                Map.of(CsrfToken.SESSION_ATTRIBUTE, "token",
                        AuthSession.USER_ATTRIBUTE, owner())));
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new ResourcePublishServlet(service).doPost(
                TestHttp.request(session, Map.of(CsrfToken.PARAMETER, "token",
                        "title", "", "description", "Description",
                        "categoryId", "1", "condition", "good", "quantity", "1"),
                        "/reuseloop", "/reuseloop/resources/publish",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/publish.jsp", forward.get());
        assertTrue(attributes.containsKey("errors"));
        assertEquals("", attributes.get("title"));
    }

    private static final class StubResourceService extends ResourceService {

        private boolean createCalled;
        private ResourceInput lastInput;
        private Resource created;
        private RuntimeException failure;

        StubResourceService() {
            super(new UnsupportedDao());
        }

        @Override
        public Resource createResource(ResourceInput input, User owner) {
            createCalled = true;
            lastInput = input;
            if (failure != null) {
                throw failure;
            }
            return created;
        }
    }

    private static final class UnsupportedDao implements ResourceDao {

        @Override
        public Resource insert(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Resource> findById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int update(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deleteById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Resource> findByOwner(long ownerId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long count(ResourceCriteria criteria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Resource> findPage(ResourceCriteria criteria) {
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
        public List<Category> findAllCategories() {
            return List.of();
        }
    }
}

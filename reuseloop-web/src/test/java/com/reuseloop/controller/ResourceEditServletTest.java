package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.PagedResult;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.service.ValidationException;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Tests for {@link ResourceEditServlet}: CSRF protection, ownership
 * authorization, validation feedback and successful updates.
 */
class ResourceEditServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User owner() {
        return new User(1, "owner@example.test", "Owner", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    private static Map<String, Object> sessionAttributes() {
        return new HashMap<>(Map.of(
                CsrfToken.SESSION_ATTRIBUTE, "token",
                AuthSession.USER_ATTRIBUTE, owner()));
    }

    @Test
    void getEditFormRequiresOwnership() throws Exception {
        StubResourceService service = new StubResourceService();
        service.resource = resource(2L);
        HttpSession session = TestHttp.session(sessionAttributes());
        AtomicInteger status = new AtomicInteger();

        new ResourceEditServlet(service).doGet(
                TestHttp.request(session, Map.of("id", "7"),
                        "/reuseloop", "/reuseloop/resources/edit"),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
    }

    @Test
    void getEditFormRendersForOwner() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(sessionAttributes());
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new ResourceEditServlet(service).doGet(
                TestHttp.request(session, Map.of("id", "7"),
                        "/reuseloop", "/reuseloop/resources/edit",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/edit.jsp", forward.get());
        assertTrue(attributes.containsKey("categories"));
        assertTrue(attributes.containsKey("conditions"));
        assertTrue(attributes.containsKey("csrfToken"));
        assertEquals(7L, ((Resource) attributes.get("resource")).id());
    }

    @Test
    void invalidCsrfBlocksUpdate() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(new HashMap<>(Map.of(
                CsrfToken.SESSION_ATTRIBUTE, "expected",
                AuthSession.USER_ATTRIBUTE, owner())));
        AtomicInteger status = new AtomicInteger();

        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "7",
                        CsrfToken.PARAMETER, "wrong")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
        assertFalse(service.updateCalled);
    }

    @Test
    void unauthorizedUpdateReturns403() throws Exception {
        StubResourceService service = new StubResourceService();
        service.resource = resource(2L);
        HttpSession session = TestHttp.session(sessionAttributes());
        AtomicInteger status = new AtomicInteger();

        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "7",
                        CsrfToken.PARAMETER, "token",
                        "title", "Stolen", "description", "D",
                        "categoryId", "1", "condition", "good", "quantity", "1")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
        assertFalse(service.updateCalled);
    }

    @Test
    void invalidIdReturns400AndMissingResourceReturns404() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(sessionAttributes());

        AtomicInteger badId = new AtomicInteger();
        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "not-a-number",
                        CsrfToken.PARAMETER, "token")),
                TestHttp.response(new AtomicReference<>(), badId));
        assertEquals(400, badId.get());

        service.notFound = true;
        AtomicInteger missing = new AtomicInteger();
        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "999",
                        CsrfToken.PARAMETER, "token")),
                TestHttp.response(new AtomicReference<>(), missing));
        assertEquals(404, missing.get());
    }

    @Test
    void validUpdateRedirectsToDetail() throws Exception {
        StubResourceService service = new StubResourceService();
        HttpSession session = TestHttp.session(sessionAttributes());
        AtomicReference<String> redirect = new AtomicReference<>();

        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "7",
                        CsrfToken.PARAMETER, "token",
                        "title", "Updated", "description", "New description",
                        "categoryId", "1", "condition", "fair",
                        "location", "Library", "quantity", "4")),
                TestHttp.response(redirect, new AtomicInteger()));

        assertTrue(service.updateCalled);
        assertEquals(7L, service.lastId);
        assertEquals("Updated", service.lastInput.title());
        assertEquals(4, service.lastInput.quantity());
        assertEquals("/reuseloop/resources/detail?id=7", redirect.get());
    }

    @Test
    void validationErrorsRedisplayFormWithFields() throws Exception {
        StubResourceService service = new StubResourceService();
        service.failure = new ValidationException(
                Map.of("title", "Title is required."));
        HttpSession session = TestHttp.session(sessionAttributes());
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new ResourceEditServlet(service).doPost(
                TestHttp.request(session, Map.of("id", "7",
                        CsrfToken.PARAMETER, "token",
                        "title", "", "description", "D",
                        "categoryId", "1", "condition", "good", "quantity", "zzz"),
                        "/reuseloop", "/reuseloop/resources/edit",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/edit.jsp", forward.get());
        assertTrue(attributes.containsKey("errors"));
        assertEquals(0, attributes.get("quantity"),
                "Non-numeric quantity must be rejected, not silently replaced");
    }

    private static Resource resource(long ownerId) {
        return new Resource(7, ownerId, 1L, "Title", "Description", "good",
                "available", "Loc", 1, null, NOW, NOW, "Books",
                "Computer Science");
    }

    private static final class StubResourceService extends ResourceService {

        private Resource resource = resource(1L);
        private boolean notFound;
        private boolean updateCalled;
        private long lastId;
        private ResourceInput lastInput;
        private RuntimeException failure;

        StubResourceService() {
            super(new UnsupportedDao());
        }

        @Override
        public Resource getResource(long id, User viewer) {
            if (notFound) {
                throw new ResourceNotFoundException("Resource not found.");
            }
            return resource;
        }

        @Override
        public Resource updateResource(long id, ResourceInput input, User editor) {
            updateCalled = true;
            lastId = id;
            lastInput = input;
            if (failure != null) {
                throw failure;
            }
            return resource;
        }

        @Override
        public List<Category> findAllCategories() {
            return List.of(new Category(1L, "Books", "books"));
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
            throw new UnsupportedOperationException();
        }
    }
}

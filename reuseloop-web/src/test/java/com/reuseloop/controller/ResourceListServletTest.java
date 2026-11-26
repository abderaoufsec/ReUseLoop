package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.ResourceService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;

/**
 * Tests for {@link ResourceListServlet}: parameter parsing, defaults,
 * pagination clamping and the attributes rendered by the JSP.
 */
class ResourceListServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User viewer() {
        return new User(1, "viewer@example.test", "Viewer", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
    }

    private static HttpSession session() {
        return TestHttp.session(new HashMap<>(Map.of(
                AuthSession.USER_ATTRIBUTE, viewer())));
    }

    @Test
    void invalidPageAndSizeFallBackToSafeDefaults() throws Exception {
        StubResourceService service = new StubResourceService();

        new ResourceListServlet(service).doGet(
                TestHttp.request(session(), Map.of("page", "abc", "size", "-9")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals(0, service.criteria.offset());
        assertEquals(12, service.criteria.limit());
    }

    @Test
    void filtersAndPaginationAreParsed() throws Exception {
        StubResourceService service = new StubResourceService();

        new ResourceListServlet(service).doGet(
                TestHttp.request(session(), Map.of(
                        "q", "  laptop  ",
                        "category", "2",
                        "condition", "good",
                        "status", "available",
                        "page", "3",
                        "size", "5")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("laptop", service.criteria.keyword());
        assertEquals(2L, service.criteria.categoryId());
        assertEquals("good", service.criteria.condition());
        assertEquals("available", service.criteria.status());
        assertEquals(10, service.criteria.offset());
        assertEquals(5, service.criteria.limit());
    }

    @Test
    void invalidNumericFiltersAreIgnoredGracefully() throws Exception {
        StubResourceService service = new StubResourceService();

        new ResourceListServlet(service).doGet(
                TestHttp.request(session(), Map.of(
                        "category", "not-a-number",
                        "owner", "also-bad")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertNull(service.criteria.categoryId());
        assertNull(service.criteria.ownerId());
    }

    @Test
    void oversizedPageAndSizeAreClamped() throws Exception {
        StubResourceService service = new StubResourceService();

        new ResourceListServlet(service).doGet(
                TestHttp.request(session(), Map.of(
                        "page", String.valueOf(Integer.MAX_VALUE),
                        "size", "100000")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals(100, service.criteria.limit());
        assertEquals((100_000 - 1) * 100, service.criteria.offset());
    }

    @Test
    void listAttributesArePopulatedForTheView() throws Exception {
        StubResourceService service = new StubResourceService();
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new ResourceListServlet(service).doGet(
                TestHttp.request(session(), Map.of("q", "book"),
                        "/reuseloop", "/reuseloop/resources",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/list.jsp", forward.get());
        assertTrue(attributes.containsKey("resources"));
        assertTrue(attributes.containsKey("categories"));
        assertTrue(attributes.containsKey("conditions"));
        assertTrue(attributes.containsKey("statuses"));
        assertTrue(attributes.containsKey("filterQuery"));
        assertTrue(attributes.containsKey("csrfToken"));
        assertEquals("book", attributes.get("q"));
    }

    private static final class StubResourceService extends ResourceService {

        private ResourceCriteria criteria;

        StubResourceService() {
            super(new UnsupportedDao());
        }

        @Override
        public PagedResult<Resource> listResources(
                ResourceCriteria criteria, User viewer) {
            this.criteria = criteria;
            return new PagedResult<>(List.of(), 0, criteria.offset(), criteria.limit());
        }

        @Override
        public List<Category> findAllCategories() {
            return List.of(new Category(1L, "Books", "books"),
                    new Category(2L, "Electronics", "electronics"));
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

package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.ClaimDao;
import com.reuseloop.dao.ExchangeHistoryDao;
import com.reuseloop.dao.PagedResult;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.BorrowingState;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.support.TestHttp;
import com.reuseloop.util.AuthSession;
import com.reuseloop.util.CsrfToken;
import com.reuseloop.util.TransactionRunner;
import com.reuseloop.util.TransactionWork;

/**
 * Tests for {@link ResourceDetailServlet}: authenticated viewing, invalid ids,
 * missing resources and image URL construction.
 */
class ResourceDetailServletTest {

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
    void invalidIdReturns400() throws Exception {
        AtomicInteger status = new AtomicInteger();

        new ResourceDetailServlet(new StubResourceService(),
                new StubReservationService()).doGet(
                TestHttp.request(session(), Map.of("id", "abc")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(400, status.get());
    }

    @Test
    void missingResourceReturns404() throws Exception {
        StubResourceService service = new StubResourceService();
        service.notFound = true;
        AtomicInteger status = new AtomicInteger();

        new ResourceDetailServlet(service, new StubReservationService()).doGet(
                TestHttp.request(session(), Map.of("id", "999")),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(404, status.get());
    }

    @Test
    void detailViewReceivesResourceAndEscapedImageUrl() throws Exception {
        StubResourceService service = new StubResourceService();
        service.resource = new Resource(7, 1L, 1L, "Title", "Description",
                "good", "available", "Loc", 2, "abc.png", NOW, NOW,
                "Books", "Computer Science");
        Map<String, Object> attributes = new HashMap<>();
        AtomicReference<String> forward = new AtomicReference<>();

        new ResourceDetailServlet(service, new StubReservationService()).doGet(
                TestHttp.request(session(), Map.of("id", "7"),
                        "/reuseloop", "/reuseloop/resources/detail",
                        attributes, forward),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("/WEB-INF/views/resources/detail.jsp", forward.get());
        assertEquals(7L, ((Resource) attributes.get("resource")).id());
        assertEquals("/reuseloop/images/abc.png", attributes.get("imageUrl"));
        assertTrue(attributes.containsKey("csrfToken"));
    }

    @Test
    void resourceWithoutImageHasNullImageUrl() throws Exception {
        StubResourceService service = new StubResourceService();
        Map<String, Object> attributes = new HashMap<>();

        new ResourceDetailServlet(service, new StubReservationService()).doGet(
                TestHttp.request(session(), Map.of("id", "7"),
                        "/reuseloop", "/reuseloop/resources/detail",
                        attributes, new AtomicReference<>()),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertNull(attributes.get("imageUrl"));
    }

    private static final class StubResourceService extends ResourceService {

        private Resource resource = new Resource(7, 1L, 1L, "Title", "Description",
                "good", "available", "Loc", 1, null, NOW, NOW, "Books",
                "Computer Science");
        private boolean notFound;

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
    }

    private static final class StubReservationService extends ReservationService {

        StubReservationService() {
            super(new DirectTransactionRunner(),
                    TestHttp.proxy(ResourceDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ClaimDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ReservationDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    TestHttp.proxy(ExchangeHistoryDao.class,
                            (proxy, method, args) -> TestHttp.defaultValue(
                                    method.getReturnType())),
                    Clock.systemUTC());
        }

        @Override
        public BorrowingState getBorrowingState(long itemId, User viewer) {
            return new BorrowingState(null, null, null, 0, 0);
        }
    }

    private static final class DirectTransactionRunner implements TransactionRunner {

        @Override
        public <T> T inTransaction(TransactionWork<T> work) {
            try {
                return work.execute(null);
            } catch (SQLException exception) {
                throw new IllegalStateException(exception);
            }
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

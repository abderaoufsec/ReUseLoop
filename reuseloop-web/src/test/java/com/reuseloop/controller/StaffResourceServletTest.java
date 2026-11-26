package com.reuseloop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

/**
 * Tests for {@link StaffResourceServlet}: role checks and department scoping.
 */
class StaffResourceServletTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static User user(Role role, String department) {
        return new User(1, "user@example.test", "User", role,
                UserStatus.ACTIVE, department, NOW);
    }

    private static HttpSession session(User user) {
        return TestHttp.session(new HashMap<>(Map.of(
                AuthSession.USER_ATTRIBUTE, user)));
    }

    @Test
    void studentCannotOpenDepartmentResources() throws Exception {
        StubResourceService service = new StubResourceService();
        AtomicInteger status = new AtomicInteger();

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.STUDENT, "Computer Science")),
                        Map.of()),
                TestHttp.response(new AtomicReference<>(), status));

        assertEquals(403, status.get());
        assertNull(service.criteria);
    }

    @Test
    void staffIsScopedToOwnDepartmentEvenWhenRequestSuppliesAnother() throws Exception {
        StubResourceService service = new StubResourceService();

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.STAFF, "Computer Science")),
                        Map.of("department", "Physics")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals("Computer Science", service.criteria.department());
    }

    @Test
    void staffWithoutDepartmentSeesNoResources() throws Exception {
        StubResourceService service = new StubResourceService();

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.STAFF, null)), Map.of()),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertFalse(service.serviceCalled,
                "A department-less staff account must not list every resource");
    }

    @Test
    void adminMayFilterByAnyDepartmentAndSeeAllWithoutFilter() throws Exception {
        StubResourceService service = new StubResourceService();

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.ADMIN, null)),
                        Map.of("department", "Physics")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));
        assertEquals("Physics", service.criteria.department());

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.ADMIN, null)), Map.of()),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));
        assertNull(service.criteria.department());
    }

    @Test
    void paginationParametersAreClamped() throws Exception {
        StubResourceService service = new StubResourceService();

        new StaffResourceServlet(service).doGet(
                TestHttp.request(session(user(Role.STAFF, "Computer Science")),
                        Map.of("page", "-4", "size", "9999")),
                TestHttp.response(new AtomicReference<>(), new AtomicInteger()));

        assertEquals(0, service.criteria.offset());
        assertEquals(100, service.criteria.limit());
        assertTrue(service.serviceCalled);
    }

    private static final class StubResourceService extends ResourceService {

        private boolean serviceCalled;
        private ResourceCriteria criteria;

        StubResourceService() {
            super(new UnsupportedDao());
        }

        @Override
        public PagedResult<Resource> listResources(
                ResourceCriteria criteria, User viewer) {
            serviceCalled = true;
            this.criteria = criteria;
            return new PagedResult<>(List.of(), 0, criteria.offset(), criteria.limit());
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

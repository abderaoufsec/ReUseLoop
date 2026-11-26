package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;

/**
 * Unit tests for {@link ResourceService} using an in-memory DAO. Authorization
 * rules are verified here without a database.
 */
class ResourceServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final FakeResourceDao dao = new FakeResourceDao();
    private final ResourceService service = new ResourceService(dao);

    private User owner;
    private User staffCs;
    private User staffPhysics;
    private User admin;
    private User otherStudent;

    @BeforeEach
    void setUp() {
        dao.resources.clear();
        dao.activeReservations.clear();
        dao.exchangeHistory.clear();

        owner = new User(1, "owner@example.test", "Resource Owner", Role.STUDENT,
                UserStatus.ACTIVE, "Computer Science", NOW);
        staffCs = new User(2, "staff@example.test", "CS Staff", Role.STAFF,
                UserStatus.ACTIVE, "Computer Science", NOW);
        staffPhysics = new User(3, "staff-physics@example.test", "Physics Staff",
                Role.STAFF, UserStatus.ACTIVE, "Physics", NOW);
        admin = new User(4, "admin@example.test", "Admin", Role.ADMIN,
                UserStatus.ACTIVE, null, NOW);
        otherStudent = new User(5, "other@example.test", "Other Student",
                Role.STUDENT, UserStatus.ACTIVE, "Computer Science", NOW);

        dao.addUser(owner);
        dao.addUser(staffCs);
        dao.addUser(staffPhysics);
        dao.addUser(admin);
        dao.addUser(otherStudent);
    }

    private ResourceInput input() {
        return new ResourceInput("Title", "Description", 1L, "good",
                "Building A", 2, null);
    }

    @Test
    void createResourceSetsAvailableStatusAndServerOwner() {
        Resource resource = service.createResource(input(), owner);

        assertNotNull(resource.id());
        assertEquals("available", resource.status());
        assertEquals(owner.id(), resource.ownerId());
        assertEquals(2, resource.quantity());
        assertEquals(1L, resource.categoryId());
    }

    @Test
    void createResourceRejectsInactiveOwner() {
        User suspended = new User(9, "suspended@example.test", "Suspended",
                Role.STUDENT, UserStatus.SUSPENDED, "Computer Science", NOW);
        assertThrows(AuthorizationException.class,
                () -> service.createResource(input(), suspended));
    }

    @Test
    void createResourceRejectsInvalidInput() {
        ResourceInput bad = new ResourceInput("", "", 0L, "broken", "", 0, null);
        ValidationException exception = assertThrows(ValidationException.class,
                () -> service.createResource(bad, owner));
        assertTrue(exception.getErrors().containsKey("title"));
        assertTrue(exception.getErrors().containsKey("description"));
        assertTrue(exception.getErrors().containsKey("categoryId"));
        assertTrue(exception.getErrors().containsKey("itemCondition"));
        assertTrue(exception.getErrors().containsKey("quantity"));
    }

    @Test
    void createResourceRejectsUnknownCategory() {
        ResourceInput badCategory = new ResourceInput("Title", "Description",
                999L, "good", "Building A", 1, null);
        assertThrows(ValidationException.class,
                () -> service.createResource(badCategory, owner));
    }

    @Test
    void ownerCanEditOwnResource() {
        Resource created = service.createResource(input(), owner);
        ResourceInput update = new ResourceInput("New Title", "New Description",
                2L, "like_new", "Building B", 5, null);

        Resource updated = service.updateResource(created.id(), update, owner);

        assertEquals("New Title", updated.title());
        assertEquals("like_new", updated.itemCondition());
        assertEquals(5, updated.quantity());
        assertEquals(owner.id(), updated.ownerId());
    }

    @Test
    void otherStudentCannotEditResource() {
        Resource created = service.createResource(input(), owner);
        ResourceInput update = new ResourceInput("Hacked", "Description",
                1L, "good", "Building A", 1, null);

        assertThrows(AuthorizationException.class,
                () -> service.updateResource(created.id(), update, otherStudent));
    }

    @Test
    void staffCanEditDepartmentResource() {
        Resource created = service.createResource(input(), owner);

        Resource updated = service.updateResource(created.id(), input(), staffCs);

        assertEquals("Title", updated.title());
    }

    @Test
    void staffCannotEditOtherDepartmentResource() {
        Resource created = service.createResource(input(), owner);

        assertThrows(AuthorizationException.class,
                () -> service.updateResource(created.id(), input(), staffPhysics));
    }

    @Test
    void adminCanEditAnyResource() {
        Resource created = service.createResource(input(), owner);

        Resource updated = service.updateResource(created.id(), input(), admin);

        assertEquals("Title", updated.title());
    }

    @Test
    void editRejectsUnknownResource() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateResource(999L, input(), owner));
    }

    @Test
    void ownerCanDeleteOwnResource() {
        Resource created = service.createResource(input(), owner);

        service.deleteResource(created.id(), owner);

        assertFalse(dao.exists(created.id()));
    }

    @Test
    void staffCanDeleteDepartmentResource() {
        Resource created = service.createResource(input(), owner);

        service.deleteResource(created.id(), staffCs);

        assertFalse(dao.exists(created.id()));
    }

    @Test
    void adminCanDeleteAnyResource() {
        Resource created = service.createResource(input(), owner);

        service.deleteResource(created.id(), admin);

        assertFalse(dao.exists(created.id()));
    }

    @Test
    void otherStudentCannotDeleteResource() {
        Resource created = service.createResource(input(), owner);

        assertThrows(AuthorizationException.class,
                () -> service.deleteResource(created.id(), otherStudent));
    }

    @Test
    void deleteRejectedWithActiveReservation() {
        Resource created = service.createResource(input(), owner);
        dao.activeReservations.merge(created.id(), 1L, Long::sum);

        assertThrows(ResourceDeletionRejectedException.class,
                () -> service.deleteResource(created.id(), owner));
        assertTrue(dao.exists(created.id()));
    }

    @Test
    void deleteRejectedWithExchangeHistory() {
        Resource created = service.createResource(input(), owner);
        dao.exchangeHistory.merge(created.id(), 1L, Long::sum);

        assertThrows(ResourceDeletionRejectedException.class,
                () -> service.deleteResource(created.id(), owner));
        assertTrue(dao.exists(created.id()));
    }

    @Test
    void deleteRejectsUnknownResource() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.deleteResource(999L, owner));
    }

    @Test
    void getResourceReturnsExistingResource() {
        Resource created = service.createResource(input(), owner);

        Resource found = service.getResource(created.id(), otherStudent);

        assertEquals(created.id(), found.id());
    }

    @Test
    void getResourceRejectsUnknownResource() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.getResource(999L, owner));
    }

    @Test
    void listResourcesReturnsPageWithTotal() {
        service.createResource(input(), owner);
        service.createResource(new ResourceInput("Second", "Description", 1L,
                "good", "Building A", 1, null), owner);

        com.reuseloop.dao.PagedResult<Resource> page = service.listResources(
                new ResourceCriteria(null, null, null, null, null, null, 0, 10), owner);

        assertEquals(2, page.total());
        assertEquals(2, page.items().size());
        assertTrue(page.hasNext() == false);
    }

    @Test
    void listResourcesPaginates() {
        for (int i = 0; i < 5; i++) {
            service.createResource(new ResourceInput("Item " + i, "Description",
                    1L, "good", "Building A", 1, null), owner);
        }

        com.reuseloop.dao.PagedResult<Resource> first = service.listResources(
                new ResourceCriteria(null, null, null, null, null, null, 0, 2), owner);
        com.reuseloop.dao.PagedResult<Resource> second = service.listResources(
                new ResourceCriteria(null, null, null, null, null, null, 2, 2), owner);

        assertEquals(5, first.total());
        assertEquals(2, first.items().size());
        assertTrue(first.hasNext());
        assertEquals(2, second.items().size());
        assertTrue(second.hasNext());
    }

    @Test
    void listResourcesFiltersByOwner() {
        service.createResource(input(), owner);
        service.createResource(input(), otherStudent);

        com.reuseloop.dao.PagedResult<Resource> page = service.listResources(
                new ResourceCriteria(null, null, null, null, null, owner.id(), 0, 10), staffCs);

        assertEquals(1, page.total());
    }

    @Test
    void ensureCanManageAllowsAdminOwnerAndStaffDepartment() {
        Resource resource = new Resource(1, owner.id(), 1L, "T", "D", "good",
                "available", "L", 1, null, NOW, NOW, "Books", "Computer Science");

        service.ensureCanManage(resource, admin);
        service.ensureCanManage(resource, owner);
        service.ensureCanManage(resource, staffCs);
    }

    @Test
    void ensureCanManageRejectsOtherStaffAndStudent() {
        Resource resource = new Resource(1, owner.id(), 1L, "T", "D", "good",
                "available", "L", 1, null, NOW, NOW, "Books", "Computer Science");

        assertThrows(AuthorizationException.class,
                () -> service.ensureCanManage(resource, staffPhysics));
        assertThrows(AuthorizationException.class,
                () -> service.ensureCanManage(resource, otherStudent));
    }

    @Test
    void createResourceRejectsUnsafeImageReference() {
        for (String unsafe : new String[] { "../escape.jpg", "folder/image.jpg",
                "..", ".", "image script.jpg", "C:\\image.jpg" }) {
            ResourceInput bad = new ResourceInput("Title", "Description", 1L,
                    "good", "Building A", 1, unsafe);
            ValidationException exception = assertThrows(
                    ValidationException.class,
                    () -> service.createResource(bad, owner));
            assertTrue(exception.getErrors().containsKey("imageUrl"),
                    "Expected rejection of: " + unsafe);
        }
    }

    @Test
    void staffWithoutDepartmentCannotManageAnyResource() {
        User departmentlessStaff = new User(8, "nodept-staff@example.test",
                "No Department", Role.STAFF, UserStatus.ACTIVE, null, NOW);

        Resource resource = new Resource(1, owner.id(), 1L, "T", "D", "good",
                "available", "L", 1, null, NOW, NOW, "Books", "Computer Science");

        assertThrows(AuthorizationException.class,
                () -> service.ensureCanManage(resource, departmentlessStaff));
    }

    private static final class FakeResourceDao implements ResourceDao {

        private final Map<Long, Resource> resources = new LinkedHashMap<>();
        private final Map<Long, String> userDepartment = new HashMap<>();
        private final Map<Long, Long> activeReservations = new LinkedHashMap<>();
        private final Map<Long, Long> exchangeHistory = new LinkedHashMap<>();
        private long nextId = 1;

        void addUser(User user) {
            userDepartment.put(user.id(), user.department());
        }

        boolean exists(long id) {
            return resources.containsKey(id);
        }

        @Override
        public Resource insert(Resource resource) {
            String department = userDepartment.getOrDefault(resource.ownerId(), null);
            Resource withId = new Resource(nextId++, resource.ownerId(),
                    resource.categoryId(), resource.title(), resource.description(),
                    resource.itemCondition(), resource.status(), resource.location(),
                    resource.quantity(), resource.imageUrl(), resource.createdAt(),
                    resource.updatedAt(), resource.categoryName(), department);
            resources.put(withId.id(), withId);
            return withId;
        }

        @Override
        public Optional<Resource> findById(long id) {
            return Optional.ofNullable(resources.get(id));
        }

        @Override
        public int update(Resource resource) {
            if (!resources.containsKey(resource.id())) {
                return 0;
            }
            resources.put(resource.id(), resource);
            return 1;
        }

        @Override
        public boolean deleteById(long id) {
            long reservations = activeReservations.getOrDefault(id, 0L);
            long exchanges = exchangeHistory.getOrDefault(id, 0L);
            if (reservations > 0 || exchanges > 0) {
                return false;
            }
            return resources.remove(id) != null;
        }

        @Override
        public List<Resource> findByOwner(long ownerId) {
            return findMatching(new ResourceCriteria(null, null, null, null, null,
                    ownerId, 0, 1000));
        }

        @Override
        public long count(ResourceCriteria criteria) {
            return findMatching(criteria).size();
        }

        @Override
        public List<Resource> findPage(ResourceCriteria criteria) {
            List<Resource> result = findMatching(criteria);
            result.sort((a, b) -> Long.compare(b.id(), a.id()));
            int from = Math.min(criteria.offset(), result.size());
            int to = Math.min(from + criteria.limit(), result.size());
            return result.subList(from, to);
        }

        private List<Resource> findMatching(ResourceCriteria criteria) {
            List<Resource> result = new ArrayList<>();
            for (Resource resource : resources.values()) {
                if (matches(resource, criteria)) {
                    result.add(resource);
                }
            }
            return result;
        }

        private boolean matches(Resource resource, ResourceCriteria criteria) {
            if (criteria.ownerId() != null && resource.ownerId() != criteria.ownerId()) {
                return false;
            }
            if (criteria.categoryId() != null
                    && resource.categoryId() != criteria.categoryId()) {
                return false;
            }
            if (criteria.condition() != null
                    && !criteria.condition().equals(resource.itemCondition())) {
                return false;
            }
            if (criteria.status() != null
                    && !criteria.status().equals(resource.status())) {
                return false;
            }
            if (criteria.department() != null
                    && !criteria.department().equals(resource.ownerDepartment())) {
                return false;
            }
            if (criteria.keyword() != null && !criteria.keyword().isBlank()) {
                String k = criteria.keyword().toLowerCase();
                if (!resource.title().toLowerCase().contains(k)
                        && !resource.description().toLowerCase().contains(k)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public long countActiveReservations(long itemId) {
            return activeReservations.getOrDefault(itemId, 0L);
        }

        @Override
        public long countExchangeHistory(long itemId) {
            return exchangeHistory.getOrDefault(itemId, 0L);
        }

        @Override
        public boolean categoryExists(long categoryId) {
            return categoryId == 1L || categoryId == 2L;
        }

        @Override
        public List<Category> findAllCategories() {
            List<Category> categories = new ArrayList<>();
            categories.add(new Category(1L, "Books", "books"));
            categories.add(new Category(2L, "Electronics", "electronics"));
            return categories;
        }
    }
}

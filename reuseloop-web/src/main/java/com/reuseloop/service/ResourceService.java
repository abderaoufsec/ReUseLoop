package com.reuseloop.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;

/**
 * Business rules for resource publication, management and discovery.
 *
 * <p>Authorization decisions are always based on the server-side session
 * {@link User} (loaded from the database at login). User ids, roles,
 * departments and ownership values supplied by the browser are never trusted.</p>
 */
public class ResourceService {

    public static final int MIN_QUANTITY = 1;
    public static final int MAX_QUANTITY = 10_000;
    public static final int MAX_TITLE_LENGTH = 160;
    public static final int MAX_DESCRIPTION_LENGTH = 4000;
    public static final int MAX_LOCATION_LENGTH = 160;

    private static final Set<String> CONDITIONS =
            Set.of("new", "like_new", "good", "fair", "poor");

    private static final Set<String> UPDATABLE_STATUSES =
            Set.of("available", "withdrawn");

    private final ResourceDao resourceDao;

    public ResourceService(ResourceDao resourceDao) {
        this.resourceDao = Objects.requireNonNull(resourceDao, "resourceDao");
    }

    /**
     * Creates the production service against the configured database.
     */
    public static ResourceService createDefault() {
        return new ResourceService(
                new com.reuseloop.dao.JdbcResourceDao(Database.getDataSource()));
    }

    /**
     * Publishes a new resource. The owner is the authenticated user passed in;
     * it is never taken from request input. A new resource is always
     * {@code available}.
     */
    public Resource createResource(ResourceInput input, User owner) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(owner, "owner");

        if (!owner.status().isActive()) {
            throw new AuthorizationException("Your account is not active.");
        }

        validateInput(input);

        if (!resourceDao.categoryExists(input.categoryId())) {
            throw new ValidationException("categoryId", "Selected category does not exist.");
        }

        Resource resource = new Resource(
                0, owner.id(), input.categoryId(),
                input.title(), input.description(), input.itemCondition(),
                "available", input.location(), input.quantity(),
                input.imageUrl(), null, null, null, null);

        Resource created = resourceDao.insert(resource);

        return resourceDao.findById(created.id())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "The resource could not be found after creation."));
    }

    /**
     * Updates an existing resource after verifying the caller may manage it.
     */
    public Resource updateResource(long id, ResourceInput input, User editor) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(editor, "editor");

        Resource current = resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));

        ensureCanManage(current, editor);

        if (!editor.status().isActive()) {
            throw new AuthorizationException("Your account is not active.");
        }

        validateInput(input);

        if (!resourceDao.categoryExists(input.categoryId())) {
            throw new ValidationException("categoryId", "Selected category does not exist.");
        }

        Resource updated = new Resource(
                id, current.ownerId(), input.categoryId(),
                input.title(), input.description(), input.itemCondition(),
                current.status(), input.location(), input.quantity(),
                input.imageUrl(), current.createdAt(), current.updatedAt(),
                current.categoryName(), current.ownerDepartment());

        resourceDao.update(updated);

        return resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));
    }

    /**
     * Deletes a resource after verifying authorization and the safe deletion
     * rule: no active reservations and no exchange history.
     */
    public void deleteResource(long id, User deleter) {
        Objects.requireNonNull(deleter, "deleter");

        Resource current = resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));

        ensureCanManage(current, deleter);

        if (!resourceDao.deleteById(id)) {
            // The resource exists and the caller is authorized, so a false
            // result means the safe business rule blocked the deletion.
            throw new ResourceDeletionRejectedException(
                    "The resource cannot be deleted because it has active "
                    + "reservations, pending waitlist claims or completed "
                    + "exchange history.");
        }
    }

    /**
     * Returns a resource by id. Any authenticated user may view a resource.
     */
    public Resource getResource(long id, User viewer) {
        Objects.requireNonNull(viewer, "viewer");
        return resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));
    }

    /**
     * Returns a page of resources matching the criteria. The viewer may see
     * all resources; department scoping is applied by the caller through
     * {@link com.reuseloop.dao.ResourceCriteria#department()}.
     */
    public com.reuseloop.dao.PagedResult<Resource> listResources(
            com.reuseloop.dao.ResourceCriteria criteria, User viewer) {

        Objects.requireNonNull(criteria, "criteria");
        Objects.requireNonNull(viewer, "viewer");

        long total = resourceDao.count(criteria);
        java.util.List<Resource> items = resourceDao.findPage(criteria);

        return new com.reuseloop.dao.PagedResult<>(items, total, criteria.offset(), criteria.limit());
    }

    public java.util.List<Category> findAllCategories() {
        return resourceDao.findAllCategories();
    }

    /**
     * Verifies that {@code user} may manage {@code resource}. Allowed when the
     * user is an administrator, the owner of the resource, or a staff member
     * whose department matches the resource owner's department.
     */
    public void ensureCanManage(Resource resource, User user) {
        Objects.requireNonNull(resource, "resource");
        Objects.requireNonNull(user, "user");

        if (user.isAdmin()) {
            return;
        }

        if (resource.ownerId() == user.id()) {
            return;
        }

        if (user.isStaff()
                && user.department() != null
                && user.department().equals(resource.ownerDepartment())) {
            return;
        }

        throw new AuthorizationException(
                "You are not authorized to modify this resource.");
    }

    private void validateInput(ResourceInput input) {
        Map<String, String> errors = new LinkedHashMap<>();

        String title = input.title();
        if (title.isBlank()) {
            errors.put("title", "Title is required.");
        } else if (title.length() > MAX_TITLE_LENGTH) {
            errors.put("title", "Title must not exceed " + MAX_TITLE_LENGTH + " characters.");
        }

        String description = input.description();
        if (description.isBlank()) {
            errors.put("description", "Description is required.");
        } else if (description.length() > MAX_DESCRIPTION_LENGTH) {
            errors.put("description", "Description must not exceed " + MAX_DESCRIPTION_LENGTH + " characters.");
        }

        if (input.categoryId() <= 0) {
            errors.put("categoryId", "Select a valid category.");
        }

        if (!CONDITIONS.contains(input.itemCondition())) {
            errors.put("itemCondition", "Select a valid condition.");
        }

        String location = input.location();
        if (!location.isBlank() && location.length() > MAX_LOCATION_LENGTH) {
            errors.put("location", "Location must not exceed " + MAX_LOCATION_LENGTH + " characters.");
        }

        int quantity = input.quantity();
        if (quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            errors.put("quantity", "Quantity must be between " + MIN_QUANTITY + " and " + MAX_QUANTITY + ".");
        }

        String imageUrl = input.imageUrl();
        if (!imageUrl.isBlank() && !isSafeImageName(imageUrl)) {
            errors.put("imageUrl", "Invalid image reference.");
        }

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    private static boolean isSafeImageName(String name) {
        if (name.isBlank() || name.equals(".") || name.equals("..")) {
            return false;
        }
        if (name.contains("/") || name.contains("\\")) {
            return false;
        }
        return name.matches("^[A-Za-z0-9._-]+$");
    }
}

package com.reuseloop.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.reuseloop.dao.JdbcResourceDao;
import com.reuseloop.dao.PagedResult;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;
import com.reuseloop.model.ResourceInput;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;

/**
 * Rules for publishing, editing, deleting and searching resources.
 * The user always comes from the session, never from the request body.
 */
public class ResourceService {

    public static final int MIN_QUANTITY = 1;
    public static final int MAX_QUANTITY = 10_000;
    public static final int MAX_TITLE_LENGTH = 160;
    public static final int MAX_DESCRIPTION_LENGTH = 4000;
    public static final int MAX_LOCATION_LENGTH = 160;

    private static final Set<String> CONDITIONS =
            Set.of("new", "like_new", "good", "fair", "poor");

    private final ResourceDao resourceDao;

    public ResourceService(ResourceDao resourceDao) {
        this.resourceDao = resourceDao;
    }

    public static ResourceService createDefault() {
        return new ResourceService(new JdbcResourceDao(Database.getDataSource()));
    }

    /** Publishes a new resource for the logged-in user. */
    public Resource createResource(ResourceInput input, User owner) {
        if (!owner.status().isActive()) {
            throw new AuthorizationException("Your account is not active.");
        }

        validateInput(input);

        if (!resourceDao.categoryExists(input.categoryId())) {
            throw new ValidationException("categoryId",
                    "Selected category does not exist.");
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

    /** Updates a resource after checking that the user may manage it. */
    public Resource updateResource(long id, ResourceInput input, User editor) {
        Resource current = resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));

        ensureCanManage(current, editor);

        if (!editor.status().isActive()) {
            throw new AuthorizationException("Your account is not active.");
        }

        validateInput(input);

        if (!resourceDao.categoryExists(input.categoryId())) {
            throw new ValidationException("categoryId",
                    "Selected category does not exist.");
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

    /** Deletes a resource if it has no active reservations or exchange history. */
    public void deleteResource(long id, User deleter) {
        Resource current = resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));

        ensureCanManage(current, deleter);

        if (!resourceDao.deleteById(id)) {
            throw new ResourceDeletionRejectedException(
                    "The resource cannot be deleted because it has active "
                    + "reservations, pending waitlist claims or completed "
                    + "exchange history.");
        }
    }

    public Resource getResource(long id, User viewer) {
        return resourceDao.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));
    }

    public PagedResult<Resource> listResources(ResourceCriteria criteria,
            User viewer) {
        long total = resourceDao.count(criteria);
        List<Resource> items = resourceDao.findPage(criteria);
        return new PagedResult<>(items, total, criteria.offset(), criteria.limit());
    }

    public List<Category> findAllCategories() {
        return resourceDao.findAllCategories();
    }

    /**
     * Allowed for an admin, the owner, or staff in the owner's department.
     */
    public void ensureCanManage(Resource resource, User user) {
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
            errors.put("title", "Title must not exceed "
                    + MAX_TITLE_LENGTH + " characters.");
        }

        String description = input.description();
        if (description.isBlank()) {
            errors.put("description", "Description is required.");
        } else if (description.length() > MAX_DESCRIPTION_LENGTH) {
            errors.put("description", "Description must not exceed "
                    + MAX_DESCRIPTION_LENGTH + " characters.");
        }

        if (input.categoryId() <= 0) {
            errors.put("categoryId", "Select a valid category.");
        }

        if (!CONDITIONS.contains(input.itemCondition())) {
            errors.put("itemCondition", "Select a valid condition.");
        }

        String location = input.location();
        if (!location.isBlank() && location.length() > MAX_LOCATION_LENGTH) {
            errors.put("location", "Location must not exceed "
                    + MAX_LOCATION_LENGTH + " characters.");
        }

        int quantity = input.quantity();
        if (quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            errors.put("quantity", "Quantity must be between "
                    + MIN_QUANTITY + " and " + MAX_QUANTITY + ".");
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

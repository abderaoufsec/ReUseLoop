package com.reuseloop.model;

import java.time.Instant;

/**
 * One published resource (one row in the items table).
 * The category name and owner department come from joined tables.
 */
public record Resource(
        long id,
        long ownerId,
        long categoryId,
        String title,
        String description,
        String itemCondition,
        String status,
        String location,
        int quantity,
        String imageUrl,
        Instant createdAt,
        Instant updatedAt,
        String categoryName,
        String ownerDepartment) {

    public Resource {
        // categoryName and ownerDepartment are read-side enrichments populated
        // by joined queries; they may be absent on write-side instances.
    }

    // Explicit getters keep JSP/EL access straightforward; Jakarta EL does not
    // resolve record accessor methods as bean properties.

    public long getId() {
        return id;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public long getCategoryId() {
        return categoryId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getItemCondition() {
        return itemCondition;
    }

    public String getStatus() {
        return status;
    }

    public String getLocation() {
        return location;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public String getOwnerDepartment() {
        return ownerDepartment;
    }

    public boolean isAvailable() {
        return "available".equals(status);
    }

    public boolean isWithdrawn() {
        return "withdrawn".equals(status);
    }

    public boolean isClaimed() {
        return "claimed".equals(status);
    }
}

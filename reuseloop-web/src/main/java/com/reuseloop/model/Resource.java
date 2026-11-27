package com.reuseloop.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A reusable campus resource published by a student or a department staff
 * member. One row represents one listing; {@code quantity} is the number of
 * copies offered.
 *
 * <p>Fields are populated from the {@code items} table together with the
 * category name and the owner's department (joined from {@code users}) so the
 * service can enforce ownership and department-based authorization without
 * extra queries.</p>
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
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(itemCondition, "itemCondition");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(location, "location");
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

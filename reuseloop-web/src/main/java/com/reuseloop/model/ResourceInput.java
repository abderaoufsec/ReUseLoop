package com.reuseloop.model;

import java.util.Objects;

/**
 * Validated input for creating or updating a resource. Populated by the
 * controller from request parameters; never trusted for ownership or role.
 */
public record ResourceInput(
        String title,
        String description,
        long categoryId,
        String itemCondition,
        String location,
        int quantity,
        String imageUrl) {

    public ResourceInput {
        title = title == null ? "" : title.trim();
        description = description == null ? "" : description.trim();
        itemCondition = itemCondition == null ? "" : itemCondition.trim();
        location = location == null ? "" : location.trim();
        imageUrl = imageUrl == null ? "" : imageUrl.trim();
    }
}

package com.reuseloop.model;

import java.util.Objects;

/**
 * A controlled category used to classify resources.
 */
public record Category(long id, String name, String slug) {

    public Category {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(slug, "slug");
    }

    // Explicit getters keep JSP/EL access straightforward; Jakarta EL does not
    // resolve record accessor methods as bean properties.

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }
}

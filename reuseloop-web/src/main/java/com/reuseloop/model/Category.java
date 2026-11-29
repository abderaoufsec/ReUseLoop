package com.reuseloop.model;


/**
 * A controlled category used to classify resources.
 */
public record Category(long id, String name, String slug) {

    public Category {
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

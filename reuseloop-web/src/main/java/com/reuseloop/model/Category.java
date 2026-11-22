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
}

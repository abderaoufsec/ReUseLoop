package com.reuseloop.dao;

/**
 * Search, pagination and authorization criteria for browsing resources.
 *
 * <p>All fields are optional. When multiple fields are set they are combined
 * with {@code AND}. The service layer builds criteria from request parameters
 * and the authenticated user; the DAO never trusts caller-supplied ownership
 * or department values beyond what the service explicitly authorizes.</p>
 */
public record ResourceCriteria(
        String keyword,
        Long categoryId,
        String condition,
        String status,
        String department,
        Long ownerId,
        int offset,
        int limit) {

    public ResourceCriteria {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
    }
}

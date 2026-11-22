package com.reuseloop.dao;

import java.util.List;
import java.util.Optional;

import com.reuseloop.model.Category;
import com.reuseloop.model.Resource;

/**
 * Persistence boundary for resources.
 */
public interface ResourceDao {

    Resource insert(Resource resource);

    Optional<Resource> findById(long id);

    int update(Resource resource);

    boolean deleteById(long id);

    List<Resource> findByOwner(long ownerId);

    long count(ResourceCriteria criteria);

    List<Resource> findPage(ResourceCriteria criteria);

    long countActiveReservations(long itemId);

    long countExchangeHistory(long itemId);

    boolean categoryExists(long categoryId);

    List<Category> findAllCategories();
}

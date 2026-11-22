package com.reuseloop.dao;

import java.util.List;
import com.reuseloop.model.Resource;

/**
 * A page of resources together with the total number of matches, used to
 * render pagination controls.
 */
public record PagedResult<ResourceT>(
        List<ResourceT> items,
        long total,
        int offset,
        int limit) {

    public boolean hasNext() {
        return offset + items.size() < total;
    }

    public boolean hasPrevious() {
        return offset > 0;
    }
}

package com.reuseloop.model;

import java.util.List;

/**
 * Owner/staff view of a resource's waiting list.
 */
public record ClaimQueue(
        Resource item,
        List<Claim> pendingClaims,
        List<Claim> decidedClaims) {

    public Resource getItem() {
        return item;
    }

    public List<Claim> getPendingClaims() {
        return pendingClaims;
    }

    public List<Claim> getDecidedClaims() {
        return decidedClaims;
    }
}

package com.reuseloop.model;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * Guards the JavaBean getters that the JSP views rely on.
 *
 * <p>Jakarta EL resolves {@code ${resource.title}} through bean property
 * descriptors, which are derived from {@code getX()}/{@code isX()} methods.
 * Record accessor methods ({@code title()}) are not exposed as properties, so
 * a missing getter produces a runtime {@code PropertyNotFoundException} when
 * the page is rendered rather than a compile error.</p>
 */
class JspBeanPropertiesTest {

    @Test
    void categoryExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(Category.class, "id", "name", "slug");
    }

    @Test
    void userExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(User.class, "id", "email", "fullName", "role", "status",
                "department", "admin", "staff", "staffOrAdmin");
    }

    @Test
    void resourceExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(Resource.class, "id", "ownerId", "categoryId", "title",
                "description", "itemCondition", "status", "location", "quantity",
                "imageUrl", "createdAt", "updatedAt", "categoryName",
                "ownerDepartment", "available", "withdrawn", "claimed");
    }

    @Test
    void claimExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(Claim.class, "id", "itemId", "claimantId", "status",
                "statusValue", "message", "decidedAt", "decidedById", "createdAt",
                "updatedAt", "itemTitle", "claimantName", "pending", "approved",
                "rejected", "cancelled", "expired", "fulfilled");
    }

    @Test
    void reservationExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(Reservation.class, "id", "itemId", "userId", "claimId",
                "status", "statusValue", "expiresAt", "createdAt", "updatedAt",
                "itemTitle", "ownerId", "claimantName", "active", "fulfilled",
                "cancelled", "expired", "pickupCodeHash",
                "pickupCodeExpiresAt", "pickupCodeAttempts", "pickupConfirmedAt",
                "pickupCodeSet");
    }

    @Test
    void exchangeHistoryExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(ExchangeHistory.class, "id", "itemId", "reservationId",
                "ownerId", "recipientId", "exchangeType", "pickupCodeVerified",
                "notes", "exchangedAt", "createdAt", "itemTitle", "ownerName",
                "recipientName", "pickup");
    }

    @Test
    void claimQueueExposesThePropertiesUsedByTheViews() throws Exception {
        assertProperties(ClaimQueue.class, "item", "pendingClaims",
                "decidedClaims");
    }

    private static void assertProperties(Class<?> type, String... expected)
            throws IntrospectionException {
        Set<String> actual = Arrays.stream(
                        Introspector.getBeanInfo(type).getPropertyDescriptors())
                .map(PropertyDescriptor::getName)
                .collect(Collectors.toSet());

        for (String property : expected) {
            assertTrue(actual.contains(property),
                    "Missing bean property '" + property + "' on "
                    + type.getSimpleName() + "; available: " + actual);
        }
    }
}

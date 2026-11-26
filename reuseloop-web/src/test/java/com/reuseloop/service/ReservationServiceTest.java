package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.reuseloop.dao.ClaimDao;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;
import com.reuseloop.model.Resource;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.TransactionRunner;
import com.reuseloop.util.TransactionWork;

/**
 * Unit tests for {@link ReservationService} with in-memory DAOs.
 */
class ReservationServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final Store store = new Store();
    private final ReservationService service = new ReservationService(
            new DirectTransactionRunner(),
            new FakeResourceDao(store),
            new FakeClaimDao(store),
            new FakeReservationDao(store),
            Clock.fixed(NOW, ZoneOffset.UTC));

    private User owner;
    private User alice;
    private User bob;
    private User carol;

    @BeforeEach
    void setUp() {
        store.clear();
        owner = store.user(1, "owner@example.test", "Owner", Role.STUDENT, "CS");
        alice = store.user(2, "alice@example.test", "Alice", Role.STUDENT, "CS");
        bob = store.user(3, "bob@example.test", "Bob", Role.STUDENT, "Physics");
        carol = store.user(4, "carol@example.test", "Carol", Role.STUDENT, "Math");
    }

    @Test
    void availableItemCreatesActiveReservationAndApprovedClaim() {
        long itemId = store.item(owner, "available", null);

        ClaimResult result = service.requestResource(itemId, " Please ", alice);

        assertTrue(result.isReserved());
        assertNotNull(result.reservation());
        assertEquals(ReservationStatus.ACTIVE, result.reservation().status());
        assertEquals(ClaimStatus.APPROVED, result.claim().status());
        assertEquals("Please", result.claim().message());
        assertEquals("reserved", store.items.get(itemId).status());
    }

    @Test
    void reservedItemAddsPendingClaim() {
        long itemId = store.item(owner, "reserved", null);
        store.activeReservation(itemId, bob, NOW.plusSeconds(3600));

        ClaimResult result = service.requestResource(itemId, null, alice);

        assertTrue(result.isWaiting());
        assertEquals(ClaimStatus.PENDING, result.claim().status());
        assertEquals("reserved", store.items.get(itemId).status());
    }

    @Test
    void duplicatePendingClaimIsRejected() {
        long itemId = store.item(owner, "reserved", null);
        store.activeReservation(itemId, bob, NOW.plusSeconds(3600));
        service.requestResource(itemId, null, alice);

        assertThrows(ClaimConflictException.class,
                () -> service.requestResource(itemId, null, alice));
    }

    @Test
    void ownerCannotClaimOwnItem() {
        long itemId = store.item(owner, "available", null);

        assertThrows(ReservationNotAllowedException.class,
                () -> service.requestResource(itemId, null, owner));
    }

    @Test
    void futureAvailabilityIsRejected() {
        long itemId = store.item(owner, "available", NOW.plusSeconds(3600));

        assertThrows(ReservationNotAllowedException.class,
                () -> service.requestResource(itemId, null, alice));
    }

    @Test
    void cancellingReservationPromotesOldestPendingClaim() {
        long itemId = store.item(owner, "reserved", null);
        Reservation active = store.activeReservation(itemId, bob,
                NOW.plusSeconds(3600));
        Claim first = store.pendingClaim(itemId, alice, NOW.plusSeconds(10));
        store.pendingClaim(itemId, carol, NOW.plusSeconds(20));

        long returnedItem = service.cancelReservation(active.id(), bob);

        assertEquals(itemId, returnedItem);
        Reservation promoted = store.activeReservationFor(itemId).orElseThrow();
        assertEquals(alice.id(), promoted.userId());
        assertEquals(ClaimStatus.APPROVED, store.claims.get(first.id()).status());
        assertEquals("reserved", store.items.get(itemId).status());
    }

    @Test
    void expiryPromotesOldestPendingClaim() {
        long itemId = store.item(owner, "reserved", null);
        store.activeReservation(itemId, bob, NOW.minusSeconds(10));
        store.pendingClaim(itemId, alice, NOW.plusSeconds(10));

        assertEquals(1, service.expireDueReservations());
        assertEquals(alice.id(),
                store.activeReservationFor(itemId).orElseThrow().userId());
        assertEquals("reserved", store.items.get(itemId).status());
    }

    @Test
    void inactiveClaimantIsSkippedDuringPromotion() {
        long itemId = store.item(owner, "reserved", null);
        Reservation active = store.activeReservation(itemId, bob,
                NOW.plusSeconds(3600));
        User suspended = store.user(5, "suspended@example.test", "Suspended",
                Role.STUDENT, "CS");
        store.users.put(suspended.id(), new User(suspended.id(), suspended.email(),
                suspended.fullName(), suspended.role(), UserStatus.SUSPENDED,
                suspended.department(), suspended.createdAt()));
        store.pendingClaim(itemId, suspended, NOW.plusSeconds(10));
        store.pendingClaim(itemId, carol, NOW.plusSeconds(20));

        service.cancelReservation(active.id(), bob);

        assertEquals(carol.id(),
                store.activeReservationFor(itemId).orElseThrow().userId());
    }

    @Test
    void unavailableItemIsRejected() {
        long itemId = store.item(owner, "withdrawn", null);

        assertThrows(ReservationNotAllowedException.class,
                () -> service.requestResource(itemId, null, alice));
    }

    // ------------------------------------------------------------------
    // In-memory state and DAOs
    // ------------------------------------------------------------------

    private static final class Store {
        private final Map<Long, User> users = new LinkedHashMap<>();
        private final Map<Long, Resource> resources = new LinkedHashMap<>();
        private final Map<Long, LockedItem> items = new LinkedHashMap<>();
        private final Map<Long, Claim> claims = new LinkedHashMap<>();
        private final Map<Long, Reservation> reservations = new LinkedHashMap<>();
        private long nextItem = 1;
        private long nextClaim = 1;
        private long nextReservation = 1;

        void clear() {
            users.clear();
            resources.clear();
            items.clear();
            claims.clear();
            reservations.clear();
            nextItem = 1;
            nextClaim = 1;
            nextReservation = 1;
        }

        User user(long id, String email, String name, Role role, String department) {
            User user = new User(id, email, name, role, UserStatus.ACTIVE,
                    department, NOW);
            users.put(id, user);
            return user;
        }

        long item(User owner, String status, Instant availableFrom) {
            long id = nextItem++;
            items.put(id, new LockedItem(id, owner.id(), "Item " + id, status,
                    availableFrom == null ? NOW : availableFrom, owner.department()));
            resources.put(id, new Resource(id, owner.id(), 1, "Item " + id,
                    "Description", "good", status, "Campus", 1, null, NOW, NOW,
                    "Books", owner.department()));
            return id;
        }

        Reservation activeReservation(long itemId, User user, Instant expiresAt) {
            Reservation reservation = new Reservation(nextReservation++,
                    itemId, user.id(), null, ReservationStatus.ACTIVE,
                    expiresAt, NOW, NOW, items.get(itemId).title(),
                    items.get(itemId).ownerId(), user.fullName());
            reservations.put(reservation.id(), reservation);
            return reservation;
        }

        Optional<Reservation> activeReservationFor(long itemId) {
            return reservations.values().stream()
                    .filter(r -> r.itemId() == itemId
                            && r.status() == ReservationStatus.ACTIVE)
                    .findFirst();
        }

        Claim pendingClaim(long itemId, User user, Instant createdAt) {
            Claim claim = new Claim(nextClaim++, itemId, user.id(),
                    ClaimStatus.PENDING, null, null, null, createdAt, createdAt,
                    items.get(itemId).title(), user.fullName());
            claims.put(claim.id(), claim);
            return claim;
        }
    }

    private static final class FakeResourceDao implements ResourceDao {
        private final Store store;

        FakeResourceDao(Store store) {
            this.store = store;
        }

        @Override
        public Resource insert(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Resource> findById(long id) {
            return Optional.ofNullable(store.resources.get(id));
        }

        @Override
        public int update(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deleteById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Resource> findByOwner(long ownerId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long count(ResourceCriteria criteria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Resource> findPage(ResourceCriteria criteria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long countActiveReservations(long itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long countExchangeHistory(long itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean categoryExists(long categoryId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Category> findAllCategories() {
            throw new UnsupportedOperationException();
        }
    }

    private static final class FakeClaimDao implements ClaimDao {
        private final Store store;

        FakeClaimDao(Store store) {
            this.store = store;
        }

        @Override
        public Claim insertPending(Connection connection, long itemId,
                long claimantId, String message, Instant createdAt) {
            User user = store.users.get(claimantId);
            Claim claim = new Claim(store.nextClaim++, itemId, claimantId,
                    ClaimStatus.PENDING, message, null, null, createdAt, createdAt,
                    store.items.get(itemId).title(), user.fullName());
            store.claims.put(claim.id(), claim);
            return claim;
        }

        @Override
        public Optional<Claim> findById(long id) {
            return Optional.ofNullable(store.claims.get(id));
        }

        @Override
        public Optional<Claim> findById(Connection connection, long id) {
            return findById(id);
        }

        @Override
        public Optional<Claim> findByIdForUpdate(Connection connection, long id) {
            return findById(id);
        }

        @Override
        public Optional<Claim> findPendingByClaimantAndItem(Connection connection,
                long itemId, long claimantId) {
            return store.claims.values().stream()
                    .filter(c -> c.itemId() == itemId
                            && c.claimantId() == claimantId
                            && c.status() == ClaimStatus.PENDING)
                    .findFirst();
        }

        @Override
        public Optional<Claim> findNextPendingForUpdate(Connection connection,
                long itemId) {
            return pendingForItem(itemId).stream().findFirst();
        }

        @Override
        public List<Claim> findByClaimant(long claimantId) {
            return store.claims.values().stream()
                    .filter(c -> c.claimantId() == claimantId)
                    .toList();
        }

        @Override
        public List<Claim> findByItem(long itemId) {
            return store.claims.values().stream()
                    .filter(c -> c.itemId() == itemId)
                    .toList();
        }

        @Override
        public List<Claim> findPendingByItem(long itemId) {
            return pendingForItem(itemId);
        }

        @Override
        public int approve(Connection connection, long claimId, Long decidedById,
                Instant decidedAt) {
            return decide(claimId, ClaimStatus.APPROVED, decidedById, decidedAt);
        }

        @Override
        public int reject(Connection connection, long claimId, Long decidedById,
                Instant decidedAt) {
            return decide(claimId, ClaimStatus.REJECTED, decidedById, decidedAt);
        }

        @Override
        public int cancel(Connection connection, long claimId, Long decidedById,
                Instant decidedAt) {
            return decide(claimId, ClaimStatus.CANCELLED, decidedById, decidedAt);
        }

        @Override
        public int expire(Connection connection, long claimId, Long decidedById,
                Instant decidedAt) {
            return decide(claimId, ClaimStatus.EXPIRED, decidedById, decidedAt);
        }

        @Override
        public long countPending(Connection connection, long itemId) {
            return pendingForItem(itemId).size();
        }

        @Override
        public long countPendingBefore(Connection connection, long itemId,
                long claimId) {
            Claim target = store.claims.get(claimId);
            return pendingForItem(itemId).stream()
                    .filter(c -> c.createdAt().isBefore(target.createdAt())
                            || (c.createdAt().equals(target.createdAt())
                                    && c.id() < target.id()))
                    .count();
        }

        @Override
        public boolean isClaimantActive(Connection connection, long claimantId) {
            User user = store.users.get(claimantId);
            return user != null && user.status().isActive();
        }

        private int decide(long claimId, ClaimStatus status, Long decidedById,
                Instant decidedAt) {
            Claim current = store.claims.get(claimId);
            if (current == null || current.status() != ClaimStatus.PENDING) {
                return 0;
            }
            store.claims.put(claimId, new Claim(current.id(), current.itemId(),
                    current.claimantId(), status, current.message(), decidedAt,
                    decidedById, current.createdAt(), decidedAt,
                    current.itemTitle(), current.claimantName()));
            return 1;
        }

        private List<Claim> pendingForItem(long itemId) {
            List<Claim> pending = new ArrayList<>();
            for (Claim claim : store.claims.values()) {
                if (claim.itemId() == itemId
                        && claim.status() == ClaimStatus.PENDING) {
                    pending.add(claim);
                }
            }
            pending.sort(Comparator.comparing(Claim::createdAt)
                    .thenComparingLong(Claim::id));
            return pending;
        }
    }

    private static final class FakeReservationDao implements ReservationDao {
        private final Store store;

        FakeReservationDao(Store store) {
            this.store = store;
        }

        @Override
        public Reservation insert(Connection connection, long itemId, long userId,
                Long claimId, Instant createdAt, Instant expiresAt) {
            LockedItem item = store.items.get(itemId);
            User user = store.users.get(userId);
            Reservation reservation = new Reservation(store.nextReservation++,
                    itemId, userId, claimId, ReservationStatus.ACTIVE, expiresAt,
                    createdAt, createdAt, item.title(), item.ownerId(),
                    user.fullName());
            store.reservations.put(reservation.id(), reservation);
            return reservation;
        }

        @Override
        public Optional<Reservation> findById(long id) {
            return Optional.ofNullable(store.reservations.get(id));
        }

        @Override
        public Optional<Reservation> findById(Connection connection, long id) {
            return findById(id);
        }

        @Override
        public Optional<Reservation> findByIdForUpdate(Connection connection,
                long id) {
            return findById(id);
        }

        @Override
        public Optional<Reservation> findActiveByItem(long itemId) {
            return store.activeReservationFor(itemId);
        }

        @Override
        public Optional<Reservation> findActiveByItemForUpdate(Connection connection,
                long itemId) {
            return store.activeReservationFor(itemId);
        }

        @Override
        public Optional<Reservation> findActiveByItemAndUser(Connection connection,
                long itemId, long userId) {
            return store.activeReservationFor(itemId)
                    .filter(r -> r.userId() == userId);
        }

        @Override
        public List<Reservation> findByUser(long userId) {
            return store.reservations.values().stream()
                    .filter(r -> r.userId() == userId)
                    .toList();
        }

        @Override
        public List<Long> findDueActiveIds(Instant now, int limit) {
            return store.reservations.values().stream()
                    .filter(r -> r.status() == ReservationStatus.ACTIVE
                            && !r.expiresAt().isAfter(now))
                    .map(Reservation::id)
                    .limit(limit)
                    .toList();
        }

        @Override
        public int markCancelled(Connection connection, long reservationId,
                Instant now) {
            return transition(reservationId, ReservationStatus.CANCELLED);
        }

        @Override
        public int markExpired(Connection connection, long reservationId,
                Instant now) {
            return transition(reservationId, ReservationStatus.EXPIRED);
        }

        @Override
        public Optional<LockedItem> findItemForUpdate(Connection connection,
                long itemId) {
            return Optional.ofNullable(store.items.get(itemId));
        }

        @Override
        public int updateItemStatus(Connection connection, long itemId,
                String status) {
            LockedItem item = store.items.get(itemId);
            store.items.put(itemId, new LockedItem(item.id(), item.ownerId(),
                    item.title(), status, item.availableFrom(),
                    item.ownerDepartment()));
            Resource resource = store.resources.get(itemId);
            store.resources.put(itemId, new Resource(resource.id(),
                    resource.ownerId(), resource.categoryId(), resource.title(),
                    resource.description(), resource.itemCondition(), status,
                    resource.location(), resource.quantity(), resource.imageUrl(),
                    resource.createdAt(), resource.updatedAt(),
                    resource.categoryName(), resource.ownerDepartment()));
            return 1;
        }

        private int transition(long reservationId, ReservationStatus status) {
            Reservation current = store.reservations.get(reservationId);
            if (current == null || current.status() != ReservationStatus.ACTIVE) {
                return 0;
            }
            store.reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(), status,
                    current.expiresAt(), current.createdAt(), NOW,
                    current.itemTitle(), current.ownerId(),
                    current.claimantName()));
            return 1;
        }
    }

    private static final class DirectTransactionRunner implements TransactionRunner {

        @Override
        public <T> T inTransaction(TransactionWork<T> work) {
            try {
                return work.execute(null);
            } catch (SQLException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}

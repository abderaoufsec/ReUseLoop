package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import com.reuseloop.dao.ExchangeHistoryDao;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.Category;
import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.ExchangeHistory;
import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;
import com.reuseloop.model.Resource;
import com.reuseloop.model.Role;
import com.reuseloop.model.User;
import com.reuseloop.model.UserStatus;
import com.reuseloop.util.PickupCodes;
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
            new FakeExchangeHistoryDao(store),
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

    /**
     * The application never schedules an item for the future, so the database
     * timestamp must not block a reservation. Checking it caused false
     * failures whenever the database clock was a few seconds ahead of Java.
     */
    @Test
    void itemCanBeReservedEvenIfDatabaseTimestampIsInTheFuture() {
        long itemId = store.item(owner, "available", NOW.plusSeconds(3600));

        ClaimResult result = service.requestResource(itemId, null, alice);

        assertTrue(result.isReserved());
        assertEquals("reserved", store.items.get(itemId).status());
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

    @Test
    void reservationCreatesHashedPickupCodeShownOnce() {
        long itemId = store.item(owner, "available", null);

        ClaimResult result = service.requestResource(itemId, null, alice);

        assertNotNull(result.pickupCode());
        Reservation reservation = result.reservation();
        assertTrue(reservation.isPickupCodeSet());
        assertNotEquals(result.pickupCode(), reservation.pickupCodeHash());
        assertTrue(PickupCodes.matches(result.pickupCode(),
                reservation.pickupCodeHash()));
        assertTrue(reservation.pickupCodeExpiresAt().isAfter(NOW));
    }

    @Test
    void correctPickupCodeFulfilsReservationAndRecordsExchange() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, "Please", alice);
        Claim waiting = store.pendingClaim(itemId, carol, NOW.plusSeconds(30));

        ExchangeHistory exchange = service.fulfilReservation(
                result.reservation().id(), result.pickupCode(),
                "Handed over at the library", owner);

        assertEquals(itemId, exchange.itemId());
        assertEquals(result.reservation().id(), exchange.reservationId());
        assertEquals(owner.id(), exchange.ownerId());
        assertEquals(alice.id(), exchange.recipientId());
        assertEquals("pickup", exchange.exchangeType());
        assertTrue(exchange.isPickupCodeVerified());
        assertEquals("Handed over at the library", exchange.notes());

        Reservation fulfilled = store.reservations
                .get(result.reservation().id());
        assertEquals(ReservationStatus.FULFILLED, fulfilled.status());
        assertEquals(NOW, fulfilled.pickupConfirmedAt());
        assertEquals(ClaimStatus.FULFILLED,
                store.claims.get(result.claim().id()).status());
        assertEquals(ClaimStatus.EXPIRED, store.claims.get(waiting.id()).status());
        assertEquals("claimed", store.items.get(itemId).status());
        assertEquals(1, store.exchanges.size());
    }

    @Test
    void wrongPickupCodeIncrementsAttemptsAndCanBeRetried() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);

        PickupCodeException failure = assertThrows(PickupCodeException.class,
                () -> service.fulfilReservation(result.reservation().id(),
                        "WRONG-CODE", null, owner));

        assertTrue(failure.getMessage().contains("4 attempt"));
        assertEquals(1, store.reservations
                .get(result.reservation().id()).pickupCodeAttempts());

        ExchangeHistory exchange = service.fulfilReservation(
                result.reservation().id(), result.pickupCode(), null, owner);
        assertNotNull(exchange);
        assertEquals(ReservationStatus.FULFILLED, store.reservations
                .get(result.reservation().id()).status());
    }

    @Test
    void regeneratingPickupCodeInvalidatesPreviousCode() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);

        String replacement = service.generatePickupCode(
                result.reservation().id(), alice);

        assertNotEquals(result.pickupCode(), replacement);
        Reservation updated = store.reservations.get(result.reservation().id());
        assertFalse(PickupCodes.matches(result.pickupCode(),
                updated.pickupCodeHash()));
        assertTrue(PickupCodes.matches(replacement, updated.pickupCodeHash()));
    }

    @Test
    void recipientCannotConfirmOwnPickup() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);

        assertThrows(AuthorizationException.class,
                () -> service.fulfilReservation(result.reservation().id(),
                        result.pickupCode(), null, alice));
    }

    @Test
    void unrelatedUserCannotConfirmPickup() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);

        assertThrows(AuthorizationException.class,
                () -> service.fulfilReservation(result.reservation().id(),
                        result.pickupCode(), null, carol));
    }

    @Test
    void expiredPickupCodeIsRejected() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);
        store.expirePickupCode(result.reservation().id());

        assertThrows(PickupCodeException.class,
                () -> service.fulfilReservation(result.reservation().id(),
                        result.pickupCode(), null, owner));
    }

    @Test
    void exhaustedPickupAttemptsAreRejected() {
        long itemId = store.item(owner, "available", null);
        ClaimResult result = service.requestResource(itemId, null, alice);
        store.setPickupAttempts(result.reservation().id(),
                ReservationService.MAX_PICKUP_ATTEMPTS);

        assertThrows(PickupCodeException.class,
                () -> service.fulfilReservation(result.reservation().id(),
                        result.pickupCode(), null, owner));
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
        private final Map<Long, ExchangeHistory> exchanges = new LinkedHashMap<>();
        private long nextItem = 1;
        private long nextClaim = 1;
        private long nextReservation = 1;
        private long nextExchange = 1;

        void clear() {
            users.clear();
            resources.clear();
            items.clear();
            claims.clear();
            reservations.clear();
            exchanges.clear();
            nextItem = 1;
            nextClaim = 1;
            nextReservation = 1;
            nextExchange = 1;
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
                    items.get(itemId).ownerId(), user.fullName(),
                    null, null, 0, null);
            reservations.put(reservation.id(), reservation);
            return reservation;
        }

        void expirePickupCode(long reservationId) {
            Reservation current = reservations.get(reservationId);
            reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(),
                    current.status(), current.expiresAt(), current.createdAt(),
                    current.updatedAt(), current.itemTitle(), current.ownerId(),
                    current.claimantName(), current.pickupCodeHash(),
                    NOW.minusSeconds(1), current.pickupCodeAttempts(),
                    current.pickupConfirmedAt()));
        }

        void setPickupAttempts(long reservationId, int attempts) {
            Reservation current = reservations.get(reservationId);
            reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(),
                    current.status(), current.expiresAt(), current.createdAt(),
                    current.updatedAt(), current.itemTitle(), current.ownerId(),
                    current.claimantName(), current.pickupCodeHash(),
                    current.pickupCodeExpiresAt(), attempts,
                    current.pickupConfirmedAt()));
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
        public int fulfil(Connection connection, long claimId, Long decidedById,
                Instant decidedAt) {
            Claim current = store.claims.get(claimId);
            if (current == null || current.status() != ClaimStatus.APPROVED) {
                return 0;
            }
            store.claims.put(claimId, new Claim(current.id(), current.itemId(),
                    current.claimantId(), ClaimStatus.FULFILLED, current.message(),
                    decidedAt, decidedById, current.createdAt(), decidedAt,
                    current.itemTitle(), current.claimantName()));
            return 1;
        }

        @Override
        public int expirePendingForItem(Connection connection, long itemId,
                Instant decidedAt) {
            int changed = 0;
            for (Claim claim : new ArrayList<>(store.claims.values())) {
                if (claim.itemId() == itemId
                        && claim.status() == ClaimStatus.PENDING) {
                    store.claims.put(claim.id(), new Claim(claim.id(),
                            claim.itemId(), claim.claimantId(),
                            ClaimStatus.EXPIRED, claim.message(), decidedAt, null,
                            claim.createdAt(), decidedAt, claim.itemTitle(),
                            claim.claimantName()));
                    changed++;
                }
            }
            return changed;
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
                    user.fullName(), null, null, 0, null);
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
        public int setPickupCode(Connection connection, long reservationId,
                String pickupCodeHash, Instant expiresAt, Instant now) {
            Reservation current = store.reservations.get(reservationId);
            if (current == null || current.status() != ReservationStatus.ACTIVE) {
                return 0;
            }
            store.reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(),
                    current.status(), current.expiresAt(), current.createdAt(),
                    now, current.itemTitle(), current.ownerId(),
                    current.claimantName(), pickupCodeHash, expiresAt, 0, null));
            return 1;
        }

        @Override
        public int incrementPickupAttempts(Connection connection,
                long reservationId) {
            Reservation current = store.reservations.get(reservationId);
            if (current == null || current.status() != ReservationStatus.ACTIVE) {
                return 0;
            }
            store.reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(),
                    current.status(), current.expiresAt(), current.createdAt(),
                    current.updatedAt(), current.itemTitle(), current.ownerId(),
                    current.claimantName(), current.pickupCodeHash(),
                    current.pickupCodeExpiresAt(),
                    current.pickupCodeAttempts() + 1,
                    current.pickupConfirmedAt()));
            return 1;
        }

        @Override
        public int markFulfilled(Connection connection, long reservationId,
                Instant confirmedAt) {
            Reservation current = store.reservations.get(reservationId);
            if (current == null || current.status() != ReservationStatus.ACTIVE) {
                return 0;
            }
            store.reservations.put(reservationId, new Reservation(current.id(),
                    current.itemId(), current.userId(), current.claimId(),
                    ReservationStatus.FULFILLED, current.expiresAt(),
                    current.createdAt(), confirmedAt, current.itemTitle(),
                    current.ownerId(), current.claimantName(),
                    current.pickupCodeHash(), current.pickupCodeExpiresAt(),
                    current.pickupCodeAttempts(), confirmedAt));
            return 1;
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
                    current.claimantName(), null, null, 0, null));
            return 1;
        }
    }

    private static final class FakeExchangeHistoryDao implements ExchangeHistoryDao {
        private final Store store;

        FakeExchangeHistoryDao(Store store) {
            this.store = store;
        }

        @Override
        public ExchangeHistory insert(Connection connection, long itemId,
                long reservationId, long ownerId, long recipientId,
                String exchangeType, boolean pickupCodeVerified, String notes,
                Instant exchangedAt) {
            long id = store.nextExchange++;
            ExchangeHistory exchange = new ExchangeHistory(id, itemId,
                    reservationId, ownerId, recipientId, exchangeType,
                    pickupCodeVerified, notes, exchangedAt, exchangedAt,
                    store.items.get(itemId).title(),
                    store.users.get(ownerId).fullName(),
                    store.users.get(recipientId).fullName());
            store.exchanges.put(id, exchange);
            return exchange;
        }

        @Override
        public Optional<ExchangeHistory> findById(long id) {
            return Optional.ofNullable(store.exchanges.get(id));
        }

        @Override
        public Optional<ExchangeHistory> findByReservation(long reservationId) {
            return store.exchanges.values().stream()
                    .filter(e -> e.reservationId() == reservationId)
                    .findFirst();
        }

        @Override
        public List<ExchangeHistory> findByItem(long itemId) {
            return store.exchanges.values().stream()
                    .filter(e -> e.itemId() == itemId)
                    .toList();
        }

        @Override
        public List<ExchangeHistory> findByUser(long userId) {
            return store.exchanges.values().stream()
                    .filter(e -> e.ownerId() == userId
                            || e.recipientId() == userId)
                    .toList();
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

package com.reuseloop.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.reuseloop.dao.ClaimDao;
import com.reuseloop.dao.JdbcClaimDao;
import com.reuseloop.dao.JdbcReservationDao;
import com.reuseloop.dao.JdbcResourceDao;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.BorrowingState;
import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimQueue;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;
import com.reuseloop.util.JdbcTransactionRunner;
import com.reuseloop.util.TransactionRunner;

/**
 * Reservation and FIFO waiting-list engine.
 *
 * <p>All state-changing operations lock the item row with
 * {@code SELECT ... FOR UPDATE} before reading or changing claims and
 * reservations. The database partial unique index on active reservations is a
 * final backstop, but the normal correctness mechanism is the item lock plus a
 * single transaction.</p>
 */
public class ReservationService {

    public static final Duration RESERVATION_DURATION = Duration.ofHours(48);
    public static final int MAX_MESSAGE_LENGTH = 1000;
    private static final int MAX_PROMOTIONS_PER_CALL = 100;

    private final TransactionRunner transactions;
    private final ResourceDao resourceDao;
    private final ClaimDao claimDao;
    private final ReservationDao reservationDao;
    private final Clock clock;

    public ReservationService(
            TransactionRunner transactions,
            ResourceDao resourceDao,
            ClaimDao claimDao,
            ReservationDao reservationDao,
            Clock clock) {

        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.resourceDao = Objects.requireNonNull(resourceDao, "resourceDao");
        this.claimDao = Objects.requireNonNull(claimDao, "claimDao");
        this.reservationDao = Objects.requireNonNull(reservationDao, "reservationDao");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Production service using the configured application database.
     */
    public static ReservationService createDefault() {
        return new ReservationService(
                new JdbcTransactionRunner(Database.getDataSource()),
                new JdbcResourceDao(Database.getDataSource()),
                new JdbcClaimDao(Database.getDataSource()),
                new JdbcReservationDao(Database.getDataSource()),
                Clock.systemUTC());
    }

    /**
     * Claims an item, either creating an immediate reservation or joining the
     * FIFO waiting list.
     */
    public ClaimResult requestResource(long itemId, String message, User requester) {
        Objects.requireNonNull(requester, "requester");
        requireActive(requester);
        if (itemId <= 0) {
            throw new ReservationNotAllowedException("Select a valid resource.");
        }
        String normalizedMessage = normalizeMessage(message);
        Instant now = clock.instant();

        return transactions.inTransaction(connection -> {
            LockedItem item = lockItem(connection, itemId);
            ensureReservable(item, requester, now);

            Optional<Reservation> active = reservationDao
                    .findActiveByItemForUpdate(connection, itemId);

            if (active.isPresent() && isDue(active.get(), now)) {
                releaseReservation(connection, item, active.get(), true, now);
                active = reservationDao.findActiveByItemForUpdate(connection, itemId);
            }

            // A pending queue must never be bypassed by a new request.
            if (active.isEmpty() && claimDao.countPending(connection, itemId) > 0) {
                promoteNext(connection, item, now);
                active = reservationDao.findActiveByItemForUpdate(connection, itemId);
            }

            if (active.isPresent()) {
                if (active.get().userId() == requester.id()) {
                    throw new ReservationConflictException(
                            "You already have an active reservation for this resource.");
                }
                if (claimDao.findPendingByClaimantAndItem(
                        connection, itemId, requester.id()).isPresent()) {
                    throw new ClaimConflictException(
                            "You are already on the waiting list for this resource.");
                }

                Claim waiting = insertPendingClaim(connection, itemId,
                        requester.id(), normalizedMessage, now);
                return new ClaimResult(waiting, null);
            }

            Claim claim = insertPendingClaim(connection, itemId,
                    requester.id(), normalizedMessage, now);
            if (claimDao.approve(connection, claim.id(), null, now) == 0) {
                throw new ClaimConflictException(
                        "The claim could not be approved. Please try again.");
            }

            Reservation reservation = insertReservation(connection, itemId,
                    requester.id(), claim.id(), now);
            reservationDao.updateItemStatus(connection, itemId, "reserved");

            Claim approved = claimDao.findById(connection, claim.id())
                    .orElse(claim);
            return new ClaimResult(approved, reservation);
        });
    }

    public List<Claim> listMyClaims(User user) {
        Objects.requireNonNull(user, "user");
        return claimDao.findByClaimant(user.id());
    }

    public List<Reservation> listMyReservations(User user) {
        Objects.requireNonNull(user, "user");
        return reservationDao.findByUser(user.id());
    }

    public BorrowingState getBorrowingState(long itemId, User viewer) {
        Objects.requireNonNull(viewer, "viewer");

        return transactions.inTransaction(connection -> {
            Optional<Reservation> active = reservationDao
                    .findActiveByItemForUpdate(connection, itemId);
            Optional<Reservation> mine = reservationDao
                    .findActiveByItemAndUser(connection, itemId, viewer.id());
            Optional<Claim> pending = claimDao
                    .findPendingByClaimantAndItem(connection, itemId, viewer.id());
            long pendingCount = claimDao.countPending(connection, itemId);

            int queuePosition = 0;
            if (pending.isPresent()) {
                long ahead = claimDao.countPendingBefore(connection, itemId,
                        pending.get().id());
                queuePosition = Math.toIntExact(ahead) + 1;
            }

            return new BorrowingState(active.orElse(null), mine.orElse(null),
                    pending.orElse(null), pendingCount, queuePosition);
        });
    }

    /**
     * Returns the full owner/staff view of an item's queue.
     */
    public ClaimQueue getClaimQueue(long itemId, User manager) {
        Objects.requireNonNull(manager, "manager");
        Resource item = resourceDao.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Resource not found."));
        ensureCanManage(item, manager);

        List<Claim> pending = new ArrayList<>();
        List<Claim> decided = new ArrayList<>();
        for (Claim claim : claimDao.findByItem(itemId)) {
            if (claim.status() == ClaimStatus.PENDING) {
                pending.add(claim);
            } else {
                decided.add(claim);
            }
        }
        return new ClaimQueue(item, pending, decided);
    }

    /**
     * Cancels a pending claim. Returns the owning item id for redirects.
     */
    public long cancelClaim(long claimId, User actor) {
        Objects.requireNonNull(actor, "actor");
        requireActive(actor);
        Instant now = clock.instant();

        return transactions.inTransaction(connection -> {
            Claim snapshot = claimDao.findById(claimId)
                    .orElseThrow(() -> new ClaimNotFoundException("Claim not found."));
            LockedItem item = lockItem(connection, snapshot.itemId());
            Claim claim = claimDao.findByIdForUpdate(connection, claimId)
                    .orElseThrow(() -> new ClaimNotFoundException("Claim not found."));

            if (claim.status() != ClaimStatus.PENDING) {
                throw new ClaimConflictException(
                        "Only pending claims can be cancelled.");
            }

            boolean self = actor.id() == claim.claimantId();
            if (!self && !canManage(item, actor)) {
                throw new AuthorizationException(
                        "You are not authorized to cancel this claim.");
            }

            Long decidedBy = self ? null : actor.id();
            if (claimDao.cancel(connection, claimId, decidedBy, now) == 0) {
                throw new ClaimConflictException(
                        "The claim could not be cancelled. Please refresh and try again.");
            }
            return item.id();
        });
    }

    /**
     * Rejects a pending claim as the item owner, department staff or an
     * administrator. Returns the owning item id for redirects.
     */
    public long rejectClaim(long claimId, User actor) {
        Objects.requireNonNull(actor, "actor");
        requireActive(actor);
        Instant now = clock.instant();

        return transactions.inTransaction(connection -> {
            Claim snapshot = claimDao.findById(claimId)
                    .orElseThrow(() -> new ClaimNotFoundException("Claim not found."));
            LockedItem item = lockItem(connection, snapshot.itemId());
            Claim claim = claimDao.findByIdForUpdate(connection, claimId)
                    .orElseThrow(() -> new ClaimNotFoundException("Claim not found."));

            if (claim.status() != ClaimStatus.PENDING) {
                throw new ClaimConflictException(
                        "Only pending claims can be rejected.");
            }
            if (actor.id() == claim.claimantId()) {
                throw new AuthorizationException(
                        "You cannot decide your own claim.");
            }
            if (!canManage(item, actor)) {
                throw new AuthorizationException(
                        "You are not authorized to manage this waiting list.");
            }
            if (claimDao.reject(connection, claimId, actor.id(), now) == 0) {
                throw new ClaimConflictException(
                        "The claim could not be rejected. Please refresh and try again.");
            }

            // A pending claim normally accompanies a reserved item. If the item
            // is actually free, make sure the next waiter is not skipped.
            if ("available".equals(item.status())
                    && reservationDao.findActiveByItemForUpdate(connection,
                            item.id()).isEmpty()
                    && claimDao.countPending(connection, item.id()) > 0) {
                promoteNext(connection, item, now);
            }
            return item.id();
        });
    }

    /**
     * Cancels an active reservation as the holder, item owner, matching
     * department staff member or administrator. Returns the item id.
     */
    public long cancelReservation(long reservationId, User actor) {
        Objects.requireNonNull(actor, "actor");
        requireActive(actor);
        Instant now = clock.instant();

        return transactions.inTransaction(connection -> {
            Reservation snapshot = reservationDao.findById(reservationId)
                    .orElseThrow(() -> new ReservationNotFoundException(
                            "Reservation not found."));
            LockedItem item = lockItem(connection, snapshot.itemId());
            Reservation reservation = reservationDao
                    .findByIdForUpdate(connection, reservationId)
                    .orElseThrow(() -> new ReservationNotFoundException(
                            "Reservation not found."));

            if (reservation.status() != com.reuseloop.model.ReservationStatus.ACTIVE) {
                throw new ReservationConflictException(
                        "Only active reservations can be cancelled.");
            }
            if (reservation.userId() != actor.id() && !canManage(item, actor)) {
                throw new AuthorizationException(
                        "You are not authorized to cancel this reservation.");
            }

            if (reservationDao.markCancelled(connection, reservationId, now) == 0) {
                throw new ReservationConflictException(
                        "The reservation changed. Please refresh and try again.");
            }
            reservationDao.updateItemStatus(connection, item.id(), "available");
            promoteNext(connection, item, now);
            return item.id();
        });
    }

    /**
     * Expires due reservations. The scheduled worker and the lazy claim path
     * both use the same locked transaction logic.
     */
    public int expireDueReservations() {
        Instant now = clock.instant();
        List<Long> due = reservationDao.findDueActiveIds(now, 200);
        int expired = 0;
        for (Long reservationId : due) {
            try {
                if (expireOne(reservationId, now)) {
                    expired++;
                }
            } catch (RuntimeException exception) {
                // Continue with the remaining due rows; the next sweep retries.
            }
        }
        return expired;
    }

    private boolean expireOne(long reservationId, Instant now) {
        return transactions.inTransaction(connection -> {
            Reservation snapshot = reservationDao.findById(reservationId)
                    .orElse(null);
            if (snapshot == null) {
                return false;
            }
            LockedItem item = lockItem(connection, snapshot.itemId());
            Reservation reservation = reservationDao
                    .findByIdForUpdate(connection, reservationId)
                    .orElse(null);
            if (reservation == null
                    || reservation.status() != com.reuseloop.model.ReservationStatus.ACTIVE
                    || !isDue(reservation, now)) {
                return false;
            }
            return releaseReservation(connection, item, reservation, true, now);
        });
    }

    private boolean releaseReservation(Connection connection, LockedItem item,
            Reservation reservation, boolean expired, Instant now)
            throws SQLException {

        int changed = expired
                ? reservationDao.markExpired(connection, reservation.id(), now)
                : reservationDao.markCancelled(connection, reservation.id(), now);
        if (changed == 0) {
            return false;
        }

        reservationDao.updateItemStatus(connection, item.id(), "available");
        promoteNext(connection, item, now);
        return true;
    }

    /**
     * Promotes the oldest eligible pending claim. Must be called while holding
     * the item row lock.
     */
    private void promoteNext(Connection connection, LockedItem item, Instant now)
            throws SQLException {

        for (int attempt = 0; attempt < MAX_PROMOTIONS_PER_CALL; attempt++) {
            Optional<Claim> next = claimDao.findNextPendingForUpdate(connection,
                    item.id());
            if (next.isEmpty()) {
                return;
            }

            Claim claim = next.get();
            if (claim.claimantId() == item.ownerId()
                    || !claimDao.isClaimantActive(connection, claim.claimantId())) {
                claimDao.expire(connection, claim.id(), null, now);
                continue;
            }

            if (claimDao.approve(connection, claim.id(), null, now) == 0) {
                continue;
            }

            try {
                insertReservation(connection, item.id(), claim.claimantId(),
                        claim.id(), now);
            } catch (ReservationConflictException exception) {
                // The transaction rolls back, leaving the claim pending and the
                // item reserved by the winning transaction.
                throw exception;
            }
            reservationDao.updateItemStatus(connection, item.id(), "reserved");
            return;
        }

        throw new ReservationConflictException(
                "The waiting list could not be promoted safely.");
    }

    private Claim insertPendingClaim(Connection connection, long itemId,
            long claimantId, String message, Instant now) throws SQLException {
        try {
            return claimDao.insertPending(connection, itemId, claimantId,
                    message, now);
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState())) {
                throw new ClaimConflictException(
                        "You are already on the waiting list for this resource.");
            }
            throw exception;
        }
    }

    private Reservation insertReservation(Connection connection, long itemId,
            long userId, Long claimId, Instant now) throws SQLException {
        try {
            return reservationDao.insert(connection, itemId, userId, claimId,
                    now, now.plus(RESERVATION_DURATION));
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState())) {
                throw new ReservationConflictException(
                        "This resource was just reserved by another user.");
            }
            throw exception;
        }
    }

    private LockedItem lockItem(Connection connection, long itemId)
            throws SQLException {
        return reservationDao.findItemForUpdate(connection, itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Resource not found."));
    }

    private static boolean isDue(Reservation reservation, Instant now) {
        return !reservation.expiresAt().isAfter(now);
    }

    private static void ensureReservable(LockedItem item, User requester,
            Instant now) {
        if ("withdrawn".equals(item.status()) || "claimed".equals(item.status())) {
            throw new ReservationNotAllowedException(
                    "This resource is not available for reservation.");
        }
        if (item.ownerId() == requester.id()) {
            throw new ReservationNotAllowedException(
                    "You cannot reserve your own resource.");
        }
        if (item.availableFrom() != null && item.availableFrom().isAfter(now)) {
            throw new ReservationNotAllowedException(
                    "This resource is not available yet.");
        }
    }

    private void ensureCanManage(Resource resource, User user) {
        if (canManage(resource, user)) {
            return;
        }
        throw new AuthorizationException(
                "You are not authorized to manage this waiting list.");
    }

    private static boolean canManage(Resource resource, User user) {
        if (user.isAdmin() || resource.ownerId() == user.id()) {
            return true;
        }
        return user.isStaff()
                && user.department() != null
                && user.department().equals(resource.ownerDepartment());
    }

    private static boolean canManage(LockedItem item, User user) {
        if (user.isAdmin() || item.ownerId() == user.id()) {
            return true;
        }
        return user.isStaff()
                && user.department() != null
                && user.department().equals(item.ownerDepartment());
    }

    private static void requireActive(User user) {
        if (!user.status().isActive()) {
            throw new AuthorizationException("Your account is not active.");
        }
    }

    private static String normalizeMessage(String message) {
        if (message == null) {
            return null;
        }
        String trimmed = message.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("message", "Message must not exceed "
                    + MAX_MESSAGE_LENGTH + " characters.");
            throw new ValidationException(errors);
        }
        return trimmed;
    }
}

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
import java.util.Optional;

import com.reuseloop.dao.ClaimDao;
import com.reuseloop.dao.ExchangeHistoryDao;
import com.reuseloop.dao.EmailOutboxDao;
import com.reuseloop.dao.JdbcClaimDao;
import com.reuseloop.dao.JdbcExchangeHistoryDao;
import com.reuseloop.dao.JdbcEmailOutboxDao;
import com.reuseloop.dao.JdbcNotificationDao;
import com.reuseloop.dao.JdbcReservationDao;
import com.reuseloop.dao.JdbcResourceDao;
import com.reuseloop.dao.NotificationDao;
import com.reuseloop.dao.ReservationDao;
import com.reuseloop.dao.ResourceDao;
import com.reuseloop.model.BorrowingState;
import com.reuseloop.model.Claim;
import com.reuseloop.model.ClaimQueue;
import com.reuseloop.model.ClaimResult;
import com.reuseloop.model.ClaimStatus;
import com.reuseloop.model.ExchangeHistory;
import com.reuseloop.model.LockedItem;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ReservationStatus;
import com.reuseloop.model.Resource;
import com.reuseloop.model.User;
import com.reuseloop.util.Database;
import com.reuseloop.util.JdbcTransactionRunner;
import com.reuseloop.util.PickupCodes;
import com.reuseloop.util.TransactionRunner;

/**
 * Reservation, waiting-list and pickup-code logic.
 *
 * The important idea is simple: before touching a resource, we lock its row
 * with SELECT ... FOR UPDATE. That makes simultaneous requests wait for each
 * other, so two people can never reserve the same item at the same time.
 */
public class ReservationService {

    public static final Duration RESERVATION_DURATION = Duration.ofHours(48);
    public static final Duration PICKUP_CODE_DURATION = Duration.ofHours(24);
    public static final int MAX_PICKUP_ATTEMPTS = 5;
    public static final int MAX_MESSAGE_LENGTH = 1000;
    public static final int MAX_NOTES_LENGTH = 1000;
    private static final int MAX_PROMOTIONS_PER_CALL = 100;

    private final TransactionRunner transactions;
    private final ResourceDao resourceDao;
    private final ClaimDao claimDao;
    private final ReservationDao reservationDao;
    private final ExchangeHistoryDao exchangeHistoryDao;
    private final NotificationDao notificationDao;
    private final EmailOutboxDao emailOutboxDao;
    private final Clock clock;

    public ReservationService(TransactionRunner transactions,
            ResourceDao resourceDao, ClaimDao claimDao,
            ReservationDao reservationDao, ExchangeHistoryDao exchangeHistoryDao,
            Clock clock) {
        this(transactions, resourceDao, claimDao, reservationDao,
                exchangeHistoryDao, null, null, clock);
    }

    public ReservationService(TransactionRunner transactions,
            ResourceDao resourceDao, ClaimDao claimDao,
            ReservationDao reservationDao, ExchangeHistoryDao exchangeHistoryDao,
            NotificationDao notificationDao, Clock clock) {
        this(transactions, resourceDao, claimDao, reservationDao,
                exchangeHistoryDao, notificationDao, null, clock);
    }

    public ReservationService(TransactionRunner transactions,
            ResourceDao resourceDao, ClaimDao claimDao,
            ReservationDao reservationDao, ExchangeHistoryDao exchangeHistoryDao,
            NotificationDao notificationDao, EmailOutboxDao emailOutboxDao,
            Clock clock) {
        this.transactions = transactions;
        this.resourceDao = resourceDao;
        this.claimDao = claimDao;
        this.reservationDao = reservationDao;
        this.exchangeHistoryDao = exchangeHistoryDao;
        this.notificationDao = notificationDao;
        this.emailOutboxDao = emailOutboxDao;
        this.clock = clock;
    }

    public static ReservationService createDefault() {
        return new ReservationService(
                new JdbcTransactionRunner(Database.getDataSource()),
                new JdbcResourceDao(Database.getDataSource()),
                new JdbcClaimDao(Database.getDataSource()),
                new JdbcReservationDao(Database.getDataSource()),
                new JdbcExchangeHistoryDao(Database.getDataSource()),
                new JdbcNotificationDao(Database.getDataSource()),
                new JdbcEmailOutboxDao(Database.getDataSource()),
                Clock.systemUTC());
    }

    /**
     * Reserve immediately if the item is free, otherwise join the waiting list.
     */
    public ClaimResult requestResource(long itemId, String message, User requester) {
        requireActive(requester);
        if (itemId <= 0) {
            throw new ReservationNotAllowedException("Select a valid resource.");
        }

        String cleanMessage = normalizeMessage(message);
        Instant now = clock.instant();

        return transactions.inTransaction(connection -> {
            LockedItem item = lockItem(connection, itemId);
            ensureReservable(item, requester);

            Optional<Reservation> active = reservationDao
                    .findActiveByItemForUpdate(connection, itemId);

            // An expired reservation is cleaned up before we decide anything.
            if (active.isPresent() && isDue(active.get(), now)) {
                releaseReservation(connection, item, active.get(), true, now);
                active = reservationDao.findActiveByItemForUpdate(connection, itemId);
            }

            // Never skip people who are already waiting.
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
                        requester.id(), cleanMessage, now);
                notify(connection, requester.id(), itemId, null, "waitlist_joined",
                        "Waiting list joined",
                        "You joined the waiting list for " + item.title() + ".", now);
                return new ClaimResult(waiting, null, null);
            }

            Claim claim = insertPendingClaim(connection, itemId,
                    requester.id(), cleanMessage, now);
            if (claimDao.approve(connection, claim.id(), null, now) == 0) {
                throw new ClaimConflictException(
                        "The claim could not be approved. Please try again.");
            }

            IssuedReservation issued = insertReservation(connection, itemId,
                    requester.id(), claim.id(), now);
            reservationDao.updateItemStatus(connection, itemId, "reserved");
            notify(connection, requester.id(), itemId, issued.reservation().id(),
                    "reservation_created", "Reservation created",
                    "Your reservation for " + item.title() + " is active.", now);

            Claim approved = claimDao.findById(connection, claim.id()).orElse(claim);
            return new ClaimResult(approved, issued.reservation(), issued.pickupCode());
        });
    }

    public List<Claim> listMyClaims(User user) {
        return claimDao.findByClaimant(user.id());
    }

    public List<Reservation> listMyReservations(User user) {
        return reservationDao.findByUser(user.id());
    }

    public List<ExchangeHistory> listMyExchanges(User user) {
        return exchangeHistoryDao.findByUser(user.id());
    }

    public BorrowingState getBorrowingState(long itemId, User viewer) {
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
                long peopleAhead = claimDao.countPendingBefore(connection, itemId,
                        pending.get().id());
                queuePosition = Math.toIntExact(peopleAhead) + 1;
            }

            return new BorrowingState(active.orElse(null), mine.orElse(null),
                    pending.orElse(null), pendingCount, queuePosition);
        });
    }

    /** Owner/staff view of one item's waiting list. */
    public ClaimQueue getClaimQueue(long itemId, User manager) {
        Resource item = resourceDao.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));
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

    /** Cancels a pending claim and returns the item id for the redirect. */
    public long cancelClaim(long claimId, User actor) {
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

    /** Rejects a pending claim as owner, department staff or admin. */
    public long rejectClaim(long claimId, User actor) {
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

            notify(connection, claim.claimantId(), item.id(), null, "claim_rejected",
                    "Waiting-list request declined",
                    "Your request for " + item.title() + " was declined.", now);

            // If the item is actually free, give the next person a chance.
            if ("available".equals(item.status())
                    && reservationDao.findActiveByItemForUpdate(connection,
                            item.id()).isEmpty()
                    && claimDao.countPending(connection, item.id()) > 0) {
                promoteNext(connection, item, now);
            }
            return item.id();
        });
    }

    /** Cancels an active reservation and returns the item id. */
    public long cancelReservation(long reservationId, User actor) {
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

            if (reservation.status() != ReservationStatus.ACTIVE) {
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

    /** Creates a new pickup code and invalidates the old one. */
    public String generatePickupCode(long reservationId, User actor) {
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

            if (reservation.userId() != actor.id()) {
                throw new AuthorizationException(
                        "Only the reservation holder can generate a pickup code.");
            }
            if (reservation.status() != ReservationStatus.ACTIVE) {
                throw new ReservationConflictException(
                        "Only active reservations can have a pickup code.");
            }
            if (isDue(reservation, now)) {
                throw new ReservationConflictException(
                        "This reservation has expired. Please reserve again.");
            }
            return issuePickupCode(connection, reservation, now);
        });
    }

    /**
     * Checks a pickup code and records the handover.
     *
     * A wrong code is saved immediately, so closing the page does not reset
     * the attempt counter. After five wrong tries the recipient needs a new code.
     */
    public ExchangeHistory fulfilReservation(long reservationId, String pickupCode,
            String notes, User actor) {

        requireActive(actor);
        if (pickupCode == null || pickupCode.isBlank()) {
            throw new PickupCodeException("Enter the pickup code.");
        }

        String cleanNotes = normalizeNotes(notes);
        Instant now = clock.instant();

        FulfilOutcome outcome = transactions.inTransaction(connection -> {
            Reservation snapshot = reservationDao.findById(reservationId)
                    .orElseThrow(() -> new ReservationNotFoundException(
                            "Reservation not found."));
            LockedItem item = lockItem(connection, snapshot.itemId());
            Reservation reservation = reservationDao
                    .findByIdForUpdate(connection, reservationId)
                    .orElseThrow(() -> new ReservationNotFoundException(
                            "Reservation not found."));

            if (reservation.status() != ReservationStatus.ACTIVE) {
                throw new ReservationConflictException(
                        "Only active reservations can be fulfilled.");
            }
            if (reservation.userId() == actor.id()) {
                throw new AuthorizationException(
                        "You cannot confirm your own pickup.");
            }
            if (!canManage(item, actor)) {
                throw new AuthorizationException(
                        "You are not authorized to confirm this pickup.");
            }
            if (isDue(reservation, now)) {
                throw new ReservationConflictException(
                        "This reservation has expired.");
            }
            if (reservation.pickupCodeHash() == null
                    || reservation.pickupCodeExpiresAt() == null) {
                throw new PickupCodeException(
                        "This reservation has no pickup code. Ask the recipient to generate one.");
            }
            if (!reservation.pickupCodeExpiresAt().isAfter(now)) {
                throw new PickupCodeException(
                        "The pickup code has expired. Ask the recipient to generate a new one.");
            }
            if (reservation.pickupCodeAttempts() >= MAX_PICKUP_ATTEMPTS) {
                throw new PickupCodeException(
                        "Too many incorrect attempts. Ask the recipient to generate a new code.");
            }

            if (!PickupCodes.matches(pickupCode, reservation.pickupCodeHash())) {
                reservationDao.incrementPickupAttempts(connection, reservationId);
                int remaining = MAX_PICKUP_ATTEMPTS
                        - reservation.pickupCodeAttempts() - 1;
                return FulfilOutcome.failure(remaining > 0
                        ? "Incorrect pickup code. " + remaining
                                + " attempt(s) remaining."
                        : "Incorrect pickup code. Ask the recipient to generate a new one.");
            }

            if (reservationDao.markFulfilled(connection, reservationId, now) == 0) {
                throw new ReservationConflictException(
                        "The reservation changed. Please refresh and try again.");
            }

            if (reservation.claimId() != null
                    && claimDao.fulfil(connection, reservation.claimId(),
                            actor.id(), now) == 0) {
                throw new ClaimConflictException(
                        "The linked claim could not be fulfilled.");
            }

            claimDao.expirePendingForItem(connection, item.id(), now);
            reservationDao.updateItemStatus(connection, item.id(), "claimed");

            ExchangeHistory exchange = exchangeHistoryDao.insert(connection,
                    item.id(), reservationId, item.ownerId(),
                    reservation.userId(), "pickup", true, cleanNotes, now);

            notify(connection, reservation.userId(), item.id(), reservation.id(),
                    "pickup_completed", "Pickup completed",
                    "Your exchange for " + item.title() + " is complete.", now);

            return FulfilOutcome.success(exchange);
        });

        if (outcome.exchange() == null) {
            throw new PickupCodeException(outcome.error());
        }
        return outcome.exchange();
    }

    /** Called by the background worker and by the lazy claim check. */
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
                // Skip this row; the next sweep will try again.
            }
        }
        return expired;
    }

    private boolean expireOne(long reservationId, Instant now) {
        return transactions.inTransaction(connection -> {
            Reservation snapshot = reservationDao.findById(reservationId).orElse(null);
            if (snapshot == null) {
                return false;
            }

            LockedItem item = lockItem(connection, snapshot.itemId());
            Reservation reservation = reservationDao
                    .findByIdForUpdate(connection, reservationId)
                    .orElse(null);

            if (reservation == null
                    || reservation.status() != ReservationStatus.ACTIVE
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
     * Gives the item to the oldest waiting user.
     * Must be called while the item row is locked.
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

            // Skip the owner and inactive accounts.
            if (claim.claimantId() == item.ownerId()
                    || !claimDao.isClaimantActive(connection, claim.claimantId())) {
                claimDao.expire(connection, claim.id(), null, now);
                continue;
            }

            if (claimDao.approve(connection, claim.id(), null, now) == 0) {
                continue;
            }

            IssuedReservation issued = insertReservation(connection, item.id(),
                    claim.claimantId(), claim.id(), now);

            notify(connection, claim.claimantId(), item.id(), issued.reservation().id(),
                    "waitlist_promoted", "Reservation ready",
                    "You have been promoted for " + item.title() + ".", now);

            reservationDao.updateItemStatus(connection, item.id(), "reserved");
            return;
        }

        throw new ReservationConflictException(
                "The waiting list could not be promoted safely.");
    }

    private Claim insertPendingClaim(Connection connection, long itemId,
            long claimantId, String message, Instant now) throws SQLException {

        try {
            return claimDao.insertPending(connection, itemId, claimantId, message, now);
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState())) {
                throw new ClaimConflictException(
                        "You are already on the waiting list for this resource.");
            }
            throw exception;
        }
    }

    private void notify(Connection connection, long userId, long itemId,
            Long reservationId, String type, String title, String body, Instant now)
            throws SQLException {

        if (notificationDao != null) {
            com.reuseloop.model.Notification notification = notificationDao.insert(
                    connection, userId, itemId, reservationId,
                    type, title, body, now);
            if (emailOutboxDao != null && notification != null) {
                emailOutboxDao.enqueue(connection, notification.id(), now);
            }
        }
    }

    private IssuedReservation insertReservation(Connection connection, long itemId,
            long userId, Long claimId, Instant now) throws SQLException {

        Reservation created;
        try {
            created = reservationDao.insert(connection, itemId, userId, claimId,
                    now, now.plus(RESERVATION_DURATION));
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState())) {
                throw new ReservationConflictException(
                        "This resource was just reserved by another user.");
            }
            throw exception;
        }

        String pickupCode = issuePickupCode(connection, created, now);
        Reservation refreshed = reservationDao.findById(connection, created.id())
                .orElse(created);

        return new IssuedReservation(refreshed, pickupCode);
    }

    private String issuePickupCode(Connection connection, Reservation reservation,
            Instant now) throws SQLException {

        Instant codeExpiry = now.plus(PICKUP_CODE_DURATION);
        if (codeExpiry.isAfter(reservation.expiresAt())) {
            codeExpiry = reservation.expiresAt();
        }

        String pickupCode = PickupCodes.generate();
        if (reservationDao.setPickupCode(connection, reservation.id(),
                PickupCodes.hash(pickupCode), codeExpiry, now) == 0) {
            throw new ReservationConflictException(
                    "The pickup code could not be generated. Please try again.");
        }
        return pickupCode;
    }

    private LockedItem lockItem(Connection connection, long itemId)
            throws SQLException {
        return reservationDao.findItemForUpdate(connection, itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found."));
    }

    private static boolean isDue(Reservation reservation, Instant now) {
        return !reservation.expiresAt().isAfter(now);
    }

    /**
     * Two simple rules: the item must still be usable, and nobody can reserve
     * their own item.
     */
    private static void ensureReservable(LockedItem item, User requester) {
        if ("withdrawn".equals(item.status()) || "claimed".equals(item.status())) {
            throw new ReservationNotAllowedException(
                    "This resource is not available for reservation.");
        }
        if (item.ownerId() == requester.id()) {
            throw new ReservationNotAllowedException(
                    "You cannot reserve your own resource.");
        }
    }

    private void ensureCanManage(Resource resource, User user) {
        if (!canManage(resource, user)) {
            throw new AuthorizationException(
                    "You are not authorized to manage this waiting list.");
        }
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
        return normalizeText(message, "message", "Message", MAX_MESSAGE_LENGTH);
    }

    private static String normalizeNotes(String notes) {
        return normalizeText(notes, "notes", "Notes", MAX_NOTES_LENGTH);
    }

    private static String normalizeText(String value, String field,
            String label, int maxLength) {

        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        if (trimmed.length() > maxLength) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put(field, label + " must not exceed " + maxLength + " characters.");
            throw new ValidationException(errors);
        }

        return trimmed;
    }

    private record IssuedReservation(Reservation reservation, String pickupCode) {
    }

    private record FulfilOutcome(ExchangeHistory exchange, String error) {

        static FulfilOutcome success(ExchangeHistory exchange) {
            return new FulfilOutcome(exchange, null);
        }

        static FulfilOutcome failure(String error) {
            return new FulfilOutcome(null, error);
        }
    }
}

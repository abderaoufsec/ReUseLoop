package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.reuseloop.dao.EmailOutboxDao;
import com.reuseloop.model.EmailOutboxMessage;

class EmailOutboxWorkerTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");

    @Test
    void successfulDeliveryMarksOutboxRowAsSent() {
        FakeOutboxDao dao = new FakeOutboxDao(
                new EmailOutboxMessage(1, 1, "student@example.edu",
                        "Student", "Reservation created", "Your reservation is active."));
        FakeSender sender = new FakeSender(false);

        new EmailOutboxWorker(dao, sender, fixedClock()).run();

        assertTrue(sender.sent);
        assertTrue(dao.markedSent);
        assertFalse(dao.markedFailed);
    }

    @Test
    void failedDeliveryIsRetriedWithoutFailingTheCallingWorkflow() {
        FakeOutboxDao dao = new FakeOutboxDao(
                new EmailOutboxMessage(2, 1, "student@example.edu",
                        "Student", "Waiting list joined", "You joined the waiting list."));
        FakeSender sender = new FakeSender(true);

        new EmailOutboxWorker(dao, sender, fixedClock()).run();

        assertTrue(dao.markedFailed);
        assertEquals(NOW.plusSeconds(60), dao.nextAttemptAt);
        assertEquals(null, dao.deadAt);
    }

    @Test
    void fifthFailedAttemptMovesMessageToDeadLetterState() {
        FakeOutboxDao dao = new FakeOutboxDao(
                new EmailOutboxMessage(3, 5, "student@example.edu",
                        "Student", "Pickup completed", "The exchange is complete."));
        FakeSender sender = new FakeSender(true);

        new EmailOutboxWorker(dao, sender, fixedClock()).run();

        assertNotNull(dao.deadAt);
        assertEquals(NOW, dao.deadAt);
    }

    private static Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    private static final class FakeSender implements TransactionalEmailSender {
        private final boolean fail;
        private boolean sent;

        private FakeSender(boolean fail) {
            this.fail = fail;
        }

        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public void send(EmailOutboxMessage message) {
            if (fail) {
                throw new BrevoEmailService.EmailDeliveryException("Simulated provider failure");
            }
            sent = true;
        }
    }

    private static final class FakeOutboxDao implements EmailOutboxDao {
        private final EmailOutboxMessage message;
        private boolean claimed;
        private boolean markedSent;
        private boolean markedFailed;
        private Instant nextAttemptAt;
        private Instant deadAt;

        private FakeOutboxDao(EmailOutboxMessage message) {
            this.message = message;
        }

        @Override
        public void enqueue(java.sql.Connection connection, long notificationId,
                Instant createdAt) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<EmailOutboxMessage> claimNext(Instant now, Instant lockedUntil) {
            if (claimed) {
                return Optional.empty();
            }
            claimed = true;
            return Optional.of(message);
        }

        @Override
        public void markSent(long id, Instant sentAt) {
            markedSent = true;
        }

        @Override
        public void markFailed(long id, String error,
                Instant nextAttemptAt, Instant deadAt) {
            markedFailed = true;
            this.nextAttemptAt = nextAttemptAt;
            this.deadAt = deadAt;
        }
    }
}

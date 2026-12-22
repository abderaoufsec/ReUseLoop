package com.reuseloop.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.reuseloop.dao.EmailOutboxDao;
import com.reuseloop.model.EmailOutboxMessage;

/**
 * Delivers queued notification emails after the transaction that created the
 * notification has committed. Failed deliveries are retried with backoff.
 */
public final class EmailOutboxWorker implements Runnable {

    private static final Logger LOGGER =
            Logger.getLogger(EmailOutboxWorker.class.getName());

    private static final int BATCH_SIZE = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration LEASE_DURATION = Duration.ofMinutes(2);
    private static final Duration[] RETRY_DELAYS = {
            Duration.ofMinutes(1),
            Duration.ofMinutes(5),
            Duration.ofMinutes(15),
            Duration.ofHours(1)
    };

    private final EmailOutboxDao outboxDao;
    private final TransactionalEmailSender emailService;
    private final Clock clock;

    public EmailOutboxWorker(EmailOutboxDao outboxDao,
            TransactionalEmailSender emailService, Clock clock) {
        this.outboxDao = outboxDao;
        this.emailService = emailService;
        this.clock = clock;
    }

    @Override
    public void run() {
        if (!emailService.isConfigured()) {
            return;
        }

        for (int index = 0; index < BATCH_SIZE; index++) {
            Instant now = clock.instant();
            Optional<EmailOutboxMessage> claimed = outboxDao.claimNext(
                    now, now.plus(LEASE_DURATION));
            if (claimed.isEmpty()) {
                return;
            }

            EmailOutboxMessage message = claimed.get();
            try {
                emailService.send(message);
                outboxDao.markSent(message.id(), clock.instant());
            } catch (RuntimeException exception) {
                recordFailure(message, exception);
            }
        }
    }

    private void recordFailure(EmailOutboxMessage message,
            RuntimeException exception) {
        Instant now = clock.instant();
        boolean exhausted = message.attemptCount() >= MAX_ATTEMPTS;
        Instant retryAt = exhausted
                ? now
                : now.plus(RETRY_DELAYS[Math.min(
                        message.attemptCount() - 1, RETRY_DELAYS.length - 1)]);
        Instant deadAt = exhausted ? now : null;

        String reason = exception.getMessage() == null
                ? "Email delivery failed." : exception.getMessage();
        outboxDao.markFailed(message.id(), reason, retryAt, deadAt);

        LOGGER.log(Level.WARNING,
                exhausted
                        ? "Email outbox message {0} moved to dead-letter state after {1} attempts."
                        : "Email outbox message {0} failed; retry {1} is scheduled.",
                exhausted
                        ? new Object[] { message.id(), message.attemptCount() }
                        : new Object[] { message.id(), message.attemptCount() + 1 });
    }
}

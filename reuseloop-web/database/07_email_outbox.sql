-- ReUseLoop transactional email outbox
-- Run after 06_pickup_fulfilment.sql using the reuseloop_app role.
--
-- Email rows are created in the same transaction as in-app notifications.
-- The background worker sends them after commit and retries transient failures.

\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE email_outbox (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notification_id     BIGINT NOT NULL,
    attempt_count       INTEGER NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    next_attempt_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_until        TIMESTAMPTZ,
    sent_at             TIMESTAMPTZ,
    dead_at             TIMESTAMPTZ,
    last_error          VARCHAR(500),

    CONSTRAINT uq_email_outbox_notification UNIQUE (notification_id),
    CONSTRAINT fk_email_outbox_notification
        FOREIGN KEY (notification_id)
        REFERENCES notifications (id)
        ON DELETE CASCADE,
    CONSTRAINT ck_email_outbox_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT ck_email_outbox_terminal_state
        CHECK (sent_at IS NULL OR dead_at IS NULL)
);

COMMENT ON TABLE email_outbox IS
    'Transactional email delivery queue linked to in-app notifications.';
COMMENT ON COLUMN email_outbox.attempt_count IS
    'Number of delivery attempts; messages are moved to dead-letter state after five failures.';
COMMENT ON COLUMN email_outbox.locked_until IS
    'Lease expiry used by workers with SELECT FOR UPDATE SKIP LOCKED.';

CREATE INDEX ix_email_outbox_ready
    ON email_outbox (next_attempt_at, created_at, id)
    WHERE sent_at IS NULL AND dead_at IS NULL;

COMMIT;

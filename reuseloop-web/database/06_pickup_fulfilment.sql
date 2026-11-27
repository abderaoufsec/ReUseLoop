-- ReUseLoop Milestone 5: pickup codes, fulfilment and exchange history
--
-- The pickup-code columns on `reservations` and the immutable
-- `exchange_history` table already exist in 01_schema.sql, together with their
-- constraints and indexes. This migration adds only supporting read indexes
-- and documentation; it does not change existing rows or drop anything.
--
-- Run once after 01_schema.sql, 02_seed_categories.sql,
-- 04_add_item_quantity_and_image.sql and 05_borrowing_engine.sql:
--
--   psql -U reuseloop_app -h localhost -p 5432 -d reuseloop \
--        -v ON_ERROR_STOP=1 -f database/06_pickup_fulfilment.sql

\set ON_ERROR_STOP on
SET TIME ZONE 'UTC';
BEGIN;

-- Manager lookup of a single item's completed exchanges.
CREATE INDEX IF NOT EXISTS ix_exchange_item_reservation
    ON exchange_history (item_id, reservation_id);

-- "My exchanges" for a recipient, newest first.
CREATE INDEX IF NOT EXISTS ix_exchange_recipient_time
    ON exchange_history (recipient_id, exchanged_at DESC, id DESC);

-- Due pickup-code rotation and cleanup ordering.
CREATE INDEX IF NOT EXISTS ix_reservations_pickup_expiry
    ON reservations (pickup_code_expires_at)
    WHERE pickup_code_hash IS NOT NULL;

COMMENT ON COLUMN reservations.pickup_code_expires_at IS
    'Expiry of the current one-time pickup code. Cleared together with the hash when a reservation is cancelled, expired or fulfilled.';
COMMENT ON COLUMN reservations.pickup_code_attempts IS
    'Consecutive incorrect verification attempts for the current code. Reset when a new code is issued; the application refuses verification at 5.';
COMMENT ON COLUMN reservations.pickup_confirmed_at IS
    'Set once, when the owner/staff verified the pickup code and completed the exchange.';

COMMENT ON COLUMN exchange_history.pickup_code_verified IS
    'Whether the handover was confirmed with a one-time pickup code.';
COMMENT ON COLUMN exchange_history.notes IS
    'Optional handover notes entered by the confirming owner or staff member.';

COMMIT;

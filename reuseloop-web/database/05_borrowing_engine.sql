-- ReUseLoop Milestone 4: borrowing engine support
--
-- The core tables, constraints and partial unique indexes already exist in
-- 01_schema.sql. This migration only adds supporting read indexes and records
-- the Milestone 3/Milestone 4 semantics that the reservation workflow relies
-- on. It does not change existing rows.
--
-- Run once after 01_schema.sql, 02_seed_categories.sql and
-- 04_add_item_quantity_and_image.sql:
--
--   psql -U reuseloop_app -h localhost -p 5432 -d reuseloop \
--        -v ON_ERROR_STOP=1 -f database/05_borrowing_engine.sql

\set ON_ERROR_STOP on
SET TIME ZONE 'UTC';
BEGIN;

-- Owner/staff queue history for one item.
CREATE INDEX IF NOT EXISTS ix_claims_item_created
    ON claims (item_id, created_at DESC);

-- "My reservations" history ordering.
CREATE INDEX IF NOT EXISTS ix_reservations_user_created
    ON reservations (user_id, created_at DESC);

COMMENT ON COLUMN items.quantity IS
    'Number of identical units offered together in this listing. A reservation holds the whole listing; it is not a count of independently reservable copies.';

COMMENT ON TABLE claims IS
    'FIFO requests/waiting-list entries. Pending claims are ordered by (created_at, id); approved claims are linked to an active or historical reservation.';

COMMENT ON TABLE reservations IS
    'Active and historical holds. At most one active reservation may exist per item, enforced by ux_reservations_one_active_per_item.';

COMMIT;

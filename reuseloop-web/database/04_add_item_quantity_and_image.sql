-- ReUseLoop Milestone 3: resource management schema extension
--
-- Adds quantity and an optional image URL to the items table so a published
-- resource can describe how many copies are offered and reference an uploaded
-- image. Existing rows keep their data and receive the default quantity of 1.
-- No table is dropped and no existing data is modified or deleted.
--
-- Run ONCE as the application role (reuseloop_app) against the reuseloop
-- database, after database/01_schema.sql and database/02_seed_categories.sql:
--
--   psql -U reuseloop_app -h localhost -p 5432 -d reuseloop \
--        -v ON_ERROR_STOP=1 -f database/04_add_item_quantity_and_image.sql

\set ON_ERROR_STOP on
SET TIME ZONE 'UTC';
BEGIN;

-- Quantity of copies offered in this listing (one or more). Existing listings
-- default to a single copy, preserving the one-row-per-listing model.
ALTER TABLE items
    ADD COLUMN IF NOT EXISTS quantity INTEGER NOT NULL DEFAULT 1;

-- Optional relative path to an uploaded image. Stored as a server-generated
-- file name only; a browser-supplied path is never accepted or stored.
ALTER TABLE items
    ADD COLUMN IF NOT EXISTS image_url VARCHAR(255);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'ck_items_quantity_positive'
          AND connamespace = 'public'::regnamespace
    ) THEN
        ALTER TABLE items
            ADD CONSTRAINT ck_items_quantity_positive CHECK (quantity > 0);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS ix_items_owner_quantity_created
    ON items (owner_id, quantity, created_at DESC);

COMMENT ON COLUMN items.quantity IS 'Number of copies offered in this listing (1 or more).';
COMMENT ON COLUMN items.image_url IS 'Server-generated file name of an optional uploaded image under the uploads directory.';

COMMIT;

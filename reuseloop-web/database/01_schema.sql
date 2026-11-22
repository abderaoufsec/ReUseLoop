-- ReUseLoop initial database schema
-- Target: PostgreSQL 18+ (also compatible with PostgreSQL 19)
-- Run as the application role (reuseloop_app) against the reuseloop database.
--
-- This script is intended for a new, empty schema. It is transactional:
-- either all objects are created, or none are.
--
-- Example:
--   psql -U reuseloop_app -h localhost -p 5432 -d reuseloop \
--        -v ON_ERROR_STOP=1 -f database/01_schema.sql

\set ON_ERROR_STOP on
SET TIME ZONE 'UTC';
BEGIN;

-- ---------------------------------------------------------------------------
-- Shared timestamp trigger
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION reuseloop_set_updated_at()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

-- ---------------------------------------------------------------------------
-- users
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email           VARCHAR(254) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(120) NOT NULL,
    role            VARCHAR(32)  NOT NULL DEFAULT 'student',
    status          VARCHAR(20)  NOT NULL DEFAULT 'active',
    department      VARCHAR(120),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_users_email_format CHECK (
        email ~ '^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$'
    ),
    CONSTRAINT ck_users_full_name_not_blank CHECK (btrim(full_name) <> ''),
    CONSTRAINT ck_users_password_hash_not_blank CHECK (btrim(password_hash) <> ''),
    CONSTRAINT ck_users_role CHECK (
        role IN ('student', 'department_staff', 'admin')
    ),
    CONSTRAINT ck_users_status CHECK (
        status IN ('active', 'suspended', 'deleted')
    )
);

COMMENT ON TABLE users IS 'Registered platform users and their role.';
COMMENT ON COLUMN users.password_hash IS 'Password hash only; plaintext passwords must never be stored.';
COMMENT ON COLUMN users.role IS 'student, department_staff or admin.';

CREATE INDEX ix_users_role_status ON users (role, status);
CREATE TRIGGER trg_users_updated_at
BEFORE UPDATE ON users
FOR EACH ROW
EXECUTE FUNCTION reuseloop_set_updated_at();

-- ---------------------------------------------------------------------------
-- categories
-- ---------------------------------------------------------------------------
CREATE TABLE categories (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(80) NOT NULL,
    slug        VARCHAR(80) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_categories_name UNIQUE (name),
    CONSTRAINT uq_categories_slug UNIQUE (slug),
    CONSTRAINT ck_categories_slug_format CHECK (
        slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'
    ),
    CONSTRAINT ck_categories_name_not_blank CHECK (btrim(name) <> '')
);

COMMENT ON TABLE categories IS 'Controlled vocabulary for classifying reusable items.';

CREATE UNIQUE INDEX ux_categories_name_lower ON categories (lower(name));
CREATE TRIGGER trg_categories_updated_at
BEFORE UPDATE ON categories
FOR EACH ROW
EXECUTE FUNCTION reuseloop_set_updated_at();

-- ---------------------------------------------------------------------------
-- items
-- Each row represents one physical item/copy. This keeps the one-active-
-- reservation-per-item invariant enforceable with a partial unique index.
-- ---------------------------------------------------------------------------
CREATE TABLE items (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id        BIGINT NOT NULL,
    category_id     BIGINT NOT NULL,
    title           VARCHAR(160) NOT NULL,
    description     TEXT NOT NULL,
    item_condition  VARCHAR(20) NOT NULL DEFAULT 'good',
    status          VARCHAR(20) NOT NULL DEFAULT 'available',
    location        VARCHAR(160),
    available_from  TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_items_owner
        FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_items_category
        FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE RESTRICT,

    CONSTRAINT ck_items_title_not_blank CHECK (btrim(title) <> ''),
    CONSTRAINT ck_items_description_not_blank CHECK (btrim(description) <> ''),
    CONSTRAINT ck_items_condition CHECK (
        item_condition IN ('new', 'like_new', 'good', 'fair', 'poor')
    ),
    CONSTRAINT ck_items_status CHECK (
        status IN ('available', 'reserved', 'claimed', 'withdrawn')
    )
);

COMMENT ON TABLE items IS 'One row per physical reusable item/copy.';
COMMENT ON COLUMN items.status IS 'available, reserved, claimed or withdrawn.';

CREATE INDEX ix_items_owner_created
    ON items (owner_id, created_at DESC);
CREATE INDEX ix_items_category_status_created
    ON items (category_id, status, created_at DESC);
CREATE INDEX ix_items_status_created
    ON items (status, created_at DESC);
CREATE INDEX ix_items_search
    ON items USING GIN (to_tsvector('english', title || ' ' || description));

CREATE TRIGGER trg_items_updated_at
BEFORE UPDATE ON items
FOR EACH ROW
EXECUTE FUNCTION reuseloop_set_updated_at();

-- ---------------------------------------------------------------------------
-- claims
-- Pending claims form the FIFO request/waiting queue for an item.
-- Multiple users may queue for one item; duplicate pending claims by the same
-- user for the same item are prevented by a partial unique index.
-- ---------------------------------------------------------------------------
CREATE TABLE claims (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id         BIGINT NOT NULL,
    claimant_id     BIGINT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'pending',
    message         TEXT,
    decided_at      TIMESTAMPTZ,
    decided_by_id   BIGINT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_claims_item
        FOREIGN KEY (item_id) REFERENCES items (id) ON DELETE CASCADE,
    CONSTRAINT fk_claims_claimant
        FOREIGN KEY (claimant_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_claims_decided_by
        FOREIGN KEY (decided_by_id) REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_claims_status CHECK (
        status IN ('pending', 'approved', 'rejected', 'cancelled', 'expired', 'fulfilled')
    ),
    CONSTRAINT ck_claims_decision_time CHECK (
        (status = 'pending' AND decided_at IS NULL)
        OR (status <> 'pending' AND decided_at IS NOT NULL)
    ),
    CONSTRAINT ck_claims_self_decision CHECK (
        decided_by_id IS NULL OR decided_by_id <> claimant_id
    )
);

COMMENT ON TABLE claims IS 'FIFO requests/waiting-list entries for an item.';
COMMENT ON COLUMN claims.status IS 'pending is the active queue state.';

CREATE UNIQUE INDEX ux_claims_pending_item_claimant
    ON claims (item_id, claimant_id)
    WHERE status = 'pending';

CREATE INDEX ix_claims_item_fifo
    ON claims (item_id, created_at, id)
    WHERE status = 'pending';

CREATE INDEX ix_claims_claimant_created
    ON claims (claimant_id, created_at DESC);

CREATE TRIGGER trg_claims_updated_at
BEFORE UPDATE ON claims
FOR EACH ROW
EXECUTE FUNCTION reuseloop_set_updated_at();

-- ---------------------------------------------------------------------------
-- reservations
-- Active holds created from approved claims. The partial unique index is the
-- database-level guarantee that an item cannot have two active reservations,
-- even if two application requests race.
-- ---------------------------------------------------------------------------
CREATE TABLE reservations (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id                 BIGINT NOT NULL,
    user_id                 BIGINT NOT NULL,
    claim_id                BIGINT,
    status                  VARCHAR(20) NOT NULL DEFAULT 'active',
    expires_at              TIMESTAMPTZ NOT NULL DEFAULT (now() + INTERVAL '48 hours'),
    pickup_code_hash        VARCHAR(255),
    pickup_code_expires_at  TIMESTAMPTZ,
    pickup_code_attempts    SMALLINT NOT NULL DEFAULT 0,
    pickup_confirmed_at     TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_reservations_item
        FOREIGN KEY (item_id) REFERENCES items (id) ON DELETE CASCADE,
    CONSTRAINT fk_reservations_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_claim
        FOREIGN KEY (claim_id) REFERENCES claims (id) ON DELETE SET NULL,

    CONSTRAINT uq_reservations_claim UNIQUE (claim_id),
    CONSTRAINT ck_reservations_status CHECK (
        status IN ('active', 'fulfilled', 'cancelled', 'expired')
    ),
    CONSTRAINT ck_reservations_expiry_after_creation CHECK (expires_at > created_at),
    CONSTRAINT ck_reservations_pickup_attempts CHECK (pickup_code_attempts >= 0),
    CONSTRAINT ck_reservations_pickup_fields CHECK (
        (pickup_code_hash IS NULL
            AND pickup_code_expires_at IS NULL
            AND pickup_confirmed_at IS NULL)
        OR (pickup_code_hash IS NOT NULL
            AND pickup_code_expires_at IS NOT NULL)
    ),
    CONSTRAINT ck_reservations_pickup_expiry CHECK (
        pickup_code_expires_at IS NULL OR pickup_code_expires_at > created_at
    ),
    CONSTRAINT ck_reservations_confirmation CHECK (
        pickup_confirmed_at IS NULL OR status = 'fulfilled'
    )
);

COMMENT ON TABLE reservations IS 'Active and historical holds on an item.';
COMMENT ON COLUMN reservations.expires_at IS 'Deadline after which an active reservation may be expired.';
COMMENT ON COLUMN reservations.pickup_code_hash IS 'Hash of the one-time pickup code, never the code itself.';

-- Core consistency rule: at most one active reservation per item.
CREATE UNIQUE INDEX ux_reservations_one_active_per_item
    ON reservations (item_id)
    WHERE status = 'active';

CREATE UNIQUE INDEX ux_reservations_pickup_code_hash
    ON reservations (pickup_code_hash)
    WHERE pickup_code_hash IS NOT NULL;

CREATE INDEX ix_reservations_user_status
    ON reservations (user_id, status, expires_at);
CREATE INDEX ix_reservations_active_expiry
    ON reservations (expires_at)
    WHERE status = 'active';
CREATE INDEX ix_reservations_item_status
    ON reservations (item_id, status);

CREATE TRIGGER trg_reservations_updated_at
BEFORE UPDATE ON reservations
FOR EACH ROW
EXECUTE FUNCTION reuseloop_set_updated_at();

-- ---------------------------------------------------------------------------
-- exchange_history
-- Immutable record of completed handovers/pickups.
-- ---------------------------------------------------------------------------
CREATE TABLE exchange_history (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id             BIGINT NOT NULL,
    reservation_id      BIGINT NOT NULL,
    owner_id            BIGINT NOT NULL,
    recipient_id        BIGINT NOT NULL,
    exchange_type       VARCHAR(20) NOT NULL DEFAULT 'pickup',
    pickup_code_verified BOOLEAN NOT NULL DEFAULT TRUE,
    notes               TEXT,
    exchanged_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_exchange_item
        FOREIGN KEY (item_id) REFERENCES items (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exchange_reservation
        FOREIGN KEY (reservation_id) REFERENCES reservations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exchange_owner
        FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exchange_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (id) ON DELETE RESTRICT,

    CONSTRAINT uq_exchange_reservation UNIQUE (reservation_id),
    CONSTRAINT ck_exchange_type CHECK (
        exchange_type IN ('pickup', 'handover')
    ),
    CONSTRAINT ck_exchange_parties CHECK (owner_id <> recipient_id)
);

COMMENT ON TABLE exchange_history IS 'Completed exchanges; retained as an audit trail.';

CREATE INDEX ix_exchange_item ON exchange_history (item_id, exchanged_at DESC);
CREATE INDEX ix_exchange_owner ON exchange_history (owner_id, exchanged_at DESC);
CREATE INDEX ix_exchange_recipient ON exchange_history (recipient_id, exchanged_at DESC);
CREATE INDEX ix_exchange_exchanged_at ON exchange_history (exchanged_at DESC);

-- ---------------------------------------------------------------------------
-- notifications
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    item_id         BIGINT,
    reservation_id  BIGINT,
    type            VARCHAR(40) NOT NULL,
    title           VARCHAR(160) NOT NULL,
    body            TEXT NOT NULL,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_item
        FOREIGN KEY (item_id) REFERENCES items (id) ON DELETE SET NULL,
    CONSTRAINT fk_notifications_reservation
        FOREIGN KEY (reservation_id) REFERENCES reservations (id) ON DELETE SET NULL,

    CONSTRAINT ck_notifications_type_not_blank CHECK (btrim(type) <> ''),
    CONSTRAINT ck_notifications_title_not_blank CHECK (btrim(title) <> ''),
    CONSTRAINT ck_notifications_body_not_blank CHECK (btrim(body) <> '')
);

COMMENT ON TABLE notifications IS 'User-facing notifications generated by domain events.';

CREATE INDEX ix_notifications_user_created
    ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_user_unread
    ON notifications (user_id, created_at DESC)
    WHERE read_at IS NULL;

COMMIT;

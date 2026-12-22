# ReUseLoop database setup

ReUseLoop uses PostgreSQL 18 or 19 and the PostgreSQL JDBC driver. The
application role is a normal login role, not the `postgres` superuser.

## Configuration

The application reads these environment variables at runtime. They must not be
placed in source files, `pom.xml`, or Git.

| Variable | Example |
|---|---|
| `REUSELOOP_DB_URL` | `jdbc:postgresql://localhost:5432/reuseloop` |
| `REUSELOOP_DB_USER` | `reuseloop_app` |
| `REUSELOOP_DB_PASSWORD` | the application role's password |\n| `REUSELOOP_BREVO_API_KEY` | optional Brevo API key; keep it secret |\n| `REUSELOOP_BREVO_SENDER_EMAIL` | optional verified Brevo sender address |\n| `REUSELOOP_BREVO_SENDER_NAME` | optional sender display name, for example `ReUseLoop` |

Recommended local environment:

- PostgreSQL 18 service on port **5432**
- Database: `reuseloop`
- Role: `reuseloop_app`
- Time zone: `UTC`

PostgreSQL 19 on port **5433** also works; change the port in the JDBC URL.

## 1. Create the role and database (one time)

Run as a PostgreSQL administrator:

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U postgres -h localhost -p 5432 -d postgres
```

Then execute the initialization script:

```sql
\i 'C:/dev/ReUseLoop/reuseloop-web/database/00_create_database.sql'
```

It prompts for the new `reuseloop_app` password through `\password`. Use a
long, unique password. Do not place it in the SQL file.

Alternatively, execute the statements manually as documented in the main
`README.md`.

## 2. Set environment variables

Set them as Windows **User** environment variables, or in the environment of
the process that launches Maven, Eclipse, VS Code or Tomcat:

```powershell
[Environment]::SetEnvironmentVariable(
    'REUSELOOP_DB_URL',
    'jdbc:postgresql://localhost:5432/reuseloop',
    'User')

[Environment]::SetEnvironmentVariable(
    'REUSELOOP_DB_USER',
    'reuseloop_app',
    'User')

$secure = Read-Host -AsSecureString 'ReUseLoop database password'
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    [Environment]::SetEnvironmentVariable(
        'REUSELOOP_DB_PASSWORD',
        $plain,
        'User')
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Variable plain
}
```

Restart Eclipse/VS Code/Tomcat if they were already running when the
variables were set.

## 3. Create the schema and seed categories

From `reuseloop-web`:

```powershell
$env:PGPASSWORD =
    [Environment]::GetEnvironmentVariable('REUSELOOP_DB_PASSWORD', 'User')

& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/01_schema.sql

& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/02_seed_categories.sql

# Milestone 3: extend items with quantity and an optional image URL.
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/04_add_item_quantity_and_image.sql

# Milestone 4: supporting indexes and semantics for the borrowing engine.
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/05_borrowing_engine.sql

# Milestone 5: pickup-code and exchange-history supporting indexes.
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/06_pickup_fulfilment.sql

# Milestone 6: transactional email outbox. Apply after migration 06.
& "C:\\Program Files\\PostgreSQL\\18\\bin\\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -v ON_ERROR_STOP=1 `
    -f database/07_email_outbox.sql

Remove-Item Env:PGPASSWORD
```

`01_schema.sql` is transactional and intended for a new schema. It creates the
tables, constraints, indexes and timestamp triggers. `02_seed_categories.sql`
is safe to re-run.

`07_email_outbox.sql` is an incremental migration. Apply it once after migration
`06_pickup_fulfilment.sql`. It creates the transactional email queue. Brevo is
optional: without its environment variables, the in-app notification inbox
continues to work and the delivery worker remains disabled. Never commit the
Brevo API key to Git.

## 4. Verify

```powershell
$env:PGPASSWORD =
    [Environment]::GetEnvironmentVariable('REUSELOOP_DB_PASSWORD', 'User')

& "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
    -U reuseloop_app -h localhost -p 5432 -d reuseloop `
    -f database/03_verify.sql

Remove-Item Env:PGPASSWORD
```

Then run the Maven build with the environment variables available:

```powershell
mvn clean test package
```

The integration tests are enabled when `REUSELOOP_DB_URL` is present. They
verify the real connection, required tables, foreign keys, partial indexes,
the one-active-reservation-per-item invariant, FIFO promotion, duplicate-claim
rejection, concurrent claims, pickup-code hashing/attempt limiting and a
completed handover that writes one `exchange_history` row. Each test creates
its own isolated fixture and removes it afterwards.

## Schema overview

| Table | Purpose |
|---|---|
| `users` | Students, department staff and administrators; hashed passwords only |
| `categories` | Controlled item classification |
| `items` | One listing per row, owned by a user; `quantity` is the bundle size |
| `claims` | FIFO requests/waiting-list entries for an item |
| `reservations` | Active and historical holds on an item |
| `exchange_history` | Immutable completed-exchange audit trail |
| `notifications` | User-facing event messages |
| `email_outbox` | Transactional email queue linked to notifications; delivery attempts and retry state |\n| `email_outbox` | Transactional email queue linked to notifications; delivery attempts and retry state |

Key consistency rules:

- `ux_reservations_one_active_per_item` is a partial unique index on
  `reservations(item_id) WHERE status = 'active'`. PostgreSQL rejects a second
  active reservation even under concurrent requests.
- `ux_claims_pending_item_claimant` prevents duplicate pending claims from the
  same user for the same item.
- `ix_claims_item_fifo` supports FIFO ordering by `created_at, id`.
- A reservation may be linked to at most one claim (`uq_reservations_claim`).
- A reservation may produce at most one exchange-history row
  (`uq_exchange_reservation`).
- Pickup codes are stored as hashes in `reservations.pickup_code_hash`, never
  as plaintext.
- `updated_at` columns are maintained by database triggers; all stored
  timestamps are `TIMESTAMPTZ` and the database is configured for UTC.

## Status values

- `users.role`: `student`, `department_staff`, `admin`
- `users.status`: `active`, `suspended`, `deleted`
- `items.status`: `available`, `reserved`, `claimed`, `withdrawn`
- `items.item_condition`: `new`, `like_new`, `good`, `fair`, `poor`
- `claims.status`: `pending`, `approved`, `rejected`, `cancelled`, `expired`,
  `fulfilled`
- `reservations.status`: `active`, `fulfilled`, `cancelled`, `expired`
- `exchange_history.exchange_type`: `pickup`, `handover`

## Application users

The application writes only `student` accounts through public registration.
Department staff and administrators are provisioned by a trusted database
administrator:

```sql
UPDATE users SET role = 'department_staff' WHERE email = 'staff@example.edu';
UPDATE users SET role = 'admin' WHERE email = 'admin@example.edu';
```

Users must sign out and sign in again before a changed role is used. Passwords
are written by the application as PBKDF2-HMAC-SHA256 hashes; never insert a
plaintext password with SQL.

## Migration note

This milestone provides the initial schema, not a migration framework. For
future schema changes, add numbered SQL migrations rather than editing an
already-applied script.

`database/04_add_item_quantity_and_image.sql` is the Milestone 3 migration: it
adds a `quantity` column and an optional `image_url` column to `items`. Existing
rows keep their data and receive a default quantity of 1.

`database/05_borrowing_engine.sql` is the Milestone 4 migration. The core
`claims` and `reservations` tables and their constraints already exist in
`01_schema.sql`; this script only adds read indexes for queue and reservation
history and documents the reservable-bundle semantics. It is safe to re-run.

`database/06_pickup_fulfilment.sql` is the Milestone 5 migration. Pickup-code
columns and the `exchange_history` table already exist in `01_schema.sql`; this
script adds supporting read indexes and documents the code and audit
semantics. It is safe to re-run.

### Reservation semantics

- A listing is reserved as one indivisible bundle. `items.quantity` describes
  how many identical units the listing contains; it is not a count of
  independently reservable copies.
- At most one active reservation may exist per item
  (`ux_reservations_one_active_per_item`).
- `ReservationService` locks the `items` row with `SELECT ... FOR UPDATE` for
  every claim, cancel, reject and expiry operation, so claims serialize per
  item.
- Pending claims are promoted in `(created_at, id)` order when a reservation is
  cancelled or expires.
- Reservations last 48 hours. Expiry runs in a background listener every five
  minutes and lazily on claim attempts.
- Resource deletion is rejected while active reservations, pending claims or
  exchange history exist.

### Pickup and exchange semantics

- Every active reservation receives a 24-hour pickup code, capped at the
  reservation expiry. Only the SHA-256 hash is stored
  (`reservations.pickup_code_hash`).
- Rotating a code resets `pickup_code_attempts`; five incorrect attempts block
  the current code until the recipient generates a new one.
- Fulfilment is performed by the item owner, matching department staff or an
  administrator, never by the recipient, and requires the reservation to be
  active and the code unexpired.
- A successful handover sets the reservation and linked claim to `fulfilled`,
  expires remaining pending claims, marks the item `claimed`, and inserts one
  `exchange_history` row. Rows are never updated or deleted by the
  application.
- `uq_exchange_reservation` guarantees at most one exchange row per
  reservation.

# ReUseLoop — Architecture

## 1. Purpose and scope

ReUseLoop is a campus resource exchange platform where students and
university departments publish, discover, reserve and exchange reusable
resources. The application is a Master's-level Distributed Applications
project and must use Jakarta EE, MVC, Maven, Apache Tomcat 10.1 and
PostgreSQL.

This document describes the target architecture and the decisions taken so
far. It distinguishes explicitly between what exists today (Milestone 4) and
what is planned.

## 2. Architectural principles

- **Layered MVC.** Servlets are controllers; services own business rules;
  DAOs own JDBC/SQL; models are domain objects; JSP/JSTL renders views.
- **No SQL in JSPs.** Views receive prepared data from controllers/services.
- **Protected views.** All JSPs live under `WEB-INF/views` and are reached by
  server-side forwards, never by direct browser URLs.
- **Server-side authorization.** Session identity and roles are checked on the
  server for every protected operation. Hiding UI controls is not security.
- **Jakarta namespace only.** `jakarta.*` APIs, Servlet 6.0, Tomcat 10.1.
- **Explicit transactions.** Reservation correctness is enforced in
  PostgreSQL, not by a Java "check then insert" race.
- **Portable build.** Standard Maven WAR layout; no IDE-specific source
  folders and no container-specific compile dependencies.

## 3. Current state (Milestone 4)

```text
Browser
  |
  v
Tomcat 10.1
  |
  +--> CharacterEncodingFilter
  +--> AuthenticationFilter  (public allow-list, session check)
  +--> AuthorizationFilter   (/admin/*, /staff/*)
  |
  +--> Servlet controller
  |      |
  |      v
  |    ResourceService / ReservationService
  |      |
  |      v
  |    ResourceDao / ClaimDao / ReservationDao
  |      |
  |      v
  |    PostgreSQL (users, items, claims, reservations, ...)
  |
  +--> /WEB-INF/views/*.jsp
```

Implemented:

- Maven WAR project targeting Servlet 6.0, Tomcat 10.1 and Java 22.
- PostgreSQL schema and connection layer from Milestone 1.
- User registration with server-side validation; public registration always
  creates a `STUDENT`.
- Login and logout with PBKDF2-HMAC-SHA256 password hashing (unique salt per
  password) and generic authentication failures.
- Session-based authentication with a fresh session identifier at login,
  HTTP-only cookie configuration, a 30-minute idle timeout and CSRF tokens on
  all state-changing forms.
- `STUDENT`, `STAFF` and `ADMIN` roles mapped to `student`,
  `department_staff` and `admin` in PostgreSQL.
- Authentication filter that protects every route except the public
  allow-list, and a role-based authorization filter for the admin and staff
  areas.
- Layered Model, DAO, Service, Controller and Filter code.
- Automated tests covering hashing, validation, authentication,
  authorization, session rotation, CSRF and real database integration.
- Resource publication, owner/staff/admin management, search, filtering,
  pagination, resource details and optional image upload (Milestone 3).
- Claims, FIFO waiting list, atomic active reservations, cancellation,
  expiration and owner/staff queue management (Milestone 4).
- Hashed one-time pickup codes, manager-verified fulfilment and an immutable
  exchange-history audit trail (Milestone 5).

Not implemented yet:

- Pooled connection pool (the current `DataSource` is not pooled).
- User profile management, e-mail verification, password reset, account
  lockout and rate limiting.
- REST API and notifications.

Public routes are `/`, `/login`, `/register` and `/assets/*`.
Everything else requires an active authenticated session. `/admin/*` requires
`ADMIN`; `/staff/*` requires `STAFF` or `ADMIN`.

## 4. Package layout

Target layout:

```text
com.reuseloop
├── controller      Jakarta Servlets and REST endpoints
├── service         Business rules and transaction boundaries
├── dao             JDBC implementations and SQL
├── model           Domain objects / records
├── filter          Authentication, authorization, encoding, security headers
└── util            Configuration, validation, hashing, JSON helpers
```

Present after Milestone 5:

```text
com.reuseloop
├── controller      RootRedirect, Home, Login, Register, Logout,
│                   AdminDashboard, StaffDashboard, resource controllers,
│                   ResourceClaim, ClaimCancel, ClaimReject, ClaimQueue,
│                   MyClaims, MyReservations, ReservationCancel,
│                   ReservationPickupCode, ExchangeFulfil, MyExchanges
├── service         AuthService, ResourceService, ReservationService and
│                   domain exceptions
├── dao             UserDao, ResourceDao, ClaimDao, ReservationDao,
│                   ExchangeHistoryDao and JDBC implementations
├── model           Role, User, Resource, Claim, Reservation, ExchangeHistory,
│                   ClaimStatus, ReservationStatus, ClaimResult, ClaimQueue,
│                   BorrowingState
├── filter          CharacterEncodingFilter, AuthenticationFilter,
│                   AuthorizationFilter
├── listener        ReservationExpiryListener
└── util            Database, DatabaseConfig, DataSourceFactory,
                    TransactionRunner, JdbcTransactionRunner, PasswordHasher,
                    PickupCodes, AuthSession, CsrfToken
```

Planned web resources:

```text
src/main/webapp/
├── assets/css/
├── assets/js/
├── WEB-INF/views/
└── WEB-INF/web.xml        (only if annotation configuration is insufficient)
```

## 5. Layer responsibilities

| Layer | Responsibilities | Must not contain |
|---|---|---|
| Controller | HTTP mapping, request parsing, validation feedback, session lookup, choosing a view or JSON response | SQL, transaction control, business rules |
| Service | Business rules, authorization decisions, transaction boundaries, orchestration of DAOs | Servlet API, HTML |
| DAO | Parameterized SQL, row mapping, JDBC resource handling | HTTP concerns, presentation logic |
| Model | Domain state and invariants | Database connections, servlet objects |
| View | HTML rendering with JSTL/EL | SQL, service calls, authentication logic |
| Filter | Cross-cutting request security, encoding, headers | Feature-specific business logic |

## 6. Request flow

Typical HTML request:

```text
Browser
  -> Filter chain (encoding, authentication, authorization, security headers)
  -> Servlet controller
       -> Service
            -> DAO
                 -> JDBC / PostgreSQL
       <- domain result / validation errors
  -> request attributes
  -> forward to /WEB-INF/views/<view>.jsp
  -> HTML response
```

REST request:

```text
Browser / client
  -> Filter chain
  -> REST servlet
       -> Service
            -> DAO
  -> JSON response (Gson)
```

## 7. Database schema (Milestone 1)

The schema is defined in `database/01_schema.sql`; categories are seeded by
`database/02_seed_categories.sql`. All timestamps are `TIMESTAMPTZ` and the
database is configured for UTC. The application role is `reuseloop_app`, a
normal login role and not the `postgres` superuser.

| Table | Purpose | Key rules |
|---|---|---|
| `users` | Students, department staff and administrators | Unique lower-case email; roles `student`, `department_staff`, `admin`; status `active`, `suspended`, `deleted`; password hash only |
| `categories` | Controlled item classification | Unique name and slug; seeded with seven categories |
| `items` | One row per physical item/copy | FK to owner and category; status `available`, `reserved`, `claimed`, `withdrawn`; GIN full-text index on title and description |
| `claims` | FIFO request/waiting-queue entries | Status `pending`, `approved`, `rejected`, `cancelled`, `expired`, `fulfilled`; at most one pending claim per user and item |
| `reservations` | Active and historical holds created from approved claims | Status `active`, `fulfilled`, `cancelled`, `expired`; at most one active reservation per item; pickup code stored only as a hash |
| `exchange_history` | Immutable completed handover/pickup audit trail | One row per reservation; owner and recipient must differ; item and reservation are protected by `ON DELETE RESTRICT` |
| `notifications` | User-facing messages generated by domain events | Optional item/reservation references; unread partial index |

Important design choices:

- **One row per physical item.** There is no separate "resource" and
  "resource copy" table: a published item is the unit that can be reserved.
  This makes the one-active-reservation rule directly enforceable on
  `reservations.item_id`.
- **Claims are the waiting queue.** Pending claims are ordered by
  `(created_at, id)` for FIFO promotion; a partial unique index prevents the
  same user from holding duplicate pending claims on one item.
- **Reservations are the active holds.** `expires_at` defaults to 48 hours
  after creation, making expiration a deterministic database operation.
- **Timestamps are maintained by triggers.** Every mutable table has an
  `updated_at` column maintained by `reuseloop_set_updated_at()`.
- **Deletion is restricted where history matters.** Items, users and
  exchange-history rows cannot be deleted while referenced; notifications and
  claim decisions degrade gracefully with `SET NULL`.

## 8. Reservation consistency design

The critical rule is:

> For a single available item, at most one active reservation may exist, even
> under concurrent requests.

This is implemented and enforced by the database:

1. **Partial unique index** `ux_reservations_one_active_per_item` on
   `reservations(item_id) WHERE status = 'active'`. PostgreSQL rejects a
   second active reservation with SQL state `23505`, even when two
   transactions race. The integration test proves this.
2. **One claim per reservation** (`uq_reservations_claim`) and **one
   exchange per reservation** (`uq_exchange_reservation`) prevent duplicate
   downstream records.
3. **FIFO queue** `ix_claims_item_fifo` on
   `claims(item_id, created_at, id) WHERE status = 'pending'`.
4. **Expiry tracking** `ix_reservations_active_expiry` supports finding
   active reservations that have passed `expires_at`.
5. **Pickup codes** are unique when present and stored only as hashes.

Implemented application-level behaviour (Milestone 4):

- A reservation attempt runs in a single database transaction owned by
  `ReservationService`.
- The service locks the item row with `SELECT ... FOR UPDATE` before reading or
  writing claims and reservations.
- The partial unique index remains a backstop; a conflict is converted into a
  friendly domain outcome.
- Promotion from the FIFO queue happens in the same transaction that releases
  an item.
- Cancellation and expiration use the same lock order and promotion path.
- A background listener expires due reservations every five minutes; claim
  attempts also expire a due reservation lazily.
- Concurrency tests issue simultaneous claims against one item and assert
  exactly one active reservation; a Java-side `isAvailable()` check alone is
  never used.
- `quantity` is listing bundle size. A listing is reserved as one unit; it is
  not a count of independently reservable copies.

## 9. Authentication and authorization (Milestone 2)

### Registration

- `RegisterServlet` accepts name, e-mail, password and confirmation only.
- `AuthService.register` normalizes the e-mail, validates every field on the
  server, hashes the password and inserts the account with
  `Role.STUDENT` as a server-side constant.
- The database's `uq_users_email` constraint is mapped to a field-level
  validation error.
- No request parameter can select `STAFF` or `ADMIN`. Elevation is a manual
  administrative database operation until an admin UI exists.

Password policy: 10–128 characters with at least one letter and one digit.

### Password storage

- `PasswordHasher` uses `PBKDF2WithHmacSHA256`, 210,000 iterations, a fresh
  128-bit `SecureRandom` salt and a 256-bit derived key.
- Encoded format:
  `pbkdf2-sha256$<iterations>$<salt>$<hash>` with base64url components.
- Verification uses `MessageDigest.isEqual` (constant-time comparison).
- A malformed or unsupported hash fails closed.
- The plaintext password is never written to the database, logs, session or
  error message.

### Login and session

- `LoginServlet` verifies the CSRF token, delegates to
  `AuthService.login`, and treats wrong password, unknown e-mail and suspended
  account identically: "Invalid e-mail address or password."
- Unknown e-mails still run a dummy PBKDF2 verification to reduce
  user-enumeration timing differences.
- On success, `AuthSession.login` invalidates the old session, creates a new
  one, sets a 30-minute idle timeout, stores only the password-free `User`
  object and generates a fresh CSRF token.
- `web.xml` sets an HTTP-only session cookie and cookie-only tracking. HTTPS
  and the `Secure` attribute are deployment concerns.
- Logout accepts POST only, validates the CSRF token, invalidates the session
  and redirects to the login page.

### Authorization

| Path | Access |
|---|---|
| `/`, `/login`, `/register`, `/assets/*` | Public |
| `/home` | Any active authenticated user |
| `/resources/*`, `/claims/*`, `/reservations/*` | Any active authenticated user; ownership and department rules are enforced in services |
| `/staff/*` | `STAFF` or `ADMIN` |
| `/admin/*` | `ADMIN` |
| `/logout` | Any active authenticated user (POST + CSRF) |
| `/images/*` | Any active authenticated user |

- `AuthenticationFilter` runs on `/*` and checks the server-side session. It
  redirects unauthenticated requests to `/login` with a validated local
  `next` path.
- `AuthorizationFilter` runs on `/admin/*` and `/staff/*` and checks the role
  stored in the session object that came from the database at login.
- A browser-supplied role, user id or e-mail is never used for authorization.
- A suspended or deleted session user is treated as unauthenticated.
- CSRF tokens protect login, registration, logout and resource state-changing
  operations (publish, edit, delete).
- Resource ownership and department-based authorization are enforced in
  `ResourceService`, not by hiding UI. Admin endpoints are never protected
  only by hidden UI.
- Unauthorized requests receive a generic 403 error page; unexpected failures
  receive a generic 500 page and are logged server-side without credentials.

## 10. Security architecture

- Passwords: salted PBKDF2-HMAC-SHA256 hashes (210,000 iterations, unique
  128-bit salt); never plaintext.
- Session: server-side `HttpSession`; login invalidates the old session and
  creates a new identifier; logout invalidates the session; 30-minute idle
  timeout.
- Cookies: HTTP-only and cookie-only tracking configured in `web.xml`. The
  `Secure` attribute must be enabled by the deployment when served over
  HTTPS. SameSite=Lax is the browser default and can be enforced by the
  Tomcat `CookieProcessor`.
- Authorization: authentication and role filters protect routes on the
  server; resource ownership and department-based authorization are enforced
  in `ResourceService` from the server-side session. Admin endpoints are never
  protected only by hidden UI.
- Input: server-side validation, bound `PreparedStatement` parameters, output
  escaping via JSTL `<c:out>`.
- Image uploads: validated by magic bytes (not the browser content type or
  file name), size-limited to 5 MB, stored under a server-generated UUID file
  name, and resolved with path-traversal checks. The original file name is
  never written to disk.
- Secrets: database credentials come from `REUSELOOP_DB_URL`,
  `REUSELOOP_DB_USER` and `REUSELOOP_DB_PASSWORD` environment variables at
  runtime and are never stored in source, `pom.xml` or a WAR. The application
  connects as the least-privilege `reuseloop_app` role. Uploaded images live in
  the directory named by `REUSELOOP_UPLOAD_DIR` (or a portable default).
- CSRF: synchronizer tokens protect login, registration, logout and resource
  state-changing endpoints (publish, edit, delete).
- Errors: authentication failures are generic; unexpected errors produce a
  generic 400/403/404/405/500 page and are logged without credentials.
- Reservations: item-row locking plus a partial unique index prevent duplicate
  active holds; claimant identity always comes from the session; cancellation
  and expiry run in locked transactions.
- Pickup codes: planned for Milestone 5; generated randomly, stored hashed,
  single-use and expiring.

## 11. Deployment topology

```text
Client browser
     |
     | HTTP (localhost during development)
     v
Apache Tomcat 10.1  (Servlet 6.0 / JSP / JSTL)
     |
     | JDBC
     v
PostgreSQL 18/19
```

Context path: `/reuseloop`.

The WAR is self-contained for application libraries. The Servlet/JSP APIs are
provided by Tomcat and must not be bundled.

The deployed application needs the three `REUSELOOP_DB_*` variables in the
Tomcat process environment (for example the Windows User environment, with a
Tomcat restart afterwards). They are not packaged into the WAR.

Database configuration flow:

```text
Environment variables
  -> DatabaseConfig.fromEnvironment()
  -> DataSourceFactory.create(config)
  -> PGSimpleDataSource
  -> Database.getDataSource() / Database.getConnection()
  -> UserDao / JdbcUserDao
```

## 12. Architecture decisions

### ADR-001: Java 22 project level on JDK 23

**Decision:** compile with `--release 22`, Eclipse Java facet 22, Dynamic Web
Module 6.0.

**Reason:** Eclipse 2024-09 (4.33 / JDT 3.39) does not offer Java 23 as a
project facet. Using 22 keeps Eclipse, m2e/WTP and Maven CLI consistent. JDK
23 remains the toolchain and runtime, and Tomcat 10.1 only requires Java 11+.

**Revisit:** when Eclipse supports a Java 23 facet, raise the POM, facet,
JDT settings and JRE container together.

### ADR-002: Servlet 6.0 facet for Tomcat 10.1

**Decision:** `jst.web` 6.0.

**Reason:** Tomcat 10.1 implements Jakarta Servlet 6.0. Eclipse also knows
6.1, but 6.1 belongs to Tomcat 11 and must not be selected here.

### ADR-003: Annotation-based servlet mapping

**Decision:** use `@WebServlet`; omit `web.xml` while it is unnecessary.

**Reason:** fewer duplicated mappings and a simpler project. `web.xml` will be
introduced only if declarative configuration becomes necessary.

### ADR-004: Context root `reuseloop`

**Decision:** use `reuseloop` consistently in the Maven `finalName`, Eclipse
deployment name and Eclipse context root.

**Reason:** a single predictable URL,
`http://localhost:8080/reuseloop/`, across Maven, Eclipse and standalone
Tomcat.

### ADR-005: JDBC with explicit transaction boundaries

**Decision:** use JDBC and a small DAO layer; transaction boundaries live in
services.

**Reason:** the assignment requires demonstrated database and transaction
concepts. An ORM would hide the locking behavior that the reservation feature
must prove.

### ADR-006: `PGSimpleDataSource` first, pooling later

**Decision:** build the application `DataSource` with the PostgreSQL driver's
`PGSimpleDataSource` in Milestone 1.

**Reason:** it is a standard `javax.sql.DataSource` with no extra dependency,
so DAO code depends only on `DataSource`. It is not a connection pool, which
is acceptable for the current schema-focused milestone. A pooled
implementation (for example HikariCP) can replace `DataSourceFactory` later
without changing DAO or service code.

**Revisit:** before production load. The Milestone 4 concurrency tests already
run against `PGSimpleDataSource`; the item-row lock, not the pool, provides
correctness. Pooling would only improve throughput and connection reuse.

### ADR-007: One physical item per `items` row

**Decision:** model each physical item/copy as one `items` row instead of
separate `resources` and `resource_copies` tables. `claims` are the FIFO
queue and `reservations` are active holds.

**Reason:** the assignment's critical invariant is one active reservation per
available item. Keeping the reservable unit as one row lets PostgreSQL enforce
that invariant with
`ux_reservations_one_active_per_item`, a partial unique index, which holds
even under concurrent transactions.

### ADR-008: PBKDF2-HMAC-SHA256 password hashing

**Decision:** implement PBKDF2 with the JDK's `SecretKeyFactory`, 210,000
iterations, a unique 128-bit salt and a 256-bit derived key. Store a
self-describing encoded string containing the algorithm, iteration count,
salt and hash.

**Reason:** the JDK provides the algorithm without a third-party dependency,
it is accepted for password storage, and the encoded parameters allow future
iteration increases. Unique salts prevent rainbow-table reuse; constant-time
comparison avoids timing leaks.

**Revisit:** raise iterations as hardware improves, or adopt Argon2id if a
reviewed library is permitted.

### ADR-009: Session fixation protection by session replacement

**Decision:** on successful login, invalidate any existing session and create
a new one; never copy pre-login attributes into it. Store only a
password-free `User` object and a fresh CSRF token.

**Reason:** invalidating the old identifier prevents an attacker who planted
a session id before login from reusing the authenticated session. Replacing
rather than reusing also discards any attacker-controlled attributes.

### ADR-010: Roles are never accepted from the browser

**Decision:** public registration hard-codes `Role.STUDENT` in
`AuthService`. Roles are read from `users.role` and mapped through the `Role`
enum. Staff and administrator accounts are promoted by a trusted database
operation.

**Reason:** role-based authorization must not depend on client input. This
also keeps the HTTP contract free of a privileged `role` parameter.

## 13. Milestone roadmap

| Milestone | Scope | Status |
|---|---|---|
| 0 | Build, tests, Eclipse/WTP metadata, docs, context root | Complete |
| 1 | PostgreSQL schema, seed data, connection configuration, data-source layer, integration tests | Complete |
| 2 | Registration, login/logout, password hashing, filters, roles | Complete |
| 3 | Resource publication and owner management | Complete |
| 4 | Claims, FIFO waiting list, atomic reservations, cancellation, expiration, concurrency tests | Complete |
| 5 | Pickup codes, fulfilment, exchange history | Complete |
| 6 | Admin dashboard, REST API, notifications | Not started |

Each milestone must leave a compiling, testable application with updated
documentation.

## 14. Known limitations at Milestone 5

- Eclipse 2024-09 cannot select a Java 23 facet; the project uses level 22.
- The `DataSource` is not pooled; it is suitable for development and tests,
  not production load.
- A listing is reserved as a bundle. Independently reservable copies would
  require a future `item_units` table and a per-unit reservation model.
- Pickup codes are delivered only through the web UI; there is no e-mail or SMS
  channel yet.
- Waiting-list promotion and completed exchanges are visible on the relevant
  pages but do not yet send a notification.
- The schema is applied manually with numbered SQL scripts; there is no
  migration tool yet.
- Sessions are stored in Tomcat memory; a multi-node deployment would need
  sticky sessions or a shared session store.
- No login rate limiting, account lockout, e-mail verification or password
  reset yet.
- No admin UI for changing roles; promotion is a documented SQL operation.
- Development uses plain HTTP, so the session cookie is not marked `Secure`
  and SameSite relies on the browser default or container configuration.
- No application assets (`assets/css`, `assets/js`) are present yet.
- The REST API and notifications remain for Milestone 6.

# ReUseLoop — Project TODO

Status snapshot: **Milestone 5 complete**, commit `2d9a217` pushed to
`origin/main`. Build verified with `mvn clean test package` — **178 tests, 0
failures**. Java 22 / Servlet 6.0 / Tomcat 10.1, no new runtime dependencies.

---

## Completed

### Milestone 0 — Foundation
- [x] Maven WAR build, Eclipse/WTP metadata and `/reuseloop` context root.
- [x] JUnit 5 test suite and baseline documentation.
- [x] Security headers, character encoding and error pages.

### Milestone 1 — Database foundation
- [x] PostgreSQL schema (`users`, `categories`, `items`, `claims`,
      `reservations`, `exchange_history`, `notifications`).
- [x] Constraints, partial unique indexes, FIFO and expiry indexes, timestamp
      triggers.
- [x] `DataSource` layer and environment-based configuration (no secrets in
      source).
- [x] Seed categories, verification script and PostgreSQL integration tests.

### Milestone 2 — Authentication and authorization
- [x] Registration with server-forced `STUDENT` role.
- [x] PBKDF2-HMAC-SHA256 password hashing (210,000 iterations, unique salt,
      constant-time verification).
- [x] Login/logout, session replacement on login, idle timeout.
- [x] Authentication filter, role-based authorization filter (`STAFF`/`ADMIN`).
- [x] CSRF protection and secure error handling.

### Milestone 3 — Resource management
- [x] Publish, view, edit and delete resources.
- [x] Owner, matching-department staff and admin authorization.
- [x] Search, filtering, pagination and resource details.
- [x] Validated image upload served through a private route.
- [x] Deletion blocked while active reservations, pending claims or exchange
      history exist.

### Milestone 4 — Reservations and borrowing engine
- [x] Immediate reservation or FIFO waiting-list claim.
- [x] Item-row locking (`SELECT ... FOR UPDATE`) as the serialization point.
- [x] Partial unique index as a database backstop for one active reservation
      per item.
- [x] Cancellation, expiration (48h), lazy expiry on claim attempts and a
      scheduled expiry listener.
- [x] Automatic promotion of the next eligible claimant.
- [x] Owner/staff queue view, claim rejection and concurrency tests.

### Milestone 5 — Pickup codes, fulfilment and exchange history
- [x] Random one-time pickup codes, stored only as SHA-256 hashes.
- [x] Code issue/rotation by the reservation holder, 24h lifetime capped at
      reservation expiry.
- [x] Five-attempt limit with committed incorrect-attempt counters.
- [x] Manager-only verification (`POST /exchanges/fulfil`); recipients cannot
      confirm their own pickup.
- [x] Successful handover updates reservation/claim/item statuses, expires
      remaining claims and writes one immutable `exchange_history` row.
- [x] “My Exchanges” history page and pickup status in reservation/detail
      views.
- [x] Migration `database/06_pickup_fulfilment.sql`.
- [x] Unit, servlet and PostgreSQL integration tests for the new workflow.
- [x] README, database README and architecture docs updated for M5.

---

## Remaining

### Milestone 6 — Admin dashboard, REST API and notifications

#### 6.1 Notifications
- [x] Implement `Notification` model, `NotificationDao` and JDBC implementation
      (the `notifications` table already exists).
- [x] Generate notifications for key events:
  - reservation created,
  - joined waiting list,
  - promoted from waiting list,
  - claim rejected or cancelled,
  - pickup completed / exchange recorded.
- [x] Add notification list and “mark as read” actions.
- [x] Add notification service tests.

#### 6.2 Admin dashboard
- [x] Replace the placeholder `/admin/dashboard` page with an operational summary
      and user-management screen.
- [x] User administration: list/search users, change roles, suspend and
      reactivate accounts.
- [ ] Resource moderation: review/remove inappropriate listings, inspect
      reservation and exchange history.
- [x] Operational summary: counts of users, resources, active reservations and
      completed exchanges.
- [x] Enforce every action server-side and CSRF-protect mutating routes.

#### 6.3 REST API
- [x] Choose and document an API strategy: existing session cookies and a
      deliberately read-only API, so no CSRF exception is required.
- [x] Add session-authenticated, read-only JSON endpoints for resources,
      claims/reservations and exchanges.
- [x] Reuse the existing service layer; do not duplicate business rules.
- [x] Define consistent JSON error shapes and HTTP status codes.
- [x] Document endpoints and smoke-test them against deployed Tomcat.

#### 6.4 Milestone 6 wrap-up
- [ ] Update milestone status, routes, tests and known limitations in the
      documentation.
- [ ] Run `mvn clean test package` and commit/push once approved.

### Security and operations hardening
- [ ] Login rate limiting and account lockout.
- [ ] E-mail verification and password reset.
- [x] Pooled `DataSource` through HikariCP instead of one connection per operation.
- [ ] Shared session store (or sticky sessions) for multi-node deployment.
- [ ] HTTPS deployment guidance and `Secure`/`SameSite` session cookie.
- [ ] Wallet/backup strategy for PostgreSQL.
- [ ] Structured application logging and audit logging for admin actions.

### Technical debt and enhancements
- [ ] Deliver pickup codes by e-mail/SMS in addition to the web view.
- [ ] Notify promoted users automatically; today they must open or refresh
      their reservations page and may need to regenerate the code.
- [ ] Introduce a migration tool instead of manually applied numbered scripts.
- [ ] Consider independently reservable units (`item_units`) if bundle
      reservations are no longer sufficient.
- [ ] Add application CSS/JS assets instead of inline styles.
- [ ] Review pickup-code lifecycle after fulfilment (currently the hash remains
      for audit consistency; confirm this is the desired retention policy).

### Documentation housekeeping
- [ ] `docs/architecture.md` still labels the opening “Current state” sections
      as Milestone 4 and section 8 as “Implemented application-level behaviour
      (Milestone 4)”; update to Milestone 5.
- [ ] Add a short M5 API/route summary wherever future REST documentation will
      live.
- [ ] Clean up or ignore untracked root diagnostic artifacts
      (`clean_cookies.txt`, `lh.txt`, `login_headers.txt`, `login_page.html`,
      `nul.txt`, `root.html`, `ru.html`, etc.).

### Manual environment actions
- [ ] Apply `database/06_pickup_fulfilment.sql` to the local database if not
      already applied.
- [ ] Set `CATALINA_HOME` to `C:\dev\apache-tomcat-10.1`.
- [ ] Ensure `REUSELOOP_DB_URL`, `REUSELOOP_DB_USER` and
      `REUSELOOP_DB_PASSWORD` are available to Maven/Tomcat.
- [ ] Promote staff/admin accounts with the documented SQL (public registration
      only creates students).

---

## Suggested next order

1. Finish Milestone 6 notifications (data layer → event generation → UI).
2. Expand the admin dashboard on top of the notification and service layers.
3. Add the REST API, reusing services and documenting auth/error conventions.
4. Address operational hardening (rate limiting, pooled connections, HTTPS).
5. Update documentation and close out the project.

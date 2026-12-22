# ReUseLoop

Campus resource exchange and reuse platform for the Distributed Applications
module. Students and university departments will publish, discover, request,
reserve and exchange reusable resources.

> **Presenting this project?** Read
> [`docs/PROJECT_EXPLAINED.md`](docs/PROJECT_EXPLAINED.md). It explains the whole
> application in plain language, with request flows, feature walkthroughs, a
> demo script and likely teacher questions.

This repository currently contains the working MVC prototype, the PostgreSQL
schema/connection layer, Milestone 2 authentication and authorization,
Milestone 3 resource management, the Milestone 4 reservation and FIFO
waiting-list engine, and Milestone 5 pickup codes, fulfilment and exchange
history. Milestone 6 now provides in-app notifications, administrator user
controls and a session-authenticated, read-only JSON API.

## Technology stack

| Concern | Choice |
|---|---|
| Language | Java, compiled with `--release 22` using JDK 23 |
| Web APIs | Jakarta EE 10, Servlet 6.0 |
| View layer | JSP + JSTL 3.0 |
| Architecture | MVC + Service + DAO |
| Build | Maven, WAR packaging |
| Server | Apache Tomcat 10.1 |
| Database | PostgreSQL 18/19, JDBC via `DataSource` |
| IDE | Eclipse IDE for Enterprise Java and Web Developers (2024-09) |
| Tests | JUnit 5 |

Spring Boot, `javax.*` APIs and non-Tomcat servers are deliberately not used:
the assignment requires Jakarta EE with a Tomcat deployment.

## Prerequisites

- JDK 23 installed at `C:\Program Files\Java\jdk-23`
- Maven 3.9+
- Apache Tomcat **10.1** (not Tomcat 9; Tomcat 9 uses `javax.servlet`)
- PostgreSQL 18 or 19 with the `reuseloop` database and `reuseloop_app` role
- Eclipse 2024-09 or newer, with the Enterprise Java and Web Developer package

> **Important environment check:** the current machine has `CATALINA_HOME`
> pointing to `C:\tools\apache-tomcat-9.0.123`. That is the wrong server for
> this project. Use `C:\dev\apache-tomcat-10.1` explicitly, or update
> `CATALINA_HOME` before launching Tomcat from a script.

## Build and test

From `reuseloop-web`:

```powershell
mvn clean test package
```

The build produces:

```text
target/reuseloop.war
```

The tests verify:

- `HomeServlet` is mapped to `/home` and forwards to the protected view.
- Database configuration validation and password masking.
- A real PostgreSQL connection, required tables, foreign keys and critical
  indexes.
- The database rejects a second active reservation for the same item.
- PBKDF2 hashing, unique salts, verification and malformed-hash rejection.
- Registration validation, forced `STUDENT` role and duplicate e-mail
  handling.
- Login success/failure, generic error messages and suspended accounts.
- Session replacement at login, idle timeout and logout invalidation.
- CSRF token generation and validation.
- Authentication filter redirects and role-based 403 responses.
- Real registration/login against PostgreSQL, including a check that only a
  password hash is stored.
- Resource creation, editing and deletion with ownership, staff and admin
  authorization.
- Resource search, filtering and pagination against PostgreSQL.
- Deletion rejection for resources with active reservations, pending waitlist
  claims or exchange history.
- Reservation creation, FIFO waiting-list promotion, cancellation and
  expiration against PostgreSQL.
- Concurrency tests proving that simultaneous claims produce exactly one
  active reservation and that duplicate claims cannot bypass the queue.
- Pickup-code issuance, hashing, attempt limiting, regeneration and
  manager-only fulfilment, including a real PostgreSQL handover that writes one
  immutable exchange-history row.
- CSRF protection on publish, edit, delete, claim, cancel, reject, pickup-code
  and fulfilment operations.

Database integration tests are enabled only when `REUSELOOP_DB_URL` is present
in the environment. The integration tests clean up the users they create.

## Database setup

Full instructions are in [`database/README.md`](database/README.md). Summary:

1. Create the `reuseloop_app` login role and `reuseloop` database using a
   PostgreSQL administrator account. The application never uses the
   `postgres` superuser.
2. Set these environment variables at User scope or in the process that starts
   Maven/Eclipse/Tomcat:

   ```text
   REUSELOOP_DB_URL=jdbc:postgresql://localhost:5432/reuseloop
   REUSELOOP_DB_USER=reuseloop_app
   REUSELOOP_DB_PASSWORD=<local secret>
   REUSELOOP_UPLOAD_DIR=<optional directory for uploaded resource images>
   REUSELOOP_BREVO_API_KEY=<optional secret; never commit>
   REUSELOOP_BREVO_SENDER_EMAIL=<optional verified Brevo sender>
   REUSELOOP_BREVO_SENDER_NAME=ReUseLoop
   ```

3. Apply the schema and seed data. For existing installations, also apply
   migration `database/07_email_outbox.sql` after `06_pickup_fulfilment.sql`:

   ```powershell
   $env:PGPASSWORD =
       [Environment]::GetEnvironmentVariable('REUSELOOP_DB_PASSWORD', 'User')

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/01_schema.sql

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/02_seed_categories.sql

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/04_add_item_quantity_and_image.sql

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/05_borrowing_engine.sql

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/06_pickup_fulfilment.sql

       & "C:\\Program Files\\PostgreSQL\\18\\bin\\psql.exe" `
        -U reuseloop_app -h localhost -p 5432 -d reuseloop `
        -v ON_ERROR_STOP=1 -f database/07_email_outbox.sql

Remove-Item Env:PGPASSWORD
   ```

4. Optionally inspect the result with `database/03_verify.sql`.

`01_schema.sql` is transactional and intended for a new schema. Do not edit an
already-applied migration; add a new numbered migration in a later milestone.

## Authentication and roles

- Public routes: `/`, `/login`, `/register` and `/assets/*`.
- All other routes require an active session.
- `/staff/*` requires `STAFF` or `ADMIN`; `/admin/*` requires `ADMIN`.
- Public registration always creates a `STUDENT`. The form has no role field
  and the service ignores any role parameter.
- Passwords use PBKDF2-HMAC-SHA256 with 210,000 iterations and a unique salt.
  Only the hash is stored.
- A successful login invalidates the previous session and creates a new one
  (session-fixation protection). Sessions expire after 30 minutes of
  inactivity.
- Login, registration and logout require a per-session CSRF token.
- Login failures use one generic message for wrong password, unknown e-mail
  and suspended account.
- Staff and administrator accounts are provisioned manually by a trusted
  database administrator, for example:

  ```sql
  UPDATE users
  SET role = 'department_staff'
  WHERE email = 'staff@example.edu';

  UPDATE users
  SET role = 'admin'
  WHERE email = 'admin@example.edu';
  ```

  The user must sign out and sign in again before the new role is used.

Password policy: 10–128 characters with at least one letter and one digit.

## Resource management (Milestone 3)

Authenticated students and department staff can publish, edit and remove
resources. All resource routes require an authenticated session; public
visitors are redirected to login.

| Route | Method | Access | Description |
|---|---|---|---|
| `/resources` | GET | Any authenticated user | Browse resources with keyword search, category/condition/availability filtering and pagination. |
| `/resources/detail?id=` | GET | Any authenticated user | Resource details page. |
| `/resources/publish` | GET/POST | Any authenticated user | Publish a new resource (status `available`). POST is CSRF-protected. |
| `/resources/edit?id=` | GET/POST | Owner, department staff or admin | Edit a resource. POST is CSRF-protected. |
| `/resources/delete` | POST | Owner, department staff or admin | Remove a resource. Rejected when active reservations or exchange history exist. CSRF-protected. |
| `/resources/mine` | GET | Any authenticated user | Resources owned by the current user. |
| `/staff/resources` | GET | STAFF or ADMIN | Resources in the staff member's department (all resources for admins). |
| `/images/*` | GET | Any authenticated user | Serves privately uploaded resource images. |

- New resources are created with status `available` and a quantity of one or
  more copies.
- Images are validated by magic bytes, size-limited to 5 MB, and stored under
  a server-generated UUID file name (the original file name is never used on
  disk), preventing path traversal and unsafe uploads. Set
  `REUSELOOP_UPLOAD_DIR` to control the storage directory.
- Ownership and department authorization are enforced in the service layer
  from the server-side session; browser-supplied ids or roles are never
  trusted.

## Reservations and waiting list (Milestone 4)

An available resource can be reserved immediately. When a resource already has
an active reservation, a new request joins the FIFO waiting list. When the
active reservation is cancelled or expires, the oldest eligible pending claim
is promoted automatically.

| Route | Method | Access | Description |
|---|---|---|---|
| `/resources/claim` | POST | Any authenticated user except the owner | Reserve an available resource or join its waiting list. CSRF-protected. |
| `/claims/mine` | GET | Any authenticated user | Claims and waiting-list entries for the current user. |
| `/claims/cancel` | POST | Claimant, owner, matching staff or admin | Cancel a pending claim. CSRF-protected. |
| `/claims/queue?itemId=` | GET | Owner, matching department staff or admin | FIFO waiting-list view. |
| `/claims/reject` | POST | Owner, matching staff or admin | Reject a pending claim. CSRF-protected. |
| `/reservations/mine` | GET | Any authenticated user | Active and historical reservations for the current user. |
| `/reservations/cancel` | POST | Holder, owner, matching staff or admin | Cancel an active reservation. CSRF-protected. |

Reservation guarantees:

- The service locks the item row with `SELECT ... FOR UPDATE` before reading or
  changing claims and reservations.
- The partial unique index `ux_reservations_one_active_per_item` is a second,
  database-level guard against duplicate active reservations.
- Pending claims are ordered by `(created_at, id)` using
  `ix_claims_item_fifo`.
- `ux_claims_pending_item_claimant` prevents duplicate pending claims from the
  same user.
- Reservations expire after 48 hours. A background worker runs every five
  minutes, and claim attempts also expire a due reservation lazily before
  deciding availability.
- A listing is reserved as one bundle; `quantity` is the number of identical
  units offered together, not a count of independently reservable copies.
- Resource deletion is rejected while active reservations, pending claims or
  exchange history exist.

## Pickup codes, fulfilment and exchange history (Milestone 5)

Every active reservation receives a one-time pickup code. The recipient shows
the code to the item owner, matching department staff member or an
administrator, who verifies it before handing over the item.

| Route | Method | Access | Description |
|---|---|---|---|
| `/reservations/pickup-code` | POST | Reservation holder | Issue or rotate the one-time pickup code. CSRF-protected. |
| `/exchanges/fulfil` | POST | Owner, matching department staff or admin (never the recipient) | Verify the pickup code and complete the handover. CSRF-protected. |
| `/exchanges/mine` | GET | Any authenticated user | Completed exchanges where the user is the owner or recipient. |

Pickup-code guarantees:

- Codes are generated from a 32-symbol alphabet with a `SecureRandom`, shown to
  the recipient once and stored only as a SHA-256 hash.
- A code lives for 24 hours, capped at the reservation expiry, and is cleared
  when the reservation is cancelled, expires or is fulfilled.
- Rotating the code invalidates the previous one immediately.
- Verification is constant-time and limited to five incorrect attempts per
  code; wrong attempts are committed so they cannot be reset by retrying.
- The recipient cannot confirm their own pickup; authorization is re-checked
  server-side from the session user.
- A successful handover sets the reservation to `fulfilled`, the linked claim
  to `fulfilled`, expires any remaining pending claims, marks the item
  `claimed`, and inserts exactly one immutable `exchange_history` row.

## Notifications, administration and API (Milestone 6)

- Notifications are written in the reservation transaction for new holds,
  wait-list joins and promotions, claim rejection and pickup completion.
  Users can mark only their own notifications as read.
- `/admin/dashboard` gives administrators live operational counts, search and
  role/status management. Mutations remain server-authorized and CSRF-protected.
- The read-only API uses the normal HttpOnly session cookie and has no mutating
  endpoints, so it introduces no CSRF exception or cross-origin access.

| Endpoint | Method | Purpose |
|---|---|---|
| `/api/resources?q=&offset=&limit=` | GET | Paginated resources |
| `/api/resources/{id}` | GET | Resource details |
| `/api/categories` | GET | Categories |
| `/api/claims` | GET | Current user's claims |
| `/api/reservations` | GET | Current user's reservations |
| `/api/exchanges` | GET | Current user's exchanges |

Errors use `{ "error": { "code", "message" } }` and standard HTTP status
codes. State-changing API routes are intentionally deferred until an explicit
non-browser CSRF/authentication policy is approved.

### Transactional email notifications (Brevo)

ReUseLoop uses the Brevo transactional email API to deliver the same important
events that appear in the in-app notification inbox, including reservation
creation, waiting-list joins/promotions, claim rejection and pickup completion.

The `ReservationService` writes the in-app notification and its
`email_outbox` row using the same PostgreSQL transaction. A separate
`EmailNotificationListener` starts a worker only when all three Brevo
environment variables are configured. The worker sends messages after commit,
leases queue rows so concurrent workers do not send the same row simultaneously,
and retries transient failures with backoff. Messages are moved to a dead-letter
state after five failed attempts. This is at-least-once delivery: a process
failure after Brevo accepts a message but before the database records success
can result in a duplicate message.

Configure these environment variables for the Tomcat process:

```text
REUSELOOP_BREVO_API_KEY=<your Brevo API key>
REUSELOOP_BREVO_SENDER_EMAIL=<sender verified in your Brevo account>
REUSELOOP_BREVO_SENDER_NAME=ReUseLoop
```

Create an API key in Brevo's account settings and configure/verify the sender
address before testing. The API key is sent server-to-server in the `api-key`
HTTP header; it is never exposed to JSP or browser JavaScript. If these
variables are absent, the email worker stays disabled and the in-app inbox
continues to work. Do not put the API key in source files or commit it to Git.

## Deploy to a standalone Tomcat 10.1

1. Build the WAR.
2. Copy `target/reuseloop.war` into `<TOMCAT_HOME>/webapps/`.
3. Start Tomcat with `bin\startup.bat` (ensure `CATALINA_HOME` points to
   Tomcat 10.1 and `JAVA_HOME` points to JDK 23).
4. Open <http://localhost:8080/reuseloop/>.

The context path is **`/reuseloop`**, matching Maven's `finalName`, the Eclipse
deployment name and the Eclipse context root.

To remove a deployment, stop Tomcat, then delete `webapps/reuseloop.war`, the
exploded `webapps/reuseloop/` directory and
`work/Catalina/localhost/reuseloop/`.

## Import into Eclipse

1. Start Eclipse with a workspace outside the project directory if possible.
2. Choose **File → Import → Maven → Existing Maven Projects**.
3. Select the `reuseloop-web` directory (the folder containing `pom.xml`) and
   finish the import.
4. Register the server runtime:
   **Window → Preferences → Server → Runtime Environments → Add**.
   Choose **Apache Tomcat v10.1**, set its installation directory to
   `C:\dev\apache-tomcat-10.1`, and select JDK 23 as the JRE.
5. Force a Maven configuration refresh:
   right-click the project → **Maven → Update Project…** (or `Alt+F5`),
   tick **Force Update of Snapshots/Releases**, then click **OK**.
6. Open **Project → Properties → Project Facets** and confirm:
   - Java: **22**
   - Dynamic Web Module: **6.0**
   - JavaScript: **1.0**

   The facet values are stored in `.settings` and should already be correct.
7. Open **Project → Properties → Targeted Runtimes** and tick
   **Apache Tomcat v10.1**.

   The workspace-specific runtime binding is intentionally not hard-coded in
   the committed `.settings` files, so the project remains importable on
   another machine. Bind the runtime locally after registering it.
8. In the **Servers** view, create a Tomcat v10.1 server, add
   `reuseloop-web`, and start it.
9. Open <http://localhost:8080/reuseloop/>.

The project uses annotation-based servlet mapping, so no `web.xml` is
required.

## Java 22 / JDK 23 compatibility note

The installed Eclipse **2024-09 (4.33)** ships JDT 3.39 and a Java facet
registry whose highest supported project level is **22**. Java 23 is not a
selectable facet in this IDE. To keep Eclipse, Maven CLI and WTP consistent,
the project compiles with `--release 22` and the Eclipse facet/JDT settings
are 22. JDK 23 remains the installed toolchain and the Tomcat runtime.

This does not affect Tomcat 10.1, which requires Java 11 or newer. When
Eclipse is upgraded to a release that supports the Java 23 facet, update all
of these together:

- `pom.xml`: `maven.compiler.release`
- `.settings/org.eclipse.jdt.core.prefs`
- `.settings/org.eclipse.wst.common.project.facet.core.xml`
- `.classpath`: JRE container execution environment

## Project structure

```text
reuseloop-web/
├── pom.xml
├── README.md
├── database/
│   ├── 00_create_database.sql
│   ├── 01_schema.sql
│   ├── 02_seed_categories.sql
│   ├── 03_verify.sql
│   └── README.md
├── docs/
│   └── architecture.md
├── src/
│   ├── main/
│   │   ├── java/com/reuseloop/
│   │   │   ├── controller/
│   │   │   │   ├── RootRedirectServlet.java
│   │   │   │   ├── HomeServlet.java
│   │   │   │   ├── LoginServlet.java
│   │   │   │   ├── RegisterServlet.java
│   │   │   │   ├── LogoutServlet.java
│   │   │   │   ├── AdminDashboardServlet.java
│   │   │   │   ├── StaffDashboardServlet.java
│   │   │   │   ├── ResourceListServlet.java
│   │   │   │   ├── ResourceDetailServlet.java
│   │   │   │   ├── ResourcePublishServlet.java
│   │   │   │   ├── ResourceEditServlet.java
│   │   │   │   ├── ResourceDeleteServlet.java
│   │   │   │   ├── ResourceMineServlet.java
│   │   │   │   ├── StaffResourceServlet.java
│   │   │   │   ├── ImageServlet.java
│   │   │   │   ├── ResourceClaimServlet.java
│   │   │   │   ├── ClaimCancelServlet.java
│   │   │   │   ├── ClaimRejectServlet.java
│   │   │   │   ├── ClaimQueueServlet.java
│   │   │   │   ├── MyClaimsServlet.java
│   │   │   │   ├── MyReservationsServlet.java
│   │   │   │   └── ReservationCancelServlet.java
│   │   │   ├── dao/
│   │   │   │   ├── UserDao.java
│   │   │   │   ├── JdbcUserDao.java
│   │   │   │   ├── ResourceDao.java
│   │   │   │   ├── JdbcResourceDao.java
│   │   │   │   ├── ResourceCriteria.java
│   │   │   │   ├── ClaimDao.java
│   │   │   │   ├── JdbcClaimDao.java
│   │   │   │   ├── ReservationDao.java
│   │   │   │   └── JdbcReservationDao.java
│   │   │   ├── listener/
│   │   │   │   └── ReservationExpiryListener.java
│   │   │   ├── filter/
│   │   │   │   ├── CharacterEncodingFilter.java
│   │   │   │   ├── AuthenticationFilter.java
│   │   │   │   └── AuthorizationFilter.java
│   │   │   ├── model/
│   │   │   │   ├── Role.java
│   │   │   │   ├── UserStatus.java
│   │   │   │   ├── User.java
│   │   │   │   ├── UserCredentials.java
│   │   │   │   ├── Category.java
│   │   │   │   ├── Resource.java
│   │   │   │   ├── ResourceInput.java
│   │   │   │   ├── Claim.java
│   │   │   │   ├── ClaimStatus.java
│   │   │   │   ├── ClaimResult.java
│   │   │   │   ├── ClaimQueue.java
│   │   │   │   ├── Reservation.java
│   │   │   │   ├── ReservationStatus.java
│   │   │   │   ├── BorrowingState.java
│   │   │   │   └── LockedItem.java
│   │   │   ├── service/
│   │   │   │   ├── AuthService.java
│   │   │   │   ├── ValidationException.java
│   │   │   │   ├── AuthenticationException.java
│   │   │   │   ├── ResourceService.java
│   │   │   │   ├── ReservationService.java
│   │   │   │   ├── ResourceNotFoundException.java
│   │   │   │   ├── AuthorizationException.java
│   │   │   │   ├── ClaimConflictException.java
│   │   │   │   ├── ClaimNotFoundException.java
│   │   │   │   ├── ReservationConflictException.java
│   │   │   │   ├── ReservationNotAllowedException.java
│   │   │   │   ├── ReservationNotFoundException.java
│   │   │   │   └── ResourceDeletionRejectedException.java
│   │   │   ├── util/
│   │   │       ├── Database.java
│   │   │       ├── DatabaseConfig.java
│   │   │       ├── DataSourceFactory.java
│   │   │       ├── JdbcTransactionRunner.java
│   │   │       ├── TransactionRunner.java
│   │   │       ├── TransactionWork.java
│   │   │       ├── PasswordHasher.java
│   │   │       ├── AuthSession.java
│   │   │       └── CsrfToken.java
│   │   └── webapp/
│   │       └── WEB-INF/
│   │           ├── web.xml
│   │           └── views/
│   │               ├── common/
│   │               │   ├── footer.jsp
│   │               │   ├── header.jsp
│   │               │   └── styles.jsp
│   │               ├── home.jsp
│   │               ├── login.jsp
│   │               ├── register.jsp
│   │               ├── error.jsp
│   │               ├── admin/dashboard.jsp
│   │               ├── claims/
│   │               │   ├── mine.jsp
│   │               │   └── queue.jsp
│   │               ├── reservations/
│   │               │   └── mine.jsp
│   │               ├── resources/
│   │               │   ├── detail.jsp
│   │               │   ├── edit.jsp
│   │               │   ├── list.jsp
│   │               │   └── publish.jsp
│   │               └── staff/
│   │                   ├── dashboard.jsp
│   │                   └── resources.jsp
│   └── test/java/com/reuseloop/
│       ├── controller/
│       ├── dao/
│       ├── filter/
│       ├── service/
│       ├── support/
│       └── util/
└── target/                     (generated, not versioned)
```

Planned packages: `controller`, `service`, `dao`, `model`, `filter`, `util`.

## Security and configuration rules

- Database credentials must never be committed. The application reads
  `REUSELOOP_DB_*` environment variables at runtime.
- The application connects with the least-privilege `reuseloop_app` role, not
  the PostgreSQL superuser.
- Passwords are stored only as PBKDF2-HMAC-SHA256 hashes with unique salts.
- Password hashes and plaintext credentials are never placed in sessions,
  views, logs or error messages.
- Roles are read from the database and never accepted from a form or query
  parameter. Public registration creates students only.
- Login rotates the session identifier; logout invalidates the session.
- CSRF tokens protect login, registration, logout and all resource, claim and
  reservation state-changing operations.
- JSP views stay under `WEB-INF/views` and are reached only through
  controllers.
- Authentication and role checks are enforced by server-side filters and must
  not be bypassable from the client.
- No commit or push is performed without explicit approval.

## Milestone status

- **Milestone 0 — foundation:** complete (build, tests, Eclipse/WTP metadata,
  documentation, context-root consistency).
- **Milestone 1 — database foundation:** complete (schema, seed data,
  `DataSource` layer, environment configuration, integration tests).
- **Milestone 2 — authentication and authorization:** complete (registration,
  login/logout, PBKDF2 hashing, sessions, roles, filters, CSRF, secure error
  pages and tests).
- **Milestone 3 — resource management:** complete (publication, owner/staff/admin
  management, search, filtering, pagination, resource details, image upload,
  tests).
- **Milestone 4 — reservations and borrowing engine:** complete (claims, FIFO
  waiting list, atomic active reservations, cancellation, expiration,
  owner/staff queue management, concurrency tests).
- **Milestone 5 — pickup codes, fulfilment and exchange history:** complete
  (hashed one-time codes, rotation, attempt limiting, manager-verified
  handover, immutable exchange audit trail, tests).
- **Milestone 6:** in progress (notifications, administrator user controls and
  a read-only API are implemented; resource moderation and API mutation policy
  remain to be completed).

## Manual actions still required

1. Set `CATALINA_HOME` to `C:\dev\apache-tomcat-10.1`.
2. Register Tomcat 10.1 with JDK 23 in Eclipse.
3. Restart Eclipse/VS Code/Tomcat if they were running before the
   `REUSELOOP_DB_*` User environment variables were configured.
4. Promote any staff or administrator account with the SQL in
   [Authentication and roles](#authentication-and-roles); public registration
   only creates students.
5. For an HTTPS deployment, enable the `Secure` attribute on the session
   cookie and enforce SameSite at the container.

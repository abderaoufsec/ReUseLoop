# ReUseLoop

Campus resource exchange and reuse platform for the Distributed Applications
module. Students and university departments will publish, discover, request,
reserve and exchange reusable resources.

This repository currently contains the working MVC prototype, the PostgreSQL
schema/connection layer and Milestone 2 authentication and authorization.
Resource management, reservations and notifications are not implemented yet.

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
- Deletion rejection for resources with active reservations or exchange
  history.
- CSRF protection on publish, edit and delete.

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
   ```

3. Apply the schema and seed data:

   ```powershell
   $env:PGPASSWORD =
       [Environment]::GetEnvironmentVariable('REUSELOOP_DB_PASSWORD', 'User')

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/01_schema.sql

   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" `
       -U reuseloop_app -h localhost -p 5432 -d reuseloop `
       -v ON_ERROR_STOP=1 -f database/02_seed_categories.sql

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
│   │   │   │   └── ImageServlet.java
│   │   │   ├── dao/
│   │   │   │   ├── UserDao.java
│   │   │   │   ├── JdbcUserDao.java
│   │   │   │   ├── ResourceDao.java
│   │   │   │   ├── JdbcResourceDao.java
│   │   │   │   └── ResourceCriteria.java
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
│   │   │   │   └── ResourceInput.java
│   │   │   ├── service/
│   │   │   │   ├── AuthService.java
│   │   │   │   ├── ValidationException.java
│   │   │   │   ├── AuthenticationException.java
│   │   │   │   ├── ResourceService.java
│   │   │   │   ├── ResourceNotFoundException.java
│   │   │   │   ├── AuthorizationException.java
│   │   │   │   └── ResourceDeletionRejectedException.java
│   │   │   ├── util/
│   │   │       ├── Database.java
│   │   │       ├── DatabaseConfig.java
│   │   │       ├── DataSourceFactory.java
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
- CSRF tokens protect login, registration, logout and future state-changing
  operations.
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
- **Milestone 4 and later:** not started. Reservations, waiting lists, REST API
  and notifications are still to come.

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

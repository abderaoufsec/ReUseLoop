# ReUseLoop — Explained Simply

This document explains the project in normal language. It is written for a
class presentation, not as API documentation.

---

## 1. What is ReUseLoop?

ReUseLoop is a small website where university students and staff can give away
or borrow reusable things: books, lab equipment, furniture, electronics, and so
on.

The problem it solves is simple: useful items sit unused in one place while
other people need to buy the same thing. ReUseLoop lets one person publish an
item, another person reserve it, and then they meet and hand it over.

There are three kinds of users:

| Role | What they can do |
|---|---|
| Student | Publish items, browse, reserve, join a waiting list, pick up items |
| Department staff | Everything a student can do, plus manage items in their department |
| Administrator | Everything, plus manage users and see dashboard counts |

---

## 2. The one-sentence explanation

> ReUseLoop is a Java web application built with Servlets and JSP, following
> the MVC pattern. A request goes through a security filter, then a servlet
> (controller), then a service that applies the business rules, then a DAO that
> talks to PostgreSQL. The result is put into a JSP page and sent back to the
> browser.

That sentence covers the whole architecture. Everything else is detail.

---

## 3. Technology, in plain words

| Technology | Why it is used |
|---|---|
| Java 22 | Main programming language |
| Jakarta Servlets 6.0 | Handle HTTP requests (the "C" in MVC) |
| JSP + JSTL | Build HTML pages (the "V" in MVC) |
| PostgreSQL | Store users, items, reservations, etc. |
| JDBC + HikariCP | Talk to the database and reuse connections |
| Maven | Build the project into a `.war` file |
| Tomcat 10.1 | Run the web application |
| JUnit 5 | Automated tests |
| Git + GitHub | Version control and backup |

No Spring Boot is used. The assignment requires Jakarta EE with Tomcat, so the
project uses plain servlets and explicit JDBC.

---

## 4. How the code is organised

The main code is under `src/main/java/com/reuseloop/`.

```text
com.reuseloop
├── controller/   Servlets. They read the request and choose the next page.
├── service/      Business rules. They decide what is allowed.
├── dao/          Database code. SQL lives here.
├── model/        Simple data objects (User, Resource, Reservation, ...).
├── filter/       Code that runs before servlets (login and role checks).
├── listener/     Background job that expires old reservations.
└── util/         Small helpers (passwords, sessions, CSRF, images, ...).
```

And the views are under `src/main/webapp/WEB-INF/views/`:

```text
views/
├── common/       Header, footer and shared CSS
├── resources/    List, detail, publish and edit pages
├── reservations/ My reservations page
├── claims/       My claims and waiting-list queue
├── exchanges/    Completed exchanges
├── notifications/
├── admin/
├── staff/
├── home.jsp
├── login.jsp
├── register.jsp
└── error.jsp
```

### The three layers

1. **Controller (servlet)** — "What did the user ask for?"
   Example: `ResourceClaimServlet` receives `POST /resources/claim`.

2. **Service** — "Is this allowed, and what is the correct result?"
   Example: `ReservationService.requestResource(...)` checks the item, locks it,
   creates a reservation or a waiting-list entry.

3. **DAO** — "How do I read or write this in PostgreSQL?"
   Example: `JdbcReservationDao` runs the SQL statements.

This separation is the main thing to explain. Each layer has one job.

---

## 5. What happens when you click something

Example: a student clicks **Reserve** on an item.

```text
Browser
  │  POST /reuseloop/resources/claim?id=7
  ▼
CharacterEncodingFilter     (sets UTF-8)
  ▼
AuthenticationFilter        (is the user logged in?)
  ▼
AuthorizationFilter         (is this an admin/staff area?)
  ▼
ResourceClaimServlet        (controller)
  │  reads id and message
  │  checks CSRF token
  ▼
ReservationService          (business rules)
  │  starts a transaction
  │  locks the item row
  │  is it free?  ── yes ──► create reservation + pickup code
  │                 no  ──► create waiting-list claim
  ▼
JdbcClaimDao / JdbcReservationDao   (SQL)
  ▼
PostgreSQL
  ▼
Servlet redirects to the item detail page
  ▼
JSP renders HTML with the result
```

The same pattern is used for every feature.

---

## 6. Database tables

| Table | What it stores |
|---|---|
| `users` | Accounts, role, status, department, password hash |
| `categories` | Item categories such as Books or Electronics |
| `items` | Published resources |
| `claims` | Requests and waiting-list entries |
| `reservations` | Active and past holds on an item |
| `exchange_history` | Permanent record of completed handovers |
| `notifications` | Messages shown in the user's inbox |

Important relationships:

- One user owns many items.
- One item has many claims and reservations over time.
- One reservation can produce one exchange-history row.
- A user has many notifications.

The database also protects itself:

- A partial unique index allows only **one active reservation per item**.
- A unique index stops the same user from having two pending claims on the same
  item.
- Foreign keys stop rows from pointing at missing users or items.

---

## 7. Feature walkthroughs

### 7.1 Register and log in

Files to open:

- `controller/RegisterServlet.java`
- `controller/LoginServlet.java`
- `service/AuthService.java`
- `util/PasswordHasher.java`
- `util/AuthSession.java`

What happens:

1. The user fills in name, e-mail and password.
2. `AuthService.register` validates the fields.
3. The password is hashed with PBKDF2 and a random salt.
4. The user is saved with the role `STUDENT`. The role is a Java constant, not a
   form field, so nobody can register as an admin.
5. On login, the password is checked against the stored hash.
6. A new session is created, and the safe `User` object is stored in it.

Why the password is safe:

- The real password is never stored.
- Each password has its own salt.
- Verification uses a constant-time comparison.
- Login always does the same amount of work, even for an unknown e-mail, so it
  is harder to discover which e-mails exist.

### 7.2 Publish a resource

Files to open:

- `controller/ResourcePublishServlet.java`
- `service/ResourceService.java`
- `dao/JdbcResourceDao.java`
- `util/ImageStore.java`

What happens:

1. The servlet checks the CSRF token.
2. It reads the form fields.
3. If an image was uploaded, `ImageStore` checks the real file type from its
   first bytes and saves it under a random UUID name.
4. `ResourceService` validates the fields and checks that the category exists.
5. `JdbcResourceDao` inserts the item with status `available`.

The original image file name is never used on disk, which prevents path
traversal and file overwriting.

### 7.3 Browse and search

Files to open:

- `controller/ResourceListServlet.java`
- `dao/JdbcResourceDao.java`
- `views/resources/list.jsp`

The servlet reads search, filter and page parameters, builds a
`ResourceCriteria` object, and asks the DAO for one page of results. The DAO
adds conditions to the SQL, but every user value is a bound parameter, so SQL
injection is not possible.

### 7.4 Reserve an item or join the waiting list

Files to open:

- `controller/ResourceClaimServlet.java`
- `service/ReservationService.java`
- `dao/JdbcReservationDao.java`
- `dao/JdbcClaimDao.java`

This is the most important part of the project.

The simple rule is:

- If the item is free, create an active reservation.
- If somebody already has it, add the user to the end of the waiting list.

The hard part is doing this safely when two people click at the same time.

The solution:

1. Start a database transaction.
2. Lock the item row with `SELECT ... FOR UPDATE`.
3. Check the current state.
4. Insert the reservation or claim.
5. Commit.

Because the row is locked, the second request waits until the first one
finishes. It then sees the new state and joins the waiting list instead of
creating a second reservation. The partial unique index is a second safety net
at database level.

When a reservation is cancelled or expires, the oldest pending claim is
promoted automatically. That is the FIFO (first in, first out) rule.

### 7.5 Pickup code and handover

Files to open:

- `controller/ReservationPickupCodeServlet.java`
- `controller/ExchangeFulfilServlet.java`
- `service/ReservationService.java`
- `util/PickupCodes.java`

What happens:

1. The reservation holder generates a short code such as `ABCD-EFGH-JK`.
2. The code is shown once and stored only as a SHA-256 hash.
3. The owner or staff member enters the code on the fulfil page.
4. The service checks the code, the expiry, and the attempt limit.
5. On success, it marks the reservation fulfilled, updates the item, expires
   remaining claims, and writes one `exchange_history` row.

The recipient cannot confirm their own pickup. The code has five attempts. A
wrong attempt is saved immediately, so refreshing the page does not reset the
counter.

### 7.6 Admin, notifications and API

Files to open:

- `controller/AdminDashboardServlet.java`
- `controller/AdminUserServlet.java`
- `service/AdminService.java`
- `service/NotificationService.java`
- `controller/ApiServlet.java`

Admins see counts, search users, and change roles or account status. They cannot
remove their own admin access, which prevents locking themselves out.

Notifications are written inside the same transaction as the event, for
example when a reservation is created or a pickup is completed.

The `/api/*` routes return JSON for the current user. They are read-only on
purpose, so the existing CSRF-protected HTML forms remain the only way to
change data.

---

## 8. Security in plain English

| Protection | How it works |
|---|---|
| Password hashing | PBKDF2-HMAC-SHA256, unique salt, 210,000 rounds |
| Session fixation | A new session is created at login |
| Session timeout | 30 minutes of inactivity |
| CSRF | A random token in the session must match the form token |
| SQL injection | All user values are bound parameters |
| Path traversal | Uploaded images get random names and are type-checked |
| Open redirect | The `next` parameter must stay inside the application |
| Role checks | Roles come from the database, never from the form |
| Ownership checks | The service compares the session user with the item owner |

The general rule: **never trust the browser**. Always re-check on the server.

---

## 9. How to run and demo

### Build

```powershell
cd reuseloop-web
mvn clean test package
```

The result is `target/reuseloop.war`.

### Database

Set these environment variables first:

```text
REUSELOOP_DB_URL=jdbc:postgresql://localhost:5432/reuseloop
REUSELOOP_DB_USER=reuseloop_app
REUSELOOP_DB_PASSWORD=your-password
```

Then run the SQL files in `database/` in order.

### Deploy

Copy `target/reuseloop.war` to `<TOMCAT_HOME>/webapps/`, start Tomcat 10.1, and
open:

```text
http://localhost:8080/reuseloop/
```

### Promote a staff or admin account

Public registration only creates students. Use SQL:

```sql
UPDATE users SET role = 'department_staff' WHERE email = 'staff@example.edu';
UPDATE users SET role = 'admin' WHERE email = 'admin@example.edu';
```

The user must sign out and sign in again.

---

## 10. A short demo script

1. Open the home page. Explain that all pages except login/register require a
   session.
2. Register a student account.
3. Log in. Point out that the session is new and the password was hashed.
4. Publish an item with an image.
5. Open a second browser or incognito window and register a second student.
6. Reserve the item as the second student. Show the pickup code.
7. As the first student (owner), open the fulfil page and enter the code.
8. Show the completed exchange in **My Exchanges**.
9. Log in as an admin and show the dashboard counts and user management.
10. Open `/api/resources` to show the read-only JSON API.

---

## 11. Questions a teacher may ask

**Why did you use MVC?**
So the page, the business rules and the database code are separate. A change in
one layer does not break the others.

**Why not Spring Boot?**
The assignment requires Jakarta EE with Tomcat. Plain servlets also make the
request flow easier to see.

**Where is the concurrency handled?**
In `ReservationService`, with a transaction and `SELECT ... FOR UPDATE` on the
item row. The unique index is a database-level backup.

**How do you stop two people reserving the same item?**
The item row lock makes the second transaction wait. When it continues, it sees
that the item is already reserved and joins the waiting list instead.

**How are passwords protected?**
They are hashed with PBKDF2 and a unique salt. The real password is never
stored or logged.

**What is CSRF and how do you stop it?**
CSRF is when another site makes the browser send a request the user did not
intend. Every changing form includes a random token from the session, and the
server rejects the request if the token is missing or wrong.

**What happens when a reservation expires?**
A background listener checks every five minutes. The claim path also checks
expiry immediately, so the system is correct even between sweeps. The next
waiting user is promoted.

**Why is the API read-only?**
To avoid creating a second way to change data without the CSRF protection used
by the HTML forms. Read-only endpoints are enough for reporting and integration.

**What would you add next?**
E-mail notifications, password reset, login rate limiting, and a real migration
tool.

---

## 12. Small glossary

| Term | Meaning |
|---|---|
| Servlet | Java class that handles an HTTP request |
| JSP | Template that produces HTML |
| DAO | Data Access Object; class that runs SQL |
| Transaction | A group of database changes that succeed or fail together |
| Row lock | A database lock that makes other requests wait |
| FIFO | First In, First Out; the oldest waiting request goes first |
| CSRF | Cross-Site Request Forgery |
| Hash | One-way transformation of a password |
| Salt | Random data added before hashing |
| WAR | Web application archive deployed to Tomcat |

---

## 13. The files to open first

If you only have five minutes before the presentation, read these:

1. `service/ReservationService.java` — the core business logic.
2. `service/AuthService.java` — registration and login.
3. `controller/ResourceClaimServlet.java` — a small, clear controller.
4. `dao/JdbcReservationDao.java` — how SQL and row locking work.
5. `filter/AuthenticationFilter.java` — how pages are protected.

Everything else follows the same pattern.

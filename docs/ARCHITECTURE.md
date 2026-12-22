# TorqueBook architecture guide

A guide for explaining TorqueBook in an interview. It describes only what exists in the code
as of 2026-11-29 (build steps 1-8, the whole MVP build order; Steps 4 to 8 are built but not
yet verified by the owner in the browser). Anything not built is marked
**(planned)**. Project status: in development, not an MVP.

Each section ends with a **Mentor note** that names the industry terms.

---

## 1. The big picture

TorqueBook is a web application for tracking preventive maintenance in a small shop. A user
opens a browser, logs in, and sees only what their role and assignment allow. There is no
JavaScript: the server builds each HTML page and sends it whole.

Today it can: log users in, enforce four roles, manage departments and work centers, list
people, list, register, edit, move and retire equipment, show the four fixed task cards, and
schedule, cancel, assign and complete maintenance tasks, show a dashboard scoped to each
role, and list the maintenance history.

```
  Browser  (plain HTML forms and links; holds only a session cookie)
     |
     |  HTTP request
     v
+----------------------------------------------------------------------+
| Spring Security filter chain     security/SecurityConfig.java        |
|   "Is this request logged in? Is the CSRF token present?"            |
+----------------------------------------------------------------------+
     |
     v
+----------------------------------------------------------------------+
| Controllers (web/)               PageController, OrgController, ...  |
|   Read the request, check the role (@PreAuthorize), call a service,  |
|   pick a template. No business rules and no SQL here.                |
+----------------------------------------------------------------------+
     |
     v
+----------------------------------------------------------------------+
| Services (org/, equipment/)      OrgService, OrgScope,               |
|                                  EquipmentService                    |
|   The rules: validation, duplicates, who may see which rows.         |
+----------------------------------------------------------------------+
     |
     v
+----------------------------------------------------------------------+
| Repositories (domain/*Repository)                                    |
|   Java interfaces. Spring Data JPA writes the SQL for them.          |
+----------------------------------------------------------------------+
     |
     v
+----------------------------------------------------------------------+
| Database (H2, in memory)                                             |
|   Tables, NOT NULL, CHECK and unique constraints, indexes.           |
+----------------------------------------------------------------------+
     ^
     |  The page is rendered by Thymeleaf templates (resources/templates)
     |  from the data the controller put in the "model".
```

How this compares to what you know:
- A **controller** is like the `main` of one URL: it receives the input and decides what runs.
- A **service** is an ordinary class holding the logic, like a class in a C++ or Java program.
- A **repository** is like a DAO (data access object), except you write only the interface.
- Spring creates one object of each of these at startup and passes them to each other through
  constructors. You never write `new OrgService(...)`.

**Mentor note.** This is a layered architecture: each layer talks only to the one below it.
The benefit is that a rule lives in exactly one place and can be tested without a browser.
The tradeoff is more files for a small feature. Spring's part is called inversion of control:
the framework constructs your objects and calls your methods, like a library calling a
callback or a virtual function you override. Passing collaborators through constructors is
dependency injection. Server-built pages are called server-side rendering.

---

## 2. One request, end to end

### 2a. Logging in

1. **Startup** (once). `TorqueBookApplication.main` starts the embedded web server. Hibernate
   creates the tables from the entity classes in `domain/`. `DemoDataSeeder.run` inserts the
   fictional business, departments, work centers, four machines and six users if the database
   is empty.
2. **The login page.** The browser asks for `/login`. `SecurityConfig.filterChain` lists
   `/login` as public, so the request reaches `PageController.login`, which returns the
   template `login.html`. The form contains a hidden CSRF token that Thymeleaf added.
3. **Submitting the form.** The browser POSTs username, password and the token to `/login`.
   None of our controllers handles this; Spring Security's own login filter does.
4. **Loading the account.** The filter calls `DbUserDetailsService.loadUserByUsername`. It
   calls `AppUserRepository.findByUsername` (one `SELECT` on `app_user`) and builds the list
   of authorities from the stored role: `ROLE_DEPARTMENT_MANAGER` plus one authority for each
   permission that `RolePermissions.forRole` returns.
5. **Checking the password.** Spring Security compares the typed password with the stored
   hash using the `PasswordEncoder` bean from `SecurityConfig.passwordEncoder` (BCrypt).
6. **The session.** On success the user's name and authorities are stored in a server-side
   session and the browser gets a new session cookie. The browser never holds the role.
   The user is redirected to `/dashboard`, served by `PageController.dashboard`.
   On failure the user is sent to `/login?error`, which shows the same message whether the
   username or the password was wrong.

### 2b. A Department Manager opens the People page

The demo manager is assigned to the department "Shop Floor".

1. The browser asks for `/org/people`, sending the session cookie.
2. **Filter chain** (`SecurityConfig.filterChain`). The session is found, so the rule
   `anyRequest().authenticated()` passes. Without a session the user would be redirected to
   `/login`.
3. **Role check.** `OrgController.people` is marked
   `@PreAuthorize("hasAnyAuthority('VIEW_ORG_WIDE', 'VIEW_DEPARTMENT', 'VIEW_WORK_CENTER')")`.
   Spring checks this before the method body runs. A manager has `VIEW_DEPARTMENT`, so it
   passes. A Technician has none of the three and would get the 403 page (`error/403.html`).
4. **Who is asking.** `OrgController.current` reloads the `AppUser` from the database with
   `AppUserRepository.findByUsername`. The department comes from this stored row, not from the
   request.
5. **Scope.** The controller calls `OrgScope.usersVisibleTo(me, q, page)`.
   - `SearchText.containsPattern(q)` turns the search box text into a safe pattern.
   - `Paging.page(page, ...)` builds a request for one page of 25 rows.
   - The manager is not org-wide but has `VIEW_DEPARTMENT` and a department, so `OrgScope`
     calls `AppUserRepository.searchInDepartment(business, department, pattern, pageable)`.
6. **The database does the work.** That repository method runs a query equivalent to:
   `SELECT ... FROM app_user WHERE business_id = ? AND department_id = ? AND (lower(display_name)
   LIKE ? OR lower(username) LIKE ?) ORDER BY username LIMIT 25`, plus a `COUNT` for the page
   numbers. Only the manager's department, and only 25 rows, ever leave the database.
7. **Rendering.** The controller puts the `Page` and the cleaned search text in the model and
   returns `org-people`. Thymeleaf fills `org-people.html`, using the search box and the
   Previous/Next links from `fragments.html`, and sends HTML back.

**Mentor note.** Two different questions are answered in two different places.
Authentication ("who are you?") happens once, at login. Authorization ("may you do this?")
happens on every request, in two halves: the role half in `@PreAuthorize`, and the scope half
in the query that `OrgScope` chooses. Because the role and department come from the stored
account on the server, changing a value in the browser cannot widen access. Terms:
authentication, authorization, session, CSRF (cross-site request forgery), role-based access
control (RBAC), and data scoping or row-level access.

---

## 3. Packages and files

### `com.torquebook` (top level)
| File | What it does | Why it exists |
|---|---|---|
| `TorqueBookApplication` | The `main` method; starts Spring Boot | Entry point |
| `NoDemoDataWarning` | Logs a warning when the app starts without the `dev` profile | So an empty login is not mistaken for a bug (SECURITY_REVIEW.md, B1) |
| `FirstAdminSetup` | On a real installation (never with `dev`): creates the business and the first Administrator from environment variables, only while there are no accounts | Without it nobody could log in to create accounts (step 13) |
| `DatabasePasswordCheck` | Stops the `local` and `postgres` profiles from starting without a database password | Real data must not sit behind an empty password |
| `HttpsCheck` | Stops the `https` profile from starting without a certificate file and its password, with a one-line message | A clear sentence instead of a long web-server error |
| `backup/BackupService`, `backup/BackupConfig` | Zip backups of the H2 database at start and daily, newest 14 kept; exist only when `torquebook.backup.folder` is set (the `local` profile) | Data that is kept needs backups nobody has to remember |
| `DemoDataSeeder` | Inserts fictional demo data at startup when the database is empty, only with the `dev` profile | So the prototype can be tried without a setup screen. Must be removed before deployment **(planned)** |

### `domain/` : the data
| File | What it does | Why it exists |
|---|---|---|
| `Business` | One company (`id`, `name`) | Every other table points to it, so more than one business can share the app later |
| `Department` | `id`, `business`, `name`, `nameKey` | Top level of the organization |
| `WorkCenter` | `id`, `business`, `department`, `name`, `nameKey` | A team inside a department |
| `AppUser` | `id`, `business`, `username`, `passwordHash`, `displayName`, `role`, `department`, `workCenter`, `enabled` | The stored account; the source of role and scope |
| `Role` | Enum: `ADMINISTRATOR`, `DEPARTMENT_MANAGER`, `WORK_CENTER_SUPERVISOR`, `TECHNICIAN` | The four generic roles |
| `Equipment` | `id`, `business`, `workCenter`, `name`, `nameKey`, `equipmentCode`, `codeKey`, `manufacturer`, `model`, `serialNumber`, `status` | One machine. `applyEdit` refuses to change a retired machine; `retire` is one-way |
| `EquipmentStatus` | Enum: `ACTIVE`, `OUT_OF_SERVICE`, `RETIRED` | Equipment is retired, never deleted |
| `TaskCard`, `TaskCardStep` | Card: `cardCode`, `codeKey`, `title`, `appliesTo`, `frequency`, `estimatedMinutes`, `tools`, `materials`, `safety`, `revision`, `status`, `steps`. Step: `stepNumber`, `instruction` | The reusable procedure. Four fixed cards in the MVP; `revision` must rise if the text changes |
| `MaintenanceTask` | `business`, `equipment`, `taskCard`, `dueDate`, `status`, `openSlot`, `cancelReason`, `assignedTo`, `assignedBy`, `assignedAt`, `createdBy`, `createdAt`, `version` | One scheduled job. `openSlot` is unique and filled only while OPEN, so the database allows at most one open task per machine and card |
| `MaintenanceRecord` | `business`, `maintenanceTask` (unique), `equipment`, `workCenter`, `taskCard`, `cardCode`, `cardTitle`, `cardRevision`, `equipmentCode`, `equipmentName`, `completedBy`, `completedAt`, `notes` | The record of one completed task. Written once: no setters, marked `@Immutable`. The card's code, title and revision, the machine's code and name, and the work center are kept as they were, so later changes cannot rewrite history |
| `Frequency`, `TaskCardStatus`, `TaskStatus` | Enums | `TaskStatus`: `OPEN`, `COMPLETED`, `CANCELLED`. Overdue is not stored; it is OPEN with a past due date |
| `CalcEntry`, `CalcKind` | `business`, `user`, `createdAt`, `kind` (`EXPRESSION` or `TORQUE`), `angleMode`, `expression`, `result` | One line of a person's calculator history. Immutable; the result is stored as the text that was shown. `CalcEntryRepository` has no method that reads or deletes without the user and the business |
| `Option` | A record of `id` and `name` | Dropdown choices without loading whole rows |
| `*Repository` | Interfaces with the queries | Spring Data JPA generates the implementation. `MaintenanceRecordRepository` extends the bare `Repository` interface and lists only save and read methods, so it has no delete method |

`nameKey` and `codeKey` hold the lower-case form of the name or code. The unique constraints
use them, so "Garage" and "garage" count as the same.

### `security/` : login and permissions
| File | What it does | Why it exists |
|---|---|---|
| `SecurityConfig` | Which URLs are public, how login and logout work, the BCrypt hasher, and `@EnableMethodSecurity` | The single place that configures Spring Security |
| `DbUserDetailsService` | Loads an account by username and turns its role into authorities | Tells Spring Security where accounts live |
| `Permission` | Enum with one constant per row of the permission table | Controllers check permissions, never role names |
| `RolePermissions` | A static table: role to set of permissions | The approved permission table, in one place |
| `LoginAttempts`, `LoginHandlers` | Count failed logins; lock a username for 15 minutes after 5 failures in 15 minutes | Basic login rate limiting (SECURITY_REVIEW.md, C1) |

### `org/` : organization rules
| File | What it does | Why it exists |
|---|---|---|
| `NameRules` | Trims, rejects empty and over-100 text, builds the lower-case key | One copy of the text rules for every name and code |
| `OrgService` | Creates departments and work centers | Validation and duplicate checks before saving |
| `OrgScope` | Decides which rows a user may see and picks the matching query | The scope half of authorization |
| `SearchText` | Turns search text into an escaped `LIKE` pattern | So `%` and `_` typed by a user are plain text |
| `Paging` | Page size (25) and dropdown limit (200) | The browser cannot ask for a bigger page |
| `ConstraintErrors` | Reads which database constraint an error names | To say "duplicate" only when that is true |
| `InvalidNameException`, `DuplicateNameException` | The two rule failures | Controllers turn them into messages |

### `equipment/`
| File | What it does | Why it exists |
|---|---|---|
| `EquipmentInput` | A record of the raw text typed for one machine | Carries five strings as one value |
| `EquipmentService` | `listVisibleTo`, `requireVisibleTo`, `register`, `update`, `retire` | The equipment rules. Every method takes the logged-in user and checks role and scope itself, so no controller can skip them |
| `StatusFilter` | Which statuses a list shows (current, retired, all) | Retired machines are hidden unless asked for |
| `EquipmentNotFoundException`, `WorkCenterNotAllowedException`, `EquipmentLockedException` | Out of scope (404), a work center id outside scope, a retired machine | One clear failure each |

### `tasks/`
| File | What it does | Why it exists |
|---|---|---|
| `TaskCardService` | `listFor`, `requireFor`, `create` | Cards are readable by every user of the business; only the Administrator may create (used by the seeder) |
| `SampleTaskCards` | The text of TC-001 to TC-004 | The fixed seed content |
| `MaintenanceTaskService` | `schedule`, `cancel`, `assign`, `unassign`, `listVisibleTo`, `listAssignedTo`, `requireVisibleTo` | Role and scope are checked here; scope follows the task's machine. A task is visible in scope or to its assignee, which is how a Technician sees their work |
| `CompletionService` | `complete`, `requireCompletable`, `mayComplete`, `recordOf` | Who may record a completion, only OPEN tasks, the notes rule. Saves the record and marks the task COMPLETED in one transaction |
| `DashboardService` | `viewFor` | The four dashboard lists (overdue, upcoming, assigned to me, recently completed), each scoped in its query and capped at 10 rows |
| `OpenTasks` | Counts and cancels a machine's open tasks | Implements `equipment.OpenTaskGuard`, so the equipment rules can ask about tasks without depending on task code |
| `TaskFilter`, `TaskRuleException`, `TaskNotFoundException`, `TaskCardNotFoundException` | List filter and the failures | One clear failure each |

### `history/`
| File | What it does | Why it exists |
|---|---|---|
| `HistoryService` | `listVisibleTo` (search, From/To dates, paging), `requireVisibleTo`, `canSee` | Read-only. Scope follows the work center stored on the record; a Technician sees only their own work |
| `HistoryNotFoundException`, `HistoryFilterException` | A record out of scope (404); a date that cannot be used (message) | One clear failure each |

`TimeConfig` (top level) provides one `Clock`, so "today" and "overdue" mean the same everywhere.
Its time zone is the single setting `torquebook.time-zone` (a zone name, or `system`).

### `calc/` : the calculators (2026-12-11)
Plain Java except for one service. Nothing here knows about HTTP or HTML.
| File | What it does |
|---|---|
| `Tokenizer`, `Token`, `Op` | Cut the typed text into tokens with one regular expression; the operators with their precedence |
| `Calculator` | `parse`: checks the order of the tokens and rearranges them into Reverse Polish Notation (shunting-yard). `evaluate`: parse and compute in one call |
| `Expression` | A parsed expression; `evaluate(mode, x)` computes it with a stack, as many times as needed |
| `CalcMath` | Each operation with its error rules. Never returns infinity or NaN. `gammaFactorial` for graphs |
| `CalcFormat` | A result as text: 12 significant digits, no rounding noise |
| `CalcException` | Every failure, thrown, with the message for the user |
| `AngleMode` | `RADIANS` or `DEGREES` |
| `TorqueCalculators`, `TorqueResult`, `TorqueUnit`, `LengthUnit`, `ForceUnit` | The four workshop calculators in `BigDecimal`; a result carries its formula, its working and its history line |
| `GraphPlotter`, `GraphPlot`, `GraphRange` | Samples a function at 601 points, chooses the y range, breaks the curve at gaps and asymptotes; the picture as plain data; the x range and its zoom neighbours |
| `CalcHistoryService` | The one Spring class: calculate then save in one transaction; list and clear a person's own history |

### `accounts/` : user accounts (step 9)
| File | What it does |
|---|---|
| `UserAccountService` | Create, change, disable, enable, reset password, change own password. Re-checks the caller's stored role; looks accounts up inside the caller's business |
| `UserImportService` | Creates up to 250 accounts from pasted lines, all or nothing, each with a random temporary password (`TemporaryPasswords`). Hashes the passwords on all cores at once |
| `PasswordRules` | Minimum 10 characters, at most 72 bytes, must not contain the username |
| `UserInput`, `UserChange`, exceptions | The form's values; the result of a change (with how many tasks were unassigned); 404 and rule errors |

### `audit/` : the audit log (step 14)
| File | What it does |
|---|---|
| `AuditLog` | `record(actor, action, detail)` is called by every service after a change. Also logins, failed logins, refusals, and the Administrator-only list |
| `domain/AuditEvent`, `AuditAction`, `AuditEventRepository` | One line of the log; the kinds of line; add and read only |
| `security/AuditingAccessDeniedHandler` | Writes a line for every 403, then answers as Spring normally does |

### `web/` : controllers
| File | Routes |
|---|---|
| `PageController` | `GET /login`, `GET /`, `GET /dashboard` |
| `OrgController` | `GET /org`, `GET /org/departments`, `GET /org/work-centers`, `GET /org/people`, `POST /org/departments`, `POST /org/work-centers` |
| `UserAdminController` | `GET /admin/users`, `GET /admin/users/new`, `POST /admin/users`, `GET /admin/users/{id}/edit`, `POST /admin/users/{id}`, `POST /admin/users/{id}/disable`, `.../enable`, `.../password` |
| `AccountController` | `GET /account/password`, `POST /account/password` (own password) |
| `AuditController` | `GET /admin/audit` (read-only) |
| `AccountStateInterceptor`, `WebConfig` | No routes. Runs before every page: ends the session of a disabled or re-roled account, and keeps a user with a temporary password on the change-password page |
| `EquipmentController` | `GET /equipment`, `GET /equipment/{id}`, `GET /equipment/new`, `POST /equipment`, `GET /equipment/{id}/edit`, `POST /equipment/{id}`, `POST /equipment/{id}/retire` |
| `TaskCardController` | `GET /task-cards`, `GET /task-cards/{id}`, `GET /task-cards/{id}/revisions/{n}`, `GET /task-cards/new`, `POST /task-cards`, `GET /task-cards/{id}/edit`, `POST /task-cards/{id}`, `POST /task-cards/{id}/retire`, `POST /task-cards/{id}/reactivate` |
| `TaskController` | `GET /tasks`, `GET /tasks/mine`, `GET /tasks/{id}`, `GET /tasks/new`, `POST /tasks`, `POST /tasks/{id}/cancel`, `GET /tasks/{id}/assign`, `POST /tasks/{id}/assign`, `POST /tasks/{id}/unassign`, `GET /tasks/{id}/complete`, `POST /tasks/{id}/complete` |
| `HistoryController` | `GET /history`, `GET /history/{id}`, `GET /equipment/{id}/history` (no POST routes: history is read-only) |
| `CalculatorController` | `GET /calculator`, `POST /calculator`, `POST /calculator/clear` (every logged-in user; each person's own history only) |
| `TorqueCalculatorController` | `GET /calculator/torque`, `POST /calculator/torque/{convert,extension,multiplier,lever}` (every logged-in user; results go to the person's own calculator history) |
| `GraphController` | `GET /calculator/graph` (every logged-in user; no POST route: a graph changes and saves nothing) |
| `NavAdvice` | No routes. Gives every page the facts the shared navigation header needs, from the logged-in user's authorities |
| `CurrentUser`, `EquipmentForm`, `AppTime` | Helpers: load the stored account; carry the form's raw text; show a stored moment in the installation's time zone |

### `resources/`
- `application.properties`: the app name, `spring.jpa.open-in-view=false`, `torquebook.time-zone`
  and the session cookie settings (HttpOnly, SameSite=Lax, 30-minute timeout).
- `application-local.properties`: the `local` profile (database in a file, password from the
  environment, automatic backups). Started by `run-local.sh`, which reads `.env`.
- `application-postgres.properties`: the `postgres` profile (PostgreSQL server; address, user
  and password from the environment). Started by `run-postgres.sh`.
- `application-https.properties`: the `https` profile, added to either of the two above.
- `db/migration/V1__baseline.sql`: the tables, as a versioned Flyway script (see 4.5).
  `V2__calculator_history.sql` adds `calc_entry`; `V3__torque_history.sql` adds its `kind`
  column. A script that has run is never edited; a change is always a new numbered script.
- `static/css/app.css`: the one stylesheet. No JavaScript anywhere.
  Layout since the redesign of 2026-12-11: a menu fixed at the left (`#app-nav`), the page in
  `<main id="main">`, and reusable classes (`.btn`, `.badge`, `.card`, `.stats`, `.actions`,
  `.pager`, `.details`). `NavAdvice` supplies `navSection`; the matching menu link gets
  `aria-current="page"`. See STUDY_GUIDE 4b.
- `templates/`: `login`, `dashboard`, `org`, `org-departments`, `org-work-centers`,
  `org-people`, `equipment-list`, `equipment-detail`, `equipment-form`, `task-card-list`,
  `task-card-detail`, `task-list`, `task-detail`, `task-form`, `task-assign`, `task-complete`,
  `history-list`, `history-detail`, `task-card-form`, `task-card-revision`, `admin-users`,
  `admin-user-form`, `account-password`, `audit-log`, `calculator`, `calculator-torque`,
  `calculator-graph`, `error/500`,
  `error/403`, `error/404`, and `fragments` (shared navigation header, search box, pager).

### Tests (`src/test`)
1,374 automated tests (2026-12-19). `PostgresSmokeTests` runs the whole workflow on a real
PostgreSQL in Docker, `HttpsProfileTests` talks to the server over real TLS, `BackupTests`
restores a backup, `MigrationTests` and `StylesheetTests` guard the scripts and the pages. `ThousandAccountsTests`
builds a business with 1,000 accounts and fails if any page sends more than 15 SQL statements.
`RealRequestRenderingTests` renders every page with no
surrounding transaction, the way a real request does (see `docs/ERRORS.md` for why). They cover login, the permission table, the name rules in
code, the same rules straight against the database, indexes, scope per role, paging, search,
the web forms, and equipment. `RepositoryBoundsTests` fails the build if a repository list
method has no page limit. The calculators have 441 of the tests: the engine and the torque
math are tested as plain Java (no application start, so hundreds of cases run in under a
second), and each page is tested through the web layer down to the database.

**Mentor note.** The packages follow responsibilities: data (`domain`), access control
(`security`), rules (`org`, `equipment`), HTTP (`web`). A class has one reason to change,
which is the single-responsibility principle. Entities are plain Java classes mapped to tables
by annotations; that mapping is object-relational mapping (ORM), done here by Hibernate
through the JPA standard. The tradeoff of ORM is convenience against control: you write less
SQL but must understand what it generates.

---

## 4. Design decisions and tradeoffs

### 4.1 Permissions are decided on the server
- **What.** The role is read from `app_user` at login. Every protected route has
  `@PreAuthorize` with a permission name. Hiding a form in a page is cosmetic only.
- **Why.** Anything the browser sends can be forged. The server is the only trusted place.
- **Tradeoff.** Authorities are computed at login, so a role change takes effect at the next
  login. Refreshing them live is **(planned)**. Permission names in `@PreAuthorize` are
  strings, so a typo is caught by tests, not the compiler.
- **Mentor note.** "Never trust the client." Controllers ask for a permission
  (`MANAGE_USERS`), not a role, so changing who may do something means editing one table.
  Terms: RBAC, least privilege, defense in depth.

### 4.2 Scope lives in the database query
- **What.** `OrgScope` picks one query per scope level: whole business, one department, or
  one work center. The `WHERE` clause does the filtering.
- **Why.** The first version loaded every row for the business and filtered in Java. That is
  a linear scan plus building every object. With an index the database finds 25 rows the way
  binary search finds an element in a sorted array.
- **Tradeoff.** More repository methods, and scope logic is split between `OrgScope` (which
  query) and the repository (the query text). Tests check both together.
- **Mentor note.** A user with no assignment sees nothing, never everything: deny by default.
  Every query also filters by `business_id`, which is what makes multi-tenancy safe. Terms:
  predicate pushdown, multi-tenancy, IDOR (insecure direct object reference), which is what
  happens when a server trusts an ID from the browser without checking scope.

### 4.3 Validation in the code and in the database
- **What.** `NameRules` and the services reject bad text with a clear message. The tables
  also have NOT NULL, length limits, CHECK constraints (trimmed and non-empty) and unique
  constraints. Tests write straight to the database to prove it refuses bad data by itself.
- **Why.** The service gives friendly messages. The database is the last line of defense if
  any code path skips the service.
- **Tradeoff.** The rules exist twice and must stay in sync.
- **Mentor note.** The duplicate check in a service is check-then-insert: two requests at the
  same moment can both pass it. The unique constraint is what actually guarantees uniqueness,
  like a mutex guarantees what an `if` cannot. Terms: data integrity constraints, race
  condition, time-of-check to time-of-use (TOCTOU).

### 4.4 Retire instead of delete
- **What.** `Equipment` has a status and no delete path. Retiring is Administrator-only and
  final: `EquipmentService.retire` sets the status, and `Equipment.applyEdit` refuses any
  later change. Retiring also cancels the machine's open tasks in the same transaction, so
  both happen or neither does.
- **Why.** Maintenance history must keep pointing at the machine it was done on. A `DELETE`
  would orphan or cascade-delete that history.
- **Tradeoff.** Old rows stay forever and every list must remember to hide retired rows.
- **Mentor note.** Terms: soft delete, referential integrity, audit trail.

### 4.5 Two databases, one set of versioned scripts (changed 2026-12-11)
- **What.** H2 (inside the application) for the demo, the tests and the single-computer
  `local` profile; PostgreSQL (a separate server) for the `postgres` profile. In every case
  the tables are created by the numbered Flyway scripts in `db/migration`, and Hibernate is
  set to `validate`: it compares tables and entity classes at startup and refuses to start
  if they differ.
- **Why.** H2 needs zero setup, which matters in 30-minute sessions, and keeps tests fast.
  PostgreSQL is built for many connections. Scripts in Git make every installation's tables
  identical and every change reviewable.
- **Tradeoff.** The SQL must be understood by both databases, and a schema change is two
  edits (entity and script). H2 indexes foreign keys automatically and PostgreSQL does not,
  so the indexes are declared explicitly. A least-privilege database user is **(planned)**.
- **Mentor note.** The repositories and entities did not change when the database did; that
  is the point of JPA. The one exception found (how enums are stored) is in
  `docs/STUDY_GUIDE.md`, decision 6. Terms: embedded database, schema migration, portability.

### 4.6 Pagination and indexes
- **What.** Every list returns 25 rows per page, sorted by a stable key, with a search box.
  Indexes exist on `business_id` and on the department and work center foreign keys.
- **Why.** The planned target is 300-1000 users per business. A page with 1000 names is
  unusable long before the server struggles.
- **Tradeoff.** A count query per page, and "contains" search (`%text%`) cannot use an
  ordinary index, so it scans the business's rows. At this size that is milliseconds.
- **Mentor note.** A composite index that starts with `business_id` also serves "all rows of
  this business", like a phone book sorted by last name finds everyone with that name. Terms:
  pagination, LIMIT/OFFSET, composite index, leftmost prefix, N+1 query problem.

### 4.7 Java 25 LTS and Spring Boot 4.1.2
- **What.** The project started on Java 24 and moved to Java 25 on 2026-11-12. Spring Boot
  4.1.2 was the current stable release when the project was generated.
- **Why.** Java 24 was a short-lived release that no longer gets fixes. Java 25 is a
  long-term-support release.
- **Tradeoff.** None found: all tests passed unchanged after the move.
- **Mentor note.** Running on a supported version is a security practice, not only a
  convenience. Terms: LTS (long-term support), dependency management.

### 4.8 Completion: one transaction, one record
- **What.** `CompletionService.complete` inserts a `maintenance_record` row and sets the task
  to COMPLETED inside one `@Transactional` method. The record table has a unique constraint
  on the task id. The record class has no setters and its repository has no delete method.
- **Why.** A record without a completed task (or the reverse) would be a lie in the history.
  A transaction is all-or-nothing: if the second write fails, the database undoes the first.
  A double click, or two people pressing the button at once, must not produce two records.
- **How the double submission is stopped.** Normally the second request reads the task, sees
  COMPLETED and gets a message. If both requests read OPEN at the same instant, the unique
  constraint refuses the second insert, and the task's `version` column (optimistic locking)
  refuses a save based on stale data. `CompletionDoubleSubmitTests` runs two real threads to
  prove exactly one record results; `CompletionAtomicityTests` makes the second write fail and
  checks the first was rolled back.
- **Tradeoff.** History can never be corrected in place. Append-only corrections are a
  recorded future requirement.
- **Mentor note.** The status check in the service is check-then-act, so by itself it is a
  race (the same TOCTOU problem as 4.3). The constraint is the real guarantee. Copying the
  card's code, title and revision into the record is deliberate denormalization: the record
  must say what was true on the day, not what the card says now. Terms: ACID, atomicity,
  idempotency, optimistic locking, immutable record, audit trail, denormalization.

### 4.9 History is a read-only view of the records
- **What.** Step 8 adds no table. `HistoryService` reads `maintenance_record` with one query per
  scope level, and `HistoryController` has only GET routes.
- **Why.** The records were made write-once in Step 7, so history is just the read side. Scope
  uses the work center saved ON the record, so moving a machine later does not move its past.
- **Tradeoff.** Copying the machine's code and name into each record repeats data that also
  lives in `equipment`. That is deliberate: history must say what was true on the day.
- **Mentor note.** Filters (search, dates) are extra `AND` conditions in the same query as the
  scope, so they can only remove rows, never add them. Terms: read model, query predicates,
  snapshot/denormalization, least privilege.

### 4.10 Security review (2026-11-29)
The full write-up, written for learning, is `SECURITY_REVIEW.md` in the project root. In short:
services now check the caller for every change (including creating departments), every lookup
filters by business in the query (and a test enforces it), demo users exist only with the `dev`
profile, logins lock after repeated failures, pages send a strict Content-Security-Policy, and
session and logout behaviour is explicit and tested against the real server.

---

### 4.11 Steps 9 to 14 (2026-12-10): the ideas worth being able to explain

- **A request-time account check (step 9).** Spring copies a user's permissions into the
  session at login. `AccountStateInterceptor` is a `HandlerInterceptor`: a hook Spring calls
  before every controller method, like a function every request must pass through first. It
  reloads the stored account and ends a session that no longer matches it.
  *Tradeoff:* one extra small query per request, in exchange for "disable" meaning "now".
- **Temporary passwords.** A flag on the account (`must_change_password`). While it is set the
  same interceptor sends every page to the change-password form.
- **Recurrence (step 11).** `Frequency` is an enum whose constants each carry a
  `java.time.Period`; `nextAfter(day)` adds it. The next task is created inside the completion
  transaction, so "completed, but no next task" cannot happen.
  *Tradeoff:* due dates drift with the real completion day instead of staying on a fixed
  calendar grid. For a shop that is usually what is wanted (the interval between services).
- **Revisions without losing the past (step 12).** A card row always holds the current text.
  Before a change, the old text is copied to `task_card_revision` (write once, like a
  `const` snapshot). A completion record stores the revision number it was done under, so
  record + revision table = the exact instructions that were followed.
  *Alternative considered:* one row per revision with a "current" flag. Rejected because every
  existing query and foreign key points at "the card", and would then need "the current
  revision of the card".
- **Optimistic locking.** `TaskCard` has a `@Version` column: Hibernate adds
  `where version = ?` to the UPDATE and raises it. If someone else saved first, zero rows
  match and the second save is refused instead of silently overwriting the first.
- **Profiles (step 13).** A Spring profile is a named set of configuration: `dev` (demo data,
  memory), `local` (your data, a file). `application-local.properties` is read only when that
  profile is active. Secrets come from environment variables: `${TORQUEBOOK_DB_PASSWORD:}`.
- **The audit log joins the caller's transaction (step 14).** `@Transactional` by default
  means "use the transaction that is already open". So the change and its log line commit or
  roll back together (`AuditRollbackTests` proves it).
  *Tradeoff:* a failed attempt leaves no line. Refusals (403) are therefore logged separately,
  outside any transaction, by `AuditingAccessDeniedHandler`.

### 4.12 Why 1,000 accounts did not need a rewrite (2026-12-10)

"Does it scale?" is answered by measuring, not by guessing. The test builds a big business
and counts SQL statements per page (Hibernate keeps statistics). The number to watch is not
the time but the **count**: a page that sends 5 statements for 25 rows sends 5 statements for
25,000 rows too, because of three earlier decisions:
- every list is a `Page` of 25, so the database returns 25 rows, never the whole table (4.6);
- scope and search are in the `WHERE` clause, so the database (with its indexes) does the
  filtering, not a Java loop (4.2);
- related rows are fetched in the same query (`@EntityGraph`, a SQL join) instead of one
  extra query per row, the "N+1 problem".

What is slow on purpose is BCrypt: about a twentieth of a second of processor time per
password check, so that stolen hashes are expensive to guess. That makes login the most
expensive request, and it is why the bulk import hashes its 250 passwords in parallel
(`parallelStream`: the list is split over a pool of worker threads, one per core).
*Tradeoff:* a burst of hundreds of simultaneous logins queues for the processor; pages that
are already logged in stay fast.

*Honest limit:* this was measured on H2 and one server. H2 is an embedded database (it runs
inside the app's own process); PostgreSQL is a separate server built for many connections,
and is the planned step before real use at this size (4.5).

### 4.13 The decisions of 2026-12-11
Session invalidation on a password change, rename and reschedule, the stylesheet, Flyway,
PostgreSQL, HTTPS and backups are explained one by one, with alternatives and tradeoffs, in
`docs/STUDY_GUIDE.md`.

### 4.14 The calculators (2026-12-11)
A feature outside the MVP list, brought over from the owner's Python class project. The ideas
worth being able to explain, each with alternatives and tradeoffs in `docs/STUDY_GUIDE.md`
sections 14 to 18:
- **A pure engine behind thin pages.** Tokenizer, shunting-yard and stack evaluator are
  plain Java; three controllers and one service connect them to pages and a table.
- **Errors are exceptions**, and every intermediate result is checked for infinity and NaN,
  so a bad value never reaches the next operation or the history.
- **`double` for the scratch calculator, `BigDecimal` for torque**, with one explicit
  rounding step and the formula shown next to every torque result.
- **History scoped by user and business in every query**; the user comes from the login.
- **Stateless pages**: the angle mode and the graph's range travel in the request. Zoom is a
  link, and the server samples the function again for each picture.
- **No JavaScript**: the graph is SVG written by the server.

## 5. What is not built yet (so you are not caught out)

- Everything from step 4 on is built and tested, and Claude clicked through it on the real
  server and in a browser, but it is not yet verified by the owner in the browser.
- Departments and work centers cannot be retired. A completion record cannot be corrected.
- A Technician sees only the tasks assigned to them and the equipment with an open task
  assigned to them.
- Calculators: the history has no size limit and no export; the angle mode is not remembered
  between visits; implied multiplication (`2x`) and a plain leading minus (`-x`) are not
  accepted (write `2*x` and `(-)x`); the extension formula covers only an extension in line
  with the wrench; a graph draws one function, with an automatic y range. The torque formulas
  are tested against the mathematics, not against any particular tool.
- There is no export to a file, no e-mail (so no self-service password reset), no reports.
- Inspections, spot checks, analytics and Divisions are Post-MVP.
- For a server on the internet **(planned)**: a certificate from a real authority and a
  redirect from HTTP to HTTPS, per-address login limits, a least-privilege database user,
  audit log retention, backups copied off the machine.
- Dropdown lists stop at 200 entries (fine for 1,000 accounts in 50 work centers; a much
  larger business needs a search box there).
- Known limits today: the login lockout counts are kept in memory (lost on restart); the H2
  database file and the backups are not encrypted; usernames are unique across all
  businesses. (The H2-only database tests got a PostgreSQL twin on 2026-12-11:
  `PostgresDatabaseRulesTests`.)

The full lists are in `REQUIREMENTS.md` ("Security requirements" and "Planned: scale and
deployment").

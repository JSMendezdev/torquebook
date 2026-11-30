# TorqueBook security review (2026-11-29)

A self-review of my own project, done by Claude while I (Joel) was in finals. Claude reviewed
AND fixed, one small commit per fix, so every change can be read or reverted on its own.
This file is written to be studied later: each finding says what it is in plain words, why it
matters in THIS app, how bad it is, where it is, and what was changed.

**Status of this file:** findings recorded first (before any fix); each "What changed" part is
filled in as the fix is committed.

## How to read the severities
| Severity | Meaning here |
|---|---|
| High | Someone could read or change data they must not, or log in as someone else, with little effort |
| Medium | A real weakness, but it needs an extra condition (a stolen session, a known username, a role change) |
| Low | Defense in depth: today's code is safe, but one future mistake would make it unsafe |
| Info | Checked and found fine; written down so you know it was checked |

Two words used a lot below:
- **Role check** ("may a Technician do this at all?") versus **scope/ownership check** ("is this
  record inside the part of the business this person may touch?"). Both are needed.
- **Tenant isolation**: a "tenant" is one business. No user may ever see or touch another
  business's rows. In TorqueBook every table has `business_id` for this.

## Summary
| ID | Area | Finding | Severity | Status |
|---|---|---|---|---|
| A1 | Access control | Creating departments and work centers is checked only on the controller, not in the service, so a user whose role is lowered keeps that power until they log out | Medium | Fixed |
| A2 | Access control / tenant isolation | Three lookups fetch a row by id alone and check the business afterwards in Java, instead of in the query | Low | Fixed |
| A3 | Tenant isolation | The database itself does not forbid a row that mixes two businesses (for example a task of business 1 on a machine of business 2) | Low | To review with Joel |
| A4 | Access control | Role changes and disabled accounts take effect for page-level checks only at the next login | Low | To review with Joel |
| A5 | Access control | Endpoint-by-endpoint check: role and scope on every route | Info | Verified |
| B1 | Misconfiguration | Demo users with published passwords are created in every environment, including a real deployment | High (for deployment) | Fixed (dev profile only); removal still a deployment blocker |
| B2 | Misconfiguration | The H2 database console library is still a dependency | Low | Fixed |
| B3 | Misconfiguration | CSRF protection | Info | Verified enabled |
| B4 | Misconfiguration | Secrets in `application.properties` | Info | None found |
| B5 | Misconfiguration | No Content-Security-Policy; other error pages fall back to the framework's page | Low | Fixed |
| B6 | Misconfiguration | Session cookie settings are left to defaults; Secure flag needs HTTPS | Low | Fixed (Secure flag waits for HTTPS) |
| C1 | Authentication | No limit on login attempts, so passwords can be guessed at full speed | Medium | Fixed (basic, per username) |
| C2 | Authentication | Password storage | Info | Verified (BCrypt) |
| C3 | Authentication | Logout and session fixation | Low | Fixed and tested |
| C4 | Authentication | Login error message reveals whether a username exists | Info | Verified (it does not) |
| D1 | Injection | SQL built from user input | Info | None found |
| E1 | XSS | Unescaped output of user data in templates | Info | None found |

---

## 1. Broken access control

### A1. Department and work-center creation are checked only on the controller (Medium)
**Where:** `src/main/java/com/torquebook/org/OrgService.java:25` (`createDepartment`) and `:39`
(`createWorkCenter`); called from `web/OrgController.java:92` and `:105`.

**Plain explanation.** Every other service in the app (`EquipmentService`,
`MaintenanceTaskService`, `CompletionService`, `TaskCardService`) takes the logged-in user and
checks their role itself, reading the role fresh from the database. `OrgService` is the
exception: it takes only a `Business`, and the only role check is the `@PreAuthorize`
annotation on the controller.

**Why it is exploitable here.** `@PreAuthorize` reads the permissions that were copied into the
session at login (see `DbUserDetailsService`). If an Administrator is demoted to Technician
while logged in, their session still says "CREATE_DEPARTMENT", and because the service does not
check again, they can keep creating departments and work centers until they log out. The other
features are safe in that situation because their services re-check the stored role.

**What changed** (commit "fix(security): check the caller inside OrgService"):
- `OrgService` has two new methods that take the logged-in user:
  `createDepartment(AppUser caller, name)` and `createWorkCenter(AppUser caller, departmentId, name)`.
  They check the caller's STORED role, and for a work center they load the department with
  `findByIdAndBusiness` (so another business's department cannot even be loaded) and check it is
  in the caller's scope.
- `OrgController` now calls only these. The department lookup moved from the controller into the
  service, next to the other rules.
- The old methods that take a `Business` stay, for the demo seeder and tests only; their comment
  says so.
- Tests: `org/OrgCreationAccessTests` reproduces the attack (a session made as Administrator,
  then the role lowered in the database: both POSTs now get 403 and nothing is created), plus
  role checks per role, another business's department, unknown and missing ids.

### A2. Lookups by id alone, checked afterwards (Low)
**Where:**
- `tasks/MaintenanceTaskService.java:175`: `users.findById(userId)` (the person picked in the assign form)
- `web/OrgController.java:112`: `departments.findById(departmentId)` (the department picked in the work-center form)
- `equipment/EquipmentService.java:212`: `workCenters.findById(workCenterId)` (the work center picked in the equipment form)

**Plain explanation.** These ids come from the browser. Each lookup fetches the row by id alone
and THEN checks in Java that it belongs to the caller's business and scope
(`OrgScope.canAccess...`). The check is correct, so this is not exploitable today.

**Why it still matters.** The rule you asked for is "enforce business_id on every query". With
`findById`, the protection lives in a separate `if` that a future change could drop or reorder.
If the query itself says `where id = ? and business_id = ?`, a row from another business can
never even be loaded. This is defense in depth.

**What changed** (commits "fix(security): check the caller inside OrgService" and
"fix(security): look rows up within the caller's business"):
- New repository methods `findByIdAndBusiness` on `AppUserRepository`, `WorkCenterRepository`
  and `DepartmentRepository` (the last one was added with A1).
- All three lookups now use them. The existing scope checks stay as well: the business is now
  checked twice, once in SQL and once in Java.
- A guard test, `TenantQueryGuardTests`, reads every file in `src/main/java` and fails the build
  if application code calls a lookup that ignores the business (`findById`, `findAll`,
  `getReferenceById`, ...). This turns "always filter by business" from a habit into a rule the
  build enforces. Existing tests for another business's person and work center (404 / refused)
  still pass.

### A3. The database does not stop a row from mixing businesses (Low, to review)
**Where:** the entity classes in `domain/` (for example `MaintenanceTask`, `MaintenanceRecord`).

**Plain explanation.** Each table has its own `business_id`, and the services always build rows
from objects of the same business (for example a task copies its business from its machine).
But the database has no rule saying "a task's business must equal its machine's business". If
some future code (or a hand-written SQL fix) got it wrong, the database would accept it.

**Why it is not exploitable today.** No code path lets a user choose a business: it always comes
from the stored account, and every id from the browser is checked against that business.

**What changed:** nothing. The fix (composite foreign keys such as
`(equipment_id, business_id) -> equipment(id, business_id)`) changes many tables. It belongs with
the planned move to PostgreSQL and migration scripts. See "TO REVIEW WITH JOEL LATER".

### A4. Role changes and disabled accounts wait for the next login (Low, to review)
**Where:** `security/DbUserDetailsService.java` (permissions are copied into the session at login).

**Plain explanation.** The `@PreAuthorize` checks on controllers use the session copy. The
services use the stored account, so data rules are always current (and after A1 is fixed, that
includes creating departments). But a disabled user who is already logged in keeps their session
until it times out or they log out.

**Why it is low today.** There is no screen to change a role or disable a user yet; it can only
be done directly in the database.

**What changed:** nothing; see "TO REVIEW WITH JOEL LATER" (do this when user management is built).

### A5. Endpoint-by-endpoint check (Info, verified)
Every route was checked for (1) a role check and (2) an ownership/scope check on every id it
receives. "Scope" below means "own business AND the caller's department / work center /
assignment, checked in the service, 404 if outside".

| Route | Role check | Ids from the browser and how they are checked |
|---|---|---|
| `GET /dashboard` | logged in | none; all lists scoped in the query (`DashboardService`) |
| `GET /org`, `/org/departments`, `/org/work-centers`, `/org/people` | VIEW_ORG_WIDE / DEPARTMENT / WORK_CENTER | none; scoped in the query (`OrgScope`) |
| `POST /org/departments` | CREATE_DEPARTMENT (Admin) | none (business from the account). See A1 |
| `POST /org/work-centers` | CREATE_WORK_CENTER (Admin) | `departmentId`: own business and scope. See A1, A2 |
| `GET /admin/placeholder` | MANAGE_USERS (Admin) | none |
| `GET /equipment`, `GET /equipment/{id}` | VIEW_EQUIPMENT | `id`: business + scope, Technician only via an open assigned task |
| `GET/POST /equipment/new`, `/equipment` | REGISTER_EQUIPMENT (Admin, Dept Manager) | `workCenterId`: business + scope. See A2 |
| `GET /equipment/{id}/edit`, `POST /equipment/{id}` | EDIT_EQUIPMENT (Admin, Dept Manager) | `id` and new `workCenterId`: both business + scope |
| `POST /equipment/{id}/retire` | RETIRE_EQUIPMENT (Admin) | `id`: business + scope |
| `GET /task-cards`, `/task-cards/{id}` | logged in | `id`: own business (cards are readable by the whole business) |
| `GET /tasks`, `/tasks/{id}` | logged in | `id`: business + scope, or assigned to the caller |
| `GET /tasks/mine` | VIEW_ASSIGNED | none; the caller's own id from the account |
| `GET /tasks/new`, `POST /tasks`, `POST /tasks/{id}/cancel` | SCHEDULE_MAINTENANCE | `equipmentId`, `taskCardId`, `id`: business + scope |
| `GET/POST /tasks/{id}/assign`, `POST /tasks/{id}/unassign` | ASSIGN_MAINTENANCE (Admin; Dept Manager own dept; Supervisor own work center) | task `id` and `userId`: business + scope; person must be eligible. See A2 |
| `GET/POST /tasks/{id}/complete` | RECORD_COMPLETION (Admin, Supervisor, Technician) | `id`: business + scope; Technician only if assigned to them; Dept Manager never |
| `GET /history`, `/history/{id}` | logged in | `id`: business + the record's own work center; Technician only own work |

Your intended permissions were compared with `security/RolePermissions.java`: create a
department, manage users and create task cards are Administrator only; assign is Administrator,
Supervisor (own work center) and Department Manager (own department); record completion is
Administrator, Supervisor and Technician. They match, and `RolePermissionsTests` pins the exact
table so a change fails the build.

---

## 2. Security misconfiguration

### B1. Demo users are created in every environment (High for any deployment)
**Where:** `src/main/java/com/torquebook/DemoDataSeeder.java:29` (`@Component`, runs on every start).

**Plain explanation.** On startup the seeder creates six accounts, including an Administrator,
whose passwords are written in the README. That is exactly right for a local demo, and exactly
wrong anywhere else.

**Why it is exploitable here.** If this build were ever started on a real server (or a
classmate's laptop on the campus network), anyone who has read the README could log in as
`demo.admin`.

**What changed** (commit "fix(security): create demo users only with the dev profile"):
- `DemoDataSeeder` now has `@Profile("dev")`: Spring creates it only when the `dev` profile is
  active. (A "profile" is a named switch for configuration, like a `#ifdef DEBUG` block in C++
  that you turn on at launch instead of at compile time.)
- `pom.xml` turns `dev` on for `./mvnw spring-boot:run` and for `./mvnw test`, so your local demo
  and all tests work exactly as before. Nothing was deleted.
- Started any other way, the app has no demo data, and the new `NoDemoDataWarning` writes a
  warning in the log so an empty login is not mistaken for a bug.
- Tests: `DemoDataProfileTests` starts the app with another profile and checks there is no demo
  business and no account at all; a second test checks the demo accounts exist with `dev`.
- **Still a deployment blocker:** remove the seeder (and its passwords in the source and README)
  before any real deployment. A profile is a switch, and switches can be flipped by mistake.

### B2. H2 console library still included (Low)
**Where:** `pom.xml:35` (`spring-boot-h2console`).

**Plain explanation.** The H2 console is a web page that runs any SQL you type against the
database. It is switched off unless `spring.h2.console.enabled=true` is set, and it would still
sit behind the login. But it is one setting away from giving every logged-in user, even a
Technician, full read/write access to every table of every business. Nothing in the app uses it.

**What changed** (commit "fix(security): remove the H2 console library"):
- The `spring-boot-h2console` dependency was removed from `pom.xml`. The H2 database itself
  stays (the app needs it); only the web console is gone.
- Test `security/H2ConsoleAbsentTests`: the console's Spring Boot 4 auto-configuration class is
  not on the classpath, and `/h2-console` is a 404 even for the Administrator.
- This also closes the planned deployment item "Remove the unused H2 console dependency".

### B3. CSRF protection (Info, verified enabled)
Spring Security's CSRF protection is on (it was never disabled in `SecurityConfig`). Every form
that changes data is a POST with a hidden `_csrf` token, added by Thymeleaf's `th:action`.
Existing tests send POSTs without the token and expect 403 (for example
`CompletionPageTests.postWithoutCsrfTokenIsRejected`). No change.

### B4. Secrets in `application.properties` (Info, none found)
The file holds only the app name, `spring.jpa.open-in-view=false` and the time zone. The H2
database uses Spring Boot's generated in-memory defaults. The only passwords in the code are
the fake demo passwords in `DemoDataSeeder` (covered by B1). No change.

### B5. No Content-Security-Policy; other error pages are the framework's (Low)
**Where:** `security/SecurityConfig.java` (headers), `src/main/resources/templates/error/`.

**Plain explanation.** Spring Security already sends good default headers (no framing, no MIME
sniffing, no caching of pages). A Content-Security-Policy (CSP) is an extra header telling the
browser which scripts it may run. TorqueBook uses no JavaScript at all, so the policy can be
"no scripts", which means that even if an escaping bug ever let HTML into a page, the browser
would refuse to run it. Separately, error codes other than 403, 404 and 500 (for example 400
for a malformed request) show Spring's plain "Whitelabel" page. It shows no secrets, but it does
reveal the framework and loses the header.

**What changed** (commit "fix(security): add a Content-Security-Policy and a generic error page"):
- `SecurityConfig` now sends `Content-Security-Policy: default-src 'self'; script-src 'none';
  object-src 'none'; style-src 'self' 'unsafe-inline'; img-src 'self'; base-uri 'none';
  form-action 'self'; frame-ancestors 'none'` and `Referrer-Policy: same-origin`. Spring
  Security's defaults (X-Frame-Options DENY, X-Content-Type-Options nosniff, no-cache) stay.
- New `templates/error.html`: our own page for every error code without a page of its own. It
  shows only the status number and has the normal header.
- Tests (real server, `web/ServerErrorPageTests`): the headers are present on normal pages, the
  login page and error pages; a 400 shows our page with no "Whitelabel" and no exception name.

### B6. Session cookie settings (Low)
**Where:** `src/main/resources/application.properties`.

**Plain explanation.** The session cookie is what keeps you logged in. Its safety settings were
left to defaults: HttpOnly (JavaScript cannot read it) is already on by default, but SameSite
(the browser does not send it with requests started by other websites) was not set, and the
timeout was implicit. The Secure flag (only send over HTTPS) cannot be turned on until the app
runs on HTTPS.

**What changed** (commit "fix(security): set the session cookie's safety flags"):
- `application.properties` now states `http-only=true`, `same-site=lax` and a 30-minute idle
  timeout for the session cookie. Each line has a comment saying what it does.
- `secure=true` is NOT set, because the app runs on plain HTTP locally and the browser would
  then drop the cookie (nobody could log in). It is listed under "TO REVIEW WITH JOEL LATER".
- Test `security/SessionHandlingTests` logs in against the real server and reads the
  `Set-Cookie` header: it must say HttpOnly and SameSite=Lax. (Checked that it fails without
  the SameSite line.)

---

## 3. Broken authentication

### C1. Unlimited login attempts (Medium)
**Where:** `security/SecurityConfig.java` (form login), `security/DbUserDetailsService.java`.

**Plain explanation.** Nothing slows down someone who tries password after password for one
username. BCrypt makes each guess cost about a tenth of a second, but a script can still try
hundreds of thousands of common passwords per day.

**Why it is exploitable here.** Usernames are easy to guess (`demo.admin`, or a predictable
`first.last` pattern later), so guessing a weak password is realistic.

**What changed** (commit "fix(security): lock a username after repeated failed logins"):
- New `security/LoginAttempts`: after **5** wrong passwords for one username within
  **15 minutes**, that username is locked for **15 minutes**. A successful login clears the
  count. Attempts made while locked do not extend the lock.
- New `security/LoginHandlers`: after Spring Security checks a password, these count the
  failure (or clear the count on success) and then redirect exactly as before
  (`/dashboard`, or `/login?error`).
- `DbUserDetailsService` marks a locked account as locked. Spring Security checks that BEFORE
  the password, so a locked account cannot be used to test passwords.
- The page for a locked account is the same "Incorrect username or password." page, and made-up
  usernames are counted just like real ones, so the lock does not reveal which usernames exist.
- Memory is capped (100,000 tracked names) so a flood of made-up names cannot exhaust it; active
  locks are kept when it is trimmed. Typed usernames are cleaned before they are logged, so a
  username containing a line break cannot forge extra log lines ("log injection").
- Tests: `security/LoginAttemptsTests` (timing rules, with a clock the test moves by hand) and
  `security/LoginRateLimitTests` (real logins through the filter chain: locked after five, the
  right password refused while locked, other users unaffected, unknown names behave the same).

### C2. Password storage (Info, verified)
Passwords are stored as BCrypt hashes (`SecurityConfig.passwordEncoder`, cost 10), never as
plain text; `LoginTests.passwordsAreStoredHashed` checks it. BCrypt adds a random salt per
password and is deliberately slow. No change.

### C3. Logout and session fixation (Low)
**Where:** `security/SecurityConfig.java:26`.

**Plain explanation.** Logout already used Spring's defaults (it invalidates the session), and
Spring already gives the browser a NEW session id at login ("session fixation protection":
otherwise an attacker who planted a session id before you logged in could ride your login).
Both were implicit and untested.

**What changed** (commit "fix(security): make logout explicit and test session handling"):
- `SecurityConfig` now states the logout behaviour instead of relying on defaults: end the
  session on the server, forget the login, delete the `JSESSIONID` cookie, go to
  `/login?logout`. Logout stays a POST with a CSRF token.
- Tests (real server, `security/SessionHandlingTests`): the session id changes at login and the
  pre-login id gives no access; after logout the old cookie, replayed, is refused (the session
  is gone on the server, not only in the browser); logout without the CSRF token is refused; a
  plain GET to `/logout` (which another website could trigger with an image tag) does not log
  you out.

### C4. Login error message (Info, verified)
A wrong username and a wrong password show the same text, "Incorrect username or password."
(`login.html`), so the login page cannot be used to find out which usernames exist. No change;
the C1 fix keeps this true (a locked account shows the same text).

---

## 4. Injection

### D1. SQL built from user input (Info, none found)
Every query is either a Spring Data method (`findByIdAndBusiness`) or a JPQL `@Query` with named
parameters (`:pattern`, `:business`). The only string joining in queries is of fixed text
constants inside the repository interfaces (for example `MATCHES`, `HISTORY`), never of user
input. Search text goes through `SearchText.containsPattern`, which escapes `%` and `_` and is
then passed as a bound parameter. There are no native queries in the application code (the
tests use raw SQL on purpose, to check database constraints). No change.

---

## 5. Cross-site scripting (XSS)

### E1. Unescaped output (Info, none found)
No template uses `th:utext` or the unescaped inline form `[(...)]`. All user data (names, notes,
search text) is written with `th:text` or `th:value`, which escape `<`, `>`, `&` and quotes.
Tests check this for completion notes (`CompletionPageTests.notesWithHtmlAreEscapedOnThePage`,
`HistoryPageTests.notesAreEscaped`). The CSP from B5 is a second layer. No change.

---

## DECISIONS I MADE
(filled in as the fixes are made)

## TO REVIEW WITH JOEL LATER
(filled in as the fixes are made)

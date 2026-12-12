# TorqueBook security review (2026-11-29)

A self-review of my own project, done by Claude while I (Joel) was in finals. Claude reviewed
AND fixed, one small commit per fix, so every change can be read or reverted on its own.
This file is written to be studied later: each finding says what it is in plain words, why it
matters in THIS app, how bad it is, where it is, and what was changed.

**Status:** review finished 2026-11-29. Every finding marked "Fixed" has its own commit and
tests. **704 automated tests pass** (`./mvnw test`), and the real server was checked by hand (see
"How it was verified" at the end). Nothing was left broken, and nothing was pushed anywhere.

**Order to study it in later:** read the Summary table, then A1 and C1 (the two real
weaknesses), then B1 (the deployment blocker), then the two closing sections. The commits are
listed at the end so you can read each change on its own with `git show <commit>`.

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
| A4 | Access control | Role changes and disabled accounts take effect for page-level checks only at the next login | Low | Fixed 2026-12-10 (step 9): checked on every request |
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

**What changed (2026-12-10, step 9):** `web/AccountStateInterceptor` runs before every page. It
compares the session with the stored account and ends the session (redirect to
`/login?changed`) when the account is missing, disabled or has a different role. It also keeps
a user with a temporary password on the change-password page. Cost: one small query per
request. Tests: `AccountStateTests`.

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
Judgment calls made without you. Each can be changed; tell Claude which.

1. **I fixed instead of only reporting**, as you asked, but only inside the MVP. No new
   features were added: no user management screens, no password reset, no HTTPS setup.
2. **Severity of A1 is Medium, not High.** It needs a role to be lowered while the person is
   logged in, and there is no screen to change roles yet. It would become High once user
   management exists, which is why it was fixed now.
3. **A2: kept the Java scope checks AND added the business to the query.** Checking twice is
   deliberate (defense in depth). I also added a build rule (`TenantQueryGuardTests`) that bans
   `findById`/`findAll` in application code. If you ever need one of them, the test will
   tell you, and you should use a `...AndBusiness` method instead.
4. **A3 (database-level tenant constraints) was NOT changed.** Composite foreign keys touch
   every table and are best done with migration scripts when moving to PostgreSQL.
5. **A4 (role changes and disabling take effect at next login for page checks) was NOT changed.**
   With A1 fixed, every service already uses the stored role. A per-request account check is
   better built together with user management, which does not exist yet.
6. **Demo users: switched by a profile, not deleted** (as you asked). I chose to turn `dev` on
   automatically for `./mvnw spring-boot:run` and `./mvnw test` (in `pom.xml`), so your workflow
   and the demo script did not change. The safe default is "no demo data": a jar started
   normally gets none.
7. **Login lockout numbers: 5 failures in 15 minutes lock the username for 15 minutes.** These
   are common textbook values: low enough to stop guessing, short enough that a locked-out
   real user waits only 15 minutes. Counting is per username (not per network address), kept in
   memory. Unknown usernames are counted too, and the message never changes, so the lock reveals
   nothing.
8. **The lockout can be used to annoy someone** (anyone can lock `demo.admin` for 15 minutes by
   typing 5 wrong passwords). I accepted this: it is the standard trade-off of username-based
   locking, and the lock is short. See "TO REVIEW".
9. **CSP allows inline `style="..."` attributes** (`'unsafe-inline'` for styles only), because
   three templates use them. Scripts are fully forbidden, which is what matters for XSS.
10. **Session timeout: 30 minutes idle** (made explicit; it was already Spring's default).
11. **No change where the review found nothing**: CSRF, password hashing (BCrypt), the login
    message, SQL injection, and XSS escaping were all already right. I wrote down WHY each is
    right instead of changing working code.
12. **A test that changes the database role of `demo.admin`** (`OrgCreationAccessTests`) runs
    inside a rolled-back transaction, so it cannot affect other tests.

## TO REVIEW WITH JOEL LATER
Things to understand before any real deployment, and decisions only you can make.

**Must do before a real deployment (blockers):**
1. **Remove the demo seeder and its passwords** (`DemoDataSeeder`, the README table). The `dev`
   profile keeps them off by default, but a profile can be switched on by mistake.
2. **HTTPS, then the Secure cookie flag** (`server.servlet.session.cookie.secure=true`) and HSTS.
   Without HTTPS, passwords and session cookies travel readable on the network.
3. ~~A way to create real accounts.~~ **Built 2026-12-10** (steps 9 and 13): user management in
   the pages, and the first Administrator from environment variables. Still to decide before a
   real deployment: stronger password rules (for example a list of common passwords).
4. **PostgreSQL with migration scripts**, with the database password in an environment
   variable, never in `application.properties`. Then add the database-level tenant constraints
   from A3.

**Decisions for you:**
5. **Lockout policy (C1):** are 5 tries / 15 minutes right for a shop? Should an Administrator
   be able to unlock someone early? Should there also be a limit per network address (harder
   behind a proxy)? If the app ever runs on more than one server, the counts must move to a
   shared store (the database or a cache), because memory is per server.
6. **Live role changes (A4):** done as recommended on 2026-12-10: a disabled or re-roled user
   is logged out at their next request. Say so if you would rather wait for the next login.
7. **Usernames are unique across ALL businesses** (`app_user.username` is unique). With several
   businesses, two shops could not both have `j.smith`. Decide whether usernames become unique
   per business (then login needs a business identifier) or stay global.
8. **Audit log:** built 2026-12-10 (step 14), see "Addendum" below. Open decisions: how long
   to keep lines, and whether failed logins for usernames that do not exist should be kept
   somewhere (today they are only counted for the lockout).

**To understand (good interview material):**
9. Why a role check on the controller is not enough by itself (A1): session copies go stale.
10. Why "filter by business in the query" beats "load, then check" (A2), and how
    `TenantQueryGuardTests` turns a habit into a rule the build enforces.
11. Why the lockout is checked before the password and shows the same message (C1): no oracle.
12. Why the Content-Security-Policy is a second layer and not a replacement for escaping (B5, E1).
13. Session fixation, and why a new session id at login defeats it (C3).

## Addendum 2026-12-10: steps 9 to 14 (written by Claude while building, not a second review)
What the new features add to the picture above. A fresh review of these parts is still worth
doing; this is the builder's own account.

- **User management (step 9).** Administrator only, on the controller and again in
  `UserAccountService`; every lookup is by id AND business, so another business's account is a
  404. Department and work center ids from the form are looked up inside the caller's business.
  Passwords: minimum 10 characters, never logged, never shown again, BCrypt only. Temporary
  passwords force a change. Guard rails: nobody can disable themselves or change their own role.
- **Live account state (A4).** See A4 above.
- **Task cards (step 12).** Same pattern: Administrator only in controller and service, 404
  for another business, card text escaped by Thymeleaf (`cardTextIsEscaped`). Two
  Administrators saving at once: a version column (optimistic locking) refuses the second.
- **Persistent mode (step 13).** No secret is in the repository: the database password and the
  first Administrator's temporary password come from the environment (`.env` is git-ignored,
  `.env.example` has empty values). The app refuses to start the `local` profile without a
  database password, and refuses weak first-Administrator values. There is no first-run web
  page that a stranger could reach before the owner. The H2 file itself is **not encrypted**;
  anyone who can read the `data/` folder can read the data. Disk encryption or PostgreSQL
  remains a deployment task.
- **Audit log (step 14).** Append-only by construction (no update or delete in the repository,
  entity marked immutable), Administrator only, own business only, text escaped. Lines hold a
  username, a kind and a short description: no passwords, no completion notes, no query strings.
  Known limits: an Administrator with direct database access can still alter it (true of any
  in-database log); a logged-in user could add many "permission denied" lines by requesting
  forbidden pages repeatedly (each needs a request; there is no cap yet); failed logins for
  unknown usernames are not stored.
- **Bulk import (2026-12-10).** Administrator only (controller and service); work centers and
  departments are looked up by name inside the caller's business only; all or nothing in one
  transaction; pasted text is escaped when shown back. Each account gets its own random
  temporary password from `SecureRandom`, stored only as a BCrypt hash, shown once on a page
  sent with `Cache-Control: no-store` and never placed in the session or the audit log.
  Residual risk: that one page is a list of working passwords until each person first logs
  in, so it must be handed out carefully (over HTTPS only, once the app is on a network).
  Each import costs up to 250 password hashes of processor time; only an Administrator can
  cause that.
- **Still blockers for a real deployment (as of 2026-12-10; see the 2026-12-11 addendum for
  what has since been built):** HTTPS with the Secure cookie flag, removing the demo seeder,
  PostgreSQL with migration scripts and the tenant constraints of A3, backups.

## Addendum 2026-12-11: session fix, HTTPS, PostgreSQL, backups (the builder's own account)
- **Found and fixed: a password change did not end other sessions.** Someone already logged
  in with a stolen password stayed logged in after the owner changed it, or after an
  Administrator reset it. Now the account carries a credentials version that is stamped into
  the session at login and compared on every request (`AccountStateInterceptor`); a mismatch
  ends the session. Tests: `AccountStateTests`, with real sessions.
- **B6 closed for HTTPS installations.** The `https` profile serves TLS and marks the session
  cookie Secure; Spring Security adds HSTS on HTTPS responses. Verified over a real TLS
  connection (`HttpsProfileTests`) and with `curl` against `run-local.sh`. The keystore and
  its password are outside the repository (`tls/` is git-ignored, the password is in `.env`
  and reaches `keytool` through the environment, not the command line).
  Residual: the certificate is self-signed (it encrypts but does not prove identity; users
  must accept a browser warning, which trains a bad habit); there is no redirect from HTTP
  because only the HTTPS port listens; the demo (`dev`) still runs over plain HTTP by design.
- **The stylesheet made `/css/**` public.** Only static files under `static/css` are served
  there; a test checks that nothing else became reachable without login. Inline styles were
  removed from the templates; the policy still allows them (`'unsafe-inline'` for styles
  only) and could now be tightened. Scripts remain forbidden entirely.
- **Schema by migration scripts.** The tables, constraints and indexes are now in
  `V1__baseline.sql` and identical on every installation; Hibernate no longer alters tables.
- **PostgreSQL.** The compose file publishes the port to `127.0.0.1` only and takes the
  password from `.env`. The app refuses to start the `postgres` profile without a database
  password. Residual: the application user owns its schema (no least-privilege split), and
  the tenant constraints of A3 are still not in the database.
- **Backups hold everything.** A backup zip contains every row, including password hashes.
  `backups/` is git-ignored; the files are not encrypted and sit on the same disk. The H2
  copy still needs the database password to open; the PostgreSQL dump is plain SQL.
- **Still open for a server on the internet:** a certificate from a real authority,
  per-address login limits, a dependency vulnerability scan, least-privilege database user,
  audit log retention.

## How it was verified
- `./mvnw test`: **704 tests, 0 failures** (675 before the review; 29 new security tests).
- For three new tests I first checked that they FAIL without the fix (the 500 page, the SameSite
  cookie flag, and A1's stale-session case), so they really test something.
- Real server, `./mvnw spring-boot:run`: the `dev` profile was active, and the full workflow
  (schedule, assign, complete, view history, plus denied actions) passed with curl.
- Packaged jar started normally (`java -jar`): no profile, "Demo data is OFF" warning, 0
  accounts, `demo.admin` refused; the CSP, X-Frame-Options and Referrer-Policy headers present.
- Both servers stopped afterwards; nothing listens on port 8080.

## The commits of this review (oldest first)
| Commit message | Finding |
|---|---|
| docs: record security review findings before fixing | all (the "before" state) |
| fix(security): check the caller inside OrgService (review A1) | A1 |
| fix(security): look rows up within the caller's business (review A2) | A2 |
| fix(security): create demo users only with the dev profile (review B1) | B1 |
| fix(security): remove the H2 console library (review B2) | B2 |
| fix(security): lock a username after repeated failed logins (review C1) | C1 |
| fix(security): add a Content-Security-Policy and a generic error page (review B5) | B5 |
| fix(security): set the session cookie's safety flags (review B6) | B6 |
| fix(security): make logout explicit and test session handling (review C3) | C3 |
| docs: finish the security review and update the guides | this file, README, ARCHITECTURE |

Any one fix can be undone on its own with `git revert <commit>`.


---

# Second security review (2026-12-11, after the interface redesign)

Asked for by the owner: "work as a cyber security and make sure you find any cyber security
risks". Done by Claude on the code of `main` at commit `b162341`. Unlike the first review this
one also **attacked the running application** with hand-made requests, not only read the code.

## What was done
1. **Code read** for the usual causes of trouble: SQL built from text, unescaped output,
   file and process access, secrets, weak randomness, logging of typed text.
2. **Attack by request** (the demo on a local port, four roles logged in at once):
   - every page requested as Technician, Technician of another bay, Supervisor and
     Administrator (46 addresses, including tricks such as `/css/../admin/users`,
     `//admin/users`, `/admin/users;x=1`, `/ADMIN/USERS`, `/admin/users.css`);
   - 15 forged form posts: no token, wrong token, a Technician completing, assigning and
     cancelling a task that is not theirs, creating an Administrator, resetting the
     Administrator's password; a Supervisor acting on another work center's task and machine;
     an Administrator disabling themself and changing their own role;
   - script and SQL text typed into names and search boxes;
   - malformed input (letters for numbers, huge numbers, bad dates, a 3 MB form);
   - other HTTP methods, a forged `Host` header, the session id before and after login,
     the answer and timing for a known and an unknown username.
3. **Dependencies**: all 97 runtime libraries were checked against the public OSV
   vulnerability database on 2026-12-11. **None has a known vulnerability.** (This is a
   snapshot: new ones are published every week.)
4. **Git history** searched for committed keys and passwords: none besides the documented,
   obviously fake demo passwords.

## What held (no change needed)
- **Access control.** Every forged request was refused: 403 where the role is wrong, 404 where
  the row belongs to another work center (so its existence is not even revealed). No path
  trick reached a protected page.
- **CSRF.** A post without a token, or with a wrong one, is refused.
- **Injection and XSS.** Typed script text came back escaped; SQL text in a search box was
  treated as plain text. No template uses unescaped output; no query is built from input.
- **Sessions.** New session id at login; cookie is HttpOnly and SameSite=Lax; a known and an
  unknown username get the same answer in the same time.
- **Errors.** No error page showed a stack trace, class name or SQL.
- **No leftovers.** No H2 console, no actuator, no `.env` or properties file reachable.

## Findings
| ID | Finding | Severity | Status |
|---|---|---|---|
| S1 | **Password spraying.** The lock counts per username. Trying one likely password against hundreds of usernames never reaches 5 for any of them, so it was not slowed at all | Medium | Fixed: a second limit per network address (`LoginAddressLimit`, `LoginAddressFilter`) |
| S2 | **Common passwords were accepted** if 10 characters long (`password123`, `1234567890`, `qwertyuiop`) | Low | Fixed: a list of common passwords, one repeated character and the product name are refused |
| S3 | **A page number in the hundreds of millions ended in a server error** (`/tasks?page=999999999`), on every list. Any logged-in user could trigger it. Nothing leaked, but it is an unhandled error and noise in the log | Low | Fixed: `Paging.MAX_PAGE` |
| S4 | **The change-password page allowed unlimited guesses of the current password.** Someone at an unattended, logged-in computer could try passwords there without ever meeting the login lock | Low | Fixed: wrong entries count toward the same lock |
| S5 | **Browser policy could be stricter.** The Content-Security-Policy still allowed inline styles although no page uses them; no Permissions-Policy or Cross-Origin-Opener-Policy header | Low | Fixed: `style-src 'self'`, both headers added |
| S6 | **Backups were readable by every account on the computer.** A backup holds every row, password hashes included | Low | Fixed: folder `rwx------`, file `rw-------`; `backup-postgres.sh` uses `umask 077` |
| S7 | **Redirects repeated the request's Host header.** A request with `Host: evil.example` was answered with `Location: http://evil.example/login`. Usable for phishing only together with a badly configured cache or proxy | Low | Fixed: redirects are sent as a path (`server.tomcat.use-relative-redirects=true`) |

### S1 in more detail (the one worth understanding)
- **Attack.** With 1,000 accounts, some people will have chosen a weak password. The attacker
  does not guess 1,000 passwords for one person (the lock stops that after 5). They try
  **one** password for 1,000 people. Each username sees one failure. Nothing locks.
- **Fix.** Count failures by where they come from as well. After 50 failed logins from one
  address in 15 minutes, logins from that address are refused until the window ends, before
  the username or password is looked at, with the same message as a wrong password.
- **Why a successful login does not reset it.** An attacker with one real account would
  otherwise log in between guesses and never be blocked.
- **Why the `X-Forwarded-For` header is ignored.** The sender writes it; trusting it would let
  the attacker claim a new address for every guess.
- **Limits, honestly.** (1) An attacker with many addresses (a botnet) is slowed per address
  only. (2) A whole shop behind one router shares one address: 50 honest typing mistakes in
  15 minutes would block everybody for the rest of the window. 50 is a guess; it is a setting.
  (3) Behind a reverse proxy every user has the proxy's address: raise the setting or limit
  at the proxy. (4) Counts are in memory: one server only.

## Still open (not fixed here, with the reason)
| Item | Why it is open |
|---|---|
| **Anyone can lock a known username for 15 minutes** by typing 5 wrong passwords (a nuisance attack, also on the Administrator) | It is the price of the per-username lock. The per-address limit now caps how many accounts one address can lock. A real cure needs a second factor or a CAPTCHA, which need JavaScript or another service |
| **No second factor (2FA)** for Administrators | A feature to design with the owner; the largest single improvement left |
| **A disabled or locked account is refused faster than a wrong password** (no hash is computed), so timing could tell an attacker that a username is disabled or locked | Very small; fixing it means computing a hash for nothing on each such attempt |
| **Self-signed certificate; no redirect from HTTP to HTTPS** | Needs a real domain name and a certificate authority |
| **The database user owns its tables** (no least-privilege split); **tenant rules are not in the database** (A3) | Matter once a second business shares the installation |
| **Backups are not encrypted and sit on the same disk** | Needs a key that is kept somewhere else: an operating decision |
| **Audit log grows forever** | Needs the owner's retention rule |
| **Usernames are unique across all businesses** | Decision 7 of the first review, still the owner's |

## Before charging money for it
These are not code defects, but a buyer or their insurer will ask:
1. A real HTTPS certificate on a real domain, and nothing reachable over plain HTTP.
2. Two-factor login for Administrators at least.
3. An independent penetration test. This review was done by the same assistant that wrote the
   code, which is the weakest kind of review: it shares the builder's blind spots.
4. A privacy notice and terms (names and work history of employees are personal data), and a
   stated answer to "where is the data, who can read it, how is it deleted".
5. A routine for updates: rerun the dependency check monthly and after every Spring Boot release.
6. Real multi-business separation (database-level tenant rules, per-business usernames) before
   two customers share one installation. Until then: one installation per customer.

## How it was verified
- `./mvnw clean test`: **920 tests, 0 failures, 0 errors, 0 skipped** (907 before; 13 new).
  New: `SecurityHardeningTests` (6, through the real filter chain), `LoginAddressLimitTests`
  (4), `RelativeRedirectTests` (1, real web server and a hand-written request), one each in
  `PasswordRulesTests` and `BackupTests`.
- S3 and S7 were first **seen failing** against the running application (a 500 answer; a
  `Location: http://evil.example/login` header), then seen fixed with the same requests.
- The stricter style policy was checked in a real browser: pages render as before and the
  browser console reports no blocked content.
- One existing test was edited: `PasswordRulesTests` used 72 times the letter "x" as its
  longest legal password; that is now refused as a repeated character, so it uses "xy" x 36.
- The suite runs with the per-address limit lifted (`pom.xml`), because every test request
  comes from 127.0.0.1 and many tests log in wrongly on purpose. The tests of the limit set
  their own low limit.

# TorqueBook Requirements

Status: planning. Rules: never silently replace a requirement; record changes below.

## Product
- Browser-based CMMS for small real-world businesses (auto shops, maintenance shops).
- Schedules, assigns, tracks and records preventive maintenance.
- Multi-business capable by design (business id on all data); MVP supports one business.
- Original product: no SKED name, Navy branding, or real military procedures/equipment/data.

## Hierarchy
Business > Departments > Work Centers (teams) > Users. Divisions postponed.

## Roles
Administrator, Department Manager, Work Center Supervisor, Technician.

**Administrator means own business only.** "Org-wide", "all" and "any" for an Administrator
always mean everything inside the Administrator's own business. No role, including the
Administrator, can see or change another business's data. Every query filters by
`business_id`, and an ID from another business is treated as not found.

## Core workflow
A user finds an equipment item, checks its maintenance due date, and records completed
maintenance. Starting fields (not final): equipment name/ID, maintenance task, due date,
status, completion notes. Schema not final.

## MVP build order
1 authentication, 2 role-based permissions, 3 organizational structure, 4 equipment
registration, 5 task creation, 6 task assignment, 7 completion tracking and dashboard,
8 maintenance history. Later (not MVP): inspections, spot checks, analytics.

## Permission matrix (Approved Oct 31, 2026)
Scope always applies: Dept Manager acts only in their department, Supervisor only in their
work center. Seniority does not automatically grant lower-level capabilities.
Principle for defaults: least privilege.

| Capability | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| View maintenance org-wide | Y | N | N | N |
| View maintenance in own department | Y | Y | N | N |
| View maintenance in own work center | Y | Y | Y | N |
| View assigned maintenance | Y | Y | Y | Y |
| Record completed maintenance | **Y** (TBD→Y) | **N** (TBD→N) | Y | Y |
| Assign maintenance | Y | **Y, own dept** (TBD→Y) | Y, own work center | N |
| Create a department | Y | N | N | N |
| Create or revise a task card | Y | **N** (TBD→N) | N | N |
| Trigger a quality inspection (post-MVP) | Y | **Y, own dept** (TBD→Y) | N | N |
| Record a spot check (post-MVP) | Y | **Y, own dept** (TBD→Y) | Y | N |
| Manage user accounts and roles | **Y** (TBD→Y) | N | N | N |

Rationale for TBD defaults:
- Admin records completion: allowed so mistakes can be corrected; always logged under the
  Admin's own name. Dept Manager does not: the person who did the work signs off.
- Dept Manager assigns within department: managing workload is their job.
- Task cards are safety procedures: Administrator only in MVP; easy to relax later.
- Inspections/spot checks: Dept Manager within department (post-MVP, not built now).
- User management: Administrator only.
Not in the original draft, proposed: register equipment and manage work centers = Admin
(and Dept Manager within own department for equipment).

## Requirement changes
| Date | Change | Reason |
|---|---|---|
| 2026-10-31 | Role names changed to generic names: Administrator, Department Manager, Work Center Supervisor, Technician (replacing the original Navy-inspired role names; owner to fill in the exact old names if wanted for the record) | Avoid military terminology/branding |
| 2026-10-31 | Divisions level of the hierarchy postponed (not in MVP) | Scope control; hierarchy is Business > Departments > Work Centers > Users |
| 2026-10-31 | "Task cards" renamed "maintenance task cards" (generic) | Avoid military terminology |
| 2026-11-11 | Equipment permission proposal approved with changes: "Rename / retire a department: Administrator only" added; "Edit / retire equipment" split so retiring is Administrator-only | Owner decision |
| 2026-11-11 | Equipment code added as a required field, unique per business | Owner decision after equipment research |
| 2026-11-12 | New permission SCHEDULE_MAINTENANCE approved (Administrator; Department Manager, own department; Supervisor, own work center). Not in the Oct 31 table | Owner decision: the Oct 31 table had no row for scheduling a maintenance task |
| 2026-11-12 | Cut from the MVP and moved to Post-MVP: task-card create/edit forms, the automatic next task after completion, the per-equipment history page | Owner decision to fit the December 2026 target |
| 2026-11-12 | The MVP build order step 5 "task creation" now means: four fixed seeded task cards, plus manually scheduled maintenance tasks | Owner decision |
| 2026-11-11 | Equipment names no longer need to be unique per business (this narrows Input validation rule 4 for equipment: the duplicate rule applies to the equipment code, not the name) | Owner decision: shops have identical machines in different bays |
| 2026-11-11 | New planned requirement: support 300-1000 users per business (see "Planned: scale and deployment") | Owner decision |
| 2026-11-29 | Security review (owner request): basic login lockout, demo users only with the `dev` profile, H2 console removed, Content-Security-Policy and session cookie settings. Details in SECURITY_REVIEW.md | Owner asked for a security review and fixes while in finals |
| 2026-11-29 | A completion record also stores the machine's code and name as they were on the day (as well as the card's code, title and revision) | Needed for the Step 8 test "a record still shows the original equipment code after the equipment is renamed" in the design. Without it a rename would change old history |
| 2026-12-10 | Scope widened beyond the eight MVP steps. To be built now, in this order: (9) user account management, (10) per-machine history page, (11) automatic next task after completion, (12) task-card create and revise forms, (13) a database that survives a restart plus first-administrator setup, (14) audit log. Items 10-12 reverse the 2026-11-12 cuts. Inspections, spot checks, analytics and Divisions stay Post-MVP | Owner instruction 2026-12-10: "build as much as we can possibly build", so that only testing is left at the end of December. The owner also allowed Claude to run the tests unattended |
| 2026-12-10 | The placeholder page `/admin/placeholder` is replaced by the real user management pages under `/admin/users` | It existed only to prove the 403 until user management was built |
| 2026-12-10 | A role change, a move to another work center or disabling an account now takes effect **at the person's very next request** (their session is ended), not at their next login. This replaces the recommended default "keep for the MVP" in the owner checklist | Needed once accounts can be changed in the pages (security review A4 recommended it for exactly this moment). The owner can still ask for a different behaviour |
| 2026-12-10 | New permission VIEW_AUDIT_LOG (Administrator only), not in the approved table | Step 14 needs a rule for who may read the audit log; proposed by Claude, awaiting owner approval (marked * in the README) |
| 2026-12-10 | New rules that came with steps 9-14 (proposed by Claude, listed in "Steps 9-14 build notes"): password rules, temporary passwords, usernames in lower case, automatic unassignment, due date of the automatic next task, at most 50 steps per task card | Decisions the new features could not work without; all are listed for the owner in `docs/OWNER_CHECKLIST.md` |
| 2026-12-10 | Bulk user import built (`/admin/users/import`, Administrator only): one person per line, all or nothing, at most 250 lines per paste, a random temporary password per person shown once. It was "Planned, not implemented" under "Planned: scale and deployment" | Owner request 2026-12-10: "make this software handle 1,000 accounts" |
| 2026-12-10 | The scale target of 1,000 accounts per business is now tested (see "Scale check, 2026-12-10"), on H2 and one server. PostgreSQL stays planned | Same owner request |
| 2026-12-11 | The owner gave Claude full autonomy to bring the project as close to finished as possible while he is in finals, and asked for every executive decision to be explained in a document to study. The rows dated 2026-12-11 below are those decisions; the explanations are in `docs/STUDY_GUIDE.md` | Owner instruction 2026-12-11 |
| 2026-12-11 | A password change or an Administrator's reset now ends the account's sessions in every other browser (a "credentials version" on the account, compared on every request) | Bug found in Claude's review of steps 9-14: a stolen session survived a password change |
| 2026-12-11 | Built: renaming a department or a work center (Administrator only; same name rules as creating) and changing an open task's due date (same permission as scheduling). Both were listed under Post-MVP. Retiring departments and work centers stays Post-MVP | Everyday gaps a real user meets in the first week; retiring needs the owner's rules |
| 2026-12-11 | A stylesheet (`/css/app.css`): one plain CSS file, no JavaScript, nothing loaded from other sites. `/css/**` is readable without login | The pages were unstyled HTML |
| 2026-12-11 | The database tables are created by versioned Flyway scripts (`db/migration`); Hibernate only validates. Enum columns are stored as plain text on every database | "Database schema managed by migration scripts" was required before deployment |
| 2026-12-11 | PostgreSQL is supported (the `postgres` profile, `docker-compose.yml`, `run-postgres.sh`). H2 stays for the demo, the tests and the `local` profile | "PostgreSQL instead of H2" was required before deployment |
| 2026-12-11 | Optional HTTPS (the `https` profile): TLS on port 8443, session cookie marked Secure, HSTS; self-signed certificate made by `make-certificate.sh` | "HTTPS only" was required before deployment |
| 2026-12-11 | Automatic backups for the `local` profile (at every start and daily, newest 14 kept) and `backup-postgres.sh`; the restore is tested | "Backups, with a tested restore" was required before deployment |
| 2026-12-11 | New feature outside the eight MVP steps: calculators (an expression calculator with a per-user history, four workshop torque calculators, a graph page). Brought over from the owner's Python class project, adapted to Java with no JavaScript. Built in five steps; step 1 (the expression engine, package `calc`, no page yet) is done. Rules chosen by Claude: an expression may be 200 characters; a run of letters must be exactly one known word (`sine` is rejected, not read as sin(e)); results show 12 significant digits, so `!10` shows 3628800 rather than the Python project's 3.628800e+06; tan of an angle where cos is 0 is an error | Owner request (plan approved 2026-12-11) |
| 2026-12-11 | Calculator step 2 built: the page `/calculator` (every logged-in user) and a per-person history (table `calc_entry`, Flyway script V2). Rules chosen by Claude: a person sees and clears only their own history, and nobody else can read it, not even the Administrator; only successful calculations are saved; the history has no size limit and is shown 25 per page, newest first, numbered from the oldest; radians or degrees is chosen on the form and saved with each line; no new permission and no audit-log entry | Owner request (approved 2026-12-11) |
| 2026-12-11 | Calculator step 3 built: the page `/calculator/torque` with four workshop calculators (unit conversion, extension or crowfoot correction, torque multiplier, force × lever arm). Each result shows its formula, the formula with the typed numbers, the units, and the notice that the manufacturer's specification is the authority; each is saved in the person's calculator history (Flyway script V3). Rules chosen by Claude: the conversion uses 1 ft·lb = 1.3558179483 N·m and exactly 12 in·lb per ft·lb, which round to the owner's 1.35582 and 8.8507 (the owner's two rounded figures multiplied give 12.00006, not 12); results are rounded half-up to one decimal place, two below 10; a number field takes plain digits with an optional decimal point, greater than 0, at most 6 digits before the point and 4 after; efficiency is typed in percent and may not exceed 100; a result that would show as zero is an error; the extension formula is offered only for an extension in line with the wrench | Owner request (approved 2026-12-11) |
| 2026-12-11 | Calculator step 4 built: the page `/calculator/graph` draws a function of x as an SVG picture made on the server (no JavaScript, no matplotlib or sympy). Rules chosen by Claude: the function uses the calculator's own syntax, so factorial is written in front (`!x`, not `x!`) and on a graph it is a smooth curve through the gamma function; zooming and moving are links that load the page with a new x range, and the server calculates 601 points for every picture; x may be from -999999 to 999999 and the range at least 0.0001 wide; points with no value are skipped and counted; the y range is chosen automatically and a curve running off toward infinity is cut at the frame; a syntax error shows "Syntax Error (see help for info on syntax)" followed by the specific reason; graphs are not saved in the history | Owner request (approved 2026-12-11) |
| 2026-12-12 | The login page shows a decorative wrench, picked at random by the server on each visit: a torque wrench or a crescent wrench, in silver, gold or "binary" (drawn from 0s and 1s). It turns a quarter turn when clicked or when it has the keyboard focus and Space is pressed, and stays on the page. No JavaScript (a checkbox and CSS). It has no effect on logging in and nothing about it is stored. The test that the failed-login page is identical for a known and an unknown username now leaves out the wrench block, as it already left out the CSRF token | Owner request (2026-12-11) |
| 2026-12-18 | The calculator pages, the graph and the login wrench were joined with the redesigned interface (the sidebar menu of 2026-12-11): "Calculator" is an entry in the menu and is marked when one of the three calculator pages is open; the three pages are linked by a row of tabs; an answer is shown in a highlighted box; "Clear history" is a danger button; Radians / Degrees sit side by side. No calculation, rule or address changed | Joining the two lines of work (docs/BRIEFING.md, 3.1) |
| 2026-12-18 | The decorative wrench on the login page (added 2026-12-12) is removed: the drawing, its code (`LoginWrench`), its styles and its tests. The login page is again the title, the tagline and the form, and the test that the failed-login page is identical for a known and an unknown username compares the whole page again, leaving out only the CSRF token | Owner request (2026-12-18): he did not like how the drawing looked |
| 2026-12-19 | A release can be built: `./make-release.sh` writes a zip with the packaged program, a start script (`release/start.sh`), install instructions and the licence list of the libraries inside. No change to what the program does | Owner asked for a finished product that can be handed over by 2027-01-01; until now it could only be started from the source code with Maven |
| 2026-12-19 | Every page declares its language (`<html lang="en">`); `.env.example` says a business name with a space needs double quotes; tests run on GitHub at every push (`.github/workflows/tests.yml`) | Found while checking the release: screen readers need the language; an unquoted name stopped the program starting; tests were only run by hand |
| 2026-12-19 | A body shop simulation was added as a test (`BodyShopSimulationTests`) with `run-simulation.sh` to view its data. Test-side only: no change to what the program does. Seven friction points it exposed are listed in `docs/SIMULATION.md` as proposals, none built | Owner asked for simulated body shop data to see whether the software works for it, having no access to a real shop |
| 2026-11-15 | Demo data: two more fictional demo Technicians are seeded, `demo.tech.bayb` (Bay B) and `demo.tech.facilities` (Building Systems). Six demo users instead of four | Owner instruction: without them most seeded tasks could not be assigned |
| 2026-12-11 | Login limit per network address added: after 50 failed logins from one address in 15 minutes (any usernames), logins from that address are refused until the window ends. Setting: `torquebook.login.max-failures-per-address` | Second security review, finding S1 (password spraying is not stopped by the per-username lock) |
| 2026-12-11 | Password rule added: a listed common password, one repeated character, or the product name is refused even when 10 characters or longer | Second security review, finding S2 |
| 2026-12-11 | Wrong "current password" entries on the change-password page count toward the same 5-try lock as wrong logins | Second security review, finding S4 |
| 2026-12-11 | Two more demo scenarios added, chosen at startup with `torquebook.demo.scenario`: `collision` (collision repair shop) and `telecom` (telecommunications network operator). Demo data only (`dev` profile); the default scenario is unchanged. See docs/SCENARIOS.md | Owner request: show the product as different kinds of company |

## Input validation rules
Added 2026-10-31. Applies to department and work center names. For equipment (changed
2026-11-11): rules 1-3 apply to the equipment name and the equipment code, but the duplicate
rule (rule 4) applies to the equipment CODE only; equipment names may repeat.

1. Trim leading and trailing spaces before validating or saving.
2. Reject empty or whitespace-only names.
3. Reject names longer than 100 characters (measured after trimming).
4. Reject a duplicate name within the same business, compared case-insensitively
   ("Garage" and "garage" are duplicates). The same name in a different business is allowed.
5. Enforce all of this in two places: in the application code (so the user gets a clear
   message) and in the database (NOT NULL, a length limit, and a unique constraint on
   business_id plus name), so bad data cannot get in even if the code is bypassed.
6. Every feature that accepts text input must include tests for these cases: leading/trailing
   spaces trimmed, empty, whitespace-only, 101 characters rejected, exactly 100 accepted,
   duplicate in the same business (including different letter case) rejected, and the same
   name in another business accepted.

Design note (implementation detail, to confirm when first built): a plain unique constraint
on (business_id, name) is case-sensitive, so the database also needs a case-insensitive form
of the name (for example a stored lower-case key column included in the unique constraint) for
rule 4 to hold at the database level.

### Uniqueness, stated per entity (clarified 2026-11-13)
| Entity | Field | Unique per business (ignoring letter case)? |
|---|---|---|
| Department | name | Yes |
| Work center | name | Yes (per business, not only per department) |
| Equipment | equipment code | Yes |
| Equipment | name | No. Equipment names may repeat |

The trim / empty / 100-character rules apply to all four fields.

## Scope checks still to add
Build step 2 (2026-10-31) enforced the ROLE part of the permission table (`RolePermissions`).
Build step 3 (2026-10-31) added department and work-center SCOPE for viewing the organization
structure (`OrgScope`, used by the /org page): Administrator = whole business; Department
Manager = own department and its work centers/people; Supervisor = own work center and its
people; Technician = no org view; users without the assignment their scope needs see nothing;
nobody ever sees another business. `OrgScope.canAccessDepartment/canAccessWorkCenter` are the
checks later features must reuse.

Still NOT enforced (the data does not exist yet):
- **Step 4 (equipment):** equipment access scoped by department / work center. DONE 2026-11-13
  (list, detail, register, edit, move, retire).
- **Step 6 (assignment), equipment:** DONE 2026-11-14. A Technician views only equipment with
  an open task assigned to them.
- **Step 6 (assignment):** DONE 2026-11-14. "Assigned maintenance" means assigned to the
  logged-in user; a Supervisor may assign only within their work center, a Department Manager
  only within their department.
- **Step 7 (completion):** DONE 2026-11-15. A Technician may record completion only on
  maintenance assigned to them; a Supervisor only within their work center; an Administrator
  within their business; a Department Manager never.
- **Step 8 (history):** DONE 2026-11-29. History is scoped by the work center stored on the
  record; a Technician sees only records they completed.
- Post-MVP: inspection and spot-check scope for Department Manager / Supervisor.
All MVP scope checks are now in place. Any later feature still needs its own scope check before
it is built.

## Step 4 Part D notes (organization page retrofit, 2026-11-12)
- The organization page is now a menu plus three lists: `/org/departments`, `/org/work-centers`
  and `/org/people`. Each shows 25 rows per page with a "contains" search box.
- `OrgScope` chooses one database query per scope level; nothing is loaded and filtered in
  Java. A test (`RepositoryBoundsTests`) fails the build if a repository list method has no
  page limit.
- Indexes declared on `app_user.business_id`, `app_user.department_id`,
  `app_user.work_center_id` and `work_center.department_id`.
- The department dropdown on the "create work center" form lists id and name only, capped
  at 200, like the approved work-center dropdown.
- The only route that takes an ID is `POST /org/work-centers` (`departmentId`). It is checked
  with `OrgScope.canAccessDepartment`; tests send the caller's own, another department's and
  another business's id for each non-administrator role.

## Build notes, 2026-12-11 (the autonomy day)
What was built, in commit order. The reasons are in `docs/STUDY_GUIDE.md`.

| Commit | What | Checked by |
|---|---|---|
| `fix: a password change or reset ends the account's other sessions` | Credentials version on the account | `AccountStateTests` (real sessions) |
| `feat: rename departments and work centers, change a task's due date` | Two small features with the standard name rules and audit lines | `RenameAndRescheduleTests` |
| `feat: one stylesheet for every page...` | `static/css/app.css`, navigation bar, dark mode, print rules | `StylesheetTests`; browser check |
| `feat: versioned database scripts (Flyway) and PostgreSQL support` | `V1__baseline.sql`, `validate`, the `postgres` profile | `MigrationTests`, `PostgresSmokeTests` (real PostgreSQL 18 in Docker) |
| `feat: optional HTTPS and automatic backups` | The `https` profile, `make-certificate.sh`, `BackupService`, `backup-postgres.sh` | `HttpsProfileTests` (real TLS), `BackupTests` (real restore) |
| `fix: phone layout of the navigation bar...` | Found in the browser check | Browser, phone width |

**Test total:** 897, 0 failures, 0 errors (`./mvnw clean test`, 2026-12-11, Docker running).
Without Docker the two PostgreSQL tests are skipped.

**PostgreSQL, one-time full run:** the whole suite (then 882 tests) was pointed at a real
PostgreSQL 18: 855 passed. The 27 that did not are in nine test classes that depend on H2
itself: most read H2's catalogue of indexes and constraints, some expect H2's behaviour after
an error inside a transaction, and some assume a fresh empty in-memory database for every
test context (the PostgreSQL database kept rows between contexts). Claude read each group's
failure and traced none to application code, but did not rewrite or re-run them on
PostgreSQL, so that is a reading, not a proof.
**Added later on 2026-12-11:** `PostgresDatabaseRulesTests` is their PostgreSQL twin for what
matters: every index and unique rule named in the scripts exists, PostgreSQL itself refuses
19 kinds of bad row (each checked for the exact reason: unique, check, not-null, foreign key,
too long), and three races between simultaneous requests (two sign-offs, two schedules, two
identical new departments) each end with exactly one winner, 8 rounds each.

**Scripts tried for real** in a throwaway copy of the project with a throwaway `.env` (the
owner's files were not touched): `make-certificate.sh` (and its refusal to overwrite),
`run-local.sh` with HTTPS (page over TLS, Secure cookie, HSTS header, plain HTTP refused with
400, backup zip written at start), `docker compose up -d db`, `run-postgres.sh` (first
administrator logged in through the pages and was sent to the change-password page),
`backup-postgres.sh`, and a restore of that file into an empty database. Everything started
for this was stopped and removed afterwards.

**Browser check (Claude's, not the owner's verification), 2026-12-11:** login, dashboard,
departments (with the "Name is required" message), equipment, a task, the new task card form,
users, audit log and the 403 page, at desktop and phone width, light and dark. One finding
(the navigation bar on a phone), fixed.

**Known limits after today:** no certificate from a real authority and no HTTP-to-HTTPS
redirect; backups stay on the same disk and are not encrypted; the PostgreSQL backup is manual;
the application's PostgreSQL user owns its tables; no load test on PostgreSQL; no dependency
vulnerability scan; inspections, spot checks, analytics, Divisions and retiring departments
are not built.

## Scale check, 2026-12-10 (1,000 accounts)
Owner request: "make this software handle 1,000 accounts". **Measured by Claude; not verified
by the owner.** What was done, and what the numbers do and do not show:

- **Measured first.** `ThousandAccountsTests` builds one business with 1,000 accounts,
  10 departments, 50 work centers, 2,000 machines, 8,000 tasks, 2,000 history records and
  20,000 audit lines, then opens every page as each role. No page sent more than 12 SQL
  statements or took more than about 0.1 s. The test fails the build if any page ever sends
  more than 15 statements, which is how a "one query per row" mistake would show up. Nothing
  in the existing pages had to be changed: pagination, scope-in-the-query and the indexes
  from the earlier steps were already doing the work.
- **The real gap was getting 1,000 people in.** Built: bulk import (see "Requirement changes").
  Decisions by Claude: all or nothing; 250 lines per paste; work centers and departments are
  named, must already exist and are looked up only inside the caller's business; a random
  14-character temporary password per person, shown once and never stored readable (a shared
  starting password would let colleagues log in as each other before first login).
  The 250 password hashes are computed on all processor cores at once: about 1.3 s per paste.
- **Load test on the real server** (`./mvnw spring-boot:run`, H2 in memory, one laptop,
  16 cores): 1,000 accounts imported through the page in four pastes, then all 1,000 logged
  in, changed their temporary password and opened six pages each, 100 people at the same
  moment. 8,000 requests in 33 seconds, **0 errors**. Median / 95th percentile: login
  0.58 s / 0.83 s, password change 0.83 s / 1.8 s, dashboard 0.52 s / 1.2 s, the other pages
  about 0.03 s / 0.1 to 0.9 s. Logins are the slow part on purpose (BCrypt); a real morning
  spreads 1,000 logins over minutes, not 33 seconds.
- **Limits that remain (not hidden by the numbers):**
  - One server and the H2 database. PostgreSQL, and repeating this test on it, is still a
    deployment task. Sessions and the login-lock counts live in the server's memory.
  - Dropdown lists show at most 200 entries (work centers on the equipment and user forms,
    people on the assign page, active task cards). A business with more than 200 work
    centers, or more than 200 Technicians and Supervisors in ONE work center, would need a
    search box there. 1,000 accounts in 50 work centers is far from that.
  - The audit log has no retention limit; at this size it grows by thousands of lines a day.

## Steps 9-14 build notes (2026-12-10)
Built in one unattended session on the owner's instruction (see "Requirement changes").
**Automated tests (846 pass) and a click-through of the real server by Claude; not yet verified
by the owner in the browser.** Every decision below was made by Claude and is the owner's to change.

- **Step 9, user accounts** (`/admin/users`, `/account/password`; Administrator only, re-checked
  in `UserAccountService`).
  - Username: 3-100 characters, letters, digits, dot, dash, underscore; stored in lower case;
    unique across the whole installation; never changes. Name: the usual text rules.
  - Placement follows the role: Administrator none; Department Manager one department;
    Supervisor and Technician one work center (its department is filled in by the server).
  - Passwords: at least 10 characters, at most 72 bytes (BCrypt's limit), must not contain the
    username, stored only as a BCrypt hash. A new account and a reset get a **temporary**
    password; the person must change it before any other page opens. There is no e-mail, so
    "forgot my password" means asking an Administrator for a reset. A reset also clears a login lock.
  - Nobody can disable themselves, change their own role or reset their own password (so the
    last Administrator cannot lock the business out by accident).
  - Disabling an account, or changing its role or work center, **unassigns its open tasks**
    (they go back to "not assigned") and ends its session at the next request.
  - Accounts are never deleted (history refers to them); they are disabled.
- **Step 10, history per machine** (`/equipment/{id}/history`): the same scoped history query,
  narrowed to one machine. Whoever may open the machine may open its history page; what it
  lists still follows the history rules (a Technician sees only their own work).
- **Step 11, automatic next task.** Completing a task creates the next task for the same
  machine and card in the same transaction. Due date = the day of completion plus the card's
  frequency (weekly 7 days, monthly 1 month, quarterly 3 months, every 6 months, yearly), not
  the old due date plus the frequency, so late work does not create a task that is already
  overdue. It starts unassigned. It is created even when a Technician signs off (a consequence,
  not a scheduling decision). No next task if the card is retired.
- **Step 12, task cards** (`/task-cards/new`, `/task-cards/{id}/edit`, `.../retire`,
  `.../reactivate`, `/task-cards/{id}/revisions/{n}`; managing is Administrator only).
  - Steps are typed one per line; 1 to 50 steps, each up to 500 characters. The card code
    follows the usual rules, is unique per business and never changes. Titles may repeat.
  - Revising copies the old text to `task_card_revision` first and raises the revision number.
    Saving without a change makes no revision. Every earlier revision stays readable by
    everyone in the business, and a history record links to the revision it was done under.
    This closes the Post-MVP item "full snapshot of a card's steps".
  - Open tasks follow the card's current revision. A retired card cannot be scheduled and gets
    no automatic next task; its open tasks can still be completed; it can be made active again.
- **Step 13, data that survives a restart.** The `local` profile stores the H2 database in the
  file `data/torquebook.mv.db`, with the database password from the environment (`.env`, git-ignored);
  it refuses to start without one. The first Administrator is created from environment
  variables only while there are no accounts, with a temporary password. Wrong values stop the
  start. There is deliberately no "create the first account" web page. Tables are created and
  extended by Hibernate (`ddl-auto=update`); versioned migration scripts are still planned.
  (Replaced 2026-12-11: Flyway scripts build the tables, Hibernate validates.)
- **Step 14, audit log** (`/admin/audit`, Administrator only, own business only). One line per
  login, failed login (existing usernames only), refused request (HTTP 403; path only) and data
  change. A change and its line are saved in one transaction. Lines hold no passwords, no
  completion notes and no form contents, and cannot be changed or deleted. No retention limit yet.

### Claude's click-through of the real server (2026-12-10), NOT the owner's verification
With `./mvnw spring-boot:run`: created, revised (a second identical save was refused), retired
and reactivated a task card and opened its earlier revision; created a user, who was forced to
change the temporary password; a Technician got 403 on `/admin/audit` and `/task-cards/new`;
scheduled, assigned and completed a task and saw the next task and the history link to the
revision; the audit log listed each of these, and the wrong-password attempt. With the `local`
profile on a throwaway database file: the first Administrator was created from environment
variables, demo users did not exist, and after a restart the new password, a department and
the audit lines were still there while changed setup values were ignored; starting without a
database password was refused. No errors in the server log.

## Step 8 build notes (Parts 8A, 8B, 2026-11-29)
Built in one unattended session while the owner was in finals. **Automated tests, a server
smoke test and a click-through by Claude; not yet verified by the owner in the browser.**
Part 8C (per-machine history page) was cut on 2026-11-12 and is not built.
- **8A** `HistoryService`: one query per scope level, newest first, 25 per page. Search and the
  From/To dates sit in the same query, so they can only narrow what the scope allows. The
  record now also copies the machine's code and name (see "Requirement changes").
- **8B** Pages `GET /history` (list with search, From and To) and `GET /history/{id}` (one
  record). Read-only: no POST route exists. A "History" link is in the header for every role;
  the dashboard's "Recently completed" rows link to their records; a completed task links to
  its record.
- **Also finished:** the 500 error page from "Security requirements", which was the last open
  MVP item there.

Rules as built (from "Decisions for steps 4-8", History):
- Administrator: every record of their business. Department Manager: records whose work
  center is in their department. Supervisor: records of their work center. Technician: only
  records they completed.
- Scope uses the work center stored on the record. After a machine moves, the new work
  center's Supervisor does not see its old records; the Administrator and the Department
  Manager of the recorded department still do.
- A record outside the user's scope, from another business, or unknown, is 404.
- Records cannot be changed or deleted; history of retired equipment stays readable.

Points the design left open, and the default Claude used (change by telling Claude):
| Point | Default used |
|---|---|
| What does search match? | The machine code or name as recorded, or the card code, ignoring letter case. Not the card title or the notes |
| How do the From and To dates work? | Both days are included, in the installation's one time zone. Either may be left blank. From after To, an impossible date, or a year outside 2000-2999 shows a message |
| Rows per page | 25, newest first, like every other list |
| Links between task and record | The record page links to its task only when that task page would open for the user; the task page links to its record only when the history page would open |
| Export to a file (decision 8.2) | Not built (postponed) |

Open point for the owner (not changed, just noticed): the task page (Step 7) shows a task's
completion record to anyone who may open the task. So a Technician whose assigned task was
completed by their Supervisor can read that record on the task page, but not in the history
(decision 8.1: only records they completed). This seems harmless, because it is their own task.
Tell Claude if the task page should hide it too.

### Claude's browser click-through (2026-11-29), NOT the owner's verification
Claude started the app in the desktop app's built-in browser and used it as every demo user.
Everything below behaved as specified; no bug was found, so `docs/ERRORS.md` has no new bug.
- **Administrator:** dashboard (2 overdue, 2 upcoming); equipment list and detail; registered
  EQ-900; refused a duplicate code in lower case, a blank code and a 101-character name;
  accepted a repeated name with a padded code (saved trimmed); moved EQ-900 to Bay B and Out of
  service; moving EQ-001 refused (1 open task); retired EQ-902, hidden by default, listed under
  Retired, locked; `%` search returns nothing; task cards; overdue filter; scheduling (blank due
  date refused); cancelling; assigning each seeded task (each list offered only that work
  center's people); history list, search, date filter, From-after-To message.
- **Department Manager:** Shop Floor only; no Retire; EQ-002 and a Facilities task are 404;
  recording completion is 403 (the denied action for the demo).
- **Supervisor:** Bay A only; EQ-004 is 404; registering is 403; "Record completion" offered.
- **Taylor (Technician, Bay A):** only own task and machine; completed it with notes; going
  back to the form shows "This task has already been completed."; history shows only own work;
  the record page; the machine leaves their equipment list.
- **Riley (Bay B):** cannot open Taylor's record (404); completed the pump task with no notes.
- **Casey (Building Systems):** only the fan task, still overdue; empty history; others' tasks 404.
- Log out works; afterwards pages go to the login page.

Cosmetic notes, not changed:
- The safety text of all four cards starts with a lower-case letter (for example "system
  depressurized..."). Changing card text means raising the revision, so it was left alone.
- After a Technician's only task is completed, the Equipment page says "Nothing is assigned to
  you yet." The word "yet" reads a little oddly at that point. **Fixed 2026-11-30:** the
  Equipment and My tasks pages now say "... assigned to you right now." (wording only).

## Step 7 build notes (Parts 7A, 7B, 7C, 2026-11-15)
Built in one unattended session. **Automated tests only; not yet verified by the owner in the
browser.** Part 7D (automatic next task) was cut on 2026-11-12 and is not built.
- **Demo data fix (before Step 7).** Two fictional demo Technicians added: `demo.tech.bayb`
  (Bay B) and `demo.tech.facilities` (Building Systems), so every seeded task can be assigned.
- **7A** Table `maintenance_record`, written once: no setters, Hibernate never updates it, and
  its repository has no delete method. `CompletionService.complete` checks role and scope
  itself. The record and the task's change to COMPLETED are one transaction. A unique
  constraint on the task id means a task can have only one record.
- **7B** Pages `GET /tasks/{id}/complete` (card steps, tools, safety, a notes box) and
  `POST /tasks/{id}/complete`. The confirmation is the task page, which now shows the
  completion record. A "Record completion" link shows on the task page for people who may
  use it.
- **7C** `GET /dashboard` now shows four lists, each scoped in the database query and capped at
  10 rows with the total counted: Overdue, Upcoming, Assigned to me, Recently completed.
- **Time zone (decision 7.8).** One setting, `torquebook.time-zone`, in
  `application.properties`.

Rules as built (from the approved permission table and "Decisions for steps 4-8"):
- May record completion: a Technician only for a task assigned to them; a Supervisor for any
  open task in their own work center; an Administrator for any task in their own business,
  under the Administrator's own name. A Department Manager may not (403).
- Only OPEN tasks. One sign-off. Notes are optional, trimmed, at most 2000 characters.
- The record stores the card code, title and revision, the work center where the work was
  done, who completed it and when. Who and when come from the stored account and the server
  clock; the form sends only the notes.
- Submitting twice never creates two records: the second attempt gets "This task has already
  been completed."
- Completion records cannot be edited or deleted. There is no route or code path for it.
- No next task is created automatically.
- Overdue means OPEN with a due date before today. A task due today is upcoming.
- IDs from the browser: a task outside the caller's business or scope, or (for a Technician)
  not assigned to them, is 404.
- Dashboard scope: Administrator = own business; Department Manager = own department;
  Supervisor = own work center; Technician = tasks assigned to them and work they completed.
  "Recently completed" is scoped by the work center stored on the record.

Points the design left open, and the default Claude used (change by telling Claude):
| Point | Default used |
|---|---|
| What is the time zone setting's starting value? | `system`: the zone of the computer running the app. Set a zone name such as `America/Chicago` to fix it |
| What does "Upcoming" mean? | Every OPEN task due today or later, soonest first. The design's separate "due in 7 days" count is not shown |
| How many rows per dashboard list? | 10, with a link to the full list when there are more |
| Does the Supervisor get a separate "unassigned" list (design proposal)? | No. The "Assigned to" column shows "(not assigned)" in the Overdue and Upcoming lists |
| What does a Technician's dashboard show? | Overdue and Upcoming hold only tasks assigned to them, so they repeat "Assigned to me"; "Recently completed" holds only work they completed |
| What does a Supervisor see under "Recently completed"? | All work recorded in their work center, whoever did it |
| Do "Recently completed" rows link anywhere? | No. The record detail page comes with Step 8 (history) |
| What is the confirmation page after completing? | The task page, with a message and the completion record |
| Is the assignee kept on a completed task? | Yes. The record separately stores who completed it, which may be someone else (a Supervisor or the Administrator) |
| May a completed task be cancelled, assigned or unassigned? | No. Only OPEN tasks can be changed |
| Does a Technician still see a machine after completing their task on it? | No (the Step 6 default). The completed task stays in their task list under "Completed" |
| Line breaks in notes | Kept. A browser's two-character line break counts as one character |

Conflicts between the session instructions and the repository: none found. Two notes:
- The design's dashboard proposal (counts for overdue, due in 7 days, open; unassigned list for
  Supervisors) differs from the session instructions (upcoming, overdue, assigned to me,
  recently completed). The design marks its dashboard content as proposed, so the session's
  four lists were built; see the defaults above.
- `docs/DESIGN_STEPS_5_TO_8.md` still opens with "Nothing here is built". That line is out of
  date for Steps 5 to 7; the design text itself was not changed.

No real bug was found by the server smoke test, so nothing was added to `docs/ERRORS.md`.

## Step 6 build notes (Parts 6A, 6B, 6C, 2026-11-14)
Built in one unattended session. **Automated tests only; not yet verified by the owner in the
browser.**
- **6A** Three assignment columns on `maintenance_task` (assignee, who assigned, when), filled
  together or empty together; index for "My tasks". `MaintenanceTaskService.assign` and
  `unassign` check role and scope themselves.
- **6B** Pages `GET /tasks/{id}/assign`, `POST /tasks/{id}/assign`, `POST /tasks/{id}/unassign`
  and `GET /tasks/mine`; a "My tasks" link in the header; the assignee shown in task lists and
  on the task page.
- **6C** A Technician now sees the tasks assigned to them, and the equipment that has an OPEN
  task assigned to them. The Step 4 and Step 5 "nothing until Step 6" rules are replaced; no
  `TODO` markers remain in the code.

Rules as built (from "Decisions for steps 4-8"):
- May assign: Administrator (own business), Department Manager (own department), Supervisor
  (own work center). A Technician may not.
- May be assigned: an enabled Technician or Supervisor who belongs to the work center of the
  task's machine, in the same business. A Supervisor may assign to themselves.
- One assignee per task. Reassigning replaces the assignee; there is no reassignment log.
- Only OPEN tasks can be assigned or unassigned.
- IDs from the browser: a task outside the caller's scope is 404; a person who is unknown, in
  another business, or outside the caller's scope is 404; a person the caller may see but who
  is not eligible for that task is refused with a message.

Points the design left open, and the default Claude used (change by telling Claude):
| Point | Default used |
|---|---|
| Does a Technician keep access to a machine after their task on it is finished? | No. Equipment is visible only while an OPEN task on it is assigned to them |
| Can a Technician still read a task assigned to them after it is cancelled? | Yes. It stays in their task list under "Cancelled"; it no longer opens the machine |
| What does "My tasks" show for other roles? | The tasks assigned to that user only, which is different from the tasks they can see |
| Is the assignee kept when a task is cancelled or its machine is retired? | Yes, as a record of who had it |
| Are the seeded sample tasks assigned to anyone? | No. They start unassigned, so assigning can be shown live |
| Can a Supervisor name a person outside their work center on the form? | No: that person is outside their scope, so the answer is 404, not a message |

No conflicts were found between the session instructions and this file.

## Step 5 build notes (Parts 5A, 5B, 5D, 5E, 2026-11-13)
Built in one unattended session. **Automated tests only; not yet verified by the owner in the
browser.** Part 5C (card forms) was cut on 2026-11-12 and is not built.
- **5A** Task card and step tables with constraints; `TaskCardService`; the four fixed cards
  TC-001 to TC-004 seeded. `TaskCardSeedTests` pins a fingerprint of each card's text and fails
  if the text changes without a revision increase.
- **5B** Read-only pages `GET /task-cards` and `GET /task-cards/{id}` for every role, limited
  to the user's own business. There are no create or edit pages.
- **5D** `maintenance_task` table; `SCHEDULE_MAINTENANCE` permission (approved 2026-11-12);
  scheduling and cancelling with role and scope checked inside `MaintenanceTaskService`.
  "At most one OPEN task per machine and card" is enforced by the database through a unique
  `open_slot` column that is only filled while a task is OPEN. Also completes the two rules
  deferred from Step 4 (see "Deferred to Step 5 Part 5D: DONE").
- **5E** Pages `GET /tasks`, `GET /tasks/{id}`, `GET /tasks/new?equipmentId=`, `POST /tasks`,
  `POST /tasks/{id}/cancel`; a "Schedule maintenance" link on each machine's page; sample
  tasks seeded with due dates relative to today.
- A Technician sees an empty task list with a friendly message and gets 404 for every task
  until Step 6 (assignment).
- Out of scope is always 404 for tasks and for the machine named in a scheduling form.

Points the design left open, and the default Claude used (change by telling Claude):
| Point | Default used |
|---|---|
| May a due date be in the past? | Yes, so an overdue job can be entered as overdue. Allowed range: from 1 year ago to 5 years ahead, to catch typos |
| Who may cancel a task? | The same roles and scope as scheduling (`SCHEDULE_MAINTENANCE`), as the design proposed |
| Which permission lets a user open the task and card pages? | Any logged-in user may open them; what they see is decided by scope (cards: own business; tasks: own scope; Technician: nothing yet) |
| How is a task scheduled in the pages? | From a machine's detail page, so the form never needs a dropdown of every machine |
| Can out-of-service equipment get tasks? | Yes. Only retired equipment is refused, as decided |
| Which time zone decides "today"? | The server's, through one shared clock. The single application setting (decision 7.8) is planned with Step 7 |
| What is recorded when a task is cancelled? | A short reason: "Cancelled by <username>" or "Equipment retired" |

No conflicts were found between the session instructions and this file.

One failure was found and fixed in this session; it is recorded in `docs/ERRORS.md`.

## Step 4 build notes (Parts B1 to C3, 2026-11-13)
Built in one unattended session. **Automated tests only; not yet verified by the owner in the
browser.**
- Routes: `GET /equipment` (list), `GET /equipment/{id}` (detail), `GET /equipment/new` and
  `POST /equipment` (register), `GET /equipment/{id}/edit` and `POST /equipment/{id}` (edit and
  move), `POST /equipment/{id}/retire`.
- Permissions coded from the table approved 2026-11-11: `VIEW_EQUIPMENT` (all four roles, each
  inside their scope), `REGISTER_EQUIPMENT` and `EDIT_EQUIPMENT` (Administrator, Department
  Manager), `RETIRE_EQUIPMENT` (Administrator).
- A Technician holds `VIEW_EQUIPMENT` but sees an empty list with a friendly message, and gets
  404 for every equipment detail page, until Step 6 gives them assigned maintenance.
- Out of scope is always 404: another work center, another department, another business, an
  unknown id and a non-numeric id all look the same.
- The role and scope checks for register, edit and retire are inside `EquipmentService`; the
  demo seeder registers its machines as the Administrator through the same checks.
- Edits may switch status between Active and Out of service only.
- **Conflict recorded:** the session instructions said a retired machine "still appears in
  lists marked Retired". This file already said retired equipment is "hidden from the default
  list" (Step 4 decisions). The repository rule was followed: the default list hides retired
  machines, and a "Show" filter (Active and out of service / Retired / All) lists them, marked
  Retired. Tell Claude if retired machines should appear in the default list instead.
- Not covered by automated tests (the simulated browser does not render error pages): the
  shared header on the 403 and 404 pages. Checked by hand against the running app on
  2026-11-13.

## Step 3 browser test and UI findings (2026-11-12)
**Step 3 browser test: all checks passed.** Verified by the owner on 2026-11-12 as
Administrator, Department Manager, Supervisor and Technician, using the Part D organization
pages. Steps 1, 2 and 3 are now all browser-verified by the owner.

UI findings from that test. **Planned fixes for Step 4 Part B, not implemented:**
| Finding | Planned fix | Status |
|---|---|---|
| There is no Log out link on the inner pages (Organization, Departments, Work centers, People); Log out exists only on the dashboard | One shared navigation header on all pages, with Log out on every page | Built in Part B3 (2026-11-13), automated tests only; awaiting the owner's browser check |
| The "Admin-only placeholder page" link shows on the dashboard for roles that cannot use it (seen as Department Manager and Technician). The server correctly returns 403 | The shared header hides the admin-only link for non-admins; the server check stays | Built in Part B3 (2026-11-13), automated tests only; awaiting the owner's browser check |

## Build step 3 notes (2026-10-31)
- "Create a work center" was added as its own permission, `CREATE_WORK_CENTER`, Administrator
  only, as instructed. It is not in the original approved table; see the matrix below.
- Name rules (Input validation rules) apply to departments and work centers; work center names
  are unique per business (not only per department).
- Database enforcement also includes a CHECK that the name is non-empty and already trimmed.

## Equipment and work-center permissions (APPROVED 2026-11-11, not coded yet)
Approved by the owner on 2026-11-11 with two changes to the proposal: "Rename / retire a
department: Administrator only" was added, and retiring equipment was split from editing and
made Administrator-only.

| Capability | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| Create a work center | Y (coded) | N | N | N |
| Rename / retire a work center | Y | N | N | N |
| Rename / retire a department | Y | N | N | N |
| Register equipment | Y | Y, own department | N | N |
| Edit equipment | Y | Y, own department | N | N |
| Retire equipment | Y | N | N | N |
| View equipment | Y, all | Y, own department | Y, own work center | Only equipment on maintenance assigned to them |

Rename / retire for departments and work centers is a recorded rule only; it is not part of
Step 4 and is not built.

## Step 4 decisions (equipment registration, 2026-11-11)
Owner decisions:
- Equipment code is required and unique per business (case-insensitive), with the same
  trim / empty / 100-character rules as names.
- Equipment NAMES do not need to be unique (decided 2026-11-11, after Part A): shops have
  identical machines in different bays; the code tells them apart. The name keeps the trim /
  empty / 100-character rules. This replaces the earlier default "equipment names are unique
  per business".
- Retiring equipment is Administrator-only for now. Retire, never hard delete.
- Work-center names stay unique per business for now.
- First-prototype fields: work center, name, equipment code, optional manufacturer, model and
  serial number, status (active, out of service, retired).
- Seed four fictional machines matching the sample task cards: AC-200 air compressor, BG-50
  backup generator, VF-12 ventilation fan, HP-7 hydraulic pump.
- Postponed: parent/child equipment, categories, custom fields, barcodes, photos, parts, bulk
  import, history tab.
- Caller check (clarified 2026-11-13): until Part C1 is built, `EquipmentService.register`
  has no check of the caller's role or scope; it only checks that the work center belongs to
  the business. Only the demo seeder and the tests call it. C1 adds the role and scope check
  inside the service.
- Scale (see "Planned: scale and deployment"): equipment, users and the organization page are
  paginated and searchable with scope applied in the database query; "contains" search with
  `%` and `_` escaped; the work-center dropdown lists in-scope work centers (id and name only),
  capped at 200, a search box can come later; relationships stay eagerly loaded until after
  the MVP.
- Build order: Part A (equipment data, rules, indexes), Part D (organization page retrofit:
  pagination, scope in queries, indexes on existing tables), Part B (viewing equipment),
  Part C (register, edit, retire). The owner browser-tests Step 3 once, after Part D.
- "Must fix before Step 4" review items are folded into Part A or D with tests.

Defaults proposed by Claude and not objected to (change by telling Claude):
- Optional fields (manufacturer, model, serial number): trimmed, blank stored as NULL, max 100
  characters, no uniqueness rule.
- Retired is final (confirmed as an owner decision on 2026-11-12; see "Decisions for steps
  4-8"); retired equipment is read-only and hidden from the default list.
- Equipment outside the user's scope returns 404, not 403.
- New permissions: VIEW_EQUIPMENT, REGISTER_EQUIPMENT, EDIT_EQUIPMENT, RETIRE_EQUIPMENT.
- A Technician sees no equipment until Step 6 (assignment) exists.

## Decisions for steps 4-8 (2026-11-12)
Owner decisions recorded 2026-11-12. The recommended defaults in
`docs/DESIGN_STEPS_5_TO_8.md` are accepted, with the changes below. None of this is built yet.

### Permission approved Nov 12, 2026 (separate from the Oct 31 table)
| Capability | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| Schedule maintenance (`SCHEDULE_MAINTENANCE`) | Y | Y, own department | Y, own work center | N |

### MVP scope after cuts
- **Kept:** the four seeded task cards (read-only), manual scheduling, assignment, completion,
  the dashboard with upcoming and overdue tasks, and the main maintenance history list.
- **Cut, moved to Post-MVP:** task-card create/edit forms; the automatic next task after
  completion; the per-equipment history page.

### Scheduling
- Due dates are entered manually.
- The dashboard shows upcoming and overdue tasks.
- A card's frequency is informational until recurrence is built (Post-MVP).
- At most one open task per machine and card. This counts only open statuses; COMPLETED and
  CANCELLED tasks do not count.

### Task cards
- The four seeded cards are fixed in the MVP.
- Completion records store the card code, title and revision.
- If seeded card text ever changes, the revision number must increase. Old instructions are
  never silently overwritten. A full snapshot of the steps is Post-MVP.
- Every user in the business may read cards. This grants no access to equipment or tasks
  outside the user's scope.

### Equipment
- Retired equipment cannot be reactivated. Its details are locked. Its history stays readable.
  Its open tasks are cancelled automatically.
- Equipment cannot be moved to another work center while it has open tasks; the page shows a
  clear message (Part C2).

### History
- A record keeps the work center where the work was done. Department Managers and Supervisors
  see history by that recorded work center (and its department). After equipment moves, the
  new work center's Supervisor does not see the old records; the Administrator and the
  Department Manager of the recorded department do.
- Technicians see only records they completed, within their business.
- No edits to completion records in the MVP. Append-only corrections are a future requirement.
- "Keep forever" is the local-demo default, not a production retention policy.

### Implementation rules
- Completion and retirement are each atomic: all changes are saved together or none.
- Submitting a completion twice must not create two records.
- Seeded sample tasks use due dates relative to today, so there is always one overdue and one
  upcoming task.
- Part B3 adds one shared navigation header to all pages. It includes Log out on every page
  and hides the admin-only link for non-admins, which fixes both UI findings from the Step 3
  browser test.

### Step 4 parts still to build (split recorded for planning)
| Part | Content |
|---|---|
| B1 | Equipment permissions; paginated, searchable, scoped equipment list |
| B2 | Equipment detail page; out-of-scope returns 404 |
| B3 | Shared navigation header on all pages (Log out everywhere; admin-only link hidden) |
| C1 | Register equipment (role and scope checked on the server) |
| C2 | Edit equipment, including moving it to another work center |
| C3 | Retire equipment (Administrator only, atomic, details locked afterwards) |

Dependency note: maintenance tasks do not exist until Step 5. The rules "no move while there
are open tasks" (C2) and "retiring cancels open tasks" (C3) are therefore completed and tested
in Step 5 Part 5D, when the task table exists.

### Deferred to Step 5 Part 5D: DONE (built in Part 5D, automated tests only)
The two equipment rules that had to wait for maintenance tasks are now enforced, and their
`TODO(Step 5D)` markers are gone:
| Rule | Where | State |
|---|---|---|
| Equipment cannot be moved to another work center while it has open tasks; a clear message says how many | `EquipmentService.update` | Enforced. Editing without moving is still allowed |
| Retiring equipment cancels its open tasks automatically, in the same transaction | `EquipmentService.retire` | Enforced and atomic: a test makes the cancellation fail and checks the machine is not retired either |

### December demo: definition of done
Shown live:
1. One complete workflow: schedule a task, assign it, complete it, view it in history.
2. One overdue task.
3. One denied action.

### Status after Step 8 (2026-11-29)
All 18 build parts are built. Left before the December demo: the owner's browser verification
of Steps 4-8 (the checklist in `docs/DEMO_SCRIPT.md` doubles as a short one), and one demo
rehearsal.

### Timeline after the cuts (estimate, 2026-11-12)
18 build parts remain: Step 4 (6: B1, B2, B3, C1, C2, C3), Step 5 (4: 5A, 5B, 5D, 5E),
Step 6 (3), Step 7 (3), Step 8 (2). With one session to rehearse the demo that is
**19 sessions**. From 2026-11-14 to 2026-12-31 there are 21 Thursday/Saturday/Sunday
sessions, so the buffer is 2 sessions. Coursework, finals and the holidays come out of that
same calendar. This is an estimate, not a commitment.

## Post-MVP
Not in the MVP. Listed so they are not lost.
- (Built 2026-12-10, steps 10-12: task-card forms, the automatic next task, the per-equipment
  history page, and earlier card revisions kept readable.)
- (Built 2026-12-11: renaming departments and work centers; changing a due date.)
- Retiring departments and work centers (needs the owner's rule for what happens to the people,
  machines and open tasks inside).
- Audit log retention and export; an Administrator unlocking a locked login early.
- Append-only corrections to completion records.
- A production retention policy for records.
- Inspections, spot checks, analytics (from the original plan).
- Divisions (postponed from the original plan).
- From Step 4: parent/child equipment, categories, custom fields, barcodes, photos, parts,
  bulk import.

## Planned: scale and deployment
Status: **PARTLY DONE (2026-12-10).** Added 2026-11-11. The scale target is tested and bulk
import and password reset are built; the table below says what is still only planned.

**Scale target (planned):** TorqueBook must eventually support 300-1000 users per business.

**Design rules that follow from the target (apply to new features from Step 4 on):**
- Lists that grow with the business (equipment, users, the organization page) are paginated
  and searchable.
- Database indexes on `business_id` and on the department and work center foreign keys.
- No query loads a whole table into memory; scope and search are applied in the database query.

**Required before any real deployment (all planned, none implemented):**
| Requirement | Status |
|---|---|
| PostgreSQL instead of H2 | Built 2026-12-11 as an added profile (`postgres`); the whole workflow is tested on a real PostgreSQL 18. H2 remains for the demo and tests |
| Bulk user import | Built 2026-12-10 (`/admin/users/import`), automated tests; awaiting owner verification |
| Password reset | Built 2026-12-10 (step 9: an Administrator sets a temporary password; no e-mail) |
| Load testing to confirm 1000 users | Done 2026-12-10 on H2, one server, one laptop (see "Scale check, 2026-12-10"). To repeat on PostgreSQL and the real server before deployment |
| Removing the demo users | Not needed for `local` / `postgres`: demo users exist only with the `dev` profile (2026-11-29). The seeder class itself stays for the demo |

## Security requirements
Status: **MOSTLY DONE; each row says where it stands.** Added 2026-11-11 after a security
review of steps 1-4A against the OWASP Top 10. (Until 2026-12-11 this header still said
"planned, not implemented", which the rows below had long overtaken.)

### Belongs in Part D or later MVP steps (planned)
| Requirement | Where |
|---|---|
| Every new route that takes an ID (equipment, later tasks) checks the record is in the user's business AND scope on the server, returns 404 otherwise, and has a test that tries another department's and another business's ID | Equipment: done 2026-11-13 (Parts B2, C2, C3). Task cards and tasks: done 2026-11-13 (Step 5). Assignment (task and user ids): done 2026-11-14 (Step 6). Completion (task id): done 2026-11-15 (Step 7). History (record id): done 2026-11-29 (Step 8). Still applies to every later step |
| Registering or editing equipment checks the caller's role and that the target work center is in their scope | Done 2026-11-13 (Parts C1, C2): the checks are inside `EquipmentService` |
| IDs chosen in forms (work center, department) are re-checked on the server; a hidden or disabled option in the page is never the control | Organization page: done in Part D (2026-11-12). Equipment: done 2026-11-13 (Parts C1, C2) |
| Scope and search are applied in the database query; page size and search length are capped on the server; `%` and `_` in search text are escaped | Organization pages: done in Part D (2026-11-12). Equipment: done 2026-11-13 (Part B1) |
| `OrgService` reports "duplicate" only when the unique constraint really failed (as `EquipmentService` already does) | Done in Part D (2026-11-12) |
| Any new SQL uses bound parameters only; no SQL built by joining strings | Every step |
| Templates use escaped output only (`th:text`); `th:utext` is not used | Every step |
| Every state-changing action is a POST form with a CSRF token; no changes through GET links | Every step |
| A role change or disabled account takes effect without waiting for the user to log in again | Done 2026-12-10 (step 9); a password change does the same since 2026-12-11 |
| Password rules (minimum length, no reuse of the username) | Done 2026-12-10 (step 9) |
| Maintenance completion and assignment record who did it and when, from the stored account | Assignment: done 2026-11-14 (Step 6). Completion: done 2026-11-15 (Step 7); the form sends only the notes |
| Own error pages for 404 and 500 that show no technical detail | 404 page added 2026-11-13 (Part B2). 500 page added 2026-11-29, tested against the real server |

### Required before any real deployment (planned)
| Requirement | Status |
|---|---|
| HTTPS only, with the session cookie marked Secure and SameSite, and HSTS | Built 2026-12-11 as the optional `https` profile (self-signed certificate), tested over real TLS. Still open: a certificate from a real authority and redirecting plain HTTP, for a server on the internet |
| Account lockout and rate limiting on login | Basic version done 2026-11-29 (security review C1): per username, in memory. Per-address limits and a store shared by several servers are still planned |
| Audit logs (logins, failed logins, permission denials, changes to data) | Done 2026-12-10 (step 14). Retention and export still planned |
| Secrets management (database password and any keys outside the code and the repository) | Done for this size: all secrets come from the git-ignored `.env` (2026-12-10, extended 2026-12-11 to the keystore password). A secrets service is not used |
| Removing the demo users and the demo seeder | Demo users are created only with the `dev` profile (2026-11-29). The seeder stays in the code for the demo |
| PostgreSQL with a least-privilege database user (no schema-owner rights for the app) | PostgreSQL: built 2026-12-11. Least-privilege user: **still planned** (the app user owns its tables so that Flyway can create them) |
| Backups, with a tested restore | Built 2026-12-11: automatic for `local` (restore tested in `BackupTests`), `backup-postgres.sh` for PostgreSQL (restore tried by hand). Copies off the computer are still the owner's job |
| Remove the unused H2 console dependency | Done 2026-11-29 (security review B2) |
| A supported long-term Java version | Done 2026-11-12 (Java 25 LTS) |
| A dependency vulnerability scan in the build | Planned, not implemented |
| Database schema managed by migration scripts, not generated at startup | Done 2026-12-11 (Flyway; Hibernate set to `validate`) |

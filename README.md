# TorqueBook (working name)

> **Work in progress: status "in development".** Everything planned is built and 1,374 automated
> tests pass, but the owner has not yet verified steps 4 onward by hand, which is the last
> step before the label "MVP". See **Status** below and `docs/OWNER_CHECKLIST.md`.
> Why things were built the way they were: `docs/STUDY_GUIDE.md`.

An original web-based maintenance management system (CMMS) for small businesses such as auto
shops and maintenance shops. It schedules, assigns, tracks and records preventive
maintenance. Users log in through a browser; nothing to install. All sample data is
fictional.

**Goal:** working prototype by **December 2026**.

**Status:** in development. Steps 1-3 (login, backend role permissions, organizational
structure) are verified by the owner in the browser (Step 3 on 2026-11-12). **Everything after
that is built and awaiting Joel's browser verification** (`docs/OWNER_CHECKLIST.md`):
equipment (4), task cards and scheduling (5), assignment (6), completion and dashboard (7),
maintenance history (8), user account management (9), history per machine (10), automatic
next task (11), task card create / revise / retire with kept revisions (12), a database that
survives a restart with first-administrator setup (13), the audit log (14), and on 2026-12-11:
renaming departments and work centers, changing a due date, a stylesheet, versioned database
scripts (Flyway), PostgreSQL support, optional HTTPS and automatic backups, and the calculators
(an expression calculator with a personal history, four workshop torque calculators, a graph
page; outside the original MVP list, to try with `docs/CALCULATOR_CHECK.md`).

Evidence: 1,374 automated tests pass on Java 25 (`./mvnw clean test`, 2026-12-19), including one
that runs the whole workflow on a real PostgreSQL in Docker, one that talks to the server over
real HTTPS, and one that restores a backup.
**Scale:** tested with 1,000 accounts in one business (every page as every role, plus a load
test of 1,000 people logging in on the real server, 0 errors), on H2 and one server; see
REQUIREMENTS.md, "Scale check, 2026-12-10". Claude also ran the real server and clicked
through the pages (2026-12-10 with curl, 2026-12-11 in a browser); that is Claude's check, not
the owner's verification. The project is not labelled MVP until Joel has verified it in the
browser. To rehearse the December demo, see `docs/DEMO_SCRIPT.md`. Security review:
`SECURITY_REVIEW.md`.

## Hierarchy
Business > Departments > Work Centers (teams) > Users. (Divisions are postponed; see
REQUIREMENTS.md.) Every row stores a business id so more than one business can use it
later; the MVP supports one business.

## Roles
| Role | Scope |
|---|---|
| Administrator | Own business only: everything inside their own business, never another business's data |
| Department Manager | Own department |
| Work Center Supervisor | Own work center |
| Technician | Own assigned maintenance |

Authentication identifies the user; authorization decides what they may do. Role and scope
come from the stored account and are enforced by the backend.

## Permission matrix (DRAFT, awaiting owner approval)
See REQUIREMENTS.md for the full table with proposed defaults. Y = yes within scope,
N = no. Items marked * were TBD in the original draft and are proposals.

| Capability | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| View maintenance org-wide | Y | N | N | N |
| View maintenance in own department | Y | Y | N | N |
| View maintenance in own work center | Y | Y | Y | N |
| View assigned maintenance | Y | Y | Y | Y |
| Record completed maintenance | Y* | N* | Y | Y |
| Schedule maintenance (approved 2026-11-12) | Y | Y, own department | Y, own work center | N |
| Assign maintenance | Y | Y* | Y | N |
| Create a department | Y | N | N | N |
| Create a work center (added in step 3) | Y | N | N | N |
| View equipment (approved 2026-11-11) | Y, own business | Y, own department | Y, own work center | Only equipment with an open task assigned to them |
| Register equipment | Y | Y, own department | N | N |
| Edit or move equipment | Y | Y, own department | N | N |
| Retire equipment | Y | N | N | N |
| Create or revise a task card | Y | N* | N | N |
| Trigger a quality inspection (post-MVP) | Y | Y* | N | N |
| Record a spot check (post-MVP) | Y | Y* | Y | N |
| Manage user accounts and roles | Y* | N | N | N |
| View the audit log (added 2026-12-10, step 14) | Y* | N | N | N |

Enforcement note: the table is enforced by role in the backend. Department / work-center scope is enforced for the organization pages, equipment, tasks, assignment, completion, the dashboard and the maintenance history. A Technician may record completion only on a task assigned to them; a Supervisor on any open task in their own work center. History follows the work center where the work was done; a Technician sees only work they completed. See REQUIREMENTS.md, "Scope checks still to add".

## Seeded demo organization (fictional)
Departments: Shop Floor (work centers Bay A, Bay B) and Facilities (work center Building Systems).
demo.admin: none (org-wide) | demo.manager: Shop Floor | demo.supervisor and demo.tech: Shop Floor / Bay A | demo.tech.bayb: Shop Floor / Bay B | demo.tech.facilities: Facilities / Building Systems.

Seeded equipment (fictional, matches sample task cards TC-001 to TC-004):
| Code | Name | Model | Work center |
|---|---|---|---|
| EQ-001 | Shop Air Compressor | AC-200 | Bay A |
| EQ-002 | Backup Generator | BG-50 | Building Systems |
| EQ-003 | Ventilation Fan | VF-12 | Building Systems |
| EQ-004 | Hydraulic Pump | HP-7 | Bay B |

## Stack and version choice
Java 25 (LTS), Spring Boot **4.1.2**, Spring Security, Spring Data JPA, Thymeleaf (one plain stylesheet, no JavaScript), JUnit 5, Maven (`./mvnw`), Flyway. Databases: H2 (demo, tests, single computer) and PostgreSQL 18 (many users).

Why 4.1.2: it is the current stable release offered by start.spring.io (2026-10-31). Spring Boot 3.5's open-source support ended in June 2026, and 4.x changed starter names and Security APIs, so the project follows 4.x conventions (e.g. `spring-boot-starter-webmvc`).
Java: the project started on Java 24 (a short-lived release that no longer gets updates) and moved to Java 25, a long-term-support release, on 2026-11-12. All tests pass on Java 25.

## Run it

Two ways. From the source code (below), which needs nothing but Java 25. Or as a **release**:
`./make-release.sh` runs every test and writes `dist/torquebook-<version>.zip`, a folder with
the packaged program, a start script, the settings example, the licences of the libraries
and its own instructions (`release/INSTALL.md`). That zip is what a shop gets: it runs with
Java alone, without the source code or Maven. Checked 2026-12-19 by unpacking it in an empty
folder and running it with a data file, on PostgreSQL, over HTTPS and as the demo.

Every push to GitHub runs all tests there (`.github/workflows/tests.yml`).

### The demo (fictional data, resets on every start)
```bash
./mvnw spring-boot:run
```
Then open http://localhost:8080 . The database is in memory, so it resets on every start.

`./mvnw spring-boot:run` (and `./mvnw test`) turn on the **`dev` profile**, which creates the demo
users below. Started any other way, the app creates **no** demo users and logs a warning saying so.
This keeps the published demo passwords off any real installation (see `SECURITY_REVIEW.md`, B1).

### With your own data, kept across restarts (the `local` profile, step 13)
1. Copy `.env.example` to `.env` (git ignores `.env`) and fill in a database password and the
   username and temporary password of the first Administrator.
2. Start it:
```bash
./run-local.sh
```
3. Open http://localhost:8080 and log in as that Administrator. You must choose a new password
   at once. Then create departments, work centers, users, equipment and task cards in the pages.

The data is the file `data/torquebook.mv.db` (git-ignored). There are no demo users in this
mode. The first-Administrator settings are used only while the database has no accounts;
afterwards they are ignored and can be deleted from `.env`.

**Backups are automatic in this mode:** a zip of the whole database is written to `backups/`
(git-ignored) at every start and every day at 12:30; the newest 14 are kept. To restore: stop
TorqueBook, unzip the chosen file into `data/` (replacing `torquebook.mv.db`), start again.
The backups are on the same disk as the data, so copy the folder somewhere else now and then.

### On PostgreSQL, for many users (the `postgres` profile)
Needs Docker. Fill in `.env` as above, then:
```bash
docker compose up -d db
```
```bash
./run-postgres.sh
```
The tables are created by the scripts in `src/main/resources/db/migration` (Flyway). For a
backup, run `./backup-postgres.sh` (the file's first lines say how to restore).

### HTTPS (optional, with `local` or `postgres`)
Without HTTPS, use TorqueBook only from the computer it runs on. To turn HTTPS on: set
`TORQUEBOOK_KEYSTORE_PASSWORD` in `.env`, run `./make-certificate.sh` once, set
`TORQUEBOOK_HTTPS=true`, and start as usual. The address becomes https://localhost:8443 . The
certificate is self-signed, so the browser warns the first time; a server reached from the
internet needs a certificate from a real authority, which is not set up here.

## Demo scenarios (three fictional businesses)
The demo can be started as a car repair shop (default), a collision repair shop or a
telecommunications network operator. Same application, same six demo users, different
fictional data:

```
./run-demo.sh              # car repair shop
./run-demo.sh collision    # collision repair and refinish shop
./run-demo.sh telecom      # telecommunications network operator
```

What each one shows, a two-minute walk-through, and what TorqueBook does not do in each:
[docs/SCENARIOS.md](docs/SCENARIOS.md). The user table below lists the work centers of the
default scenario; in the other two the same users sit in that scenario's work centers.

## A simulated body shop with half a year of data
`./run-simulation.sh` plays 26 weeks of an invented collision repair shop (35 machines, 20
task cards, 14 people, about 250 signed-off tasks) through the real rules and opens the
result in the browser. What it showed, and the logins: [docs/SIMULATION.md](docs/SIMULATION.md).

## Demo users (LOCAL DEMO ONLY, `dev` profile only, fictional, fake passwords, stored as BCrypt hashes)
| Username | Password | Role |
|---|---|---|
| demo.admin | demo-only-admin-pw | Administrator |
| demo.manager | demo-only-manager-pw | Department Manager |
| demo.supervisor | demo-only-supervisor-pw | Work Center Supervisor |
| demo.tech | demo-only-tech-pw | Technician (Bay A) |
| demo.tech.bayb | demo-only-tech-bayb-pw | Technician (Bay B) |
| demo.tech.facilities | demo-only-tech-facilities-pw | Technician (Building Systems) |

Seeded task cards and sample tasks (fictional). An Administrator can add, revise and retire cards (step 12). Sample tasks get due dates relative to the day the app starts, so there is always overdue and upcoming work:
| Machine | Card | Due |
|---|---|---|
| EQ-003 Ventilation Fan | TC-003 | 10 days ago (overdue) |
| EQ-004 Hydraulic Pump | TC-004 | 3 days ago (overdue) |
| EQ-001 Shop Air Compressor | TC-001 | in 5 days |
| EQ-002 Backup Generator | TC-002 | in 30 days |

All four sample tasks start open and unassigned. Each work center has at least one Technician, so every sample task can be assigned and completed in the demo.

Time zone: one setting, `torquebook.time-zone` in `src/main/resources/application.properties`, decides "today", "overdue" and the times shown. It is `system` (the computer's own zone) unless changed to a zone name such as `America/Chicago`.

## What the app does (pages)
| Page | Who | What |
|---|---|---|
| Dashboard | everyone | Overdue, due soon, assigned to me, within the user's scope |
| Organization | Administrator, Manager, Supervisor | Departments, work centers, people; the Administrator creates and **renames** departments and work centers |
| Equipment | by scope | Register, edit, move, retire; each machine has its own **maintenance history** page |
| Task cards | everyone reads; Administrator manages | The procedure for one kind of maintenance. **New**, **Revise** (every earlier revision stays readable), **Retire** / make active again |
| Tasks, My tasks | by scope | Schedule, assign, **change the due date**, cancel, record completion. Completing a task **schedules the next one automatically** from the card's frequency |
| History | by scope | Completed maintenance, read-only, with a link to the exact card revision that was followed |
| Users | Administrator | Create accounts with a temporary password, **import many at once** (one person per line, up to 250 per paste), change role and placement, disable / enable, reset a password |
| Audit log | Administrator | Logins, failed logins, refused requests and every change to data; cannot be edited |
| Calculator | everyone | Three pages. **Expression calculator**: type `(2+3)*4` or `sin(30)`, radians or degrees; each person has their own history. **Workshop torque calculators**: unit conversion, extension or crowfoot correction, torque multiplier, force × lever arm; every result shows its formula and the working. **Graph**: a function of x drawn on the server, with zoom links |
| Change password | everyone | Own password; forced after a temporary password. A change or reset logs the account out everywhere else |

Torque calculators: **the manufacturer's specification is always the authority.** The
calculators are an aid for checking arithmetic; they show the formula used so a result can be
verified by hand.

Password rules: at least 10 characters, at most 72 bytes, must not contain the username.

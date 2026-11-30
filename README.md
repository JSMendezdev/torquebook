# TorqueBook (working name)

> **Work in progress: this project is in development and not finished.** All eight planned
> build steps exist and the automated tests pass, but the owner has not yet verified the
> later steps by hand, and the app is not ready for real use: it has no HTTPS, no way to
> create real accounts, and only an in-memory demo database. See **Status** below and the
> deployment blockers in `SECURITY_REVIEW.md`.

An original web-based maintenance management system (CMMS) for small businesses such as auto
shops and maintenance shops. It schedules, assigns, tracks and records preventive
maintenance. Users log in through a browser; nothing to install. All sample data is
fictional.

**Goal:** working prototype by **December 2026**.

**Status:** in development. **Step 8 built, awaiting Joel's browser verification.** **Step 7 built, awaiting Joel's browser verification.** **Step 6 built, awaiting Joel's browser verification.** **Step 5 built, awaiting Joel's browser verification.** **Step 4 built, awaiting Joel's browser verification.** Steps 1-3 (login, backend role permissions, organizational structure) are verified by the owner in the browser (Step 3 on 2026-11-12). Step 4 (equipment), Step 5 (four fixed task cards, manual scheduling), Step 6 (assignment, My tasks, Technician sees own assigned work), Step 7 (recording completion, dashboard) and Step 8 (maintenance history) are built and covered by automated tests. Evidence: 704 automated tests pass on Java 25 (`./mvnw test`, 2026-11-29). Claude also ran the app and clicked through Steps 4-8 as every demo user on 2026-11-29 and found no bugs; that is Claude's check, not the owner's verification. All eight MVP build steps are now built. The project is not labelled MVP until Joel has verified Steps 4-8 in the browser. To rehearse the December demo, see `docs/DEMO_SCRIPT.md`. A security review with fixes was done on 2026-11-29: see `SECURITY_REVIEW.md` (704 tests pass after it).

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
Java 25 (LTS), Spring Boot **4.1.2**, Spring Security, Spring Data JPA, Thymeleaf, JUnit 5, Maven (`./mvnw`), H2 (in memory for now).

Why 4.1.2: it is the current stable release offered by start.spring.io (2026-10-31). Spring Boot 3.5's open-source support ended in June 2026, and 4.x changed starter names and Security APIs, so the project follows 4.x conventions (e.g. `spring-boot-starter-webmvc`).
Java: the project started on Java 24 (a short-lived release that no longer gets updates) and moved to Java 25, a long-term-support release, on 2026-11-12. All tests pass on Java 25.

## Run it
```bash
./mvnw spring-boot:run
```
Then open http://localhost:8080 . The database is in memory, so it resets on every start.

`./mvnw spring-boot:run` (and `./mvnw test`) turn on the **`dev` profile**, which creates the demo
users below. Started any other way (for example a packaged jar, or the IDE's Run button without
`--spring.profiles.active=dev`), the app creates **no** demo users and logs a warning saying so.
This keeps the published demo passwords off any real server (see `SECURITY_REVIEW.md`, B1).

## Demo users (LOCAL DEMO ONLY, `dev` profile only, fictional, fake passwords, stored as BCrypt hashes)
| Username | Password | Role |
|---|---|---|
| demo.admin | demo-only-admin-pw | Administrator |
| demo.manager | demo-only-manager-pw | Department Manager |
| demo.supervisor | demo-only-supervisor-pw | Work Center Supervisor |
| demo.tech | demo-only-tech-pw | Technician (Bay A) |
| demo.tech.bayb | demo-only-tech-bayb-pw | Technician (Bay B) |
| demo.tech.facilities | demo-only-tech-facilities-pw | Technician (Building Systems) |

Seeded task cards and sample tasks (fictional). The four cards TC-001 to TC-004 are fixed in the MVP. Sample tasks get due dates relative to the day the app starts, so there is always overdue and upcoming work:
| Machine | Card | Due |
|---|---|---|
| EQ-003 Ventilation Fan | TC-003 | 10 days ago (overdue) |
| EQ-004 Hydraulic Pump | TC-004 | 3 days ago (overdue) |
| EQ-001 Shop Air Compressor | TC-001 | in 5 days |
| EQ-002 Backup Generator | TC-002 | in 30 days |

All four sample tasks start open and unassigned. Each work center has at least one Technician, so every sample task can be assigned and completed in the demo.

Time zone: one setting, `torquebook.time-zone` in `src/main/resources/application.properties`, decides "today", "overdue" and the times shown. It is `system` (the computer's own zone) unless changed to a zone name such as `America/Chicago`.

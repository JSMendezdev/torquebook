# TorqueBook (working name)

An original web-based maintenance management system (CMMS) for small businesses such as auto
shops and maintenance shops. It schedules, assigns, tracks and records preventive
maintenance. Users log in through a browser; nothing to install. All sample data is
fictional.

**Goal:** working prototype by **December 2026**.

**Status:** in development. **Step 4 built, awaiting Joel's browser verification.** Steps 1-3 (login, backend role permissions, organizational structure) are verified by the owner in the browser (Step 3 on 2026-11-12). Step 4 (equipment: scoped list, detail, shared navigation header, register, edit and move, retire) is built and covered by automated tests only. Evidence: 362 automated tests pass on Java 25 (`./mvnw test`, 2026-11-13). Two equipment rules wait for Step 5D because tasks do not exist yet: blocking a move while open tasks exist, and cancelling open tasks on retirement. NOT done: task cards, tasks, assignment, completion, history (steps 5-8). This is not an MVP yet.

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
| Assign maintenance | Y | Y* | Y | N |
| Create a department | Y | N | N | N |
| Create a work center (added in step 3) | Y | N | N | N |
| View equipment (approved 2026-11-11) | Y, own business | Y, own department | Y, own work center | Only equipment on maintenance assigned to them (none until Step 6) |
| Register equipment | Y | Y, own department | N | N |
| Edit or move equipment | Y | Y, own department | N | N |
| Retire equipment | Y | N | N | N |
| Create or revise a task card | Y | N* | N | N |
| Trigger a quality inspection (post-MVP) | Y | Y* | N | N |
| Record a spot check (post-MVP) | Y | Y* | Y | N |
| Manage user accounts and roles | Y* | N | N | N |

Enforcement note: the table is enforced by role in the backend. Department / work-center scope is enforced for the organization page only; scope for equipment, assignment and completion comes with those features. See REQUIREMENTS.md, "Scope checks still to add".

## Seeded demo organization (fictional)
Departments: Shop Floor (work centers Bay A, Bay B) and Facilities (work center Building Systems).
demo.admin: none (org-wide) | demo.manager: Shop Floor | demo.supervisor and demo.tech: Shop Floor / Bay A.

Seeded equipment (fictional, matches sample task cards TC-001 to TC-004; no pages show it yet):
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

## Demo users (LOCAL DEMO ONLY, fictional, fake passwords, stored as BCrypt hashes)
| Username | Password | Role |
|---|---|---|
| demo.admin | demo-only-admin-pw | Administrator |
| demo.manager | demo-only-manager-pw | Department Manager |
| demo.supervisor | demo-only-supervisor-pw | Work Center Supervisor |
| demo.tech | demo-only-tech-pw | Technician |

The four task cards (TC-001 to TC-004) are not seeded yet; they arrive with build step 5.


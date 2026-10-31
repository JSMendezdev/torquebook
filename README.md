# TorqueBook (working name)

An original web-based maintenance management system (CMMS) for small businesses such as auto
shops and maintenance shops. It schedules, assigns, tracks and records preventive
maintenance. Users log in through a browser; nothing to install. All sample data is
fictional.

**Goal:** working prototype by **December 2026**.

**Status:** planning (no code yet; documents only).

## Hierarchy
Business > Departments > Work Centers (teams) > Users. (Divisions are postponed; see
REQUIREMENTS.md.) Every row stores a business id so more than one business can use it
later; the MVP supports one business.

## Roles
| Role | Scope |
|---|---|
| Administrator | Whole business (program owner) |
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
| Create or revise a task card | Y | N* | N | N |
| Trigger a quality inspection (post-MVP) | Y | Y* | N | N |
| Record a spot check (post-MVP) | Y | Y* | Y | N |
| Manage user accounts and roles | Y* | N | N | N |

## Planned stack
Java, Spring Boot, Spring Security, Spring Data JPA, Thymeleaf, JUnit, Maven, H2.

## Demo users
Not created yet. When added they will be fictional, local-demo-only accounts with obviously
fake passwords, stored hashed.

# CLAUDE.md — Rules for working on TorqueBook

TorqueBook (working name) is an original maintenance management web app (CMMS) for small
businesses such as auto shops. It is inspired by the owner's Navy experience but must NOT
use the name SKED, Navy branding, or real military procedures, equipment names or data.
Use generic role names and "maintenance task cards". All sample data is fictional.

## About the owner
- B.S. Computer Science student. Strong: C++, SQL, Java. Weaker: Python. Knows no JavaScript.
  New to Spring Boot.
- Must be able to understand and defend all code in an interview. Explain Spring concepts in
  plain language, comparing them to Java/C++ ideas (e.g. beans ~ objects the framework
  constructs for you; dependency injection ~ passing collaborators via constructor).
- Works in 30-minute sessions (Thu, Sat, Sun). Each session: one small task, one concrete
  deliverable, a clear completion check. Coursework comes first. Target: working prototype by
  December 2026.
- Workflow: Claude builds; the owner approves key decisions and tests. Ask only when an
  essential decision is unresolved.

## Rules
1. **Never mark anything complete without passing tests.** If something fails, stop and write
   the error down (in `docs/ERRORS.md`) instead of working around it.
2. **Explain key decisions in plain language**, briefly, as they are made.
3. **Small Git commits with conventional messages** (`feat:`, `fix:`, `test:`, `docs:`,
   `chore:`, `refactor:`). One commit per step.
4. **No secrets in code.** No real credentials or real company data. Configuration secrets go
   in environment variables / `.env` (git-ignored). Demo passwords are obviously fake, stored
   hashed, and documented as local demo only.
5. **Keep scope to the MVP.** Do not add features that were not asked for.
6. **Label project status only with evidence.** Allowed labels: idea, planning,
   in development, MVP, deployed. Evidence = passing tests / running build.
7. **Authorization is enforced in the backend.** Role and scope (department, work center) come
   from the stored account, never from the client.
8. **Every business-owned row carries a `business_id`** (multi-business later; MVP = one).
9. **Requirement changes are never silent.** Record them in REQUIREMENTS.md
   "Requirement changes".

## Stack
Java + Spring Boot, Spring Security, Spring Data JPA, Thymeleaf (server-rendered, no
JavaScript), JUnit 5, Maven (via the project's `mvnw` wrapper). Database: H2 for the
prototype. Java target: 25 LTS (Temurin; moved from 24 on 2026-11-12).

## MVP build order (keep this order)
1 authentication, 2 role-based permissions, 3 organizational structure, 4 equipment
registration, 5 task creation, 6 task assignment, 7 completion tracking and dashboard,
8 maintenance history. Inspections, spot checks and analytics are NOT in the MVP.

Added outside the MVP list on the owner's request (2026-12-11): the calculators (package
`calc`, pages under `/calculator`). The owner commits this work himself: for the calculators,
Claude makes no commits and adds no co-author line.

## Input validation rules
Full text in REQUIREMENTS.md ("Input validation rules"). Summary:
- Department and work center names: trim leading/trailing spaces; reject empty or
  whitespace-only; reject over 100 characters; reject a duplicate name within the same business
  (case-insensitive).
- Equipment (changed 2026-11-11): the name and the equipment code follow the trim / empty /
  100-character rules. Only the equipment CODE must be unique per business (case-insensitive).
  Equipment NAMES may repeat, because shops have identical machines in different bays.
- Enforce in application code AND in the database (NOT NULL, length limit, unique constraint
  on business_id plus the lower-case key of the unique field).
- Every feature that accepts text input must include tests for these cases. A text-input
  feature without them is not complete.

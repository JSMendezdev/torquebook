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

## Core workflow
A user finds an equipment item, checks its maintenance due date, and records completed
maintenance. Starting fields (not final): equipment name/ID, maintenance task, due date,
status, completion notes. Schema not final.

## MVP build order
1 authentication, 2 role-based permissions, 3 organizational structure, 4 equipment
registration, 5 task creation, 6 task assignment, 7 completion tracking and dashboard,
8 maintenance history. Later (not MVP): inspections, spot checks, analytics.

## Permission matrix (PROPOSED, awaiting approval)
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

## Input validation rules
Added 2026-10-31. Applies to department names now, and to work center and equipment names
when those features are built.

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

## Scope checks still to add
Build step 2 (2026-10-31) enforced the ROLE part of the permission table (`RolePermissions`).
Build step 3 (2026-10-31) added department and work-center SCOPE for viewing the organization
structure (`OrgScope`, used by the /org page): Administrator = whole business; Department
Manager = own department and its work centers/people; Supervisor = own work center and its
people; Technician = no org view; users without the assignment their scope needs see nothing;
nobody ever sees another business. `OrgScope.canAccessDepartment/canAccessWorkCenter` are the
checks later features must reuse.

Still NOT enforced (the data does not exist yet):
- **Step 4 (equipment):** equipment access scoped by department / work center.
- **Step 6 (assignment):** "assigned maintenance" means assigned to the logged-in user; a
  Supervisor may assign only within their work center, a Department Manager only within their
  department (use `OrgScope`).
- **Step 7 (completion):** a Technician may record completion only on maintenance assigned to
  them; a Supervisor only within their work center.
- Post-MVP: inspection and spot-check scope for Department Manager / Supervisor.
Until these are added, no scoped feature may be built before its scope check.

## Build step 3 notes (2026-10-31)
- "Create a work center" was added as its own permission, `CREATE_WORK_CENTER`, Administrator
  only, as instructed. It is not in the original approved table; see the matrix below.
- Name rules (Input validation rules) apply to departments and work centers; work center names
  are unique per business (not only per department).
- Database enforcement also includes a CHECK that the name is non-empty and already trimmed.

## Equipment and work-center permissions (PROPOSED, not coded, awaiting approval)
| Capability | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| Create a work center | Y (coded) | N | N | N |
| Rename / retire a work center | Y | N | N | N |
| Register equipment | Y | Y, own department | N | N |
| Edit / retire equipment | Y | Y, own department | N | N |
| View equipment | Y, all | Y, own department | Y, own work center | Only equipment on maintenance assigned to them |

## Planned: scale and deployment
Status: **PLANNED, NOT IMPLEMENTED.** Added 2026-11-11. Nothing in this section is built or
tested. Do not build infrastructure for it during the MVP; design new features so they do not
block it.

**Scale target (planned):** TorqueBook must eventually support 300-1000 users per business.

**Design rules that follow from the target (apply to new features from Step 4 on):**
- Lists that grow with the business (equipment, users, the organization page) are paginated
  and searchable.
- Database indexes on `business_id` and on the department and work center foreign keys.
- No query loads a whole table into memory; scope and search are applied in the database query.

**Required before any real deployment (all planned, none implemented):**
| Requirement | Status |
|---|---|
| PostgreSQL instead of H2 | Planned, not implemented |
| Bulk user import | Planned, not implemented |
| Password reset | Planned, not implemented |
| Load testing to confirm 1000 users | Planned, not implemented |
| Removing the demo users | Planned, not implemented |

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

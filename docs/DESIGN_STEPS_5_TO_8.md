# Design proposal: build steps 5 to 8

**Status: PROPOSAL. Nothing here is decided or built.** Written 2026-11-12 for the owner to
review. Every "open decision" lists a recommended default; none is chosen until the owner
says so. Steps 5-8 come after Step 4 Parts B and C (equipment pages), which are also not
built yet.

Sources: `REQUIREMENTS.md` (approved permission table, "Planned: scale and deployment",
"Security requirements", "Input validation rules") and the four sample task cards.

## Rules that apply to every step (already agreed)

- **Scale.** Every list is paginated (25 rows) and searchable; scope and search are in the
  database query; no query loads a whole table; indexes on `business_id` and the foreign keys
  used for scope. `RepositoryBoundsTests` already enforces the page limit.
- **Security.** Every route that takes an ID checks business and scope on the server and
  returns 404 when out of scope, with tests that send another department's and another
  business's ID. Changes are POST forms with a CSRF token. Output is escaped. Role and scope
  come from the stored account.
- **Validation.** Every text input: trim, reject empty where required, length limit, enforced
  in code and in the database, with tests for each case.
- **Data.** Every table has `business_id`. Nothing is hard-deleted.

How scope works for maintenance: a task belongs to one piece of equipment, and equipment
belongs to one work center. So "may this user see this task?" is answered by
`OrgScope.canAccessWorkCenter` on the equipment's work center, plus "assigned to me" for a
Technician.

Approved permission rows these steps finally use (from `RolePermissions`):

| Permission | Admin | Dept Manager | Supervisor | Technician |
|---|---|---|---|---|
| VIEW_ORG_WIDE / VIEW_DEPARTMENT / VIEW_WORK_CENTER | all | own department | own work center | - |
| VIEW_ASSIGNED | Y | Y | Y | Y |
| MANAGE_TASK_CARDS | Y | N | N | N |
| ASSIGN_MAINTENANCE | Y | Y, own department | Y, own work center | N |
| RECORD_COMPLETION | Y | N | Y | Y |

---

## Step 5: task creation

Two different things are created in this step, and it helps to keep the words apart:
- A **task card** is the reusable procedure (TC-001: steps, tools, safety).
- A **maintenance task** is one scheduled job: "do TC-001 on machine EQ-001 by 30 November".

### Entities (proposed)

**`task_card`**
| Field | Type | Rule |
|---|---|---|
| `id` | PK | |
| `business_id` | FK | NOT NULL, indexed (leads the unique constraint) |
| `card_code`, `code_key` | VARCHAR(100) | Required, trimmed, unique per business ignoring case (e.g. TC-001) |
| `title` | VARCHAR(100) | Required, trimmed; not unique |
| `applies_to` | VARCHAR(100) | Optional free text, e.g. "Model AC-200 shop air compressor" |
| `frequency` | enum | WEEKLY, MONTHLY, QUARTERLY, SEMIANNUAL, ANNUAL |
| `estimated_minutes` | INT | Required, 1 to 1440 |
| `tools`, `materials`, `safety` | VARCHAR(1000) each | Optional text |
| `revision` | INT | Starts at 1, goes up by 1 on each revise |
| `status` | enum | ACTIVE, RETIRED (retire, never delete) |

**`task_card_step`**
| Field | Type | Rule |
|---|---|---|
| `id` | PK | |
| `task_card_id` | FK | NOT NULL, indexed |
| `step_number` | INT | 1..n, unique with `task_card_id` |
| `instruction` | VARCHAR(500) | Required, trimmed |

**`maintenance_task`**
| Field | Type | Rule |
|---|---|---|
| `id` | PK | |
| `business_id` | FK | NOT NULL |
| `equipment_id` | FK | NOT NULL, indexed |
| `task_card_id` | FK | NOT NULL, indexed |
| `due_date` | DATE | NOT NULL |
| `status` | enum | OPEN, COMPLETED, CANCELLED. "Overdue" is not stored; it is OPEN with a due date before today |
| `created_by_user_id`, `created_at` | FK, TIMESTAMP | NOT NULL, set by the server |
| `version` | INT | Optimistic lock (see Step 7) |
| assignment fields | | Added in Step 6 |

Indexes: (`business_id`, `status`, `due_date`) for dashboards and lists; `equipment_id`;
`task_card_id`.

**Seed data.** The four sample cards with their steps, tools, materials and safety text:
TC-001 (AC-200, monthly, 30 min, 8 steps), TC-002 (BG-50, quarterly, 60 min, 7 steps),
TC-003 (VF-12, quarterly, 40 min, 8 steps), TC-004 (HP-7, weekly, 15 min, 6 steps).

### Pages and routes (proposed)
| Route | What it does |
|---|---|
| `GET /task-cards` | Paged, searchable list of cards (code or title) |
| `GET /task-cards/{id}` | Card detail with numbered steps |
| `GET /task-cards/new`, `POST /task-cards` | Create a card |
| `GET /task-cards/{id}/edit`, `POST /task-cards/{id}` | Revise a card (revision + 1) |
| `POST /task-cards/{id}/retire` | Retire a card |
| `GET /tasks` | Paged, scoped list of maintenance tasks; filter by status and due date |
| `GET /tasks/{id}` | Task detail: equipment, card steps, due date, status |
| `GET /tasks/new`, `POST /tasks` | Schedule a card on a machine with a due date |
| `POST /tasks/{id}/cancel` | Cancel an open task |

Without JavaScript, steps are typed in one text box, one step per line, and numbered by the
server.

### Permission and scope checks (proposed)
- Create, revise, retire a card: `MANAGE_TASK_CARDS` (Administrator), same business.
- View cards: see open decision 5.2.
- Schedule or cancel a task: see open decision 5.1. Scope: the equipment's work center must
  pass `OrgScope.canAccessWorkCenter`; the card must be ACTIVE and in the same business; the
  equipment must not be RETIRED.
- View tasks: Administrator all; Department Manager own department; Supervisor own work
  center; Technician none until Step 6 gives them "assigned to me".
- IDs in play: card id, task id, `equipmentId`, `taskCardId`. Each is checked for business and
  scope; out of scope returns 404.

### Planned tests
- Card rules: code and title trim/empty/100; code duplicate ignoring case; same code in
  another business allowed; minutes 0, negative, 1441 rejected; text over the limit rejected;
  the same rules straight against the database.
- Steps: blank lines ignored; numbering 1..n; a card with no steps rejected; step over 500
  rejected.
- Revise: revision goes up; steps replaced; retired card cannot be revised or scheduled.
- Task: due date required; retired equipment rejected; equipment or card from another business
  rejected.
- Routes: each role allowed or denied; another department's and another business's IDs return
  404; POST without CSRF rejected; anonymous redirected.
- Lists: paging, search, filters never widen scope.
- Seed: the four cards exist with the right step counts.

### Split into 30-minute parts
- **5A** Task card data, rules, database constraints, seed the four cards.
- **5B** Card list and detail pages (read only).
- **5C** Card create, revise and retire forms.
- **5D** Maintenance task data, scheduling service, scope checks.
- **5E** Task list, detail, schedule and cancel pages.

### Open decisions for Step 5
| # | Decision | Recommended default |
|---|---|---|
| 5.1 | Who may schedule (create) a maintenance task? The approved table has no row for it. | A new permission `SCHEDULE_MAINTENANCE` with the same holders as "Assign maintenance": Administrator, Department Manager (own department), Supervisor (own work center). |
| 5.2 | Who may read task cards? | Every logged-in user of the business may read ACTIVE cards; a Technician needs the steps to do the work. |
| 5.3 | How does a card relate to equipment? | The card has free text "applies to"; the real link is made when a task is scheduled. No enforced model match in the MVP. |
| 5.4 | Tools, materials, safety: text fields or separate tables? | One text field each. |
| 5.5 | Which frequencies? | Weekly, monthly, quarterly, semiannual, annual. |
| 5.6 | When a card is revised, what do old records show? | Keep one current version plus a `revision` number; each completion record stores the card code, title and revision it was done under. Full version history is postponed. |
| 5.7 | May the same card be open twice on the same machine? | No: at most one OPEN task per equipment and card. |
| 5.8 | Seed sample tasks as well as cards? | Yes: one open task per demo machine, with one overdue and one due this week, so the dashboard has something to show. |

---

## Step 6: task assignment

### Entities (proposed)
New fields on `maintenance_task`:
| Field | Rule |
|---|---|
| `assigned_to_user_id` | FK, nullable. Indexed with (`status`, `due_date`) for "my tasks" |
| `assigned_by_user_id` | FK, nullable |
| `assigned_at` | TIMESTAMP, nullable, set by the server |

No new table (see open decision 6.3).

### Pages and routes (proposed)
| Route | What it does |
|---|---|
| `GET /tasks/{id}/assign` | Form with a dropdown of eligible people (id and name only, capped at 200) |
| `POST /tasks/{id}/assign` | Assign or reassign (`userId`) |
| `POST /tasks/{id}/unassign` | Remove the assignee |
| `GET /tasks/mine` | "My tasks": paged list of OPEN tasks assigned to the logged-in user |

### Permission and scope checks (proposed)
- Assign, reassign, unassign: `ASSIGN_MAINTENANCE`, and the task's equipment work center must
  be in the caller's scope (Administrator any; Department Manager own department; Supervisor
  own work center).
- The assignee is checked on the server too: same business, enabled, eligible (open
  decisions 6.1 and 6.2). Both IDs, task and user, come from the browser and are both checked.
- Only OPEN tasks can be assigned.
- `GET /tasks/mine`: `VIEW_ASSIGNED`; the query filters on the logged-in user's id from the
  stored account.
- **Scope checks from earlier steps that become possible here:** a Technician can view a task
  only if it is assigned to them, and can view only equipment that is on a task assigned to
  them (recorded in REQUIREMENTS.md as waiting for Step 6).

### Planned tests
- Each role: allowed and denied; a Supervisor cannot assign in a sibling work center; a
  Department Manager cannot assign in another department; nobody reaches another business.
- Assignee rules: wrong work center, wrong role, disabled user, another business all rejected.
- IDs: another department's and another business's task id and user id return 404 or are
  rejected, and nothing changes.
- State: assigning a COMPLETED or CANCELLED task rejected; reassign replaces; unassign clears.
- "My tasks" shows only the caller's tasks; paging works; a Technician opening someone else's
  task gets 404.
- Technician equipment view: sees equipment on their tasks and nothing else.

### Split into 30-minute parts
- **6A** Assignment fields, service rules, tests.
- **6B** Assign form and "My tasks" page.
- **6C** Technician scope: own tasks and the equipment on them.

### Open decisions for Step 6
| # | Decision | Recommended default |
|---|---|---|
| 6.1 | Which roles can be given a task? | Roles that may record completion in that work center: Technician and Supervisor. |
| 6.2 | Must the assignee belong to the equipment's work center? | Yes. Cross-work-center help is postponed. |
| 6.3 | Keep a history of every reassignment? | No: store the current assignee, who assigned and when. A full assignment log is postponed. |
| 6.4 | May a Supervisor assign a task to themselves? | Yes. |
| 6.5 | One assignee or several? | One. |

---

## Step 7: completion tracking and dashboard

### Entities (proposed)
**`maintenance_record`**: one row per completed task, written once and never changed. Kept
separate from `maintenance_task` so history is never overwritten.

| Field | Rule |
|---|---|
| `id` | PK |
| `business_id` | FK, NOT NULL |
| `maintenance_task_id` | FK, NOT NULL, **unique**: a task can be completed once |
| `equipment_id` | FK, NOT NULL, indexed with `completed_at` |
| `work_center_id` | FK, NOT NULL: the work center at the time of the work (open decision 7.5) |
| `task_card_id` | FK, NOT NULL |
| `card_code`, `card_title`, `card_revision` | Copied from the card at completion |
| `completed_by_user_id` | FK, NOT NULL, from the stored account, indexed with `completed_at` |
| `completed_at` | TIMESTAMP, NOT NULL, server clock |
| `notes` | VARCHAR(2000), see open decision 7.2 |

There is no update or delete path for this table, in the code or in the pages.

Completing a task is one transaction: insert the record, set the task to COMPLETED, and (if
approved in 7.1) create the next task. Either all of it happens or none of it.

Two people pressing "complete" at once: the unique constraint on `maintenance_task_id` lets
only one record exist, and the `version` column on the task (optimistic locking) makes the
second save fail cleanly with a "already completed" message.

### Pages and routes (proposed)
| Route | What it does |
|---|---|
| `GET /tasks/{id}/complete` | Shows the card's steps, tools and safety text, and a notes box |
| `POST /tasks/{id}/complete` | Records the completion |
| `GET /dashboard` | Extended: counts and the next tasks, by role |

Dashboard content, all scoped in the query and paged:
- Administrator: counts for the business (overdue, due in 7 days, open) and the next due tasks.
- Department Manager: the same for their department.
- Supervisor: the same for their work center, plus unassigned tasks.
- Technician: their own tasks only.

### Permission and scope checks (proposed)
- Record completion: `RECORD_COMPLETION`.
  - Technician: only a task assigned to them.
  - Supervisor: tasks in their own work center (open decision 7.3).
  - Administrator: any task in the business, recorded under the Administrator's own name.
  - Department Manager: not allowed (approved table).
- Only OPEN tasks; equipment must not be RETIRED.
- The task id is checked for business and scope; out of scope returns 404.
- `completed_by` and `completed_at` are set by the server, never read from the form.

### Planned tests
- Each role allowed or denied, including a Department Manager denied and a Technician denied
  on a task assigned to someone else.
- Another department's and another business's task id return 404; nothing is written.
- Completing twice: the second attempt fails and exactly one record exists (service test and a
  database test of the unique constraint).
- Transaction: if any part fails, no record exists and the task is still OPEN.
- Notes: trimmed, length limit, required or optional per decision 7.2.
- Record content: card code, title and revision are the values at completion, and stay the
  same after the card is later revised.
- Next task (if approved): created once, with the right due date.
- Dashboard: counts per role match seeded data; "overdue" boundary on today's date; a
  Technician's dashboard never shows another person's task.

### Split into 30-minute parts
- **7A** `maintenance_record`, the completion service, transaction and double-completion tests.
- **7B** Completion form and confirmation.
- **7C** Dashboard counts and lists per role.
- **7D** Next-task creation, only if decision 7.1 is "yes".

### Open decisions for Step 7
| # | Decision | Recommended default |
|---|---|---|
| 7.1 | After a completion, create the next task automatically from the card's frequency? | Yes. This is what makes it preventive maintenance. Next due date = completion date + frequency. |
| 7.2 | Are completion notes required? | Optional, up to 2000 characters. |
| 7.3 | May a Supervisor complete any open task in their work center, or only tasks assigned to them? | Any open task in their work center. |
| 7.4 | Can a completion be corrected afterwards? | No edits in the MVP. Records are write-once; an "amendment" feature is postponed. |
| 7.5 | If equipment later moves to another work center, who sees its old records? | The record keeps the work center where the work was done, and history scope uses that. |
| 7.6 | What happens to open tasks when equipment is retired? | They are cancelled automatically in the same transaction. |
| 7.7 | Per-step checkboxes, or one sign-off? | One sign-off with notes. |
| 7.8 | Which time zone decides "today" and "overdue"? | One application setting for the whole installation. |

---

## Step 8: maintenance history

### Entities (proposed)
No new tables. History is the read side of `maintenance_record`.

Indexes added for the history queries: (`business_id`, `completed_at`),
(`work_center_id`, `completed_at`), and the two from Step 7 on `equipment_id` and
`completed_by_user_id`.

### Pages and routes (proposed)
| Route | What it does |
|---|---|
| `GET /history` | Paged, scoped list, newest first; filter by date range; search by equipment code or name, or card code |
| `GET /history/{id}` | One record: who, when, which card and revision, notes |
| `GET /equipment/{id}/history` | The history of one machine (the "history tab" postponed from Step 4) |

All three are read-only. There are no POST routes in this step.

### Permission and scope checks (proposed)
- Administrator: all records in the business.
- Department Manager: records whose work center is in their department.
- Supervisor: records of their work center.
- Technician: see open decision 8.1.
- Record id and equipment id are checked for business and scope; out of scope returns 404.
- Date filters and search only narrow a list that is already scoped.

### Planned tests
- Scope per role, including a manager not seeing another department's records and nobody
  seeing another business's.
- Another department's and another business's record id and equipment id return 404.
- Paging and newest-first order with more than 25 records; date range boundaries; search with
  `%` and `_` as plain text; filters never widen scope.
- A record still shows the original card title and revision after the card is revised, and the
  original equipment code after the equipment is renamed or retired.
- No route can change or delete a record.
- Index test: the declared indexes exist.

### Split into 30-minute parts
- **8A** History queries, scope, indexes, tests.
- **8B** History list and record detail pages.
- **8C** Per-equipment history page, linked from the equipment detail page.

### Open decisions for Step 8
| # | Decision | Recommended default |
|---|---|---|
| 8.1 | What history does a Technician see? | Only records they completed themselves. |
| 8.2 | Export to a file (CSV)? | Postponed. |
| 8.3 | How long are records kept? | Forever; nothing is deleted in the MVP. |

---

## Timeline note

This proposal is 14 parts (5A-5E, 6A-6C, 7A-7C, 8A-8C), or 15 if 7D is approved. Step 4 Parts B and C still
come first. At three sessions a week from 2026-11-12 there are roughly 20 sessions before the
end of December 2026. That fits only if almost every part takes one session and nothing
slips, so it is tight. If time runs short, the parts that could be cut or simplified with the
least damage are 5C (card forms: the four cards are seeded), 7D (automatic next task) and 8C
(per-equipment history). That choice is the owner's.

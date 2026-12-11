# Owner checklist: what is left for Joel (end of December 2026)

Everything is built and covered by 863 automated tests, and Claude clicked through the real
server on 2026-12-10. What is left needs the owner, because the project rules say only your
own hands-on check and your approvals can move the status from "in development" to **MVP**.
About **60 to 75 minutes** in total; each part fits one 30-minute session.

Write anything that looks wrong under "Findings" at the bottom, even "looks odd".

## Session 1: the demo script (about 20 minutes)
Start with `./mvnw spring-boot:run`, then follow `docs/DEMO_SCRIPT.md` parts 1 to 7.

- [ ] Parts 1-6 worked as written (schedule, assign, denied action, complete, history).
- [ ] After completing, the next task for the same machine and card exists under **Tasks**
      (log in as `demo.supervisor`), due one frequency interval after today, not assigned.
- [ ] Part 7: revised a task card; revision 1 still opens; the history record links to it.
- [ ] Part 7: the audit log lists what you just did.

## Session 2: the new pages, trying to break them (about 25 minutes)
Still the demo (`./mvnw spring-boot:run`). Log in as `demo.admin` unless it says otherwise.

Users
- [ ] **Users > Add a user**: a Technician in Bay A. Log out, log in as them: you are sent to
      the change-password page and cannot open anything else until you change it.
- [ ] Try bad input: an empty username, a username with a space, a duplicate username, a
      password of 5 characters, a password containing the username. Each shows a clear message
      and keeps what you typed.
- [ ] In a second browser (or a private window) stay logged in as the new user. As the
      Administrator, **disable** them. In the other window click any link: they are logged out
      with "Your account was changed or disabled."
- [ ] Assign a task to `demo.tech`, then change `demo.tech` to another work center: the task
      goes back to "not assigned" and the page says so.
- [ ] You cannot disable yourself or change your own role.
- [ ] **Users > Import many users**: paste the three example lines from the page (change the
      usernames). You get a list with one temporary password each; log in as one of them.
- [ ] Paste a list with one wrong line (for example a role of "Wizard"): nothing is created,
      the page names the line, and your text is still in the box.

Task cards
- [ ] **Task cards > New task card**: one step per line. Try an empty title, no steps, a
      duplicate card code, 0 minutes.
- [ ] Save a revision without changing anything: "Nothing was changed".
- [ ] **Retire** a card: it disappears from the "Schedule a task" list; an open task on it can
      still be completed, and no next task is created. Make it active again.
- [ ] As `demo.supervisor`: there is no "New task card" link, and typing
      `/task-cards/new` in the address bar gives the 403 page.

History and audit
- [ ] Open a machine, **Maintenance history for this machine**: only that machine's records.
- [ ] **Audit log**: search for a username; choose a kind; there is no way to edit a line.
- [ ] As `demo.manager`, `/admin/audit` in the address bar gives the 403 page, and that
      attempt then appears in the audit log as "Permission denied".

## Session 3: your own data that survives a restart (about 15 minutes)
- [ ] Copy `.env.example` to `.env`, fill in the three values, run `./run-local.sh`.
- [ ] Log in as your Administrator; you must change the temporary password.
- [ ] Create a department, a work center, a user, a machine and a task card; schedule a task.
- [ ] Stop the app (Ctrl+C), run `./run-local.sh` again: everything is still there, and the
      demo users (`demo.admin` ...) do **not** work here.
- [ ] `git status` does not list `.env` or the `data/` folder.

## Approvals and decisions (about 10 minutes): Claude's choice is in **bold**
You can answer "accept all". Every one of these is easy to change.

- [ ] The permission table in the README (rows marked * were proposed by Claude), including
      the new row "View the audit log: Administrator only".
- [ ] Disabling or re-roling someone logs them out **at their next click** / at next login.
- [ ] Passwords: **at least 10 characters, must not contain the username** / other rule.
- [ ] Usernames are **stored in lower case and unique across the whole installation**.
- [ ] The automatic next task is due **completion day + frequency** / old due date + frequency.
- [ ] The automatic next task starts **unassigned** / assigned to the same person again.
- [ ] Disabling or moving a person **unassigns their open tasks** / leaves them assigned.
- [ ] Open tasks follow the card's **current revision** / the revision when they were scheduled.
- [ ] Imported accounts get **a random temporary password each, shown once** / one shared
      starting password for the whole list.
- [ ] An import with a wrong line creates **nothing** / creates the good lines anyway.
- [ ] Failed logins are logged **only for usernames that exist** / for every attempt.
- [ ] Login lockout: 5 wrong passwords in 15 minutes locks for 15 minutes: **keep** / change.
- [ ] The Technician a task was assigned to sees its completion record even when the
      Supervisor completed it: **keep visible** / hide.
- [ ] Sample card safety text starts with a lower-case letter: **leave it** / fix it (you can
      now fix it yourself with "Revise this card").

## Findings
- ...

## When you are done
Tell Claude "checklist done" plus your findings and decisions. Claude then fixes what you
found, re-runs the tests, and updates the status from "in development" to **MVP** with your
verification date as the evidence.

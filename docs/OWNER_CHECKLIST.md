# Owner checklist: what is left for Joel (end of December 2026)

Everything is built and covered by 1,374 automated tests, and Claude clicked through the real
server (2026-12-10) and looked at the pages in a browser (2026-12-11). What is left needs the
owner, because only your own hands-on check and your approvals move the status from
"in development" to **MVP**. About **75 to 90 minutes** in total; each part fits one
30-minute session. Session 4 is optional. Session 5 (the calculators, about 20 minutes) is
separate: they are outside the MVP list, so the MVP label does not wait for it.

**Start with `docs/BRIEFING.md`** (written 2026-12-19): where the project stands. The join
with GitHub that it describes was done on 2026-12-18; what you check here is the joined app.

To understand why things were built the way they were, read `docs/STUDY_GUIDE.md` (one
decision per sitting is enough).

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

New on 2026-12-11
- [ ] The pages are styled, with a menu down the left side (across the top on a phone). Anything hard to read or ugly goes
      under Findings.
- [ ] **Organization > Departments**: rename a department; try an empty name and the name of
      another department. Same for a work center.
- [ ] Open a task: **Change the due date**. An overdue task moved to next week leaves the
      Overdue list.
- [ ] Log in as `demo.tech` in two browsers (or one private window). Change the password in
      one; click a link in the other: it is logged out.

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
- [ ] `git status` does not list `.env`, the `data/` folder or the `backups/` folder.
- [ ] The `backups/` folder has one zip per start.

## Session 4 (optional, about 20 minutes): PostgreSQL and HTTPS
Needs Docker Desktop running. Use a fresh `.env` or keep the one from Session 3.
- [ ] `docker compose up -d db`, then `./run-postgres.sh`: log in as your first Administrator.
- [ ] `./backup-postgres.sh` writes a file into `backups/`.
- [ ] Put a `TORQUEBOOK_KEYSTORE_PASSWORD` in `.env`, run `./make-certificate.sh`, set
      `TORQUEBOOK_HTTPS=true`, start again: the app is at https://localhost:8443 (the browser
      warns once about the self-signed certificate; that is expected).

## Session 4b (optional, about 10 minutes): the release
- [ ] `./make-release.sh` ends with "Release written: dist/torquebook-...zip".
- [ ] Unzip it somewhere else, read `INSTALL.md`, run `./start.sh demo`, log in.

## Session 4c (optional, about 15 minutes): the simulated body shop
- [ ] `./run-simulation.sh`, log in as `sim.owner` (password in `docs/SIMULATION.md`).
- [ ] Look at the dashboard, History and one machine's history. Does it look like a shop?
- [ ] Read the seven points in `docs/SIMULATION.md` and mark the ones you agree with.

## Session 5: the calculators (about 20 minutes, not needed for the MVP label)
Start the demo, open **Calculator**, and follow `docs/CALCULATOR_CHECK.md`. It has the inputs
and the expected results.

- [ ] Expression calculator: the answers, the radians and degrees cases and the errors match.
- [ ] Your history: numbered, private to you, survives logging out, "Clear history" works.
- [ ] Workshop torque calculators: the four tables match; each result shows the formula, the
      working, the units and the manufacturer's-specification sentence.
- [ ] **Check two torque results by hand or against a conversion chart you trust.** The tests
      prove the code matches the formulas; only you can say the formulas fit your shop.
- [ ] Graph: the pictures look right (a test now checks that the styling is applied, but
      only you can judge the shape of a curve), and the zoom and move links work.
- [ ] The work is **not committed**: Joel commits it himself in VS Code (see the end).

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
- [ ] Changing or resetting a password **logs the account out everywhere else** / leaves
      other sessions alone.
- [ ] Renaming departments and work centers: **Administrator only** / also the Manager.
- [ ] Changing a due date needs **the same permission as scheduling** / Administrator only.
- [ ] Backups: **at every start and daily at 12:30, newest 14 kept** / other numbers.
- [ ] Sample card safety text starts with a lower-case letter: **leave it** / fix it (you can
      now fix it yourself with "Revise this card").

Calculators (all chosen by Claude; details in `docs/STUDY_GUIDE.md` 14 to 17)
- [ ] `(-)2^2` is 4, as in the Python project: **keep** / make it -4 like a textbook.
- [ ] `sine(0)` is an error instead of being read as sin(e): **keep** / allow it.
- [ ] `!10` shows 3628800, not 3.628800e+06: **keep** / scientific notation as in Python.
- [ ] Nobody can read another person's calculator history, not even the Administrator: **keep** / let the Administrator see it.
- [ ] Conversion uses 1 ft·lb = 1.3558179483 N·m and exactly 12 in·lb per ft·lb (your 1.35582
      and 8.8507 to more digits): **keep** / use exactly your two figures.
- [ ] Torque results rounded to one decimal place, two below 10: **keep** / other.
- [ ] The extension calculator covers only an extension in line with the wrench: **keep** / add an angle field.

## Findings
- ...

## When you are done
Nothing has been pushed to GitHub: the work up to 2026-12-11 is in local commits on `main`.
Push when you are ready (`git push`), or ask Claude to.

**The calculators are not committed at all.** By your instruction Claude made no commit for
them: the files are in the working folder, and you commit them yourself in VS Code, with no
co-author line. `git status` lists them.

Tell Claude "checklist done" plus your findings and decisions. Claude then fixes what you
found, re-runs the tests, and updates the status from "in development" to **MVP** with your
verification date as the evidence.

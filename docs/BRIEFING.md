# TorqueBook briefing for Joel (written 2026-12-18, for after finals)

Read this first when you come back. It takes about 15 minutes. It says what exists, what
does not, what should be refined, what stands between this prototype and something you can
charge money for, and what to do in your first three sessions.

Everything here was checked on 2026-12-18 against the code and a fresh test run, not copied
from older notes. Where I could not check something, it says so.

**Updated the same evening:** you agreed to the Xcode licence, Git works again, and the join
described in section 3.1 is **done**. The sections below are corrected for that.

## 1. The short version

- **Status: in development.** Not "MVP" yet. The only thing missing for that label is your
  own hands-on check (`docs/OWNER_CHECKLIST.md`, about 75 to 90 minutes over three sessions).
- **Everything planned for the MVP is built**, plus a good deal more (section 2).
- **Since 2026-12-19 there is a release you can hand over:** `./make-release.sh` writes
  `dist/torquebook-<version>.zip`. Section 2.5 says what is in it and how it was checked.
- **Evidence:** 1,374 automated tests pass (run 2026-12-19 by `./make-release.sh`;
  0 failures, 0 skipped). That includes a run of the whole workflow on a real PostgreSQL in
  Docker, a real HTTPS connection, and a backup that is actually restored.
- **One thing needs you before anything else** (section 3): commit and push. Everything
  since 2026-12-11 that was built in this folder is still uncommitted and exists only on
  this laptop.
- **As a product to sell, it is a strong prototype, not yet a product.** The gap is mostly
  not code inside the app. It is hosting, sign-up, payment, legal text and, above all,
  proof that a real shop wants it (section 6).

## 2. What we have done

### 2.1 The MVP list (all eight steps built)
| # | Step | State |
|---|---|---|
| 1 | Login | Built. Verified by you in the browser |
| 2 | Role-based permissions, enforced in the backend | Built. Verified by you |
| 3 | Organization: business, departments, work centers | Built. Verified by you on 2026-11-12 |
| 4 | Equipment registration (register, edit, move, retire) | Built, tested. **Awaiting your check** |
| 5 | Task cards and scheduling | Built, tested. **Awaiting your check** |
| 6 | Assignment | Built, tested. **Awaiting your check** |
| 7 | Completion and the dashboard | Built, tested. **Awaiting your check** |
| 8 | Maintenance history | Built, tested. **Awaiting your check** |

### 2.2 Built beyond the MVP list
All of it is tested; all of it is awaiting your check.

- **User accounts (step 9):** create, change role and placement, disable and enable, reset a
  password, import up to 250 people from pasted lines. A temporary password must be changed
  at first login.
- **History per machine (10), automatic next task (11), task card revisions (12):** completing
  a task creates the next one; old revisions of a card stay readable.
- **A database that survives a restart (13),** with the first Administrator created from
  settings in `.env`, and demo users that exist only in the demo.
- **Audit log (14):** logins, failed logins, permission denials, changes to data.
- **2026-12-11:** rename departments and work centers; change a due date; one stylesheet with
  a navigation bar, dark mode and print rules; database scripts with version numbers (Flyway);
  PostgreSQL support; optional HTTPS; automatic backups.
- **The calculators** (your request, outside the MVP list): an expression calculator with a
  private history, four workshop torque calculators, a graph page.
- **Security work:** a review against the OWASP Top 10 (`SECURITY_REVIEW.md`), login lockout,
  Content-Security-Policy, sessions that end when a password or role changes.
- **Scale:** tested with 1,000 accounts in one business, and 1,000 logins against the running
  server with 0 errors. On H2, on one laptop.

### 2.3 Size, so you can say it in an interview
133 Java source files (about 9,400 lines), 91 test files, 34 page templates, 3 database
scripts, 1,374 tests. Four roles. No JavaScript anywhere.

### 2.4 The documents, and what each is for
| File | Use it for |
|---|---|
| `docs/BRIEFING.md` | This file: where things stand |
| `docs/OWNER_CHECKLIST.md` | Your hands-on check, and the decisions waiting for your yes or no |
| `docs/STUDY_GUIDE.md` | Why each thing was built the way it was. Your interview preparation |
| `docs/DEMO_SCRIPT.md` | The December demo, step by step |
| `docs/CALCULATOR_CHECK.md` | Inputs and expected results for the calculators |
| `docs/ARCHITECTURE.md` | How the code is organised |
| `docs/ERRORS.md` | Every failure found on the way, and its lesson |
| `REQUIREMENTS.md` | The rules, and every change to them with its date |
| `SECURITY_REVIEW.md` | The security findings and what was done about each |

### 2.5 The release (2026-12-19)
You asked for a finished product by 2027-01-01. What "finished" means here: **a shop can be
handed one zip and run TorqueBook with Java alone.** It does not mean the product features of
sections 5 and 6 (e-mail, export, sign-up, a server on the internet); those are still yours
to choose.

| In the zip | What it is |
|---|---|
| `torquebook.jar` | The whole program in one file |
| `start.sh` | `./start.sh` (your data in a file), `./start.sh postgres`, `./start.sh demo` |
| `INSTALL.md` | Instructions for the person installing it |
| `.env.example` | The settings to fill in |
| `THIRD-PARTY-NOTICES.txt` | The 97 libraries inside and their licences |
| `make-certificate.sh`, `docker-compose.yml`, `backup-postgres.sh` | HTTPS and PostgreSQL helpers |

**Checked on 2026-12-19**, with the zip unpacked in an empty folder away from the source:

- With a data file: first Administrator created, forced to change the temporary password,
  a department created, program stopped and started, department still there, demo users
  refused, one backup zip per start.
- On PostgreSQL in Docker: the same, and `backup-postgres.sh` wrote a dump.
- Over HTTPS: the same, cookie marked Secure, plain HTTP refused.
- As the demo: I followed `docs/DEMO_SCRIPT.md` parts 1 to 6 in a browser (schedule, assign,
  the denied action, complete, history, next task created) and read the audit log. All as
  written. On 2026-12-20 I also followed parts 7 and 8 from the source (`./mvnw
  spring-boot:run`): card revised to revision 2 with revision 1 still readable and the
  history record still pointing at revision 1, a user added, the audit log complete, and
  the three calculator pages giving the answers the script names (20, the 1/0 message with
  nothing saved, 85.7 N·m, the tan(x) graph and its zoom).
- A quick accessibility pass over 14 pages: every field has a label, one heading per page,
  the skip link is there. One fault found and fixed: no page declared its language.

**Found and fixed on the way:** a business name with a space in `.env` stopped the program
starting (now documented in `.env.example` and `INSTALL.md`).

**Not checked:** Windows; a person using a screen reader; the version number is still
`0.0.1-SNAPSHOT`, because the MVP label waits for your checklist.

### 2.6 The body shop simulation (2026-12-19)
You asked for simulated body shop data. `./run-simulation.sh` shows an invented shop after
half a year of use; `docs/SIMULATION.md` has the logins and the findings. In short: the data
stayed correct through 249 sign-offs and every forbidden action was refused, and it was the
first time two businesses shared one database (they cannot see each other). The biggest
friction it exposed: **a person belongs to one work center only**, so in a small shop the
owner ended up signing off 35% of the work. Seven such points are listed there for you to
judge; I built none of them.

## 3. What is waiting for you (nobody else can do these)

In this order.

1. ~~Unblock Git.~~ Done by you on 2026-12-18.
2. ~~Join the two lines of work.~~ Done by me on 2026-12-18. See 3.1 below.
3. **Commit and push (5 minutes). The most urgent item on this page.** By your instruction
   I made no commit for the calculators. `git status` lists the work: the calculators, the
   fitting into the redesign, and the documents written since 2026-12-11, this
   one included. No co-author line. Your `main` now starts from the same commit as GitHub's
   `main`, so a plain commit and `git push` will go through. **Until then a lost or broken
   laptop loses all of it.**
4. **The checklist, sessions 1 to 3** (`docs/OWNER_CHECKLIST.md`). This is what turns "in
   development" into "MVP".
5. **The approvals at the end of the checklist.** 25 choices where I picked one and wrote
   the other next to it. "Accept all" is a valid answer.
6. **Session 5, the calculators.** Includes checking two torque results by hand. The tests
   prove the code matches the formulas. Only you can say the formulas fit a real shop.

### 3.1 The fork: what is on GitHub and not in this folder

On the evening of 2026-12-11, work from other sessions was pushed to GitHub's `main`. This
folder was not updated afterwards, and the calculators were then built here on the older
state. I found this on 2026-12-18 by reading the repository's files directly, since Git
itself is blocked. GitHub's `main` has these four commits on top of what this folder has:

| Commit | What it adds |
|---|---|
| `b60d746` | Tests of the database rules and of simultaneous requests on a real PostgreSQL |
| `b162341` | **A redesigned interface:** a sidebar menu, dashboard tiles, status badges (merged from the branch `ui-redesign`) |
| `daddb9e` | A second security review: a login limit per network address, a list of common passwords, a fix for a paging overflow |
| `8f04cae` | Two more demo scenarios (a collision repair shop, a telecom operator), with `docs/SCENARIOS.md` and `run-demo.sh` |

Together they change 63 files and add 10.

**What the join was (2026-12-18).**

- Two safety copies of the uncommitted work were made first. One is still there: a Git stash
  named "pre-join", also reachable as `refs/backup/pre-join`. Delete it once you have
  committed (`git stash drop`).
- `main` was moved forward to GitHub's `main`. No new commit was needed for that: your `main`
  was a direct ancestor, so Git only moved the pointer (a "fast-forward").
- The uncommitted work was put back on top. Git joined the documents by itself. Three files
  needed a decision by hand: `app.css`, `fragments.html`, `login.html`. In each the
  redesign's version was kept and the calculator and graph parts were placed into it.
- The calculator pages were fitted into the new look: an entry in the menu, tabs between the
  three pages, a highlighted box for an answer, a danger button for "Clear history".
- **Checked:** 1,383 tests pass after `./mvnw clean test` (the 1,356 of this folder plus the
  27 that came from GitHub). In a browser I looked at the login page, the dashboard and all
  three calculator pages, in dark mode on a desktop and in light mode at phone width.
- **The login wrench was removed afterwards, the same evening, at your request.** 11 tests
  went with it, which is why the total was 1,372 that evening (it is 1,374 since 2026-12-19:
  one test for the page language and one for the body shop simulation).
- **Demo scenarios:** I looked at the collision shop in a browser (dashboard, equipment,
  tasks, task cards: all correct). On 2026-12-19 I did the same for the telecom scenario
  (`./run-demo.sh telecom`): dashboard (2 overdue, 4 upcoming), 6 machines, 6 task cards,
  all correct.

The side branches (`ui-redesign`, `postgres-rule-checks`, `security-review-2`,
`demo-scenarios`) all point at commits that are inside `main`. They hold nothing extra. I
left them alone; delete them when you like.

The full account, with the reasons, is in `docs/STUDY_GUIDE.md`, section 21.

## 4. What we have not done

### 4.1 Left out on purpose (written down in REQUIREMENTS.md, "Post-MVP")
| Not built | Why not |
|---|---|
| Inspections, spot checks, analytics | They need your definitions: what is inspected, by whom, what is measured |
| Divisions | Postponed from the original plan |
| Retiring a department or work center | Needs your rule for the people, machines and open tasks inside it |
| Corrections to a completion record | Needs a rule: who may correct, and the original must stay visible |
| Parts, photos, barcodes, equipment categories, parent and child equipment | Scope. Each is a feature of its own |
| Audit log export and a rule for how long lines are kept | A decision about records, yours to make |
| An Administrator unlocking a locked login early | Small. Waiting for your yes |

### 4.2 Open before a server on the internet
| Open | Why it matters |
|---|---|
| A certificate from a real authority, and sending plain HTTP to HTTPS | Today's HTTPS uses a self-made certificate. Browsers warn about it |
| A weaker database user for the running app | Today the app's database user owns its tables. A weaker one limits the damage of a break-in |
| Login limits kept in the database | The lockout (per username, and since the second security review per network address) is held in memory, so it resets on restart and does not work across two servers |
| A scan of the libraries for known vulnerabilities, in the build | Not set up. The usual tool needs an account with an outside service, so it waits for you |
| The load test repeated on PostgreSQL | It was run on H2 only |
| Copies of the backups off the computer | Backups are written next to the database. A dead disk takes both |
| Tests run automatically on every push (GitHub Actions) | **Written 2026-12-19** (`.github/workflows/tests.yml`). It starts working with your first push; it has not run yet |

### 4.3 Never checked
No full accessibility audit (a quick pass was done on 2026-12-19, section 2.5). Nothing run on Windows. No second person has reviewed the code. No
real mechanic has used it.

## 5. What to refine

Things that work but that I would improve. In my order of value.

1. **The look.** The redesigned interface (sidebar menu, tiles, badges) is now in this
   folder and the calculators are fitted into it. Judge it with your own eye: a buyer compares it with polished products, and I cannot tell you what
   a shop owner finds trustworthy.
2. **No password reset by e-mail.** An Administrator resets passwords by hand. Fine for one
   shop where everyone knows the boss, not fine for a product people sign up for.
3. **No reminders.** Overdue work shows on the dashboard only when someone looks. A CMMS
   earns its keep by telling people. E-mail (or text) on "due tomorrow" and "overdue" is
   probably the single feature a shop would notice most.
4. **No export.** History cannot be downloaded as a spreadsheet or a PDF. Shops show records
   to inspectors, insurers and customers.
5. **Usernames are unique across the whole installation.** With many shops, two could not
   both have `j.smith`. Harmless now, a real decision before a second customer.
6. **The name.** "TorqueBook" is a working name. Before spending anything on it, check that
   the name is free: trademark databases, the web domain, existing products. I have not
   checked.
7. **The README's top note was stale** (it still said 897 tests). Fixed on 2026-12-18.

## 6. If you want to make money with this

You said on 2026-12-18 that you want to capitalise on TorqueBook. Here is my honest read. I
am not a lawyer or an accountant, and the legal and money points below need a real one.

### 6.1 Where it stands as a product
The hard, boring parts that most student projects skip are done and tested: permissions on
the server, scoping by department, audit log, backups, versioned database scripts, a
security review. That is real value and a real head start.

What a paying customer needs that does not exist yet:

| Needed | State today |
|---|---|
| **Many shops in one installation** | Half done. Every row already carries a `business_id` and every query filters on it (rule 8, enforced by a test). Missing: a second business has never existed in practice, there is no sign-up, and usernames are global |
| **A server on the internet** | Not started. It runs on your laptop. Needs hosting, a domain, a real certificate, monitoring, backups stored elsewhere |
| **Sign-up and payment** | Not started. Use a payment provider (for example Stripe); never handle card numbers yourself |
| **E-mail** | Not started. Needed for password reset, reminders, receipts |
| **Terms of service and a privacy policy** | Not started. You would hold other companies' data and their employees' names. This needs a lawyer or at least a reviewed template |
| **Support** | Not started. Someone has to answer when a shop cannot log in on a Monday morning |

### 6.2 Three things to sort out before any money changes hands
1. **Who owns the code.** If any of it was written for a course, on university equipment, or
   under a scholarship or employer agreement, read those rules. Usually a student owns their
   own project, but check.
2. **The Navy connection.** The project rules already forbid Navy names, branding, real
   procedures and real data, and the code follows them. For a commercial product that rule
   matters more, not less. If you are still serving or bound by any agreement, ask the right
   office before selling something described as "inspired by" your service.
3. **The licences of the libraries.** Spring Boot, Hibernate, Thymeleaf, Flyway, H2 and the
   PostgreSQL driver all allow commercial use. I audited every dependency on 2026-12-19:
   nothing blocks selling TorqueBook closed-source. The duties (mainly shipping a notices
   file) and four decisions that are yours are in [LICENCES.md](LICENCES.md). I am not a
   lawyer; have one confirm it before the first sale.

### 6.3 The step that matters most, and it is not code
**Put it in front of one real shop.** Everything in this repository is my guess and yours
about what a shop needs. One owner of an auto shop using it for two weeks will tell you more
than another thousand tests: which screens they ignore, what they ask for first, and whether
they would pay and how much. Products of this kind fail far more often because nobody wanted
them than because the code was weak.

Your Navy maintenance background is the real advantage here. You know what a maintenance
programme that works feels like, and most people writing software for shops do not.

So the order I recommend is: finish the checklist, show it to one shop on your laptop, and
only then decide what to build next. Do not build sign-up and billing first.

### 6.4 A possible path (an outline, not a promise)
1. **Now:** MVP label (your checklist). Push to GitHub. Make the repository private if it is
   public and you intend to sell (it is your call; a public repository is good for job
   applications, a private one for a product).
2. **Pilot:** one friendly shop, free, on a small rented server with PostgreSQL and a real
   certificate. This needs section 4.2, and nothing from 6.1 except hosting.
3. **Learn:** two to four weeks of their feedback. Expect reminders and export to come up.
4. **Product:** only now sign-up, payment, e-mail, legal text.

## 7. Your first three sessions back (30 minutes each)

| Session | Do | Done when |
|---|---|---|
| 1 | Commit and push (section 3, item 3). Then checklist session 1 (the demo script) | `git status` is clean and GitHub shows your commit |
| 2 | Checklist session 2 (try to break the new pages) | Every box ticked, or a finding written down |
| 3 | Checklist session 3 (your own data survives a restart), then the approvals | You tell me "checklist done" with your findings |

After that I fix what you found, re-run the tests, and the status becomes **MVP** with your
date as the evidence.

## 8. What I will and will not do while you are away

You gave full autonomy on 2026-12-11 and again on 2026-12-13 and 2026-12-18. How I read it:

- **I will:** keep the tests green, fix defects I find, keep the documents true, and write
  every decision into `docs/STUDY_GUIDE.md`.
- **I will not, without you:** push to GitHub or change the repository's visibility; commit
  the calculator work (your instruction in `CLAUDE.md`); sign up for outside services or
  spend money; add features nobody asked for (rule 5). The product features in sections 5
  and 6 are listed so that you can choose, not so that I start on them.
- **I cannot work on a schedule by myself.** I work when a session is open. Nothing has
  happened in this folder between 2026-12-13 and 2026-12-18 except this briefing.

## 9. Questions only you can answer

Bring answers to these and the next weeks plan themselves.

1. Who is the first shop you could show this to?
2. Is the goal a job (then the repository stays public and the study guide matters most), a
   product (then a pilot matters most), or both, in which order?
3. Is "TorqueBook" the name you want to keep?
4. Reminders, export, or a better look: which would you want first if you ran a shop?
5. The Python and C++ rewrites you planned for after the Java version: still wanted, or does
   the product come first now?

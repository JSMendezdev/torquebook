# Owner checklist: what is left for Joel to finish the MVP

Everything else is built and tested (704 automated tests). These are the only things that
need the owner, because they are approvals and a hands-on check that the project rules say
Claude cannot do for you. Total: about **30 minutes, one session**, after finals.

## 1. Browser check of Steps 4-8 (about 15 minutes)
Follow `docs/DEMO_SCRIPT.md` from start to finish. It covers equipment (Step 4), scheduling
(Step 5), assignment (Step 6), completion and the dashboard (Step 7) and history (Step 8).

- [ ] Every step in the demo script worked as written.
- [ ] Anything that looked wrong is written down here (even "looks odd" is fine):
  - ...

## 2. Approve the permission table (about 5 minutes)
Read "Permission matrix (DRAFT, awaiting owner approval)" in the README. Items marked * were
proposals by Claude.

- [ ] Approved as is, or: list the rows to change.

## 3. Decisions (about 5 minutes): Claude's recommendation is in **bold**
You can answer "accept all recommendations".

- [ ] Task page shows a completion record to the Technician the task was assigned to, even if
  their Supervisor completed it: **keep it visible** (it is their own task) / hide it.
- [ ] Login lockout of 5 wrong passwords in 15 minutes, locked for 15 minutes: **keep** / change.
- [ ] A role change takes effect at the person's next login (the server re-checks the stored
  role for the risky actions already): **keep for the MVP** / make it immediate.
- [ ] Sample card safety text starts with a lower-case letter: **leave it** (changing card
  text means a new card revision) / fix it.

## When all three are done
Tell Claude "checklist done" plus anything you wrote above. Claude then fixes what you found,
re-runs the tests, and updates the status from "in development" to **MVP** with your
verification date as the evidence.

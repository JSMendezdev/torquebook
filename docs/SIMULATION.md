# Body shop simulation (2026-12-19)

You asked: since you cannot ask someone who runs a body shop, simulate one and see whether
the software works for that data. This is that simulation, what it showed, and how to look
at it yourself.

**One line to keep in mind.** TorqueBook holds the maintenance of the shop's **own
equipment** (lifts, welders, paint booths), not customers' cars or repair orders. So "what
the shop is working on" here means its maintenance tasks. A shop still needs its estimating
and repair-order software for the cars.

## See it yourself
```
./run-simulation.sh
```
Wait for `Started TorqueBookApplication`, open http://localhost:8080 and log in:

| Who | Username | Password |
|---|---|---|
| The owner (Administrator) | `sim.owner` | `sim-only-owner-pw` |
| Everyone else, for example `sim.paint.manager`, `sim.frame.lead`, `sim.tech.paint` | see **Users** | `sim-only-first-login-pw`, then you must choose a new one |

LOCAL DEMO ONLY: the passwords are published here, so never run this where others can reach
it. The half year is played again at every start, so nothing you change is kept, and it
always ends "today".

## What was simulated
An invented shop, "Simulated Collision and Paint Shop". Every name, machine and procedure is
made up; nothing comes from a real company.

- **4 departments, 10 work centers:** Body and Frame (Frame Bay, Body Repair Bay, Welding
  Station), Refinish (Prep Area, Paint Booth, Mixing Room), Mechanical and Reassembly
  (Mechanical Bay, Alignment and Calibration Bay), Facilities (Building Systems, Detail and
  Wash Bay).
- **35 machines:** frame bench, measuring system, pulling tower, three lifts, four welders,
  two paint booths, prep station, breathing-air unit, mixing scale, gun washer, solvent
  recycler, A/C machine, tire equipment, alignment rack, calibration targets, compressor, air
  dryer, eyewash, extinguishers, pressure washer and others.
- **20 task cards**, weekly to yearly: booth filters, lift inspections, welder test welds,
  calibration checks, compressor service, safety equipment.
- **14 people:** the owner, two Department Managers, two Supervisors, nine Technicians (one
  leaves, one is hired).
- **26 weeks, 135 working days,** ending today. Each morning the Supervisor (or the Manager,
  or the owner) assigns the coming week; people sign off about 80% of what is due each day,
  so some work is late.

Things that happened on the way, on purpose: a new machine; a Technician leaves; a hire; a
procedure revised; two busy weeks where almost nothing got done; a lift moved to another bay;
an old welder retired; a paint booth out of service for two weeks; a procedure retired; a
two-day closure; a Technician moved to another work center; and ten attempts at things that
must be refused.

Everything went through the same service code the pages call, as the person doing it, so
every permission and scope rule applied. The program's clock was replaced by one the test
can set, which is why the records carry real dates across the half year.

## The numbers (this run)
| | |
|---|---|
| Tasks signed off | 249 (161 on time, 88 late, worst 15 days late) |
| Assignments made | 171 |
| Open today | 35, of which 4 overdue (run on 2026-12-19; a day later it showed 5, because the simulation always ends on the day you run it) |
| Cancelled | 3 |
| Audit log lines | 558 |
| Refused as planned | 10 of 10 |
| Refused when it should have worked | 0 |

## What held up
The test checks each of these automatically at the end of the half year:

1. **No lost or doubled work.** Exactly one history record per signed-off task. No machine
   ever had two open tasks for the same procedure, and every machine in use still has exactly
   one waiting: the "sign off, next one is scheduled" chain never forked or broke in 249 turns.
2. **History keeps the past.** Booth checks done before the procedure was revised still say
   revision 1; later ones say revision 2. The moved lift's records stay with the bay where
   the work was done.
3. **People leaving and moving.** Their open tasks went back to "not assigned" by
   themselves, and their past records kept their name.
4. **Permissions.** All ten forbidden actions were refused: a Technician signing off someone
   else's task, a Manager signing off, a Supervisor reaching into another work center, a
   duplicate machine code typed with different capitals and spaces, and others.
5. **Two businesses in one database, for the first time.** The simulated shop and the demo
   auto shop share the database, and neither Administrator can see or touch the other's
   machines, tasks or history.
6. **Scope.** Each Technician's History shows exactly their own work; the Refinish Manager
   sees exactly the Refinish records; the Frame Bay Supervisor sees only Frame Bay.

In the browser I also looked at the dashboard, History (including one machine's history),
Equipment, Tasks and Users on this data. They show it correctly and the lists page properly.

## What the simulation exposed
None of these is a defect: the program did what it was built to do. They are places where a
small body shop would feel friction. They are my reading; a real shop owner is the judge.

| # | What happened | Why it matters | A possible answer (your decision) |
|---|---|---|---|
| 1 | **The owner signed off 86 of 249 tasks (35%).** A person belongs to exactly one work center, and a task can only go to someone in the machine's work center. Mixing Room, Alignment Bay and Building Systems had nobody of their own, so only the Administrator could do that work. | In a real shop the painter also looks after the mixing room and the mechanic also does alignments. This is the biggest gap the simulation found. | Fewer, broader work centers (a setup choice, no code); or let a person belong to several work centers (a real change to the rules) |
| 2 | **Moving a lift to another bay was refused** because it had 2 open tasks. They had to be cancelled, the lift moved, and the tasks scheduled again by hand. | Safe, but three manual steps, and the cancelled tasks stay in the list as "Cancelled". | Let a move carry the open tasks along |
| 3 | **A two-day closure meant moving 7 tasks one at a time.** | Every public holiday repeats this. | Closed days, or moving several tasks at once |
| 4 | **A paint booth that was out of service still had its checks fall due** and they would show as overdue. | "Overdue" then means two different things: neglected, or the machine is down. | Pause a machine's tasks while it is out of service |
| 5 | **Late work pushes the schedule back.** The next task is due one interval after the day the work was done, so 88 late sign-offs each moved their machine's calendar. | Fine for wear-based work; wrong for "every Monday" or a certificate with a fixed date. This choice is already on your approvals list. | Per procedure: count from the due date or from the completion date |
| 6 | **Four machines had no procedure at all**, and nothing in the program points that out. | A forgotten machine is exactly what an insurer's audit finds. | A list of machines with no open task |
| 7 | **88 late sign-offs, and no page says so.** History shows when work was done but not that it was late or by how much. | "How are we doing?" is the first thing an owner asks. | Show days late in History; this is the start of the analytics that are post-MVP |

Already known and unchanged: no export of the history (a shop would want to hand it to an
insurer), no reminders, no e-mail.

## What a simulation cannot tell you
It proves the data stays correct and shows where the rules pinch. It cannot tell you whether
a shop owner finds the screens clear, which of the seven points they would actually mind, or
whether they would pay. The machines, frequencies and habits are my guesses at a typical
shop. One real shop for two weeks is still worth more than this.

## Where it lives
- `src/test/java/com/torquebook/simulation/BodyShopSimulationTests.java`: the simulation and
  its checks. It runs with every `./mvnw test` (in memory, about 2 seconds).
- `run-simulation.sh`: plays it into the file `target/simulation/shop.mv.db` and starts
  TorqueBook on it. Also writes `target/simulation/report.txt` (numbers and a diary).
- Nothing in the program itself changed for this.

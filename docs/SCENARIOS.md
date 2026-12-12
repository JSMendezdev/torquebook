# Demo scenarios

TorqueBook can be started as three different fictional businesses, to show that the same
application fits more than one kind of company. All names, machines and procedures are
invented. No real company's name, equipment list or procedure is used.

| Start it with | Business shown | Kind of company |
|---|---|---|
| `./run-demo.sh` | Demo Auto & Maintenance Shop | A car repair shop |
| `./run-demo.sh collision` | Demo Collision & Refinish Center | A body shop that repairs cars after collisions and works with insurers |
| `./run-demo.sh telecom` | Demo Telecom Network Services | A large telecommunications network operator |

Then open http://localhost:8080. The six demo users and passwords are the same in every
scenario (see the README). The demo keeps nothing: each start builds the data again.

## What TorqueBook is in every scenario (read this first)
TorqueBook manages the maintenance of **the business's own equipment**: what must be done, how
often, by whom, and the proof that it was done. It is **not** a system for customers' cars,
repair orders, estimates, invoices or insurance claims. A collision shop would still use its
estimating and claims software for those. The scenarios below are honest about that line.

## 1. Car repair shop (the default)
- **Structure.** Shop Floor (Bay A, Bay B) and Facilities (Building Systems).
- **Equipment.** Shop air compressor, backup generator, ventilation fan, hydraulic pump.
- **Why a shop wants it.** A lift or compressor that fails stops paid work. The dashboard
  shows what is overdue; the Technician sees only their own tasks; the owner sees the history.
- **Show it in 2 minutes.** Log in as `demo.supervisor`, open the overdue task, assign it to
  Taylor Technician. Log in as `demo.tech`, open "My tasks", record completion with a note.
  Open History: the record is there, and the next task was scheduled automatically.

## 2. Collision repair and refinish shop
- **Structure.** Body and Frame (Frame Bay, Body Repair Bay) and Refinish (Paint Booth).
- **Equipment.** Frame straightening bench, electronic measuring system, resistance spot
  welder, two-post lift, downdraft paint booth, paint mixing scale.
- **Task cards.** CR-001 to CR-006: chain and anchor inspection, measuring-system calibration
  check, welder tip and test welds, lift safety inspection, booth filters and airflow, scale
  accuracy.
- **Where insurance comes in.** Insurers and vehicle makers that send work to a body shop
  commonly ask the shop to show that its structural and refinish equipment is maintained and
  calibrated. In this scenario the **History** page is that evidence: who checked the
  measuring system, when, against which revision of the procedure, with what result. The
  seeded record's note reads "Report saved for the next insurer audit."
  This is the scenario's story, not a statement about any particular insurer's rules.
- **Show it.** Log in as `demo.admin`: two overdue items (paint booth filters, lift
  inspection). Open History for the calibration record. Log in as `demo.tech.facilities`
  (the Paint Booth Technician): they see only the paint booth's work.
- **What it does not do.** No claims, estimates, parts orders or customer vehicles.

## 3. Telecommunications network operator
- **Structure.** Network Field Operations (North Region Sites, South Region Sites) and
  Switching and Data Facilities (Central Office). A region is a work center.
- **Equipment.** Per site: backup generator, battery plant, tower lighting, shelter air
  conditioner. In the central office: UPS and rectifier plant.
- **Task cards.** TN-001 to TN-006: generator run test, battery voltage check, tower lighting
  ground inspection, air-conditioner service, UPS status check, rectifier module test.
- **Why a large operator wants it.** Thousands of unattended sites, each with equipment that
  only matters on the day the mains power fails. The value is in scope and proof: a regional
  Supervisor sees only their region, a Department Manager sees all regions of their
  department, and every completed check is a record that cannot be edited.
- **Show it.** Log in as `demo.supervisor`: only North Region work is visible. Log in as
  `demo.manager`: both regions. Log in as `demo.admin`: everything, plus the audit log.
- **What a real operator of that size would still need** (not built):
  - sites as their own level (today a site is part of the machine's name);
  - many thousands of machines imported from a file (only users can be imported today);
  - login through the company's own identity system (single sign-on) and two-factor login;
  - a phone app that works without a signal at a remote site;
  - links to the network's alarm and ticket systems.
  TorqueBook was load-tested with 1,000 accounts, not with a national network's data.

## How a scenario is built (for the code reader)
- `DemoScenarios.java` holds the two extra scenarios as plain data.
- `DemoDataSeeder.java` builds the rows by calling the same services a logged-in Administrator
  would, so every rule applies to demo data too. The default scenario is unchanged.
- The setting is `torquebook.demo.scenario` (`auto-shop`, `collision`, `telecom`). A mistyped
  value stops the start with a message listing the three.
- Only the `dev` profile builds demo data. A real installation (`local`, `postgres`) never does.
- Tests: `DemoScenarioTests` starts each extra scenario and checks what was built.

## Adding a fourth scenario
Add one method to `DemoScenarios` that returns a `Scenario`, add its key to `keys()` and
`find()`, add the key to `run-demo.sh` and to the `@ValueSource` in `DemoScenarioTests`.
Keep to exactly three work centers that have Technicians (the six demo users cover three).

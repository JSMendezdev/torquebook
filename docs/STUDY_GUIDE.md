# Study guide: the decisions Claude made on its own, and why

Written 2026-12-11. On that day the owner gave Claude full autonomy to bring TorqueBook as
close to finished as possible, and asked for a document to study later that explains every
executive decision. This is that document.

It covers the work of 2026-12-11. The reasoning behind earlier work is in
`docs/ARCHITECTURE.md`, section 4 (4.1 to 4.12); section 12 below lists where to look.

**How to use it.** Each decision has the same six parts, so you can practise answering an
interview question from it:

- **Problem**: what was wrong or missing.
- **Decision**: what was built.
- **Why**: the reasoning.
- **Alternatives**: what else could have been done, and why not.
- **Tradeoff**: what the decision costs. Every real decision costs something; an interviewer
  trusts an answer that names the cost.
- **Say it in an interview**: two or three sentences in your own voice.

Read one decision per session, open the files it names, and try to explain it out loud
without the page.

---

## 1. The order of work: review first, then finish, then polish

- **Problem.** "Finish the project" is not one task. Something had to come first.
- **Decision.** The order was: (1) re-read the code written the day before, looking for
  mistakes; (2) fix them; (3) close gaps a real user would hit in the first week; (4) make it
  look finished; (5) make the data layer fit for real use; (6) HTTPS and backups; (7) look at
  every page in a real browser; (8) write everything down.
- **Why.** Building on top of a bug makes the bug more expensive. A review costs an hour; a
  security bug found after deployment costs far more. The review did find one (decision 2).
- **Alternatives.** Start with the most visible work (the stylesheet). It would have looked
  like faster progress, but appearance is the cheapest thing to change later and the data
  layer is the most expensive.
- **Tradeoff.** The first hours produced nothing you can see.
- **Say it.** "When I was given a free hand I reviewed the existing code before adding to it,
  because defects get more expensive the longer they stay. It found a real session bug."

## 2. A password change now ends the account's other sessions

Files: `domain/AppUser.java` (`credentials_version`), `security/SessionKeys.java`,
`security/LoginHandlers.java`, `web/AccountStateInterceptor.java`, `web/AccountController.java`.
Tests: `AccountStateTests`.

- **Problem.** Suppose someone learns your password and logs in. You notice and change your
  password. Before this fix, the intruder's browser **stayed logged in**: a session is a
  cookie that says "this browser already proved who it is", and nothing connected it to the
  password it was proved with.
- **Decision.** Every account has an integer, `credentials_version`. Changing or resetting the
  password adds 1. At login the current number is copied into the session. On every request
  the interceptor (the hook that already runs before each controller method) compares the
  session's number with the stored one; if they differ, that session is ended.
  The browser that made the change gets the new number at once, so you are not logged out of
  the window you are sitting at.
- **Why.** It is the smallest change that gives "changing the password throws everyone else
  out". It reuses a check that already ran on every request, so it costs no extra query.
- **Java/C++ comparison.** It is a version stamp, like an iterator that remembers the
  container's modification count and fails when the container changed underneath it
  (`ConcurrentModificationException` in Java works exactly this way).
- **Alternatives.** (a) Keep a list of all sessions per user and delete them: Spring can do
  this (`SessionRegistry`), but the list lives in one server's memory, which breaks as soon as
  there are two servers. (b) Store sessions in the database: more moving parts than a
  prototype needs.
- **Tradeoff.** One more column. A session opened before the column existed has no number;
  the code adopts the current one instead of logging everybody out on upgrade.
- **Say it.** "Sessions were not tied to the password, so a password change did not evict an
  attacker. I added a version number to the account, stamped it into the session at login,
  and compare the two on every request."

## 3. Rename a department or work center; move a task's due date

Files: `org/OrgService.java` (`renameDepartment`, `renameWorkCenter`),
`tasks/MaintenanceTaskService.java` (`reschedule`), `web/OrgController.java`,
`web/TaskController.java`. Tests: `org/RenameAndRescheduleTests`.

- **Problem.** A typo in a department name was permanent. A task due on a day the shop is
  closed had to be cancelled and scheduled again, which loses who it was assigned to.
- **Decision.** Two small features, each following the existing pattern exactly: the
  controller checks the permission, the service checks it **again** from the stored account,
  the row is looked up by id **and** business, the name goes through the same rules as a new
  name (trim, not empty, 100 characters, no duplicate ignoring upper/lower case), and the
  change writes an audit line with the old and the new value.
- **Why "follow the pattern" matters.** A rename is a second way to put a name into the
  database. If it skipped the rules that "create" applies, the rules would be decoration.
  The tests for rename therefore repeat the input cases from CLAUDE.md.
- **Why retiring departments was NOT built.** Retiring a department raises questions only the
  owner can answer (what happens to its work centers, people, machines and open tasks?).
  Guessing business rules is worse than leaving a gap that is written down.
- **Tradeoff.** Old audit lines and history records still show the old name. That is on
  purpose: history says what was true on the day.
- **Say it.** "Every new write path reuses the validation and authorization of the existing
  ones, and gets the same tests. I did not build the parts that needed a business decision."

## 4. One stylesheet, no JavaScript

Files: `resources/static/css/app.css`, every template's `<head>`, `fragments.html` (the
navigation bar), `security/SecurityConfig.java` (`/css/**` is public). Tests:
`web/StylesheetTests`.

- **Problem.** The pages were unstyled HTML. Correct, but it reads as "unfinished" in a demo.
- **Decision.** One CSS file, linked from every page. It styles HTML **elements** (`table`,
  `button`, `h2`) rather than a long list of class names, so the templates barely changed.
  Colours are CSS variables declared once; a media query swaps them for dark mode; another
  media query hides navigation and buttons when a task card is printed.
- **Why no framework (Bootstrap, Tailwind).** The project rule is server-rendered pages with
  no JavaScript, and you must be able to defend every line. 200 lines of plain CSS you can
  read beats 200 kB you cannot. It also keeps the Content-Security-Policy strict: the browser
  is told to load styles **only from this server** and to run **no scripts at all**, so
  nothing is fetched from another site.
- **Java/C++ comparison.** CSS variables are named constants: `--accent` is declared once and
  used everywhere, like a `static final` or a `constexpr`. Dark mode redefines the constants,
  not the code that uses them.
- **A security detail.** The stylesheet has to be readable **before** login (the login page
  uses it), so `/css/**` was added to the public paths. A test checks that only that folder
  became public and that `/dashboard` still redirects to the login page.
- **Tradeoff.** No dropdown menus, no client-side sorting, no live validation: those need
  JavaScript. Every action is a full page load. For this kind of app that is acceptable.
- **Verified how.** Looked at in a real browser on 2026-12-11: desktop and phone width, light
  and dark. The browser check found one layout problem (the phone navigation bar), fixed in
  its own commit.
- **Say it.** "I styled elements instead of adding classes, used CSS variables for theming,
  and kept a Content-Security-Policy that forbids scripts and outside resources."

### 4b. The redesign: an application shell and a small set of components (added later on 2026-12-11)

Files: `static/css/app.css` (rewritten), every template, `fragments.html`, `web/NavAdvice.java`.
Tests: three new ones in `web/StylesheetTests`.

- **Problem.** The owner asked for an interface that looks "industry standard". The first
  stylesheet was tidy but looked like a document: a bar across the top and plain links.
- **What "industry standard" means here.** Business applications (ticketing, inventory,
  maintenance tools) share a layout, and people already know how to use it:
  1. an **application shell**: a menu fixed at the left, the page beside it, and the entry of
     the page you are on highlighted;
  2. **summary tiles** on the dashboard: the few numbers a person looks for first, each a link;
  3. **status badges**: "Open", "Active", "Retired" as small coloured labels, so a list can be
     scanned without reading;
  4. a **button hierarchy**: one filled button for the main action of a page, outlined buttons
     for the others, red for an action that ends something;
  5. **cards**: forms and tables sit on white panels on a grey background.
- **Decision 1: component classes replace "style the elements".** Section 4 styled bare
  elements. That stops working once two links on a page must look different (a main action
  and a plain link). So the stylesheet now has a short list of reusable classes: `.btn`,
  `.btn-secondary`, `.btn-danger`, `.badge`, `.card`, `.stats`, `.actions`, `.pager`,
  `.details`. This is what Bootstrap gives you; here it is about 430 lines you can read.
  **Comparison:** a component class is a small reusable function. `.btn` is written once and
  called from every page, instead of repeating its rules.
- **Decision 2: design tokens.** Every colour, corner radius and shadow is a CSS variable at
  the top of the file. Dark mode redefines the variables only. Professional design systems
  work the same way; the variables are called "tokens".
- **Decision 3: the highlighted menu entry comes from the server.** With no JavaScript, the
  page cannot work out its own address. `NavAdvice` now also supplies `navSection` (for
  example `"tasks"`), computed from the request address, and the menu link that matches gets
  `aria-current="page"`. The stylesheet highlights that attribute, and a screen reader
  announces "current page". One attribute serves both, so they cannot disagree.
  The rule list tests `/tasks/mine` before `/tasks`, because the longer address also starts
  with the shorter one. A test covers exactly that case.
- **Decision 4: accessibility basics that a reviewer will look for.** Every page has a
  `<main>` region and a "Skip to content" link (visible when you press Tab), keyboard focus is
  always outlined, and status is never shown by colour alone: a badge always carries its word.
- **Decision 5: no icons, no web font.** Both would normally be loaded from another site,
  which the Content-Security-Policy forbids. The system font is what many commercial
  applications use anyway.
- **What did not change.** No controller logic, no permissions, no data. `navSection` only
  picks a highlight; hiding or highlighting a link never grants access (rule 7).
- **Two tests were edited, and why.** They looked for the exact text `<td>Retired</td>` and
  `<td>Cancelled</td>`. The word is now inside a badge, so they look for
  `>Retired</span></td>`. They check the same fact (the status shown in the list).
- **Phone.** Under about 900 px the menu moves to the top and its links become one row that
  scrolls sideways. A slide-out menu would need JavaScript.
- **Verified how.** 900 tests pass (897 + 3 new). Looked at in a real browser: login,
  dashboard, task list and detail, equipment, departments, user form, task-card form,
  organization, an empty search; desktop and phone width, light and dark; no console errors.
- **Not on `main` yet.** This work is on the branch `ui-redesign`, for the same reason as the
  PostgreSQL rule tests: uncommitted work from another session was in the project folder.
- **Say it.** "I built an application shell with a fixed sidebar and a small component library
  in plain CSS: design tokens, a button hierarchy, status badges. The active menu item is set
  on the server with aria-current, so the visual highlight and the accessibility state are
  the same attribute."

## 5. The database is built by versioned scripts (Flyway), not by Hibernate

Files: `resources/db/migration/V1__baseline.sql`, `application.properties`
(`spring.jpa.hibernate.ddl-auto=validate`), `pom.xml`. Tests: `MigrationTests`.

- **Problem.** Until now Hibernate created the tables at startup from the Java classes
  (`ddl-auto=create` or `update`). That is fine while every start begins with an empty
  database. With real data it is dangerous: `update` only ever **adds**. It cannot rename a
  column, change a type, or move data, and it does all of it silently. Two installations can
  end up with different tables and nobody knows.
- **Decision.** The tables are created by numbered SQL files. Flyway runs each file exactly
  once, in order, and records it in its own table (`flyway_schema_history`). Hibernate is set
  to `validate`: at startup it only **compares** the tables with the entity classes and
  refuses to start if they disagree.
- **Why.** The database's structure becomes source code: reviewed, in Git, the same
  everywhere. `validate` is the safety net: if you add a field to an entity and forget the
  script, all 897 tests fail at startup instead of the mistake reaching real data.
- **Java/C++ comparison.** A migration is a commit for the database. `V1`, `V2`, `V3` are its
  history, and like commits that are already pushed, a script that has already run is never
  edited: you add a new one. (Flyway stores a checksum of each file and refuses to start if
  one changed.)
- **How V1 was made.** Hibernate was asked to print the tables it would create, and the
  output was tidied and commented. So V1 matches the entities by construction, and `validate`
  proves it on every start.
- **How you add a column from now on.** (1) Add the field to the entity. (2) Add
  `V2__what_it_does.sql` with the `ALTER TABLE`. (3) Run the tests. Never edit `V1`.
- **Alternatives.** Liquibase does the same job with XML/YAML files; Flyway's plain SQL suits
  someone strong in SQL. Keeping `ddl-auto=update` was the "it works today" option.
- **Tradeoff.** Every schema change is now two edits (entity and script) instead of one.
- **Say it.** "Hibernate generating the schema is fine for a demo but not for data you keep.
  I moved to Flyway migrations and set Hibernate to validate, so a mismatch between the
  classes and the tables stops the build."

## 6. PostgreSQL support, with one set of SQL for both databases

Files: `application-postgres.properties`, `docker-compose.yml`, `run-postgres.sh`,
`DatabasePasswordCheck.java`, the `@JdbcTypeCode(SqlTypes.VARCHAR)` lines on enum fields.
Tests: `postgres/PostgresSmokeTests`.

- **Problem.** H2 runs inside the application. That is ideal for a demo and for tests, but a
  real installation with many users wants a database **server**: built for many connections
  at once, with mature backup tools.
- **Decision.** A third profile, `postgres`. The same migration script runs on both
  databases. H2 stays for the demo, the tests and the single-computer `local` profile.
- **The one real incompatibility found.** Hibernate stored Java enums as a native `ENUM` type
  on H2 and as text with a `CHECK` on PostgreSQL, so one script could not satisfy both. The
  enum fields now say "store me as plain text" on every database. Lesson: "the ORM hides the
  database" is only mostly true, and you find the exceptions by running on the real thing.
- **How it was tested, honestly.**
  1. The **entire** test suite was pointed at a real PostgreSQL 18 once: 855 of 882 passed.
     The 27 failures were in nine test classes that depend on H2 itself (reading H2's
     catalogue of indexes, H2's behaviour after an error inside a transaction, or expecting
     an empty in-memory database for every test context). Reading each group's failure
     pointed at the tests, not the application; they were not rewritten for PostgreSQL.
  2. A permanent test, `PostgresSmokeTests`, starts a real PostgreSQL in Docker
     (Testcontainers), runs the whole workflow through the real services (first
     administrator, departments, import, equipment, task card with a revision, schedule,
     assign, reschedule, complete, next task, history, audit), checks the duplicate rules both
     in code and as raw database errors, checks that `%` and `_` in a search are treated as
     text, then **restarts the application** on the same database and checks the data is
     still there. Where Docker is missing, this one test is skipped instead of failing.
  3. The start script, the compose file and the backup script were run for real in a
     throwaway copy of the project.
  4. `PostgresDatabaseRulesTests` then closed the gap those 27 left: on a real PostgreSQL it
     checks that every index and unique rule in the scripts exists, that the database itself
     refuses bad rows **for the right reason** (the test compares PostgreSQL's error class,
     so a row refused by accident does not count), and that two requests arriving at the
     same instant (two sign-offs, two schedules, two identical departments) produce exactly
     one result. Races are decided by the database's locking, which is where two database
     products are most likely to differ, so they are worth testing on the real one.
  What is **not** done: no load test was repeated on PostgreSQL.
- **Why Docker.** `docker compose up -d db` gives the same PostgreSQL version on any machine
  with one command and nothing installed system-wide. The port is opened only to this
  computer (`127.0.0.1`).
- **Alternatives.** Drop H2 and use PostgreSQL everywhere: tests would need Docker and be
  slower, and the demo would need setup. Keeping both costs the discipline of writing SQL
  both understand.
- **Tradeoff.** The application's database user owns its tables (Flyway needs that). A
  stricter setup uses one user to migrate and a weaker one to run; that is still open.
- **Say it.** "I kept H2 for fast tests and added PostgreSQL for real use, with one set of
  Flyway scripts for both. I verified it by running the whole suite against PostgreSQL once
  and by a Testcontainers test that runs the full workflow and a restart."

## 7. HTTPS as an optional profile

Files: `application-https.properties`, `HttpsCheck.java`, `make-certificate.sh`,
`run-local.sh` / `run-postgres.sh` (`TORQUEBOOK_HTTPS=true`). Tests: `HttpsProfileTests`.

- **Problem.** Over plain HTTP, the password typed at login and the session cookie cross the
  network readable by anyone on the same Wi-Fi. That was the main "not ready for a network"
  blocker in the security review.
- **Decision.** A profile, `https`, added on top of `local` or `postgres`. It makes the server
  speak TLS on port 8443 using a certificate file, and marks the session cookie **Secure**
  (the browser then refuses to send it over plain HTTP). Spring Security adds the
  `Strict-Transport-Security` header by itself on HTTPS responses ("use HTTPS for this site
  from now on"). `make-certificate.sh` creates a self-signed certificate with the JDK's own
  `keytool`.
- **Secrets.** The certificate file and backups are git-ignored. The keystore password comes
  from `.env`, and the script passes it to `keytool` through the environment
  (`-storepass:env`) so it never appears in the list of running commands.
- **Fail fast.** `HttpsCheck` stops the start with one clear sentence if the password or the
  file is missing. Without it you get forty lines of stack trace from the web server.
  The same idea as `DatabasePasswordCheck`: check the configuration **before** anything is
  constructed. (Both are `BeanFactoryPostProcessor`s: code Spring runs after reading the
  configuration and before creating any object, a little like a static initialiser that can
  abort the program.)
- **Why a profile and not always on.** The demo must start with one command and no
  certificate. A profile is a named bundle of settings you opt into.
- **What "self-signed" means.** A certificate does two jobs: it encrypts, and it proves the
  server's identity because an authority vouched for it. A self-signed one encrypts but
  nobody vouches, so the browser warns once. Fine for your own computer or a shop's back
  room; for the internet you need a certificate from an authority (for example Let's
  Encrypt), usually on a reverse proxy in front of the app. That part is not built.
- **Tested how.** The test creates a certificate, starts the real server, connects over real
  TLS, and checks the page, the `Secure` flag and the header. A second test checks the
  opposite: **without** the profile the cookie is not Secure (otherwise the plain-HTTP demo
  could never stay logged in). Testing both directions is how you know a test can fail.
- **Tradeoff.** Certificates expire (this one after 365 days) and somebody has to renew them.
- **Say it.** "HTTPS is an opt-in Spring profile: TLS, a Secure cookie and HSTS. Secrets come
  from the environment, and a startup check turns a missing certificate into one clear
  message."

## 8. Automatic backups, with a restore that is actually tested

Files: `backup/BackupService.java`, `backup/BackupConfig.java`,
`application-local.properties`, `backup-postgres.sh`. Tests: `backup/BackupTests`.

- **Problem.** The `local` profile keeps everything in one file. One dead disk or one wrong
  delete and the maintenance history is gone. "Stop the app and copy the file" is a backup
  plan nobody follows.
- **Decision.** With the `local` profile the app writes a zip of the whole database at every
  start and once a day (12:30), into `backups/`, and keeps the newest 14.
- **Why H2's own `BACKUP TO` command.** Copying a database file while the database is
  writing can catch it half-written. `BACKUP TO` is the database copying **itself**
  consistently while it keeps running.
- **Why at startup too.** A shop computer is switched off at night. A fixed clock time alone
  might never fire.
- **Why a failed backup does not stop the app.** A full disk in the backup folder should not
  stop a technician recording maintenance. The failure is logged loudly as an error instead.
  This is a judgement call: for a bank, refusing to run without backups might be right.
- **Deleting is the dangerous part.** The code that removes old backups only touches files
  whose names match its own exact pattern; a test puts other files in the folder and checks
  they survive.
- **"A backup you have not restored is a hope."** The test unzips the backup into an empty
  folder, opens it as a database and checks it holds exactly the data from the moment of the
  backup (and still needs the database password).
- **Java/C++ comparison.** `BackupService` is a plain class with a constructor; it has no
  Spring annotations. `BackupConfig` is the only place that knows about Spring: it
  constructs the service and decides when it runs. That separation is why the service is
  easy to test. `@ConditionalOnProperty` means "these objects exist only if this setting has
  a value", so the demo and the tests have no backup timer at all.
- **PostgreSQL.** `backup-postgres.sh` runs `pg_dump` (PostgreSQL's own tool). It was run for
  real and its output restored into an empty database. It is manual: scheduling it is left
  to the operating system.
- **Tradeoff.** The backups sit on the same disk as the data. That protects against a
  mistake, not against a dead disk or a fire. Copying the folder somewhere else is still a
  human job. The zip is not encrypted.
- **Say it.** "Backups use the database's own online backup command, run at startup and
  daily, are pruned to the newest 14, and the restore is covered by a test."

## 8b. The second security review: attack it, then fix what gave way (2026-12-11)

Files: `SECURITY_REVIEW.md` ("Second security review"), `security/LoginAddressLimit.java`,
`security/LoginAddressFilter.java`, `accounts/PasswordRules.java`, `org/Paging.java`,
`backup/BackupService.java`, `security/SecurityConfig.java`. Tests: `SecurityHardeningTests`,
`LoginAddressLimitTests`, `RelativeRedirectTests`.

- **Method.** Reading code finds what you thought of. Sending hostile requests finds what you
  did not. So the demo was started and attacked with `curl` as four roles at once: forged
  forms, other people's ids, script text, absurd numbers, a forged Host header.
- **Result in one line.** The permission system held against everything. Seven smaller
  things gave way; all seven are fixed and tested. The list is in `SECURITY_REVIEW.md`.
- **The one to be able to explain: password spraying (S1).** A lock per username stops
  "many passwords, one account". It does nothing against "one password, many accounts",
  because no single account reaches the limit. The fix counts by network address too.
  **Comparison:** it is a second `unordered_map`, keyed by address instead of by name.
- **A filter, and why.** The address check must run before Spring Security checks the
  password. A servlet **filter** is code every request passes through before any controller,
  like a guard at the door. `LoginAddressFilter` is placed just before Spring's login filter.
- **Why not trust `X-Forwarded-For`.** It is a header the sender writes. Rule 7 again: never
  take a security decision from something the client supplies.
- **Bug found by attack, not by reading (S3).** `/tasks?page=999999999` made
  "page x 25" larger than an `int` can hold, and the request died with a server error. In
  C++ you know this as integer overflow. The lesson: every number from the address bar needs
  an upper bound as well as a lower one. `Paging.page` already had the lower one.
- **Defence in depth (S5, S6, S7).** None of these was exploitable alone. Each removes
  something an attacker could combine with a future mistake: inline styles, backups any
  local account can read, redirects that repeat a forged Host header.
- **What a review by the builder is worth.** Less than one by a stranger. The same mind
  wrote the code and chose what to attack. Before selling this, pay for an independent test.
- **Say it.** "The per-username lock did not stop password spraying, so I added a
  per-address limit in a servlet filter that runs before authentication. I found an integer
  overflow in paging by fuzzing the page parameter, and I check dependencies against OSV."

## 8c. Demo scenarios: one application, three fictional businesses (2026-12-11)

Files: `DemoScenarios.java`, `DemoDataSeeder.java`, `run-demo.sh`, `docs/SCENARIOS.md`.
Tests: `DemoScenarioTests`.

- **Request.** Show the product as a car shop, a collision repair shop that works with
  insurers, and a company the size of a national telecom operator.
- **Decision 1: scenarios are data, not code paths.** The application has no "collision
  mode". A scenario is only different rows: departments, machines, task cards. That is the
  point being demonstrated: the same code serves all three. **Comparison:** `Scenario` is a
  struct of lists; `seed()` is one function that walks it.
- **Decision 2: the default scenario was left exactly as it was.** Hundreds of tests log in
  as its users and count its rows. The new scenarios are a second path that those tests never
  enter, so nothing that passed before could break.
- **Decision 3: demo data is built through the services, not by inserting rows.** A demo
  machine with a duplicate code or an over-long name is refused like a real one.
- **Decision 4: fictional names only.** Project rule: no real company's name or data. "A
  company like Verizon" became "Demo Telecom Network Services"; the procedures are invented.
- **Decision 5: say what the product is not.** TorqueBook tracks the shop's own equipment. It
  does not handle insurance claims or customers' cars, and `docs/SCENARIOS.md` says so, with
  a list of what a real telecom operator would still need. A demo that overpromises loses
  the sale at the first hard question.
- **A rule that caught the builder.** The first version looked up the Technician with
  `users.findAll()`. `TenantQueryGuardTests` failed the build: application code may not load
  rows without naming the business. The fix keeps the created accounts in a map instead.
  This is what a guard test is for: it enforces a habit even on the person who wrote it.
- **Verified how.** 924 tests pass (920 + 4). Both new scenarios were started and looked at
  in a browser: dashboard, equipment, task cards, history, and a Supervisor's scoped view.
- **Say it.** "The demo scenarios are data-driven and seeded through the service layer, so
  they exercise the same validation and permission rules as real input."

## 9. What Claude decided NOT to do, and why

Saying no is also a decision, and an interviewer will ask.

| Not done | Why |
|---|---|
| Inspections, spot checks, analytics, Divisions | They need definitions only the owner has (what is inspected, by whom, what is measured). Building a guess would create code to throw away, and the project rules forbid copying real military procedures. They stay Post-MVP. |
| Retiring departments / work centers | Needs a business rule for what happens to the people, machines and open tasks inside (decision 3). |
| Changing the status label to "MVP" | The documents promised that label only after the owner's own hands-on check. Automated tests cannot say "this is what I wanted". The label stays "in development"; `docs/OWNER_CHECKLIST.md` is the remaining step. |
| Removing the demo users | They exist only with the `dev` profile and are needed for the December demo. |
| A separate, weaker database user for running the app | Useful hardening, but it doubles the setup steps. Written down as open. |
| A dependency vulnerability scanner in the build | The usual tool downloads a large database from an outside service on every build and wants an account key. That is a decision about an outside service, so it is left to the owner. |
| Pushing to GitHub | Publishing is not reversible in the way a local commit is. All work is in local commits; the owner pushes. |
| Editing `CLAUDE.md` | It is the owner's rule file. |

## 10. How the work was checked (and what was not)

"It compiles" and "the tests pass" are different claims from "it works". The checks used, in
rising order of trust:

1. **Unit and integration tests**: 897, all passing (`./mvnw clean test`, 2026-12-11).
2. **Guard tests** that fail when a future change forgets a rule: every list query must have
   a page limit; every page must render like a real request; no lookup by id alone; no page
   may send more than 15 SQL statements with 1,000 accounts; every template must link the
   stylesheet and contain no script; no profile may switch schema generation back on.
3. **The real thing instead of a stand-in**: a real PostgreSQL, a real TLS connection, a real
   zip restored into a real database.
4. **Running the scripts as a user would**, in a throwaway copy of the project with a
   throwaway `.env`, so the owner's own files were never touched: certificate, HTTPS start,
   PostgreSQL start, login as the first administrator, backup, restore.
5. **Looking at it**: a real browser, nine pages, phone and desktop width, light and dark.

Not done, so you know the edges: the new tests were not each "mutation checked" (breaking the
code on purpose to see the test fail), except where a pair of opposite tests does that job;
no accessibility audit; no test on Windows; no second-person code review; the load test was
not repeated on PostgreSQL.

## 11. Six ideas that came up again and again

1. **Check on the server, twice.** Controller and service both check the role, from the
   stored account. The page hiding a button is convenience, never security.
2. **Rules live in the code and in the database.** The code gives a friendly message; the
   database constraint is the guarantee when two requests race.
3. **Fail at startup, with one sentence.** A wrong setting should stop the program before it
   touches data, and say what to do.
4. **Secrets come from the environment.** Nothing secret is in Git; `.env.example` has empty
   values.
5. **Test the opposite case too.** "The cookie is Secure with HTTPS" means little without
   "and it is not Secure without".
6. **Write down what you did not do.** A known limit in a document is engineering; an unknown
   one is a surprise.

## 12. Where the earlier decisions are explained

| Topic | Where |
|---|---|
| Permissions decided on the server; scope inside the query | ARCHITECTURE 4.1, 4.2 |
| Validation in code and database | ARCHITECTURE 4.3 |
| Retire instead of delete | ARCHITECTURE 4.4 |
| Paging, indexes, the N+1 problem, 1,000 accounts | ARCHITECTURE 4.6, 4.12 |
| Completion as one transaction; history as read-only records | ARCHITECTURE 4.8, 4.9 |
| The security review and its fixes | SECURITY_REVIEW.md |
| Account state on every request, recurrence, card revisions, optimistic locking, profiles, the audit log | ARCHITECTURE 4.11 |
| Errors met on the way and what they taught | docs/ERRORS.md |

## 13. Words to know

- **Profile**: a named set of settings switched on at start (`dev`, `local`, `postgres`, `https`).
- **Migration**: a numbered SQL script that changes the database's structure once.
- **Schema**: the structure of a database (tables, columns, constraints), as opposed to its rows.
- **TLS / HTTPS**: encryption between browser and server. A **certificate** holds the server's
  public key; a **keystore** is the password-protected file holding certificate and private key.
- **HSTS**: a response header telling the browser to use only HTTPS for this site.
- **Session**: the server's memory of a logged-in browser, found through a cookie.
- **Bean**: an object Spring constructs and hands to whoever needs it (dependency injection
  is passing collaborators through the constructor, done by the framework).
- **Testcontainers**: a library that starts a real service in Docker for the length of a test.
- **Content-Security-Policy**: a response header listing what the page may load and run.
- **Online backup**: a consistent copy made while the database is in use.

---

## 14. The calculator's expression engine (step 1 of 5)

Files: package `calc`: `Tokenizer`, `Calculator`, `Expression`, `CalcMath`, `CalcFormat`,
`Op`, `Token`, `AngleMode`, `CalcException`. Tests: `CalculatorTests`, `CalcMathTests`,
`CalcFormatTests` (169 tests). No page and no database table yet; those are steps 2 to 5.

This is your CSC 113 Python calculator rewritten in Java. The design is the same three steps,
so you can explain it from what you already built:

| Step | Class | "2+3*4" becomes |
|---|---|---|
| 1. Tokenize (regex) | `Tokenizer` | `[2] [+] [3] [*] [4]` |
| 2. Shunting-yard to RPN | `Calculator.toRpn` | `2 3 4 * +` |
| 3. Evaluate with a stack | `Expression.evaluate` | `14` |

### 14.1 The engine is plain Java, with no Spring in it

- **Problem.** The calculator needs a web page, a history table and the math. Mixed together
  they would be hard to test and hard to explain.
- **Decision.** The engine classes have no Spring annotation, no database and no HTML (the
  one Spring class in the package, `CalcHistoryService`, came in step 2; see 15). Their
  methods are `static`, like functions in a C++ namespace. The web page (step 2) will call
  `Calculator.evaluate(text, mode)`, one line.
- **Why.** Math has no collaborators, so there is nothing for Spring to inject. 169 tests run
  in a fifth of a second because no application has to start.
- **Alternatives.** A Spring `@Service` bean. It would work, but it would add a framework to
  code that does not need one.
- **Tradeoff.** None worth naming here; this one is cheap.
- **Say it.** "I kept the parser as a pure library with no framework dependency, so I could
  unit-test every edge case in milliseconds and reuse it for the graph page."

### 14.2 Errors are thrown as `CalcException`, never returned as text

- **Problem.** Your Python bug: an error returned as a string was used in later math.
- **Decision.** Every failure throws `CalcException`; the message is the text for the user.
  `CalcMath.finite()` checks every result, so infinity and NaN become errors too
  (`10^300*10^300` gives "Error: Result too large", not "inf").
- **Why.** A method that returns `double` cannot return a message, so the compiler now
  prevents the old bug. In Python any variable can hold a string; in Java the type forbids it.
- **Java/C++ comparison.** `CalcException extends RuntimeException` is an unchecked
  exception, like a C++ exception: callers are not forced to declare it.
- **Alternatives.** One exception class per error (DivisionByZeroException...). More classes,
  and the page only needs the message.
- **Tradeoff.** The messages are the contract. Tests compare them letter for letter, so
  changing a message means changing a test.
- **Say it.** "Errors propagate as exceptions, and I check every intermediate result for
  infinity and NaN, so an invalid value can never flow into the next operation or be saved."

### 14.3 The order check is a single true/false value

- **Problem.** `2+*3`, `2(3)` and `2+` must be rejected with the right message.
- **Decision.** While reading tokens the parser keeps one boolean, `expectValue`. It is true
  at the start, after an operator and after `(`; false after a number and after `)`. A token
  that arrives in the wrong state is "invalid sequence of operations". If the text ends while
  a value is still expected: "expression must end with a number".
- **Why.** It is a two-state machine. Two states cover every case, which is why the test
  list of bad inputs is long and the code is short.
- **Tradeoff.** `2(3)` is an error, not 6. Implied multiplication is not supported, the same
  as your Python version.
- **Say it.** "Validation is a two-state machine inside the shunting-yard loop: expecting an
  operand or expecting an operator."

### 14.4 Unary operators bind tightest, so `(-)2^2` is 4

- **Decision.** Kept exactly as in your project: ln, sin, cos, tan, `!` and `(-)` have the
  highest precedence. So `(-)2^2` = `((-)2)^2` = 4, and `!3^2` = 36, and `ln e ^ 2` = 1.
- **Why.** It is your specification. But know that a math textbook reads -2² as -4. If an
  interviewer asks, the honest answer is "it is a documented rule of this calculator, and
  parentheses give the other reading: `(-)(2^2)`".
- **It caught me too.** My first test expected `!10^300` to say "Value too large". The engine
  answered "Error: Result too large", and the engine was right: it is `(!10)^300`. The test
  was corrected to `!(10^300)`.

### 14.5 Four places where this differs from the Python version (all recorded in REQUIREMENTS.md)

1. **A word must match exactly.** `sin`, `SIN`, `Sin` all work (your capital-letters bug).
   But `sine(0)` is "Unrecognized characters", where a letter-by-letter tokenizer would read
   `sin` then `e` and quietly answer sin(e) = 0.41. A wrong answer with no error is the worst
   kind of bug in a workshop tool. Cost: `sinPi` must be written `sin(Pi)` or `sin Pi`.
2. **12 significant digits.** A `double` gives `0.1+0.2 = 0.30000000000000004` and
   `sin(30°) = 0.49999999999999994`. `CalcFormat` rounds to 12 digits for display: 0.3 and
   0.5. `!10` shows `3628800`; scientific notation starts at 1e15.
3. **sin(Pi) is 0 and tan(90°) is an error.** Pi cannot be stored exactly, so `Math.sin(Math.PI)`
   is 1.2e-16 and `Math.tan` of 90° is 16331239353195370, a huge wrong number. Results within
   1e-15 of zero are treated as zero, and tan where cos is zero throws.
4. **Factorial stops at 170.** 171! is larger than a `double` can hold (about 1.8e308), so the
   overflow limit and the "do not freeze" limit are the same number. `!171` gives
   "Value too large" without looping at all.

### 14.6 The variable `x` is already there

`Calculator.parse(text, true)` accepts `x` and returns an `Expression` that can be evaluated
for many values of x. The calculator page will pass `false`, so there `x` is unrecognized.
The graph (step 4) will parse once and evaluate a few hundred times; an undefined point
throws `CalcException` and the graph will skip it.

---

## 15. The calculator page and its history (step 2 of 5)

Files: `web/CalculatorController.java`, `calc/CalcHistoryService.java`, `domain/CalcEntry.java`,
`domain/CalcEntryRepository.java`, `templates/calculator.html`,
`db/migration/V2__calculator_history.sql`. Tests: `CalculatorPageTests` (62), plus additions to
`RealRequestRenderingTests`, `RepositoryBoundsTests` and `PostgresSmokeTests`.

How one calculation travels (the same layers as every other feature):

| Layer | Class | Its one job |
|---|---|---|
| Web | `CalculatorController` | read the form, pick the page to show |
| Service | `CalcHistoryService` | calculate, then save, in one transaction |
| Engine | `Calculator` | the math (section 14) |
| Data | `CalcEntryRepository` | the SQL |

### 15.1 The history lives in the database, and it is yours alone

- **Problem.** The Python program kept the history in a list, in memory. A web server has
  many users at once and restarts now and then; a list in memory would mix everyone's
  calculations together and lose them at every restart.
- **Decision.** A table, `calc_entry`, with the person (`user_id`), the business
  (`business_id`, project rule 8), the time, the mode, the text and the answer.
- **Why it is private.** Every repository method takes the user AND the business, and the
  controller gets the user from the login (`Principal`), never from a form field. There is
  simply no method that could load someone else's line. A test posts a made-up `userId`
  field and checks nothing happens.
- **Alternatives.** Keep it in the HTTP session: simpler, but lost at logout and after 30
  idle minutes. Let the Administrator read everyone's: nobody asked for it, and scratch
  arithmetic is not maintenance data.
- **Tradeoff.** One INSERT per calculation, and the table grows without limit. Rows are
  tiny and each person can clear their own, so I did not build a cap. If it ever matters,
  "keep the newest 500 per person" is a small change in `CalcHistoryService`.
- **Say it.** "History is a table scoped by user and tenant in every query, and the user
  identity comes from the authenticated session, so there's no request a client could
  craft to read another person's rows."

### 15.2 "Errors are never saved" needs no special code

In `CalcHistoryService.calculate` the first line computes and the second line saves. A bad
expression throws `CalcException` on the first line, so the second never runs. This is the
payoff of 14.2: because errors are thrown, "save only successes" is just the order of two
lines. Fifteen tests check that each kind of error leaves the history empty.

### 15.3 Radians or degrees is sent with every request

- **Problem.** The terminal program had a variable `mode` that `rad` and `deg` changed. A
  web server has no variable that belongs to "this user's conversation".
- **Decision.** The mode is a radio button in the form and `?mode=DEGREES` in the address.
  The server reads it on each request and sends it back in the page. Anything that is not
  exactly `DEGREES` means radians, so a made-up value cannot cause an error.
- **Alternatives.** Store it in the session, or as a column on the account. Both are hidden
  state: with trig, a hidden mode is how you get a wrong answer without noticing. On the
  page, the mode is always visible next to the box, and each history line shows the mode it
  was calculated with.
- **Tradeoff.** If you open the page from the menu it starts in radians again.
- **Say it.** "HTTP is stateless, so instead of server-side mode state I carry the angle
  mode in the request and store it with each history row."

### 15.4 POST, then redirect, then GET

- **Problem.** If the answer page were the direct reply to the form's POST, pressing Reload
  would send the form again and save the same line twice.
- **Decision.** After a successful calculation the server answers "go to `/calculator`"
  (a redirect). The browser then does a GET, and Reload only repeats that harmless GET. The
  answer rides along as a "flash attribute": Spring keeps it for exactly one next request.
  After an ERROR there is no redirect: nothing was saved, so there is nothing to protect,
  and the page can keep your text in the box to correct.
- **Why.** The same pattern the task-card and password forms already use here.
- **Say it.** "Post/Redirect/Get, so a refresh can't duplicate the write."

### 15.5 A new table means a new numbered script (V2), never an edit to V1

- **Decision.** `V2__calculator_history.sql` creates the table. Flyway runs it once on every
  database that has only V1. The table repeats the rules in SQL (NOT NULL, lengths, a CHECK
  that the text is trimmed and not empty, the two allowed modes, foreign keys), so bad rows
  are refused even if the Java code is bypassed; a test tries fourteen bad rows.
- **What went wrong.** The first full run failed one test: `PostgresSmokeTests` expected
  exactly 1 row in Flyway's history table, and now there are 2. The application was right
  and the test had a hard-coded number. It now counts the script files instead. It is
  written up in `docs/ERRORS.md`, and the good news inside it: that test runs on a real
  PostgreSQL, so V2 is proven there too.
- **Say it.** "Schema changes are append-only migrations; I never edit one that has run."

### 15.6 What was checked, and how

- 1,129 automated tests passed after `./mvnw clean test` at the end of step 2 (169 engine, 62 page, the rest as before).
- Claude opened the real page as `demo.tech` in a browser: `2+3*4` gave 14, `SIN(30)` in
  degrees gave 0.5, `1/0` showed the error and saved nothing, the history showed two
  numbered lines.
- **Not checked by you yet.** The inputs to try, with the expected results, are in
  `docs/CALCULATOR_CHECK.md`; five minutes with it is the completion check for this step.

---

## 16. The workshop torque calculators (step 3 of 5)

Files: `calc/TorqueCalculators.java` (the math), `calc/TorqueUnit.java`, `LengthUnit.java`,
`ForceUnit.java`, `TorqueResult.java`, `web/TorqueCalculatorController.java`,
`templates/calculator-torque.html`, `db/migration/V3__torque_history.sql`,
`domain/CalcKind.java`. Tests: `TorqueCalculatorsTests` (80), `TorquePageTests` (34).

| Calculator | Formula | Example |
|---|---|---|
| Unit conversion | 1 ft·lb = 1.3558179483 N·m; 1 ft·lb = 12 in·lb | 100 ft·lb = 135.6 N·m = 1200.0 in·lb |
| Extension / crowfoot | setting = desired × L ÷ (L + E) | 100 N·m, L 300 mm, E 50 mm: set 85.7 N·m |
| Multiplier | output = input × ratio × efficiency | 100 N·m × 4 × 0.9 = 360.0 N·m |
| Force × lever arm | torque = force × length | 50 lbf × 18 in = 900.0 in·lb = 75.0 ft·lb = 101.7 N·m |

### 16.1 BigDecimal here, double in the expression calculator

- **Problem.** A `double` is binary: it cannot store 0.1 exactly, so sums carry tiny errors.
  Fine for a scratch calculator that shows 12 digits. Not something to leave to chance for a
  number that goes onto a torque wrench.
- **Decision.** The torque calculators use `BigDecimal`: decimal digits stored exactly, like
  arithmetic on paper. Rounding happens once, in one method (`show`), at the very end.
- **Java/C++ comparison.** `BigDecimal` is a class, not a primitive: `a.multiply(b)` instead
  of `a * b`, because Java has no operator overloading (C++ would let you write `a * b`).
  It is immutable, like `String`: every operation returns a new object.
- **Why the two calculators differ.** The expression calculator needs sin, ln and powers,
  which `BigDecimal` does not have. The torque formulas need only × ÷ +, which it does
  exactly. Each tool where it fits.
- **Tradeoff.** More verbose code. Division needs a stated precision (`MathContext.DECIMAL64`,
  16 digits), because 1 ÷ 3 never ends.
- **Say it.** "For the safety-relevant numbers I used decimal arithmetic and a single,
  explicit rounding step, instead of binary floating point."

### 16.2 Your two constants did not quite agree, so I used the definitions

- **Problem.** You gave 1 ft·lb = 1.35582 N·m and 1 N·m = 8.8507 in·lb. Both are correct to
  the digits shown. But chained together they say 1 ft·lb = 1.35582 × 8.8507 = 12.00006 in·lb,
  and a foot is exactly 12 inches. Rounded constants multiply their rounding errors.
- **Decision.** One measured constant, to more digits: 1 ft·lb = 1.3558179483 N·m (from
  1 lbf = 4.4482216152605 N and 1 ft = 0.3048 m, both exact by definition). Inch-pounds are
  always ft·lb × 12, exactly. Every conversion goes through ft·lb.
- **Check.** A test proves the constant rounds to your 1.35582, that 1 N·m comes out as
  8.8507 in·lb at four decimals, and that it equals the product of the two definitions.
- **What you see.** The page shows the constant that is actually used, so the working on
  screen can be repeated on a hand calculator and gives the same result.
- **Say it.** "Two rounded conversion factors were mutually inconsistent in the fifth digit,
  so I derived one factor from the exact unit definitions and made the 12:1 relation exact."

### 16.3 Rounding: one decimal, two below 10, halves up

- **Decision.** 85.714 shows as 85.7; 8.1818 as 8.18; 10.05 as 10.1. The page says so.
- **Why.** A click-type wrench is set to about 1 part in 100 of its scale at best. One decimal
  is already finer than the tool; more digits would suggest an accuracy that is not there.
  Below 10 (small in·lb or N·m values) one decimal would lose too much, so two.
- **An edge that had to be handled.** 9.995 rounds to "10.00" at two decimals, which then
  breaks the "one decimal from 10" rule. `show` rounds to two decimals, looks at the result,
  and if it reached 10 rounds the original again to one: "10.0". A test covers it.
- **Never zero.** A result that would display as 0.00 is an error ("Result is smaller than
  0.01"), because "0.00 N·m" would look like an answer.

### 16.4 Strict number fields

- **Decision.** A field accepts digits with an optional decimal point, greater than 0, up to
  6 digits before the point and 4 after. `85,5`, `1e3`, `-5`, `85 N·m` are refused with a
  message that names the field. Nothing is guessed.
- **Why.** `85,5` means 85.5 in much of the world and could be read as 855 by lenient code.
  For a torque value a refusal is better than a guess. Negative and zero make no physical
  sense in these formulas. The digit limit also guarantees every line fits the history table.
- **Units come from a dropdown,** but the server still checks them (`choice`): the dropdown is
  in the browser, and the browser can be made to send anything.
- **Generics, once.** `choice(Class<E> type, ...)` is a generic method: one method that reads
  a `TorqueUnit`, a `LengthUnit` or a `ForceUnit`. It is the Java form of a C++ function
  template (`template<typename E>`).

### 16.5 What the page says about safety, and what the formula does not cover

- Every result shows: the result with its unit, the general formula, the formula with your
  numbers in it, and "The manufacturer's specification is always the authority." The same
  sentence is at the top of the page.
- **Extension formula.** It is valid for an extension pointing straight out from the wrench.
  The page says that, says that at 90 degrees no correction is needed, and says where L and E
  are measured. An angled extension needs the effective length (E × cosine of the angle);
  that is not built, on purpose: one more input is one more thing to get wrong.
- **Multiplier.** Efficiency is typed in percent and cannot exceed 100. The page tells the
  user to take ratio and efficiency from the multiplier's own chart.
- **Be honest in an interview.** These are textbook formulas implemented and tested by
  software. The tests prove the code matches the formulas. They do not prove a formula suits
  a particular tool or joint. That is why the notice is there.

### 16.6 One method for four forms (a function passed as a parameter)

- **Problem.** The four POST routes do the same thing: read the fields, calculate, save and
  redirect, or show the error. Only the calculation differs.
- **Decision.** One private method, `run(...)`, takes the differing part as a parameter of
  type `Function<Map<String,String>, TorqueResult>`. Each route passes a lambda, for example
  `f -> TorqueCalculators.convert(f.get("convertValue"), f.get("convertUnit"))`.
- **Java/C++ comparison.** A lambda is a small unnamed function, as in C++ (`[](auto f){...}`).
  `Function<A,B>` is the type "takes an A, returns a B", like `std::function<B(A)>`.
- **A safety detail.** The form arrives as a map of ALL posted fields, which includes the
  CSRF token. Only the 15 known field names are copied out before anything is echoed back or
  kept for the next page. A test checks that nothing else gets through.

### 16.7 The history table grew by a new script, V3

- **Decision.** Torque results go into the same `calc_entry` table, marked by a new column
  `kind` (EXPRESSION or TORQUE). A torque line has no radians/degrees, so `angle_mode` may now
  be empty, and a CHECK constraint ties the two together: an expression line must have a mode,
  a torque line must not. The result column grew from 40 to 120 characters for the
  three-unit results.
- **Why V3 and not an edit to V2.** V2 may already have run on a database (yours, if you
  started the app after step 2). Flyway refuses to start if a script that has run is changed.
  A new script is always safe. Existing rows get `kind = 'EXPRESSION'` from the column default.
- **Alternatives.** A second table for torque lines: two tables, two lists, two "clear"
  buttons, for the same idea ("a log of my calculations").
- **Say it.** "I extended the table with a discriminator column and a CHECK constraint that
  keeps the two row shapes valid, in a new migration."

### 16.8 What was checked

- 1,243 automated tests pass after `./mvnw clean test`, including V3 on a real PostgreSQL.
- Two test mistakes of my own on the way, both caught by the first run: an input with eight
  decimals (the four-decimal rule correctly refused it), and a variable named `org` in the
  test base class hiding the package name `org.assertj`.
- Claude used the real page as `demo.tech`: 100 N·m, L 300 mm, E 50 mm gave 85.7 N·m with the
  formula, the working and the notice, and the fields kept their values.
- **Not checked by you yet.** `docs/CALCULATOR_CHECK.md` now has a torque section.

---

## 17. The graph page (step 4 of 5)

Files: `calc/GraphPlotter.java` (sampling and scaling), `calc/GraphPlot.java` (the result as
data), `calc/GraphRange.java` (the x range and the zoom links), `CalcMath.gammaFactorial`,
`web/GraphController.java`, `templates/calculator-graph.html`, a few lines in `app.css`.
Tests: `GraphPlotterTests` (57), `GraphPageTests` (39).

### 17.1 No matplotlib, no sympy, no JavaScript: the server draws an SVG

- **Problem.** The Python version opened a matplotlib window and parsed with sympy. This app
  is Java, and its pages may not run any script (the Content-Security-Policy forbids it).
- **Decision.** The server calculates the points and writes them into the page as SVG. SVG is
  a picture described in text: `<polyline points="70.0,470.0 71.2,468.5 ...">` means "draw a
  line through these points". The browser draws it; nothing runs in the browser.
- **Why.** No new dependency, no script, and the picture follows the stylesheet (light and
  dark mode) because its colors are CSS like everything else.
- **Alternatives.** A JavaScript charting library: against the project's rule and its
  security policy. A PNG image made on the server: needs an image route, is blurry when
  enlarged and ignores dark mode.
- **Tradeoff.** No dragging or pinch-zoom; zooming is by links (17.3).
- **Say it.** "The page has a strict no-script CSP, so I render charts server-side as inline
  SVG, sampled by the same expression engine the calculator uses."

### 17.2 The parser is reused; that is what step 1 prepared

`Calculator.parse(text, true)` returns an `Expression` that accepts `x`. The plotter calls
`expression.evaluate(mode, x)` 601 times. Parsing happens once, evaluation many times: this is
why the engine was split into "parse" and "evaluate" in step 1 (14.6). sympy's job (turning
text into something that can be evaluated) is done by your own shunting-yard code.

The cost is syntax: the graph uses the calculator's rules, so `2*x`, not `2x`; `!x`, not `x!`;
`(-)x`, not `-x`. The page's help table says so, and `^` needs no conversion to `**`.

### 17.3 Zoom is a link, and every picture is sampled afresh

- **Problem.** matplotlib re-samples when you zoom so the curve stays accurate. How, without
  a script?
- **Decision.** "Zoom in", "Zoom out", "Move left", "Move right" and "Reset" are ordinary
  links to the same page with a different `from` and `to`. Each request calculates 601 points
  across exactly the range asked for. So a zoomed picture is as detailed as the first one,
  by construction: there is no "old curve" to stretch.
- **Why GET.** Drawing changes nothing and saves nothing, so the whole request lives in the
  address: `?fn=x^2&from=-5&to=5`. A graph can be bookmarked or reloaded freely. There is no
  POST route at all (a test checks that a POST is refused).
- **`GraphRange`** computes the four neighbouring ranges. It uses `BigDecimal` so the links say
  `-5` and `2.5`, not `-4.999999999`. Values are kept to 6 decimals; a link that would leave
  the allowed range (narrower than 0.0001, or beyond 999999) is not shown.
- **Say it.** "Zoom is stateless: each zoom level is a URL, and the server re-samples the
  function for that window."

### 17.4 Points with no value, and curves that run off to infinity

- **Undefined points.** `1/x` at 0 throws `CalcException` (14.2). The plotter catches it for
  that one point, marks the point as missing, and counts it. The curve is ended there and a
  new piece starts after it. The page says how many points were skipped.
- **Asymptotes.** Next to 0, `1/x` is -30 on one side and +30 on the other. Joining those
  two points would draw a vertical line that is not part of the function. Rule: if one point
  is above the top of the picture and the next is below the bottom (or the reverse), the
  curve is broken between them. `tan(x)` from -10 to 10 comes out as seven separate pieces.
- **The y range.** If the picture showed everything from -30 to +30, most of `1/x` would be
  squashed flat. `yRange` sorts the values, takes the middle 90%, widens that generously,
  and never goes beyond the true lowest and highest value. For `x^2` this changes nothing
  (0 to 100); for `1/x` it shows about -8 to 8. This is a judgment rule, not mathematics:
  the tests pin down its results for typical functions.
- **Nothing to draw.** `ln(x)` from -10 to -1 has no value anywhere: a message, no picture.

### 17.5 Factorial between the whole numbers: the gamma function

- **Problem.** The calculator's `!` accepts whole numbers only. A graph of it would be a few
  dots.
- **Decision.** On a graph, `!x` uses the gamma function: gamma(n + 1) equals n! at whole
  numbers and is a smooth curve in between (0.5 "factorial" is about 0.886). This is what
  your Python version did through sympy. The calculator page keeps the strict rule: `!0.5`
  is still "Domain Error" there.
- **How.** `CalcMath.gammaFactorial` uses the Lanczos approximation: a fixed list of nine
  numbers and a short formula, accurate to about 15 digits. Whole numbers still use the exact
  loop. It has no value at -1, -2, -3..., where the graph gets a gap.
- **Honesty for an interview.** I did not derive the Lanczos numbers; they are the standard
  published set. What you can defend is the test: the method is checked against known values
  (0.5! = 0.886226925452758, 4.5! = 52.34277778455352, and n! for whole numbers).
- **How the engine knows.** `Expression` carries one boolean, `forGraph`, set when it is
  parsed with `allowVariable = true`.

### 17.6 Two formatters for one number

The grid labels use `CalcFormat.format` (12 digits), which turns 0.6000000000000001 into 0.6.
The caption under the picture uses the new `CalcFormat.brief` (4 digits): the first version
said "y shown from -1.09999863818 to 1.09999863818" for a sine wave in radians, because no
sample lands exactly on the peak. A caption needs "-1.1 to 1.1". A test found this.

### 17.7 What went wrong on the way (all five were my test expectations)

The first run of the 96 new tests had 5 failures. In every case the program was right and
the expectation was wrong, but each taught something:

1. The caption with 12 digits (17.6): the code was "correct" but unhelpful, so the code changed.
2. I claimed zooming in and out returns to exactly the same range. With links rounded to
   6 decimals that holds for 7 zooms, then drifts by a hair. The claim and the test were
   corrected to say what is true.
3. I expected at least 4 grid lines; for -999999 to 999999 there are 3 (-500000, 0, 500000),
   which is fine.
4. I expected no "Zoom in" link for a range 0.0002 wide; halving it gives exactly the
   allowed minimum 0.0001, so the link is rightly there.
5. `x!` gives "invalid sequence of operations", not "must end with a number".

The lesson is the one from 14.4: write down what you expect before you run it, and when the
two disagree, find out which one is wrong instead of assuming.

### 17.8 What was checked

- 1,339 automated tests pass after `./mvnw clean test`.
- Claude opened the real page as `demo.tech`: `tan(x)` drew seven clean branches with grid,
  axes and numbers, in dark mode; "Zoom in" loaded the same function from -5 to 5.
- **Not checked by you yet:** the graph section of `docs/CALCULATOR_CHECK.md`. A picture
  is the one thing a test cannot judge well: tests count pieces and check numbers, but only
  eyes can say whether it looks right.

---

## 18. The calculators as a whole (step 5 of 5: the wrap-up)

Step 5 wrote no program code. It brought the guides up to date: the README (status, page
table), `ARCHITECTURE.md` (the `calc/` package, 4.14, the "not built" list), `DEMO_SCRIPT.md`
(part 8), `OWNER_CHECKLIST.md` (session 5 and seven decisions for you), and one line in
`CLAUDE.md` so a later session knows the calculators exist and that you commit them yourself.

### 18.1 The map

| You type | Page | Controller | Does the work | Saved? |
|---|---|---|---|---|
| `(2+3)*4` | `/calculator` | `CalculatorController` | `Calculator`, `CalcMath` (double) | yes, your history |
| torque, lengths, units | `/calculator/torque` | `TorqueCalculatorController` | `TorqueCalculators` (BigDecimal) | yes, your history |
| `sin(x)`, a range | `/calculator/graph` | `GraphController` | `Calculator` + `GraphPlotter` | no |

All three need a login and nothing else. All three report every problem as a `CalcException`
message on the page; none can produce a 500 error from what a user types (the tests try).

### 18.2 What came from Python, feature by feature

| Python feature | In TorqueBook |
|---|---|
| Regex tokenizer | `Tokenizer`, one pattern, whole words only |
| Shunting-yard, RPN, stack | `Calculator.toRpn`, `Expression.evaluate` |
| Precedence, right-associative `^` | the `Op` enum |
| Power, factorial, ln, trig, errors | `CalcMath`, same messages |
| "rad" / "deg" | a radio button, sent with every request |
| History, "history", "clear" | table `calc_entry`, per person; a button |
| Errors never saved, never crash | exceptions; the save line comes after the calculation |
| "graph" with matplotlib and sympy | SVG from the server, the same parser, gamma for `!x` |
| Zoom re-sampling | every picture is sampled afresh; zoom is a link |
| "help" | a table on each page |
| "exit" | Log out |
| The four bugs you found | capitals accepted; infinity is an error; errors are thrown; 441 tests |

### 18.3 Why it took five steps

Each step ended with every test passing and something you could check, and each one built
only on what was already tested: the engine alone, then a page around it, then the torque
math and its page, then the graph on top of the same engine, then the documents. When the
first PostgreSQL run failed in step 2, there was exactly one new thing that could have caused
it. That is the point of small steps: not speed, but knowing where to look.

### 18.4 A sixty-second answer to "tell me about this feature"

"I'd written a terminal calculator in Python for a class: a regex tokenizer, the
shunting-yard algorithm and a stack evaluator. I brought it into my Spring Boot maintenance
app. The parser is a plain Java library with no framework in it, so I could test hundreds of
edge cases in milliseconds, and I reused it for a graph page that renders SVG on the server,
because the app has a no-script security policy. For the workshop torque calculators I
switched to decimal arithmetic, show the formula and the working beside every result, and
state that the manufacturer's spec is the authority, because a wrong torque value is a safety
problem. History is a table scoped to the user and the tenant in every query. There are about
440 tests for it, including the database constraints and a run on real PostgreSQL."

Every sentence of that points at a section above (14 to 17). If you can explain those
sections with the files open, you can defend the feature.

### 18.5 What is still yours to do

1. `docs/CALCULATOR_CHECK.md`, about 20 minutes (session 5 of the owner checklist).
2. Check two torque results against a source you trust.
3. The seven decisions in the owner checklist ("accept all" is a valid answer).
4. Commit, in VS Code. Nothing of the calculators is committed.

---

## 19. The wrench on the login page (2026-12-12)

> **Removed on 2026-12-18 at your request (section 22).** `LoginWrench`, its drawing, styles
> and tests no longer exist. 19.1 to 19.5 are kept because the ideas in them (a random choice
> made on the server, the checkbox trick, a security test tripped by decoration) are still
> good interview material. 19.6 and 19.7 still apply, to the graph.

Files: `web/LoginWrench.java`, `web/PageController.java` (the `/login` method),
`templates/login.html`, a block in `app.css`. Tests: `LoginWrenchTests` (6), and a change to
`LoginMessageTests`.

You asked for something more interactive on the login page: a torque wrench or a crescent
wrench at random, in silver, gold or "binary", that stays on the page and does something on
Space.

### 19.1 "Random" is decided on the server

- **Decision.** `LoginWrench.pick(random)` chooses one of 2 kinds and one of 3 finishes. The
  controller puts the result in the model, and the template draws that wrench as SVG.
- **Why on the server.** Random choice in the browser means JavaScript, which this app does
  not run. The server already builds the page, so it can choose.
- **Why the random source is a parameter.** `pick` takes a `RandomGenerator`. The real page
  passes `ThreadLocalRandom`; a test passes `new Random(42)`, which gives the same sequence
  every run, so the test can prove all six combinations are reachable. This is dependency
  injection in its smallest form: pass in the thing you would otherwise not control.
- **Not `SecureRandom`.** That is for secrets (tokens, passwords). A decoration needs no
  secrecy, and using the heavy tool everywhere hides where security actually matters.

### 19.2 Interactive without JavaScript: the checkbox trick

- **Problem.** "Press Space and it turns" sounds like a script.
- **Decision.** Inside the wrench block there is an invisible checkbox, and the picture is its
  `<label>`. Browsers already tick a checkbox when you click its label, or when it has the
  focus and you press Space. The stylesheet then says: while the checkbox is ticked, rotate
  the drawing by a quarter turn and show the word ("click!" for the torque wrench, "snug!"
  for the crescent wrench). One CSS line does it:
  `.wrench-toggle:checked + label .wrench-body { transform: rotate(0deg); }`
- **Why it stays.** The state lives in the checkbox. Nothing is removed from the page; press
  again and it swings back.
- **Details that matter.**
  - The checkbox is outside the login form, so it is never sent to the server (tested).
  - It is hidden with `opacity: 0`, not `display: none`: a `display: none` control cannot be
    reached by keyboard. The focus outline is drawn on the picture instead.
  - The cursor still starts in the username box, because that is what people came for. The
    wrench comes just before it, so the keyboard reaches it with **Shift+Tab, then Space**.
    While the cursor is in the username box, Space types a space, as it must.
  - `prefers-reduced-motion`: someone who has asked their computer for less animation gets
    the turn without the swing.
- **Tradeoff.** It is a known trick, slightly indirect to read. The comment in the template
  explains it.
- **Say it.** "The app has a no-script policy, so I made it interactive with a checkbox and
  the CSS :checked selector. The browser's built-in behavior is the event handler."

### 19.3 "Binary" is a pattern fill

The silver and gold wrenches are the same shapes with a different fill color. For "binary",
the shapes are filled with an SVG `<pattern>`: a small tile containing `01` over `10`,
repeated like wallpaper. The wrench is then visibly made of 0s and 1s, with no extra drawing.
The fill is set in the template (not the stylesheet), because a `url(#...)` reference in a
separate CSS file would point into the CSS file, not into the page.

### 19.4 The decoration broke a security test, and that was the test doing its job

Read `docs/ERRORS.md`, 2026-12-12. Short version: one test checks the failed-login page is
identical for a real and a made-up username (so nobody can discover which accounts exist).
A random picture made two loads differ. The fix was not to delete or loosen the test in
general, but to exclude exactly the wrench block, the way the test already excluded the
random CSRF token, and to keep comparing everything else. Worth telling in an interview: "a
cosmetic change failed a security test; here is how I decided the test was still right."

### 19.5 What was checked, and what was not

- 1,356 automated tests pass after `./mvnw clean test` (2026-12-13; 19.6 and 19.7 added 11).
- In a real browser Claude saw all six wrenches (2026-12-12: the gold, silver and binary
  crescent wrench and the binary torque wrench; 2026-12-13: the silver and the gold torque
  wrench), turned one by a click and one by Shift+Tab then Space, and saw the word appear.
- On 2026-12-13 Claude also saw the login page in light mode at phone width (375 pixels):
  nothing runs off the side of the screen.
- Whether the drawings look good is your call; they are simple shapes.

### 19.6 A mistake found on 2026-12-13: half a comment in the stylesheet

- **Problem.** The session of 2026-12-12 ended in the middle of an edit to `app.css`. The
  comment above the graph rules had lost its opening `/*`, so the file contained loose words
  followed by `*/`.
- **Why it matters.** CSS has no compiler. A browser that meets text it cannot read throws
  away everything up to the next `}` and carries on without a word. Here that was the
  `.graph { ... }` rule: the picture on the Graph page lost its width limit and background.
  Compare C++ or Java, where one stray token stops the build. In CSS nothing stops.
- **Why no test saw it.** All 1,345 tests passed. They check that the stylesheet is served
  and that pages link to it; none read it for mistakes.
- **Decision.** Put the `/*` back, and add one test to `StylesheetTests`: take the comments
  out of the file; no `/*` or `*/` may be left over, and every `{` must have its `}`.
- **Alternative.** A real CSS checker (a "linter"). Rejected: those are JavaScript tools, a
  second toolchain for one 200-line file. Twelve lines of Java catch this kind of mistake.
- **Tradeoff.** The test catches unclosed comments and braces only, not a misspelt property.
- **How to explain it.** "CSS fails silently, so I test the two structural mistakes that can
  hide a whole rule, and I look at the page in a browser for the rest."
- **Checked.** The new test fails on the broken file and passes on the repaired one. In the
  browser the graph of `x^2` is drawn 800 pixels wide with its background and blue curve.

### 19.7 The browser checks turned into tests (2026-12-13)

File: `src/test/java/com/torquebook/web/DrawingStyleTests.java` (10 tests).

You said "automate all those tests". I took that to mean: the things I had just checked by
hand in a browser (19.5 and 19.6) should be checked by the test run from now on, so nobody
has to remember to look. If you meant something else, for example "run the tests
automatically before every commit", say so; that is a different, small job.

- **Problem.** A hand check is done once. The next change can undo it and nobody notices.
  But a JUnit test has no screen: it cannot "look" at a page.
- **Decision.** The test reads the stylesheet the way a browser does. `liveRules(css)` takes
  the comments out, cuts the file into rules, and keeps a rule only if its selector is
  readable, because a browser throws away a rule it cannot read. The result is a
  `Map<String, String>`: selector to declarations. The tests then ask that map questions.
  In C++ terms it is a 40-line hand-written parser feeding a `std::map`.
- **What each hand check became.**

  | Checked by hand | Now a test |
  |---|---|
  | All six wrenches are drawn and coloured | Loads `/login` until all six have come up; every `class` in the drawing must have a kept rule |
  | The graph is styled | Every `class` in the graph must have a kept rule; `.graph` must still have its width limit and background |
  | A click or Space turns the wrench | The `:checked` rules exist, the label comes straight after the checkbox, the moving parts are inside the label, no script |
  | The keyboard reaches it | The checkbox is not `display: none`; there is a focus outline rule |
  | Light and dark mode | Every colour variable in use is defined for both modes; the parts drawn on the page background use variables, not fixed colours |
  | Phone width | The wrench is 15rem wide, under the 20rem of the narrowest phone; drawings are `width: 100%` and nothing sets a minimum width |

- **Alternative.** Drive a real browser from the tests (Selenium or Playwright). That is what
  larger teams do and it would see the real pixels. Rejected for now: it adds a dependency, a
  browser download of some hundred megabytes, and tests that take seconds each and sometimes
  fail for reasons of timing. For two small drawings that is too much machinery. It becomes
  worth it when the pages grow, and it is a fair thing to name in an interview as the next step.
- **Tradeoff.** These tests prove the rules exist and are attached to the right elements.
  They do not prove the result looks good, or that a browser lays it out as expected. The
  numbers are also tied to this stylesheet: change the wrench to 30rem and the phone test
  fails on purpose, and you then decide which of the two is wrong.
- **The reader is tested too.** A test tool with a mistake in it gives false comfort. One
  test feeds `liveRules` a small stylesheet with half a comment in it and checks that it
  drops exactly the rule a browser would drop.
- **Checked that the tests can fail.** With the mistake of 19.6 put back, three of the ten
  fail (graph styled, colours, graph shrinks). With the file repaired all ten pass, and so
  does the whole suite: 1,356 tests after `./mvnw clean test`.
- **How to explain it.** "I could not look at the page from a unit test, so I modelled the
  one browser behaviour that had bitten me, silently dropping unreadable rules, and tested
  against that model. I know its limit, and I know what tool I would reach for next."

## 20. The briefing, and a fork I found while writing it (2026-12-18)

File: `docs/BRIEFING.md`.

- **What you asked.** A detailed briefing for after finals: done, not done, to refine. You
  also said you want to make money with TorqueBook.
- **Decision 1: check, do not copy.** I rebuilt the picture from the code and a fresh test
  run instead of summarising older notes. That is how two stale facts turned up: the README
  still said 897 tests, and, far more important, GitHub's `main` had four commits this
  folder never received (briefing, section 3.1).
- **How the fork was found with Git blocked.** Git refused to run (an Xcode licence prompt).
  A Git repository is only files: a branch is a text file holding a commit's id, and a
  commit is a compressed file naming its parent and its folder tree. A 30-line Python script
  read those files and compared the two trees. Worth knowing for an interview: "Git is a
  content-addressed store; when the tool was unavailable I read the objects directly."
- **Decision 2: do not attempt the join by hand.** I could have copied files across without
  Git. Rejected: a merge done without the tool that records it leaves a history that lies
  about what happened, and eight files conflict. One password prompt from you makes it safe.
- **Decision 3: for the business question, say what I do not know.** The briefing separates
  what the code can prove (tests) from what only a customer can prove (that a shop wants
  it), and it names the points that need a lawyer rather than guessing at them.
- **Lesson.** Two lines of work on one project must be joined often. Here they ran apart
  for a week and nobody noticed, because each side's tests passed. "My tests pass" says
  nothing about code you have not pulled.

## 21. Joining two lines of work (2026-12-18)

Files touched by hand: `static/css/app.css`, `templates/fragments.html`,
`templates/login.html`, the three `calculator*.html` templates, `web/NavAdvice.java`,
`web/DrawingStyleTests.java`. Background: section 20 and `docs/BRIEFING.md`, 3.1.

### 21.1 The situation
GitHub's `main` was four commits ahead of this folder (among them the redesigned interface).
This folder had a week of uncommitted work (calculators, wrench) built on the older state.

### 21.2 Decision: stash, fast-forward, re-apply (and why not "branch and merge")
- **The steps.**
  1. `git stash push -u`: Git puts every uncommitted change, new files included (`-u`), into
     a hidden commit and returns the folder to the last commit. Think of it as a clipboard
     that survives a restart.
  2. `git merge --ff-only origin/main`: move `main` forward to GitHub's `main`. "Fast-forward"
     means the old `main` is an ancestor of the new one, so nothing has to be combined; the
     branch pointer just moves. `--ff-only` makes Git refuse if that is not true.
  3. `git stash apply`: replay the stashed changes on the new state. `apply` keeps the stash;
     `pop` would delete it. I kept it as a safety copy.
- **Alternative, the one the briefing first named.** Commit the work on a branch and merge
  GitHub's `main` into it. Cleaner in general, because the merge is then recorded in the
  history. Rejected here because your rule is that you make the calculator commits yourself.
  The stash route joins the code and leaves every commit to you.
- **Tradeoff.** The history will not show that a join happened: your commit will simply sit
  on top of GitHub's `main`. This section and `REQUIREMENTS.md` are the record instead.
- **Two safety copies first.** The stash itself, with a second name pointing at it
  (`refs/backup/pre-join`) so that an accidental `git stash drop` could not lose it, and a
  plain archive of the changed files outside the project. Rule of thumb: before any Git
  operation that rewrites the working folder, be able to answer "how do I get back?".

### 21.3 The three conflicts, and the rule used for each
A conflict means both sides changed the same lines and Git will not guess. Git writes both
versions into the file between `<<<<<<<`, `=======` and `>>>>>>>` and waits.

| File | GitHub's side | This folder's side | Settled as |
|---|---|---|---|
| `fragments.html` | every menu link got a marker for "the page you are on" | a new link, Calculator | GitHub's links, plus Calculator with the same marker |
| `login.html` | a tagline under the title | the wrench under the title | both: tagline, then wrench |
| `app.css` | a new phone section for the sidebar | wrench and graph rules, and the old phone section | wrench and graph rules, then GitHub's phone section; the old phone section dropped |

The rule: **the redesign owns layout, this folder owns its own features.** Where the two
touched the same lines, neither side was wrong, so the answer was nearly always "both", in
the newer structure. The one thing dropped was the old phone section, which the redesign had
replaced.

A conflict Git did **not** report: `NavAdvice.java` decides which menu entry is marked, from
a list of addresses. The redesign wrote that list before the calculators existed, so
`/calculator` was missing and the Calculator entry would never have been marked. Git saw no
conflict because only one side had touched the file. **A clean merge only means the text did
not collide. Whether the result is right is a separate question,** answered here by reading
the redesign's code and by the browser.

### 21.4 What the tests caught, and what only the browser caught
After the join, 1,381 of 1,383 tests passed. The two failures were both useful:

- The redesign had brought a test that every page with the menu has a `<main id="main">`
  region. The three calculator pages, written before that rule, failed it. A guard test
  written by one line of work caught a gap in the other. That is what guard tests are for.
- My own test "every colour variable is defined for light and for dark" failed on `--radius`,
  a size the redesign had added as a variable. The test's rule was too broad; it now applies
  to variables whose value is a colour.

What no test caught: under the redesign's form rules the Radians and Degrees buttons were
drawn far apart on separate lines. It worked and it looked broken. I saw it in the browser
and added two CSS rules. Tests check behaviour; a person (or a screenshot) checks appearance.

### 21.5 Fitting in, without changing behaviour
The calculator pages now follow the redesign's conventions, by CSS wherever possible so that
the markup the tests pin stays as it was: tabs between the three pages, a highlighted box
for an answer, a danger button for "Clear history" (it ends something, like Retire and
Cancel), a primary button for "Draw". No calculation, rule or address changed.

### 21.6 Checked, and not checked
- 1,383 tests pass after `./mvnw clean test` (2026-12-18).
- Seen in a browser: login, dashboard, expression calculator with an answer and history,
  torque conversion with a result, graph of `sin(x)`; dark mode on a desktop, light mode at
  phone width with no sideways scrolling.
- Not seen by me: the collision and telecom demo scenarios in a browser.
- Noticed, not changed: an address typed by hand with a bare `^` in it (`?fn=x^2`) gets the
  web server's own plain "400 Bad Request" page, because the server rejects that character
  before TorqueBook sees the request. The form on the page encodes it correctly, so nobody
  using the page meets this.

### 21.7 How to explain it in an interview
"Two lines of work had run apart for a week. I made two backups, fast-forwarded to the
published state, replayed my uncommitted work, and resolved three conflicts with one rule:
the redesign owns layout, the feature owns its content. Then I looked for the conflicts Git
cannot see, found one in the menu logic, and let the combined test suite and a browser pass
confirm the result."

## 22. Taking the wrench out again (2026-12-18)

- **What you asked.** Remove the wrench from the login page: you did not like how the
  drawing looked.
- **Decision: remove all of it, not hide it.** Deleted: `web/LoginWrench.java`,
  `LoginWrenchTests` (6 tests), the block in `login.html`, about 25 lines of `app.css`, and
  the five wrench tests in `DrawingStyleTests`. `PageController` and `LoginMessageTests` went
  back to exactly their committed versions (`git checkout -- <file>`), so the security test
  once more compares the whole failed-login page.
- **Alternative.** Leave the code and switch it off with a setting, in case you want it
  back. Rejected: code that never runs still has to be read, compiled and kept working, and
  it sits on the login page, the one page everybody can reach without an account. The wrench
  was never committed, so it leaves no trace in the history either; section 19 is the record.
- **What stayed.** `DrawingStyleTests` keeps its five tests for the graph, and the small
  stylesheet reader they use. Those came out of the wrench work and are still earning their
  place.
- **Checked.** A search of `src` for "wrench" finds only the torque calculators and the tool
  lists of the sample task cards. 1,372 tests pass after `./mvnw clean test` (1,383 minus
  the 11 removed). In a browser the login page shows the title, the tagline and the form.
- **Lesson.** Removing a feature is a change like any other: find every place it touched
  (page, code, styles, tests, documents), take each out, and prove nothing else moved. And a
  drawing is judged by the person who has to look at it, which no test can do. I said so in
  19.5; this is what that looks like in practice.


## 23. Checking the licences of the libraries (2026-12-19)

- **What you asked.** After the wrench you asked whether anything was left; I named the
  telecom demo check and the licence audit, and you said "do both".
- **Telecom demo.** Started with `./run-demo.sh telecom`, logged in as the demo
  administrator, read the dashboard, equipment and task card pages. All show the telecom
  data (business "Demo Telecom Network Services", 6 machines, 6 task cards, 2 overdue,
  4 upcoming). No code changed.
- **Decision: let Maven list the licences instead of reading them by hand.** Every library
  published to Maven's central store carries a small description file that names its
  licence. A Maven plugin reads those files for all 152 libraries, including the ones pulled
  in indirectly. By hand I would have missed the indirect ones.
- **Decision: run the plugin from the command line, not add it to `pom.xml`.** You can run
  a Maven plugin once by giving its full name. That way the build file is untouched and no
  new dependency enters the project just to answer one question.
- **Decision: separate "shipped" from "test only".** Maven gives each dependency a *scope*.
  `test` scope means the library is on the classpath only while tests run, like a header you
  include only in your test files. 55 of the 152 are test-only and never reach a customer,
  so their licences put no duty on a sale. The audit is about the other 97.
- **What it found.** 90 of the 97 are permissive (Apache, BSD, MIT). Six are "weak copyleft"
  (EPL, MPL, LGPL): the sharing duty covers changes to the library itself, not programs that
  use it. One offers a choice and we take the permissive one. No GPL or AGPL. Full table and
  the to-do list for a release: `docs/LICENCES.md`.
- **Limit.** The plugin reports what each library *says* its licence is. I did not open 97
  jars to compare. And I am not a lawyer, which the document says at the top.

## 24. Making a release (2026-12-19)

- **What you asked.** "Do everything you have to do to finish this project", as if a finished
  product were due on 2027-01-01.
- **Decision: what "finished" means.** The program already did everything on the MVP list.
  What it lacked was a way to *hand it over*: it could only be started from the source code
  with Maven. So I defined finished as "one zip that runs with Java alone", built it, and
  proved it by running it from an empty folder. I did **not** build new features (e-mail,
  export, sign-up): rule 5 says scope stays at the MVP, and those are product choices you
  have not made. If you meant those, say which.
- **The fat jar.** `./mvnw package` produces one `.jar` holding our classes *and* all 97
  libraries and the web server. A normal jar is like a static library; this one is like a
  statically linked executable: `java -jar torquebook.jar` and nothing else is needed. Spring
  Boot's Maven plugin does this; it was in `pom.xml` from the start.
- **Profiles on the command line.** The run scripts pass the profile to Maven
  (`-Dspring-boot.run.profiles`). A jar has no Maven, so `release/start.sh` passes
  `--spring.profiles.active=local` to the program itself. Same switch, different door.
- **Decision: `make-release.sh` runs the tests first and stops if one fails** (`set -e`).
  Rule 1 says nothing is complete without passing tests; this makes it impossible to build a
  release that skipped them.
- **Decision: the release is not committed.** `dist/` is git-ignored. A release is *built
  from* the source, so storing it in Git would store the same thing twice, 60 MB each time.
- **Decision: test the zip, not the project folder.** I unpacked it in a scratch folder so
  that nothing from the source tree could help it by accident. That is how I found the
  business-name fault: `.env` is read by the shell, and the shell treats a space as the end
  of a value, so `NAME=Joe's Shop` ran "Shop" as a command. I fixed the instructions, not the
  parser, because quoting is how every `.env` file works.
- **A mistake of mine, for the record.** My check script set `SERVER_PORT`, which overrides
  the HTTPS profile's port, so the first HTTPS check talked to the wrong port and failed. The
  program was right and my script was wrong; I reran it correctly. Also, port 8080 was taken
  by another project of yours during the check, so I used 18080. `INSTALL.md` now says what
  to do when the port is taken.
- **`lang="en"`.** One attribute on the `<html>` tag of all 34 pages (I first missed the three error pages in a subfolder; the new test caught it, see `docs/ERRORS.md`). A screen reader uses
  it to pick the pronunciation. A new test (`everyTemplateDeclaresItsLanguage`) fails if a
  future page forgets it. Test count: 1,373.
- **GitHub Actions.** A YAML file in `.github/workflows/` tells GitHub: on every push, take a
  fresh Linux machine, install Java 25, run `./mvnw clean test`. It is a build server you do
  not have to own. `permissions: contents: read` means the job cannot change the repository.
  **It has never run**: it starts with your first push, so the first run is itself a test.

## 25. Simulating a body shop (2026-12-19)

- **What you asked.** No access to a real body shop, so simulate one: its equipment and its
  work, to see whether the software copes with real-looking data.
- **Decision: simulate use over time, not just load a bigger list.** The demo scenarios
  already load a few machines. What they cannot show is what half a year of use does to the
  data: late work, people leaving, machines moving. So the simulation is a loop over 135
  working days in which invented people assign and sign off work.
- **How time is faked.** Every class that needs the time gets a `Clock` object through its
  constructor (dependency injection) instead of calling `LocalDate.now()`. In the test a
  second `Clock` bean marked `@Primary` wins, and it has a `set()` method. In C++ terms: the
  code depends on an abstract `Clock` interface, and the test passes in a subclass it
  controls. That design decision from November (one clock for the whole installation) is
  what made this possible without touching the program.
- **Decision: go through the services, as each person.** The simulation never writes rows
  itself (except the very first Administrator, as on a real installation). It calls
  `tasks.assign(supervisor, ...)`, `completion.complete(technician, ...)`. So rule 7
  (authorization in the backend) is tested for real: when the simulated Supervisor reaches
  into another bay, the service refuses.
- **Decision: a fixed random seed.** `new Random(20261219)` gives the same "random" half
  year at every run. A test that fails only sometimes is worse than no test.
- **Decision: it is a test, and it also makes a viewable database.** As a test it runs with
  the other 1,373 and checks ten properties at the end. With `-Dsim.dir=...` the same code
  writes to an H2 file, and `run-simulation.sh` starts the program on that file. One piece
  of code, two uses, no second copy of the shop to keep in step.
- **Decision: report friction, do not fix it.** The simulation found seven places where a
  small shop would be slowed down (the main one: a person belongs to one work center). None
  is a defect and each needs a product decision, so they are written in
  `docs/SIMULATION.md` and nothing was built (rule 5).
- **A number I got wrong first.** I asserted "more than 400 sign-offs" and got about 250. I
  had forgotten that late work pushes the next due date back, so a weekly check does not
  happen 26 times. That is finding 5 in the document: my own wrong guess is what a shop
  owner would also assume.
- **Limit.** The shop is my guess at a typical one. It shows whether the data stays right,
  not whether a real owner would like the product.

## 26. Closing the loose ends (2026-12-20)
- **What was left.** Two parts of the demo script (7 and 8) had not been followed in a
  browser since the release was made, and I had not looked at the simulated shop again
  after its last change. Both are now done; the results are in `docs/BRIEFING.md` 2.5 and
  `docs/SIMULATION.md`.
- **Decision: I committed my own finished work, and left the calculators to you.** Until
  today nothing since 2026-12-11 was in Git, so one mistake with a file could have lost a
  week of work. CLAUDE.md says the calculator work is yours to commit, so I committed only
  files that contain none of it: the release, the licence audit, the simulation, the
  briefing, the GitHub workflow and the `lang` attribute. A file that mixes both kinds of
  change (for example this guide, the README, `fragments.html`) stays uncommitted for you.
  Think of it like a C++ project where two people changed the same header: you can commit
  the files only one of you touched, but the shared header waits for its owner.
- **How I checked that a partial commit is safe.** A commit that leaves out half the
  working folder could describe a program that does not compile. So I checked out exactly
  the committed state into a second folder (`git worktree`) and ran every test there. The
  927 tests ran and passed there; the other 447 of the 1,374 belong to the calculators and
  are not committed yet.
- **Decision: nothing was pushed.** Pushing publishes to GitHub and starts the first
  automatic test run. That stays yours.
- **The simulation's numbers move by a day.** It always ends "today", so on 2026-12-20 it
  showed 5 overdue where the document says 4. That is the design, not a fault.
- **A failure I caused myself.** I ran that check and the release build at the same time,
  and one HTTPS test failed once. Two test runs on one machine both open servers on random
  ports and can get in each other's way. Alone, everything passes. Written down in
  `docs/ERRORS.md` (2026-12-20).

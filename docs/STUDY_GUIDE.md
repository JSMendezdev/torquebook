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

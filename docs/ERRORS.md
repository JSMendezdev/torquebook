# Errors log

Failures found while building, written down as CLAUDE.md rule 1 requires. Newest first.

## 2026-11-13: task detail page returned a 500 error on the real server (FIXED)

- **Where:** `GET /tasks/{id}`, Step 5 Part 5E.
- **How it was found:** a manual check against the running application after all 510
  automated tests had passed. The page returned 500 for every role.
- **Error:** `org.hibernate.LazyInitializationException: Could not initialize proxy
  [com.torquebook.domain.AppUser#1] - no session`, raised while the template read
  `task.createdBy.displayName`.
- **Cause:** `MaintenanceTaskRepository.findByIdAndBusiness` used an `@EntityGraph` that did
  not list `createdBy`. With an entity graph, anything not listed is left unloaded. The page
  is drawn after the database session has closed (`spring.jpa.open-in-view=false`), so the
  user who scheduled the task could not be loaded at that point.
- **Why the tests missed it:** the page tests are `@Transactional` so their data is rolled
  back. That keeps a database session open for the whole test, so the missing data was loaded
  on demand and the page rendered.
- **Fix:** `createdBy` added to that query's entity graph.
- **Guard added:** `RealRequestRenderingTests` renders every page, for each role, with no
  surrounding transaction, the way a real request does. It failed on `/tasks/{id}` before the
  fix and passes after it.
- **Lesson:** a test that passes inside a transaction does not prove a page renders for a real
  request. Any new page gets added to `RealRequestRenderingTests`.

## 2026-11-29: a test passed although the page it checks was missing (test-only, no app bug)

- **Where:** `ServerErrorPageTests`, written for the new 500 error page.
- **How it was found:** as a deliberate check, the new template was moved away and the test
  run again. It still passed.
- **Cause:** Maven copies templates into `target/classes` and does not delete old copies. The
  earlier run had copied `error/500.html` there, so the app still found it.
- **Fix:** none needed in the code. With the old copy removed as well, the test failed as it
  should (Spring's default error page appeared) and passed again once the template was back.
- **Lesson:** when checking that a test can fail, remove the build output too (or run
  `./mvnw clean test`). A green test only means something if it can turn red.

## 2026-12-11: a test failed because it had the number of database scripts written into it (test-only, no app bug)

- **Where:** `PostgresSmokeTests.theWholeWorkflowRunsOnPostgresAndSurvivesARestart`.
- **How it was found:** the full test run after adding `V2__calculator_history.sql` (the
  calculator history table). 1,128 tests passed and this one failed.
- **Error:** `[the scripts are not run a second time] expected: 1 but was: 2`.
- **Cause:** the test checks that a second start does not run the Flyway scripts again, by
  counting the rows of `flyway_schema_history`. It compared the count with the literal 1,
  which was only true while V1 was the only script.
- **Fix:** the test now counts the `V*.sql` files in `db/migration` and expects that many
  rows, the way `MigrationTests` already did. The same test now also saves, lists and clears
  calculator history on PostgreSQL and checks it survives the restart.
- **Lesson:** a test should state the rule ("one row per script"), not today's number.

## 2026-12-12: the random login wrench broke the "identical error page" security test

(The wrench was removed on 2026-12-18 and the test is back to its earlier form. The entry stays
for its lesson.)

- **Where:** `LoginMessageTests.errorTextIsIdenticalForWrongPasswordAndUnknownUser`.
- **How it was found:** the first test run after adding the decorative wrench to the login page.
- **What the test protects:** after a failed login, the page must be the same whether the
  username exists or not. Otherwise an attacker could try names and learn which accounts
  exist ("username enumeration"). The test loads the page twice and compares the two.
- **Cause:** the wrench is picked at random on every page load, so two loads differ.
- **Was it a real security problem?** No: the wrench is picked by `LoginWrench.pick`, which
  receives only a random source. It cannot see the username, so the picture carries no
  information about it. But the test could no longer prove the rest of the page is identical.
- **Fix:** the test already ignored one random value, the CSRF token. It now also cuts out
  the one `<div id="login-wrench">` block, then checks that no trace of the wrench is left
  and that everything else is identical. The first attempt at this still failed, usefully:
  an explanatory HTML comment about the wrench sat outside the block and was being sent to
  the browser. It is now a Thymeleaf comment, which is removed on the server.
- **Lesson:** a test that compares whole pages is strict on purpose. When something random
  is added, exclude exactly that thing and nothing more, and say why in the test.

## 2026-12-13: half a comment left in the stylesheet silently switched off the graph styling (FIXED)

- **Where:** `src/main/resources/static/css/app.css`, the comment above the `.graph` rules.
- **How it was found:** reading the uncommitted changes at the start of the session. The
  previous session had stopped in the middle of an edit.
- **Error:** none was reported, which is the point. The comment had lost its opening `/*`,
  leaving loose words and a `*/` in the file. All 1,345 tests passed.
- **Effect:** a browser skips what it cannot read up to the next `}`, so the `.graph` rule
  (width limit, background) was ignored. The rules after it still worked.
- **Fix:** the opening `/*` is back.
- **Guard added:** `StylesheetTests.everyCommentAndEveryBraceInTheStylesheetIsClosed`. With
  the fix undone it fails; with the fix it passes. 1,346 tests passed after `./mvnw clean test`; with the ten tests of `DrawingStyleTests`, added the same evening, 1,356.
- **Lesson:** CSS has no compiler. A passing build says nothing about the stylesheet unless a
  test reads it, and a page must still be looked at in a browser.

## 2026-12-19: three error pages missed when the language was added to every page

- **Where:** `src/main/resources/templates/error/` (the 403, 404 and 500 pages).
- **How it was found:** the new test `StylesheetTests.everyTemplateDeclaresItsLanguage`
  failed on `error/403.html` during `./make-release.sh` (1,373 run, 1 failure), so no release
  was written.
- **Cause:** I added `lang="en"` with a command that covered only the top folder of
  `templates`, 31 files. The test walks subfolders too and found the other 3.
- **Fix:** the same change applied to all 34 files.
- **Also on 2026-12-19, found by running the release, not by a test:** a business name with a
  space in `.env` (`NAME=Joe's Shop`) stopped the program starting, because the shell reads
  the file and a space ends a value. Fixed in the instructions (`.env.example`,
  `release/INSTALL.md`): such a name goes in double quotes.
- **Lesson:** write the test before trusting the count. "31 files changed" looked complete
  only because I had counted the same folder I changed.

## 2026-12-20: one HTTPS test failed when two test runs were going at the same time

- **Where:** `HttpsProfileTests.withoutTheHttpsProfileTheCookieIsNotMarkedSecure`, line 113
  (`NoSuchElementException: No value present`: the answer had no `Set-Cookie` header).
- **How it was found:** `./make-release.sh` reported 1,374 run, 1 error, and wrote no
  release. At that moment I was running a second full test run in another folder (the
  check of the committed state, STUDY_GUIDE section 26).
- **What the log shows:** the test's own server started on a random port, but it never
  logged "Initializing Spring DispatcherServlet", which it does on its first request. So
  the request for `http://localhost:<port>/login` was answered by something else.
- **Likely cause (not proven):** the other test run had a server on the same port number
  at another local address, and `localhost` led there. Both runs start and stop dozens of
  servers on random ports.
- **What I did:** nothing to the test. Run alone it passed 3 times out of 3, and
  `./make-release.sh` run on its own afterwards passed all 1,374 and wrote the release.
- **Lesson:** run one full test run at a time on one machine. If this ever fails with a
  single run, the test should ask for `127.0.0.1` instead of `localhost`.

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

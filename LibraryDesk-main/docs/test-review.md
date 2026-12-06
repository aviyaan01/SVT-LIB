# Independent Test Review — LibraryDesk

**Reviewed Branch:** `feature/member-a-testing` (plus cross-branch audit of `origin/feature/member-b-testing` for `pom.xml`, `.github/workflows/ci.yml`, `LibraryServiceBlackBoxTest.java`, `LibraryParameterizedTest.java`, and CSV resources)  
**Review Date:** 2026-12-05  
**Reviewer Role:** Independent Test Reviewer (read-only audit; no `src/`, `pom.xml`, or `.github/` files modified)

---

## 1. Summary Verdict

**Verdict: PASS WITH FIXES**

The automated test suite on `feature/member-a-testing` is deterministic (0 flaky tests across 3 consecutive runs), clean (no stray `library.json` or `test-library.json` artifacts left in `git status`), achieves strong code coverage on core logic (`92.01%` line / `72.79%` branch overall), and killed **8/8** deliberate mutations. However, there are **3 Critical** and **4 Major** defects—most notably a GitHub Actions workflow placed inside `LibraryDesk-main/.github/workflows/ci.yml` (so CI never runs on GitHub), unrealistically low JaCoCo thresholds (`25%` line / `4%` branch) on Member B's `pom.xml`, and two black-box tests (`BB-18`, `BB-19`) that encode buggy negative-setter behavior as expected.

---

## 2. Step 1 & Step 3 Metrics Summary

| Metric | Observed Result |
|---|---|
| `mvn clean verify` (Run 1, `feature/member-a-testing`, JDK 21) | `87` run, `0` failed, `0` errors, `0` skipped (`BUILD SUCCESS`) |
| `mvn test` (Run 2 & Run 3 — flakiness check) | Identical `87/87` pass on both runs (**0 flaky tests**) |
| `git status` after 3 runs | Clean working tree (no `library.json` / `test-library.json` created) |
| `@Disabled` tests | `0` on `feature/member-a-testing`; `1` on `origin/feature/member-b-testing` (`BB-21`: `@Disabled("Waiting for A-BUG-01")`) |
| JaCoCo Coverage (JDK 21, 87-test suite via CLI) | Overall: **92.01%** line (`530/576`), **72.79%** branch (`99/136`)<br>`LibraryService`: **92.15%** line (`223/242`), **85.71%** branch (`60/70`)<br>`LibraryRepository`: **90.16%** line (`55/61`), **66.67%** branch (`28/42`)<br>`LibraryController`: **98.33%** line (`59/60`), **50.00%** branch (`1/2`)<br>`GlobalExceptionHandler`: **76.19%** line (`16/21`), **50.00%** branch (`1/2`) |
| Deliberate Mutations Killed (Step 3) | **8 / 8 killed** (`0` survived) |

---

## 3. Step 3 — Mutation Sanity Check Results (Temp Directory Outside Repo)

All 8 mutations were applied one at a time to a temporary copy of `LibraryDesk-main` outside the repository, tested with `mvn -B test`, and the temp copy was deleted afterwards.

| ID | Mutation in `LibraryService.java` | Result | Killed By (sample failing tests) |
|---|---|---|---|
| M1 | `issueBook`: `copiesAvailable <= 0` → `< 0` | **KILLED** (4 failures) | `LibraryTest.shouldNotIssueBookWhenNoCopiesAvailable`, `LibraryApiIntegrationTest.it06_issueWhenNoCopiesReturns400`, `LibraryServiceMockitoTest.mk03_issueBookNoCopiesNeverSaves`, `LibraryServiceWhiteBoxTest.wb27_issueBookZeroCopies` |
| M2 | `returnBookWithDetails`: `Math.max(0L, rawDaysLate)` → `rawDaysLate` | **KILLED** (4 failures) | `LibraryControllerTest.shouldIssueReturnAndQueryIssuesHistoryOverdueAndStats`, `LibraryTest.shouldReturnBookAndMoveRecordToHistory`, `LibraryApiIntegrationTest.it05_fullIssueAndReturnFlow`, `LibraryServiceWhiteBoxTest.wb08_returnBookManyDaysLateAndEarly` |
| M3 | `addBook`: drop duplicate ISBN check (`if (false)`) | **KILLED** (4 failures) | `LibraryControllerTest.shouldAddGetUpdateAndDeleteBook`, `LibraryTest.shouldNotAllowDuplicateISBN`, `LibraryApiIntegrationTest.it03_duplicateIsbnReturnsConflict`, `LibraryServiceWhiteBoxTest.wb17_addBookDuplicateIsbn` |
| M4 | `returnBookWithDetails`: `lateFee = 0.0` always | **KILLED** (5 failures) | `LibraryTest.shouldCalculateLateFeeWithDefaultAndCustomRate`, `LibraryServiceMockitoTest.mk04_returnBookSuccessSavesOnce`, `LibraryServiceWhiteBoxTest.wb07_returnBookOneDayLate`, `wb08_returnBookManyDaysLateAndEarly` |
| M5 | `issueBook` rollback lambda: skip `+ 1` on `copiesAvailable` | **KILLED** (2 failures) | `LibraryServiceMockitoTest.mk09_issueBookSaveFailureRollsBackState`, `LibraryServiceWhiteBoxTest.wb31_issueBookSaveFailureRollsBack` |
| M6 | `addBook`: remove `copiesAvailable < 0` check (`if (false)`) | **KILLED** (3 failures) | `LibraryTest.shouldRejectBlankBookAndStudentFieldsAndNegativeCopies`, `LibraryServiceMockitoTest.mk06_addBookValidationFailureNeverSaves`, `LibraryServiceWhiteBoxTest.wb14_addBookNegativeCopies` |
| M7 | `issueBook`: `issueDate.plusDays(...)` → `minusDays(...)` | **KILLED** (6 failures) | `LibraryControllerTest.shouldIssueReturnAndQueryIssuesHistoryOverdueAndStats`, `LibraryTest.shouldCalculateLateFeeWithDefaultAndCustomRate`, `shouldReturnBookAndMoveRecordToHistory`, `shouldReturnOverdueIssuesAndStats` |
| M8 | `issueBook`: remove `saveOrRollback(...)` call | **KILLED** (6 failures) | `LibraryTest.shouldPersistIssueAndReturn`, `LibraryApiIntegrationTest.it10_persistenceAndRestartSimulation`, `LibraryServiceMockitoTest.mk02_issueBookSuccessSavesUpdatedLibrary`, `mk09_issueBookSaveFailureRollsBackState` |

---

## 4. Findings by Severity

### Critical (False Confidence or Broken Quality Gate)

- **R-01 — CI workflow is in the wrong directory and missing `working-directory`**
  - **Location:** `LibraryDesk-main/.github/workflows/ci.yml:1-23` (and Member B's `ci.yml:1-44` on `origin/feature/member-b-testing`)
  - **Quote:** `run: mvn -B clean test` (and Member B: `run: mvn -B clean verify`, `path: target/site/jacoco`)
  - **Problem:** GitHub Actions only discovers workflows at `<git-root>/.github/workflows/*.yml`. Because this file sits inside `LibraryDesk-main/.github/workflows/ci.yml`, **CI never triggers on GitHub**. Even if moved to the repo root, `mvn` and `upload-artifact` paths lack `working-directory: LibraryDesk-main` and `LibraryDesk-main/target/...`, and `actions/setup-java@v4` `cache: maven` needs `cache-dependency-path: LibraryDesk-main/pom.xml`.
  - **Fix:** Move `ci.yml` to `<git-root>/.github/workflows/ci.yml`, set `defaults.run.working-directory: LibraryDesk-main`, set `cache-dependency-path: LibraryDesk-main/pom.xml`, and prefix artifact paths with `LibraryDesk-main/target/...`.

- **R-02 — JaCoCo coverage gate thresholds are meaningless (`25%` line / `4%` branch) and absent on `feature/member-a-testing`**
  - **Location:** `LibraryDesk-main/pom.xml:80-87` (`feature/member-a-testing`); `origin/feature/member-b-testing:LibraryDesk-main/pom.xml:122-134`
  - **Quote:** `<counter>LINE</counter> ... <minimum>0.25</minimum>` and `<counter>BRANCH</counter> ... <minimum>0.04</minimum>`
  - **Problem:** On `feature/member-a-testing`, `mvn clean verify` runs no JaCoCo gate at all. On Member B's branch, thresholds were lowered to `25%` / `4%` to work around a local OpenJDK 25 mismatch, even though actual JDK 21 coverage is `92.5%` line / `72.8%` branch. Deleting most of the test suite would still pass CI.
  - **Fix:** After merging both branches, raise `jacoco:check` minimums in `pom.xml` to realistic gates (e.g., `LINE >= 0.85`, `BRANCH >= 0.65`) and run CI on JDK 21.

- **R-03 — Black-box tests `BB-18` and `BB-19` assert buggy negative-setter behavior as correct**
  - **Location:** `origin/feature/member-b-testing:LibraryDesk-main/src/test/java/com/librarydesk/blackbox/LibraryServiceBlackBoxTest.java` (`BB-18`, `BB-19`)
  - **Quote:** `service.setLateFeePerDay(-5.0); ... assertEquals(-5.0, fee);` and `service.setLoanPeriodDays(-5); ... assertTrue(record.getDueDate().isBefore(record.getIssueDate()));`
  - **Problem:** A library system should never allow negative daily late fees (paying the student for returning late) or negative loan periods (due date before issue date). Encoding these defects as passing assertions prevents fixing `OBS-02` without breaking tests.
  - **Fix:** Either validate `lateFeePerDay >= 0` and `loanPeriodDays >= 1` in those setters and update `BB-18`/`BB-19` to assert `ValidationException`, or mark them as explicit defect-tracking tests rather than passing specifications.

### Major

- **R-04 — Midnight clock-rollover flakiness in `LibraryTest`**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/LibraryTest.java:139-140, 221-223`
  - **Quote:** `service.issueBook(book, student); LocalDate returnDate = LocalDate.now().plusDays(17);`
  - **Problem:** `issueBook` reads `LocalDate.now()` internally, and the next line calls `LocalDate.now()` again. If execution crosses midnight between the two calls, `daysLate` shifts by 1 day and `assertEquals(15.0, defaultFee)` fails.
  - **Fix:** Derive `returnDate` and `asOfDate` from the issued record's actual `dueDate` (`service.getAllIssueRecords().get(0).getDueDate().plusDays(3)`), as done in `LibraryServiceWhiteBoxTest` and `LibraryParameterizedTest`.

- **R-05 — `@Disabled("Waiting for A-BUG-01")` test `BB-21` not yet re-enabled; branches unmerged**
  - **Location:** `origin/feature/member-b-testing:LibraryDesk-main/src/test/java/com/librarydesk/blackbox/LibraryServiceBlackBoxTest.java` (`BB-21`)
  - **Quote:** `@Disabled("Waiting for A-BUG-01")`
  - **Problem:** `A-BUG-01` is already fixed on `feature/member-a-testing`, but `BB-21` remains skipped on Member B's branch and neither branch is merged into `main`.
  - **Fix:** Merge both feature branches into `main`, remove `@Disabled` on `BB-21`, verify it passes, and close `B-BUG-01` in `docs/member-b/bug-reports.md`.

- **R-06 — Broad `RuntimeException.class` without cause check and missing message assertions in `LibraryServiceWhiteBoxTest`**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/whitebox/LibraryServiceWhiteBoxTest.java:234, 322-324, 330, 400, 508`
  - **Quote:** `assertThrows(NotFoundException.class, () -> service.issueBook("MISSING", "S001"))` (`WB-26`); `assertThrows(RuntimeException.class, ...)` (`WB-11`, `WB-18`, `WB-24`, `WB-31`)
  - **Problem:** `WB-26` does not verify whether `"Book not found"` vs `"Student not found"` was thrown. `WB-11`/`18`/`24`/`31` check `ex.getMessage()` but do not verify `assertInstanceOf(IOException.class, ex.getCause())`, so a `NullPointerException` wrapped in a matching message would not be distinguished.
  - **Fix:** Assert exact messages in `WB-26` and assert `assertInstanceOf(IOException.class, ex.getCause())` in `WB-11`, `WB-18`, `WB-24`, and `WB-31`.

- **R-07 — Missing error-body assertions in `LibraryControllerTest`**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/LibraryControllerTest.java:121, 147, 177, 179, 180`
  - **Quote:** `.andExpect(status().isConflict());` / `.andExpect(status().isBadRequest());`
  - **Problem:** Only the HTTP status code is asserted; `$.status`, `$.error`, and `$.message` JSON fields are unchecked, so a broken `GlobalExceptionHandler` returning an empty body would still pass.
  - **Fix:** Add `jsonPath("$.status")`, `jsonPath("$.message")` assertions on each error response.

### Minor

- **R-08 — Floating-point equality without delta in `LibraryTest`**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/LibraryTest.java:126, 131, 143, 148`
  - **Quote:** `assertEquals(15.0, defaultFee);`
  - **Problem:** Comparing `double` values without a tolerance delta is brittle for decimal late-fee rates.
  - **Fix:** Use `assertEquals(15.0, defaultFee, 0.001)`.

- **R-09 — Missing `Content-Type` assertions in `LibraryApiIntegrationTest`**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/integration/LibraryApiIntegrationTest.java:70-370` (`IT-01`–`IT-10`)
  - **Quote:** `.andExpect(status().isCreated()).andExpect(jsonPath(...))`
  - **Problem:** Responses are parsed with `jsonPath`, which verifies JSON syntax, but `Content-Type: application/json` header is never explicitly asserted.
  - **Fix:** Add `.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))` to key endpoints and error responses.

- **R-10 — Stale JaCoCo numbers in `docs/member-a/cfg.md`**
  - **Location:** `LibraryDesk-main/docs/member-a/cfg.md:250-258`
  - **Quote:** `LibraryService: 92.41% (219 / 237) | 88.57% (62 / 70)` (recorded after 66 tests)
  - **Problem:** After A3/A4 and adding the `getOverdueIssues(null)` guard, actual `LibraryService` coverage is `92.15%` line (`223/242`) and `85.71%` branch (`60/70`) across 87 tests.
  - **Fix:** Update `docs/member-a/cfg.md` coverage table to match the latest JaCoCo run (and add a test for `getOverdueIssues(null)`).

- **R-11 — Missing exception message assertions in `LibraryServiceMockitoTest` (`MK-06`, `MK-07`)**
  - **Location:** `LibraryDesk-main/src/test/java/com/librarydesk/mockito/LibraryServiceMockitoTest.java:165-177`
  - **Quote:** `assertThrows(ValidationException.class, () -> service.addBook(new Book("   ", "Author", "ISBN-1", 1)))`
  - **Problem:** Does not assert the specific validation error message, so a wrong validation rule firing first would still pass.
  - **Fix:** Capture `ValidationException ex = assertThrows(...)` and assert `ex.getMessage()`.

- **R-12 — Parameterized CSV hand-check (`PT-04`, `PT-05`, `PT-06`) passed, but `PT-06` trims empty quotes cleanly**
  - **Location:** `origin/feature/member-b-testing:LibraryDesk-main/src/test/resources/books.csv` & `invalid-students.csv`
  - **Check result:** Hand-verified 5 `PT-04` rows (`0*5=0`, `1*5=5`, `3*5=15`, `10*2.5=25`, `30*0=0`, `-2*5=0`) — all mathematically correct; `numLinesToSkip = 1` properly skips headers; `nullValues = "NULL"` maps `NULL` cleanly. No defects in CSV data, though `PT-04` has no test case with fractional days/non-integer rate like `7 * 1.25 = 8.75`.

### Nit

- **R-13 — Uncovered defensive branches in `LibraryRepository.migrateLegacyIssueRecords`**
  - **Location:** `LibraryDesk-main/src/main/java/com/librarydesk/LibraryRepository.java:85-115` (`21/32` branches covered)
  - **Problem:** Non-object elements in `issueRecords` array (e.g., `null` or `123`) and missing `issueRecords` field are not exercised by `WB-38`.
  - **Fix:** Add one JSON test fixture with a non-object array entry and a file omitting `issueRecords`.

- **R-14 — Dynamic Mockito agent warning on JDK 21**
  - **Location:** `LibraryDesk-main/pom.xml` (Surefire configuration)
  - **Problem:** Every test run prints `Mockito is currently self-attaching... WARNING: Dynamic loading of agents will be disallowed by default in a future release`.
  - **Fix:** Configure `maven-surefire-plugin` `<argLine>` with `-XX:+EnableDynamicAgentLoading` (while preserving `@{argLine}` for JaCoCo).

---

## 5. Missing Tests & Coverage Gaps (from `target/site/jacoco/jacoco.xml`)

1. **`GET /api/settings` (`LibraryController.getSettings`)** — `0/1` lines (`0%`). No controller or integration test calls `GET /api/settings`.
2. **`GlobalExceptionHandler` handlers (`0%`):** `handleMissingParam` (missing `?isbn=` on `/api/issue`), `handleIllegal`, and `handleGeneric` (`500`).
3. **`LibraryService.getOverdueIssues(null)`** — newly added null guard is uncovered (`6/8` branches in `getOverdueIssues`).
4. **`LibraryService.updateBook` / `updateStudent` / `updateSettings` negative & rollback paths:** null book/student, negative copies on update, negative lateFee / `<1` loanPeriod / `<1` maxBooks on `updateSettings`, and save-failure rollback lambdas for all 5 methods (`0%`).
5. **`LibraryService.getMaxBooksPerStudent()`** (`0/1`), **`LibraryService()`** (`0/2`), **`LibraryRepository()`** (`0/2`), and **`PasswordHashGenerator.main`** (`0/7` lines, `0/4` branches).
6. **Domain scenarios missing:**
   - Re-issuing a book to the same student *after* returning it (verify it succeeds and history keeps the prior return).
   - Multi-threaded concurrent `issueBook` on the last remaining copy (verifying `synchronized` prevents `copiesAvailable` going to `-1`).
   - `addBook`/`addStudent` duplicate check when a hand-edited JSON file contains an existing entry with `null` `isbn` or `studentId`.

---

## 6. Top 5 Fixes to Do First

1. **Fix GitHub Actions CI (`R-01`):** Move `ci.yml` to repository root `.github/workflows/ci.yml` and add `working-directory: LibraryDesk-main`, `cache-dependency-path: LibraryDesk-main/pom.xml`, and `LibraryDesk-main/target/...` artifact paths so CI actually runs and passes on GitHub.
2. **Merge both branches & raise JaCoCo gates (`R-02`, `R-05`):** Merge `feature/member-a-testing` and `feature/member-b-testing` into `main`, re-enable `BB-21` (closing `B-BUG-01`), and raise `jacoco:check` thresholds from `25%/4%` to `85%` line / `65%` branch.
3. **Eliminate midnight flakiness in `LibraryTest` (`R-04`):** Compute `returnDate` and overdue `asOfDate` from `record.getDueDate()` instead of calling `LocalDate.now()` separately after `issueBook()`.
4. **Fix `BB-18`/`BB-19` negative-setter expectations (`R-03`):** Stop asserting that negative late fees (`-5.0`) and past due dates are valid behavior; validate `setLateFeePerDay`/`setLoanPeriodDays` or align tests with domain rules.
5. **Close key coverage & assertion gaps (`R-06`, `R-07`, Missing Tests):** Add tests for `GET /api/settings`, missing `@RequestParam` (`400`), `getOverdueIssues(null)`, `updateSettings` validation errors, and tighten exception message/cause assertions in `WB-26`/`WB-11`/`MK-06`/`MK-07`.

---

## 7. Resolution Log (Post-Fix Re-Verification)

Re-verified on `feature/member-a-testing` after applying confirmed Member A and shared-baseline Critical/Major fixes and coverage-gap tests (without modifying any Member B files):
- **`mvn -B clean verify` + JaCoCo:** `BUILD SUCCESS` — **92 / 92 tests passing** (`0` failed, `0` errors, `0` skipped); Overall **93.78%** line (`543/579`), **75.36%** branch (`104/138`); `LibraryService` **95.49%** line / **90.28%** branch; `LibraryController` **100.00%** line (`60/60`); `GlobalExceptionHandler` **80.95%** line (`17/21`).
- **Mutation Sanity Check Re-Run:** **8 / 8 killed** (`M1`–`M8`, 0 survived).

| ID | Severity | Owner | Resolution | Reason / Details |
|---|---|---|---|---|
| `R-01` | Critical | Member B (`CI`) | **Deferred** | Owned by Member B (`.github/workflows/ci.yml` / CI scope). Not touched from Member A's branch; Member B must move `ci.yml` to repo root `.github/workflows/ci.yml` and add `working-directory: LibraryDesk-main`. |
| `R-02` | Critical | Member B (`pom.xml`) | **Deferred** | Owned by Member B (`pom.xml` JaCoCo configuration). Not touched from Member A's branch; raise `LINE >= 0.85` and `BRANCH >= 0.65` after merging both branches. |
| `R-03` | Critical | Member B (`blackbox`) | **Deferred** | Owned by Member B (`LibraryServiceBlackBoxTest.java` on `feature/member-b-testing`). Not present on this branch; Member B to align `BB-18`/`BB-19` with validated setter expectations. |
| `R-04` | Major | Shared baseline | **Fixed** | Updated `LibraryTest.java` (`shouldCalculateLateFeeWithDefaultAndCustomRate`, `shouldReturnOverdueIssuesAndStats`) to derive dates from `record.getDueDate()` instead of `LocalDate.now()`, eliminating midnight rollover flakiness (also added `0.001` delta for doubles). |
| `R-05` | Major | Member B (`blackbox`) | **Deferred** | Owned by Member B (`BB-21` on `feature/member-b-testing`). Re-enable `BB-21` and close `B-BUG-01` once both feature branches merge into `main`. |
| `R-06` | Major | Member A (`whitebox`) | **Fixed** | Tightened `WB-26` to assert `"Book not found"` and `"Student not found"`, and added `assertInstanceOf(IOException.class, ex.getCause())` to `WB-11`, `WB-18`, `WB-24`, `WB-31`. |
| `R-07` | Major | Shared baseline | **Fixed** | Added `jsonPath("$.status")` and `jsonPath("$.message")` assertions to all 5 unchecked error responses in `LibraryControllerTest.java`. |
| `R-08` | Minor | Shared baseline | **Fixed** (bundled with `R-04`) | Added `0.001` delta to `assertEquals` double checks in `LibraryTest.shouldCalculateLateFeeWithDefaultAndCustomRate`. |
| `R-09` | Minor | Member A (`integration`) | **Deferred** (Minor) | New integration tests `IT-11` and `IT-12` assert `contentTypeCompatibleWith(MediaType.APPLICATION_JSON)`; older `IT-01`–`IT-10` deferred as Minor. |
| `R-10` | Minor | Member A (`docs`) | **Fixed** | Updated `docs/member-a/cfg.md`, `test-cases.md`, and `report.md` to exact 92-test JaCoCo numbers. |
| `R-11` | Minor | Member A (`mockito`) | **Deferred** (Minor) | Scope restricted to Critical & Major fixes; `MK-06`/`MK-07` remain passing. |
| `R-12` | Minor | Member B (`parameterized`) | **Deferred** (Minor / Member B) | Hand-verified CSV rows are mathematically correct. |
| `R-13` | Nit | Member A (`whitebox`) | **Deferred** (Nit) | Defensive branches in `migrateLegacyIssueRecords` left as Nit. |
| `R-14` | Nit | Member B (`pom.xml`) | **Deferred** (Nit / Member B) | Surefire `<argLine>` warning cleanup belongs in `pom.xml`. |
| Gaps | Coverage | Member A | **Fixed** | Added `WB-39` (`getOverdueIssues(null)`), `WB-40` (`updateSettings` validation & rollback), `WB-41` (re-issue after return), `IT-11` (`GET /api/settings`), and `IT-12` (missing `@RequestParam` -> `400`). |

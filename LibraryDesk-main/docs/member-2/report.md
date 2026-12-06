# Member 2 — Verification & Testing Report

## 1. Executive Summary

Member 2 focused strictly on **white-box structural testing** (statement, branch, and basis-path coverage) and **Mockito unit testing** (collaborator isolation and interaction verification) for the `LibraryService` methods not covered by Member A: `updateBook`, `deleteBook`, `updateStudent`, `deleteStudent`, `getOverdueIssues(LocalDate)`, `getStats`, `loadLibrary`, `saveLibrary`, and read-only queries.

Starting from the branch baseline of **28 passing tests** (`LibraryTest`: 20, `LibraryControllerTest`: 4, `SecurityControllerTest`: 4), Member 2 added **46 deterministic tests** (`LibraryServiceWhiteBoxMember2Test`: 32, `LibraryServiceMockitoMember2Test`: 14), bringing the suite total to **74 passing tests** (0 failures, 0 errors, 0 skipped across 3 consecutive `mvn clean test` runs, with no `library.json` created in the repository). No defects were found in the 6 target methods of `src/main`.

---

## 2. Measured JaCoCo Coverage (Before vs After Member 2)

Measured without modifying `pom.xml` using:

```bash
mvn clean org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.12:report
```

### Class & Project Coverage

| Scope | Before (28 tests) — Line | After (74 tests) — Line | Delta (Line) | Before (28 tests) — Branch | After (74 tests) — Branch | Delta (Branch) |
|---|---:|---:|---:|---:|---:|---:|
| **Overall Project (`LibraryDesk`, 21 classes)** | 88.77% (514 / 579) | **90.33% (523 / 579)** | +1.56 pp (+9) | 60.87% (84 / 138) | **65.22% (90 / 138)** | +4.35 pp (+6) |
| **`com.librarydesk.LibraryService`** | 85.66% (209 / 244) | **89.34% (218 / 244)** | +3.68 pp (+9) | 69.44% (50 / 72) | **77.78% (56 / 72)** | +8.34 pp (+6) |

### Target Method Coverage (`LibraryService`)

Every Member 2 target method — including all four `saveOrRollback` rollback lambdas and the `record.getDueDate() != null` short-circuit guard — reached **100.00% line coverage** and **100.00% branch coverage** (see [cfg.md](cfg.md) for the per-method table).

---

## 3. White-Box Testing (Statement, Branch & Basis-Path Coverage)

### What It Is
White-box (structural) testing derives test cases directly from the internal source code and control flow graph (CFG) of each method. Using McCabe cyclomatic complexity `V(G) = D + 1`, it guarantees every statement, every boolean branch outcome (including short-circuit `&&` / `||` predicates), loop iteration counts (0, 1, 2+), and error/rollback path is executed systematically.

### Why It Was Used on LibraryDesk
`LibraryService` contains validation guards, lookup failures, active-issue deletion constraints, exact-index rollback lambdas (`add(index, existing)`), and date boundary logic (`asOfDate.isAfter(dueDate)`). Black-box checks alone easily miss edge branches such as `updatedBook == null`, `record.getDueDate() == null`, off-by-one overdue boundaries (`asOf == dueDate`), or index corruption during save-failure rollback.

### How It Is Implemented
- **Class:** `src/test/java/com/librarydesk/member2/whitebox/LibraryServiceWhiteBoxMember2Test.java` (`WB2-01`–`WB2-32`).
- **Techniques & conventions:**
  - `@TempDir` for isolated per-test JSON files (`wb2-library.json`), guaranteeing zero side effects in the repository.
  - Inline `serviceWithFailingSaveAfter(int allowedSaves)` helper subclassing `LibraryRepository` to throw `IOException("Simulated disk failure")` on the *N*-th save and verify rollback restoration (including exact list index preservation in `WB2-13` and `WB2-24`).
  - Deterministic date checks using `record.getDueDate()` or explicit `LocalDate` values (`getOverdueIssues(LocalDate)` and far-past/far-future seeded `IssueRecord`s for `getStats`), never calling `LocalDate.now()` twice.
  - `@DisplayName` with `WB2-XX` IDs, `assertAll`, `assertSame`, and exact exception-message checks.
- **Design artifacts:** Mermaid CFGs, decision lists, `V(G)` calculations, and basis-path tables in [cfg.md](cfg.md).

### Results
- **32 / 32 tests passing** (`WB2-01`–`WB2-32`), zero flakiness across 3 runs.
- Drove all 6 target methods and their rollback lambdas to **100% line and 100% branch coverage**.
- Confirmed zero defects in `updateBook`, `deleteBook`, `updateStudent`, `deleteStudent`, `getOverdueIssues(LocalDate)`, and `getStats`.

### Limitations
White-box unit tests are coupled to internal method structure (refactoring conditionals or lambdas requires updating CFGs) and do not verify HTTP status mapping, Spring Security/CSRF filters, or controller-level `@Valid` annotations.

---

## 4. Mockito Unit Testing (Dependency Isolation)

### What It Is
Mockito testing replaces external collaborators (`LibraryRepository`) with programmable test doubles so `LibraryService` can be verified in complete isolation from the filesystem.

#### Stub vs Mock
- A **stub** supplies canned return values or forced exceptions to steer execution down a specific branch (e.g., `when(repository.load()).thenReturn(sample)`, `when(repository.load()).thenThrow(new IOException("corrupt"))`, or `doThrow(new IOException("disk full")).when(repository).save(any())`).
- A **mock** verifies interaction contracts after execution — confirming that a method was invoked the right number of times, in the right order, with the right arguments, or never invoked at all (`verify(repository, times(1))`, `verify(repository, never())`, `ArgumentCaptor<Library>`, `argThat`, `InOrder`, `verifyNoMoreInteractions`).

#### Why Strict Stubs Matter (`UnnecessaryStubbingException`)
With `@ExtendWith(MockitoExtension.class)`, Mockito enables **strict stubbing** by default. If a test configures a `when(...).thenReturn(...)` stub that is never called during test execution (for example, placing `when(repository.load()).thenReturn(...)` in `@BeforeEach` when some tests do not call `loadLibrary()`), Mockito fails the test with `UnnecessaryStubbingException`. Strict stubs catch dead test setup, mismatched argument matchers, and silent bugs where production code stopped calling a dependency. In `LibraryServiceMockitoMember2Test`, `@BeforeEach` only constructs `new LibraryService(repository)` while each test configures only the stubs it actually uses — zero unused stubs remain.

### Why It Was Used on LibraryDesk
Injecting `@Mock LibraryRepository` via `new LibraryService(repository)` verifies persistence contracts directly without disk I/O: proving invalid mutations and read-only queries *never* call `save()`, inspecting the exact `Library` payload passed to `save()`, validating `"disk full"` / `"corrupt"` `IOException` handling, and verifying strict save ordering across multi-step workflows (`addBook -> updateBook -> deleteBook`).

### How It Is Implemented
- **Class:** `src/test/java/com/librarydesk/member2/mockito/LibraryServiceMockitoMember2Test.java` (`MK2-01`–`MK2-14`).
- **Mockito features exercised:**
  - `@ExtendWith(MockitoExtension.class)` & `@Mock LibraryRepository`
  - `when(repository.load()).thenReturn(sample)` + `service.loadLibrary()`
  - `when(repository.load()).thenThrow(new IOException("corrupt"))` (`MK2-11`)
  - `doThrow(new IOException("disk full")).when(repository).save(any())` (`MK2-03`, `MK2-06`, `MK2-08`)
  - `verify(repository, times(1))` and `verify(repository, never()).save(any())`
  - `ArgumentCaptor<Library>` (`MK2-01`, `MK2-04`, `MK2-12`)
  - `argThat(...)` (`MK2-07`, `MK2-10`)
  - `InOrder` + `doAnswer` state snapshots (`MK2-14`)
  - `verifyNoMoreInteractions(repository)` across tests

### Results
- **14 / 14 tests passing** (`MK2-01`–`MK2-14`), zero `UnnecessaryStubbingException` warnings/errors, zero disk files touched.

### Limitations
Mockito tests verify interactions against a simulated `LibraryRepository`, not real JSON serialization, atomic file moves, or corrupt-file `.bak` recovery on disk (those rely on real-repository tests).

---

## 5. Mutation Sanity Check (Out-of-Repo Temp Copy)

To verify that Member 2's assertions genuinely catch injected faults rather than merely executing code, 4 targeted mutations were applied one at a time to `LibraryService.java` inside an isolated temporary copy under `%TEMP%` (outside the Git repository). Only Member 2's test classes (`LibraryServiceWhiteBoxMember2Test,LibraryServiceMockitoMember2Test`, 46 tests) were run against each mutant, and the temporary copy was deleted immediately afterward.

| Mutant ID | Target Method | Injected Mutation | Outcome | Member 2 Tests That Killed the Mutant |
|---|---|---|---|---|
| **M1** | `deleteBook` | Negate `r.getIsbn().equals(cleanIsbn)` → `!r.getIsbn().equals(cleanIsbn)` | **KILLED** (3 failing) | `WB2-11`, `WB2-12`, `MK2-05` |
| **M2** | `updateBook` | Remove `if (updatedBook.getCopiesAvailable() < 0)` validation check | **KILLED** (2 failing) | `WB2-05`, `MK2-02` |
| **M3** | `getOverdueIssues` | Flip `asOfDate.isAfter(record.getDueDate())` → `asOfDate.isBefore(...)` | **KILLED** (5 failing) | `WB2-27`, `WB2-28`, `WB2-29`, `WB2-31`, `MK2-13` |
| **M4** | `deleteBook` | Change rollback `library.getBooks().add(index, existing)` → `add(existing)` | **KILLED** (2 failing) | `WB2-13`, `MK2-06` |

- **Mutation score:** **4 / 4 killed (100%)** — every mutant was caught by *both* the White-Box suite and the Mockito suite.
- **Cleanup verified:** Temporary project folder deleted (`Test-Path == False`); repository `src/main` never modified.

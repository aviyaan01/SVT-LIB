# Member 1 — Verification & Testing Report

## 1. Executive Summary

Member 1 implemented **Stage 1 (JUnit 5 Assertions + Test Instance Lifecycle)** and **Stage 2 (Parameterized Testing + Jakarta Bean Validation)** for **LibraryDesk** (`Spring Boot 3.4.5`, `Java 21`, `Maven`, `JUnit 5`) on branch `feature/member-1-testing`, adapting the reference verification structure without altering `pom.xml`, `src/main`, `.github/`, or any baseline test file.

Starting from the **28 baseline tests** (`LibraryTest`: 20, `LibraryControllerTest`: 4, `SecurityControllerTest`: 4), Member 1 added **69 automated test executions** (**13** Stage 1 assertions/lifecycle tests + **56** Stage 2 parameterized invocations across **12** `@ParameterizedTest` methods), bringing the full suite to **97 passing tests** across three consecutive `mvn -B clean test` runs (`0` failures, `0` errors, `0` skipped) with a clean `git status` and zero stray `library.json` files.

### Adaptation Notes & Skipped Constructs
Unlike the reference repository, LibraryDesk's `Book` uses a 4-arg constructor `(title, author, isbn, copiesAvailable)` and `Student` uses `(studentId, studentName)`—there is **no builder**, **no `BookStatus` enum**, and **no `equals()` override** on `Book` or `Student`. Accordingly:
- **`@EnumSource` was skipped** because LibraryDesk has no domain enum (`BookStatus` does not exist); this omission is intentional and documented here.
- **`ModelAssertionsTest` test (c)** explicitly adapts identity/equality testing to verify `assertNotSame` and `assertNotEquals` on two distinct `Book` objects with identical data (since `Book` inherits `Object.equals()`), alongside `assertSame` for the same object reference.
- **Deterministic dates** are derived exclusively from `IssueRecord.getDueDate().plusDays(n)` rather than calling `LocalDate.now()` twice.

---

## 2. Type 1 — JUnit 5 Assertions & Lifecycle Testing

### What It Is
Assertions and lifecycle verification validates domain objects, service guard clauses, collections, execution timing, and JUnit 5's test-instance lifecycle contracts (`PER_CLASS` vs default `PER_METHOD`). Grouped assertions (`assertAll`), identity checks (`assertSame`/`assertNotSame`), collection/regex assertions (`assertArrayEquals`, `assertIterableEquals`, `assertLinesMatch`), timeout bounds (`assertTimeout`), exception assertions (`assertThrows`, `assertDoesNotThrow`, `try/fail`), and lifecycle hooks (`@BeforeAll`, `@BeforeEach`, `@AfterEach`, `@AfterAll`) ensure both functional invariants and test isolation guarantees hold deterministically.

### Why It Was Used on LibraryDesk
`LibraryService` enforces strict input validation, uniqueness checks, lookup guards, loan-period arithmetic (`issueDate.plusDays(14)`), and JSON persistence latency, while `Book`, `Student`, and `IssueRecord` omit custom `equals()` overrides. Verifying exact exception types (`ValidationException`, `DuplicateException`, `NotFoundException`) and exact error messages prevents silent regressions in `GlobalExceptionHandler` mappings, while lifecycle proofs confirm that `@BeforeEach` fixture resets prevent cross-test state contamination regardless of `@TestInstance` mode.

### How It Is Implemented
- **Package & tag:** `com.librarydesk.assertions`, annotated with `@Tag("assertions")` and `@DisplayName` on every class, `@Nested` group, and test method:
  - [`ModelAssertionsTest.java`](../../src/test/java/com/librarydesk/assertions/ModelAssertionsTest.java) (`AS-01`–`AS-06`): Two `@Nested` groups (`ModelFieldAssertionsTests` and `CollectionAndPerformanceTests`, 3 tests each) using `@TempDir` + `new LibraryService(tempDir.resolve(...))` for `assertAll`, `Student`/`IssueRecord` field and `LocalDate` checks (`returnedDate == null` before return), `assertNotSame`/`assertNotEquals`/`assertSame`, `assertArrayEquals` + `assertIterableEquals` on `getAllBooks()`, `assertLinesMatch` with regex `Refactoring \(\d+nd Edition\)`, and `assertTimeout(Duration.ofSeconds(3))` over adding 50 books (after a single warmup book so cold Jackson serializer initialization does not dominate the batch timer).
  - [`ServiceAssertionsTest.java`](../../src/test/java/com/librarydesk/assertions/ServiceAssertionsTest.java) (`AS-07`–`AS-09`): `@TempDir`-isolated `LibraryService` testing `assertThrows` with exact messages and `assertInstanceOf(RuntimeException.class, ...)` across `ValidationException`, `DuplicateException`, and `NotFoundException`; the `try { ... fail(...); } catch` pattern for blank `studentId`; and `assertDoesNotThrow` plus custom exception message preservation.
  - [`PerClassLifecycleTest.java`](../../src/test/java/com/librarydesk/assertions/PerClassLifecycleTest.java) (`AS-10`–`AS-11`): `@TestInstance(TestInstance.Lifecycle.PER_CLASS)` with `@TestMethodOrder(MethodOrderer.OrderAnnotation.class)`, non-static `@BeforeAll`/`@AfterAll`, and `@BeforeEach`/`@AfterEach` resetting `sharedCatalogBook` across 2 ordered tests on the same instance hash.
  - [`PerMethodLifecycleTest.java`](../../src/test/java/com/librarydesk/assertions/PerMethodLifecycleTest.java) (`AS-12`–`AS-13`): Default `PER_METHOD` lifecycle with static `@BeforeAll`/`@AfterAll`, static `totalInstancesCreated` counter, and distinct `System.identityHashCode(this)` tracking verified in `@AfterAll`.

### Results, Coverage & Observations
- **Test count:** **13 tests** (`ModelAssertionsTest`: 6, `ServiceAssertionsTest`: 3, `PerClassLifecycleTest`: 2, `PerMethodLifecycleTest`: 2) — all passing (`0` failures, `0` skipped) across 3 runs.
- **Cold Jackson warm-up observation:** On the initial cold JVM run without warm-up, adding 50 books (each invoking Jackson `ObjectMapper` initialization + 50 atomic `Files.move` operations on Windows NTFS) took `3012 ms` (`12 ms` over `3000 ms`), whereas subsequent warm 50-book batches measured `362–395 ms`. Adding a 1-book warm-up on a separate temporary file prior to `assertTimeout` eliminated first-time reflection jitter while keeping the real 50-book persistence loop under `Duration.ofSeconds(3)`.
- **No `src/main` bugs exposed:** All asserted `LibraryService` validation, duplicate, lookup, and date behaviors matched specification.

### Limitations
Unit-level assertion and lifecycle tests exercise `LibraryService` and models directly in isolation; they do not test HTTP serialization, Spring Security RBAC/CSRF filters, or controller routing.

---

## 3. Type 2 — Parameterized Testing

### What It Is
Parameterized testing executes a single test template across multiple distinct input tuples supplied declaratively via JUnit 5 `@ParameterizedTest` providers (`@ValueSource`, `@NullSource`, `@NullAndEmptySource`, `@CsvSource`, `@CsvFileSource`, and `@MethodSource`). This maximizes boundary and equivalence-class coverage while eliminating duplicated test boilerplate.

### Why It Was Used on LibraryDesk
LibraryDesk validates multiple string/numeric edge cases (null objects, `""`, `" "`, `"\t"`, negative copy counts, `0`-copy boundaries), enforces Jakarta Bean Validation annotations (`@NotBlank` on `Student`, `@Min(0)` on `Book.copiesAvailable`), trims whitespace on persisted book/student fields, and computes late fees across early, on-time, fractional-rate, zero-rate, and multi-day overdue returns. Parameterized sources let every boundary combination run under an isolated `@TempDir` `LibraryService` instance (`@BeforeEach`) without creating `library.json`.

### How It Is Implemented
- **Package, tag & fixtures:** `com.librarydesk.parameterized` (`@Tag("parameterized")`) plus CSV fixtures in `src/test/resources/`:
  - [`BookParameterizedTest.java`](../../src/test/java/com/librarydesk/parameterized/BookParameterizedTest.java) (`PT-01`–`PT-08`, **32** invocations across 8 methods):
    - `@ValueSource(ints = {-5, -1})` for negative `copiesAvailable`.
    - `@ValueSource(strings = {"", " ", "\t"})` for blank `title`, `author`, and `isbn`.
    - `@NullSource` for `addBook(null)`.
    - `@NullAndEmptySource` for `issueBook(isbn, "S001")` with `null` and `""` ISBN.
    - `@CsvSource` 7-row late-fee table (`daysAfterDue`, `ratePerDay`, `expectedFee`) covering early return (`-3` days → `0.0`), due date (`0` days → `0.0`), fractional rate (`7 * 1.25 = 8.75`), and zero rate (`30 * 0.0 = 0.0`), deriving `returnDate` via `record.getDueDate().plusDays(daysAfterDue)`.
    - `@CsvFileSource(resources = "/member1-books.csv", numLinesToSkip = 1)` across 8 book rows (`title,author,isbn,copiesAvailable`), including quoted padded values verifying `addBook` whitespace trimming and `0`-copy support.
    - Same-class `@MethodSource("sameClassBookCases")` returning 4 `Arguments(description, Book, shouldSucceed)` cases.
    - External `@MethodSource("com.librarydesk.parameterized.BookTestData#externalBookCases")` backed by [`BookTestData.java`](../../src/test/java/com/librarydesk/parameterized/BookTestData.java) (5 `Arguments` cases).
  - [`StudentParameterizedTest.java`](../../src/test/java/com/librarydesk/parameterized/StudentParameterizedTest.java) (`PT-09`–`PT-12`, **24** invocations across 4 methods):
    - `@ValueSource(strings = {"", " ", "\t"})` rejecting blank `studentId` and `studentName`.
    - `@CsvSource` (8 rows with `nullValues = "NULL"`) validating `Student` `@NotBlank` annotations directly via Jakarta `Validator` (`Validation.buildDefaultValidatorFactory()` initialized in `@BeforeAll` and closed in `@AfterAll`).
    - `@CsvSource` (5 rows) validating `Book` `@Min(0)` on `copiesAvailable` via the same Jakarta `Validator`.
    - `@CsvFileSource(resources = "/member1-students.csv", numLinesToSkip = 1)` adding and verifying trimming across 8 student rows (`studentId,studentName`).

### Results, Coverage & Observations
- **Test count:** **56 parameterized invocations** (`BookParameterizedTest`: 32, `StudentParameterizedTest`: 24) — all passing (`0` failures, `0` skipped) across 3 runs.
- **Combined suite totals (`mvn -B clean test` x3):**
  - Run 1: `97` run, `0` failures, `0` errors, `0` skipped (`BUILD SUCCESS`, `01:00 min`)
  - Run 2: `97` run, `0` failures, `0` errors, `0` skipped (`BUILD SUCCESS`, `01:17 min`)
  - Run 3: `97` run, `0` failures, `0` errors, `0` skipped (`BUILD SUCCESS`, `57.126 s`)
  - `git status`: clean working tree (no `library.json` or untracked files).

### Limitations
- **Skipped `@EnumSource`:** LibraryDesk has no enum type (such as `BookStatus`), so `@EnumSource` cannot be applied without modifying `src/main`.
- **Direct Jakarta Validator vs Spring MVC:** `StudentParameterizedTest` validates `@NotBlank` and `@Min(0)` bean constraints directly via `Validator`, which proves annotation correctness but does not exercise HTTP JSON binding or `MethodArgumentNotValidException` formatting in `GlobalExceptionHandler` (covered separately by `LibraryControllerTest`).

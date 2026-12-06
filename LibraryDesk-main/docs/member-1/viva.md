# Member 1 — Viva Preparation (10 Questions & Answers)

1. **What is the difference between `@TestInstance(Lifecycle.PER_CLASS)` and default `PER_METHOD`?**
   Under default `PER_METHOD` (`PerMethodLifecycleTest`), JUnit 5 instantiates a brand-new test class object for every `@Test` method, so instance fields reset automatically and `@BeforeAll`/`@AfterAll` must be `static`. Under `PER_CLASS` (`PerClassLifecycleTest`), JUnit 5 creates only one test class instance shared by all test methods, allowing `@BeforeAll`/`@AfterAll` to be non-static instance methods—while `@BeforeEach` is still needed to reset mutable fixtures between tests.

2. **Why use `assertAll(...)` instead of separate sequential assertions?**
   Sequential assertions abort at the very first failure, hiding any broken fields below it. `assertAll` (`ModelAssertionsTest`) runs every assertion lambda in the group and reports all failures together in a single `MultipleFailuresError`, which speeds up debugging when validating multi-field entities like `Book`.

3. **How does `assertTimeout(...)` differ from `@Timeout` (and `assertTimeoutPreemptively`)?**
   `assertTimeout(Duration.ofSeconds(3), executable)` runs the code on the calling test thread, waits for it to finish, and fails afterward if elapsed execution time exceeded the budget—making it safe with thread-local state and `@TempDir`. `@Timeout` is a declarative annotation applied to a method or class that interrupts the test thread upon expiry, while `assertTimeoutPreemptively` executes on a separate thread and aborts immediately when time runs out.

4. **What does `@NullAndEmptySource` do, and when should you also add `@ValueSource`?**
   `@NullAndEmptySource` combines `@NullSource` and `@EmptySource` so one `@ParameterizedTest` automatically receives `null` and `""`. It does not supply whitespace-only strings like `" "` or `"\t"`, so in `BookParameterizedTest` we use `@NullAndEmptySource` for `null`/`""` ISBN checks and `@ValueSource(strings = {"", " ", "\t"})` for full blank-string validation.

5. **When would you choose `@CsvSource` vs `@CsvFileSource`?**
   `@CsvSource` embeds small tabular test matrices inline right above the test method (`daysAfterDue, ratePerDay, expectedFee` in `BookParameterizedTest` and Bean Validation tables in `StudentParameterizedTest`), keeping test data and logic together. `@CsvFileSource` externalizes larger datasets (`member1-books.csv`, `member1-students.csv` with `numLinesToSkip = 1`) into `src/test/resources/`, making test fixtures easy to inspect, reuse, and edit without recompiling Java code.

6. **Why use an external `@MethodSource` (`BookTestData#externalBookCases`)?**
   While a same-class `@MethodSource` works well for small local factories, an external `@MethodSource` (`"com.librarydesk.parameterized.BookTestData#externalBookCases"`) separates complex `Book` object construction from test assertions, prevents the test class from becoming bloated, and lets multiple test classes reuse the same test-data stream.

7. **Why did `assertNotEquals(firstCopy, secondCopy)` pass for two `Book` objects with identical field values?**
   `Book` in LibraryDesk does not override `equals()` or `hashCode()`, so it inherits `Object.equals()`, which compares object references (`this == obj`). Therefore, two separate `Book` objects with identical `title`, `author`, `isbn`, and `copiesAvailable` satisfy both `assertNotSame` and `assertNotEquals`, whereas an alias pointing to the same instance satisfies `assertSame` and `assertEquals`.

8. **Why was `@EnumSource` skipped in LibraryDesk compared to the reference repository?**
   The reference repository defines a `BookStatus` enum (`AVAILABLE`, `BORROWED`), which allows `@EnumSource(BookStatus.class)`. LibraryDesk models availability numerically via `int copiesAvailable` on `Book` and has no enums in `com.librarydesk.model`, so `@EnumSource` is not applicable without altering `src/main`.

9. **How do your tests avoid midnight clock-rollover flakiness when verifying `IssueRecord` dates and late fees?**
   `LibraryService.issueBook` records `LocalDate.now()` internally when computing `issueDate` and `dueDate`. Calling `LocalDate.now()` a second time inside a test to build `returnDate` can fail if the system clock crosses midnight between the two calls. Instead, `ModelAssertionsTest` and `BookParameterizedTest` read `record.getIssueDate()` and `record.getDueDate()` directly from the returned `IssueRecord` (`record.getDueDate().plusDays(n)`).

10. **Why build and close a Jakarta `Validator` in `@BeforeAll`/`@AfterAll` inside `StudentParameterizedTest`?**
    Building `ValidatorFactory` once via `Validation.buildDefaultValidatorFactory()` in `@BeforeAll` and closing it in `@AfterAll` avoids repeatedly bootstrapping Hibernate Validator across all parameterized invocations, prevents resource leaks, and verifies `@NotBlank` (`Student`) and `@Min(0)` (`Book`) Bean Validation annotations quickly without starting a Spring Boot context.

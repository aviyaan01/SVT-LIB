# Member A — Verification & Testing Report

## 1. Executive Summary

Member A focused on structural verification (**white-box basis-path testing**), isolated unit verification (**Mockito mocking and stubbing**), and end-to-end **integration testing** across the `LibraryController -> LibraryService -> LibraryRepository -> JSON file` stack of LibraryDesk. Starting from a baseline of 28 passing tests, Member A added **64 automated tests** (bringing the branch total to **92 passing tests** with 0 failures, 0 errors, and 0 skipped), uncovered and fixed one real defect ([A-BUG-01](bug-reports.md)), and documented two architectural observations ([O-A-01, O-A-02](bug-reports.md)).

### Measured JaCoCo Coverage (Full 92-Test Suite)

Measured without modifying `pom.xml` via:
```bash
mvn clean org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.12:report
```

| Scope | Line Coverage | Branch Coverage |
|---|---:|---:|
| **Overall Project (`LibraryDesk`, 21 classes)** | **93.78%** (543 / 579) | **75.36%** (104 / 138) |
| `com.librarydesk.LibraryService` | **95.49%** (233 / 244) | **90.28%** (65 / 72) |
| `com.librarydesk.LibraryRepository` | **90.16%** (55 / 61) | **66.67%** (28 / 42) |
| `com.librarydesk.LibraryController` | **100.00%** (60 / 60) | **50.00%** (1 / 2) |
| `com.librarydesk.GlobalExceptionHandler` | **80.95%** (17 / 21) | **50.00%** (1 / 2) |

All 5 white-box target methods reached **100% reachable branch coverage** (see [cfg.md](cfg.md)).

---

## 2. White-Box Testing (Statement, Branch & Basis-Path Coverage)

### What It Is
White-box (structural) unit testing derives test cases directly from the internal control flow of the source code—specifically statements, decision branches, and linearly independent basis paths—rather than treating the component as an opaque black box. In verification and validation (V&V), white-box testing verifies that the implementation's internal logic (loops, short-circuit predicates, exception guards, and rollback handlers) behaves faithfully on every reachable execution path.

### Why It Was Used on LibraryDesk
`LibraryService` and `LibraryRepository` concentrate the application's highest decision density: multi-condition guards (`&&` / `||`), search loops over active issue records, late-fee arithmetic, rollback lambdas on I/O failures, and corrupt-file recovery in `LibraryRepository.load()`. Black-box testing alone can easily miss short-circuit branches (such as matching a book ISBN while failing the student ID check on the first record) or error-recovery paths.

### How It Is Implemented
- **Class:** `src/test/java/com/librarydesk/whitebox/LibraryServiceWhiteBoxTest.java` (`WB-01`–`WB-41`).
- **Key annotations & APIs:** `@TempDir` for isolated JSON persistence, `@BeforeEach` for a fresh `LibraryService(path)`, `@DisplayName` with explicit test IDs, deterministic 3-arg `returnBook(book, student, LocalDate)`, an inline `LibraryRepository` subclass injected via `LibraryService(LibraryRepository)` to trigger `IOException` after *N* saves, and diverse JUnit 5 assertions (`assertThrows` with message checks, `assertAll`, `assertEquals(expected, actual, delta)`, `assertSame`/`assertNotSame`, `assertDoesNotThrow`).
- **Design artifacts:** Control flow graphs (Mermaid), cyclomatic complexity `V(G) = D + 1`, and basis-path tables in [cfg.md](cfg.md).

### Results, Coverage & Defects
- **Test count:** 41 tests (`WB-01`–`WB-41`), all passing.
- **Target method coverage:** 100% line and 100% reachable branch coverage across `returnBook` (3-arg) / `returnBookWithDetails`, `addBook`, `addStudent`, `issueBook`, and `LibraryRepository.load()` (with the single unreachable `root == null` branch in Jackson 2.18 documented in [cfg.md](cfg.md)).
- **Bugs found:** **A-BUG-01** (`WB-03`) — passing `null` `returnDate` to `returnBook` threw an unguarded `NullPointerException` inside `ChronoUnit.DAYS.between` instead of `ValidationException`. Evidence saved in `docs/member-a/evidence/A-BUG-01-failure.txt`; fixed with a 3-line guard in `LibraryService.returnBookWithDetails` and closed in [bug-reports.md](bug-reports.md).

### Limitations
White-box tests are tightly coupled to internal control structures (refactoring loop structures requires updating CFGs) and do not verify HTTP routing, JSON deserialization, or Spring Security filters.

---

## 3. Mockito Unit Testing (Dependency Isolation)

### What It Is
Mockito-based unit testing isolates a single unit under test (`LibraryService`) from its collaborator (`LibraryRepository`) by replacing the collaborator with controlled test doubles—**stubs** (`when(...).thenReturn(...)` / `doThrow(...)`) to supply deterministic inputs or faults, and **mocks** (`verify(...)`, `ArgumentCaptor`) to assert that expected interactions occurred and forbidden interactions did not. This keeps unit verification fast, deterministic, and independent of filesystem state.

### Why It Was Used on LibraryDesk
Before Task A1's constructor-injection refactoring, `LibraryService` instantiated `LibraryRepository` internally, coupling unit tests to real disk I/O. Injecting a mocked `LibraryRepository` via `LibraryService(LibraryRepository)` enables exact verification of persistence contracts (e.g., ensuring invalid operations *never* call `save()`, inspecting the exact `Library` snapshot passed to `save()`, and simulating `"disk full"` `IOException` rollbacks).

### How It Is Implemented
- **Class:** `src/test/java/com/librarydesk/mockito/LibraryServiceMockitoTest.java` (`MK-01`–`MK-11`).
- **Key annotations & APIs:** `@ExtendWith(MockitoExtension.class)`, `@Mock LibraryRepository`, `@InjectMocks LibraryService` (unambiguously resolved to `LibraryService(LibraryRepository)`), `when().thenReturn()`, `doThrow(new IOException("disk full")).when(repository).save(any())`, `ArgumentCaptor<Library>`, `verify(..., times(1) / never())`, and `verifyNoMoreInteractions(repository)`.

### Results, Coverage & Observations
- **Test count:** 11 tests (`MK-01`–`MK-11`), all passing.
- **Coverage contribution:** Exercises `loadLibrary()`, `issueBook()`, `returnBook()`, `addBook()`, `addStudent()`, and `saveOrRollback()` rollback lambdas without touching disk.
- **Observations logged:** **O-A-01** (`MK-08`) in [bug-reports.md](bug-reports.md) — `LibraryService` auto-persists CRUD/issue/return/updateSettings via `saveOrRollback()`, whereas individual setters (`setLateFeePerDay`, `setLoanPeriodDays`, `setMaxBooksPerStudent`) mutate memory without calling `save()`.

### Limitations
Mocks verify *interaction contracts* against a simulated collaborator, so they cannot detect real Jackson serialization bugs, file-locking issues, or Spring wiring problems.

---

## 4. Integration Testing (Controller -> Service -> Repository -> JSON File)

### What It Is
Integration testing verifies that multiple real components work together across architectural boundaries rather than in isolation. In V&V terms, it acts primarily as black-box verification at the REST API boundary while validating real cross-layer wiring: HTTP request binding, `@Valid` Bean Validation, Spring Security & CSRF filters, `LibraryController`, `LibraryService`, `GlobalExceptionHandler`, `LibraryRepository`, and real JSON file persistence on disk.

### Why It Was Used on LibraryDesk
Unit and Mockito tests cannot prove that Spring boots cleanly with `@Autowired LibraryService(@Value(...))`, that `GlobalExceptionHandler` maps domain exceptions to the right HTTP status codes (`400`/`404`/`409`), or that data written through REST endpoints survives an application restart when reloaded from JSON.

### How It Is Implemented
- **Class:** `src/test/java/com/librarydesk/integration/LibraryApiIntegrationTest.java` (`IT-01`–`IT-12`).
- **Key annotations & APIs:** `@SpringBootTest`, `@AutoConfigureMockMvc`, `@WithMockUser(username = "admin", roles = "ADMIN")`, `@DynamicPropertySource` pointing both `library.file` and `library.file-path` to a temporary file inside `Files.createTempDirectory(...)` (cleaned up in `@AfterAll`), `MockMvc` with `.with(csrf())`, and `ObjectMapper` + `JavaTimeModule` plus a fresh `new LibraryService(path).loadLibrary()` for restart simulation.

### Results, Coverage & Observations
- **Test count:** 12 tests (`IT-01`–`IT-12`), all passing.
- **Coverage contribution:** Drives `LibraryController` to **100.00% line coverage** (60/60) and `GlobalExceptionHandler` to **80.95% line coverage** (17/21).
- **Observations logged:** **O-A-02** (`IT-03`, `IT-04`, `IT-07`) in [bug-reports.md](bug-reports.md) — confirms `GlobalExceptionHandler` already returns proper `404 Not Found` for unknown entities and `409 Conflict` for duplicates, and `@Valid` returns `400 Bad Request` (never `500`) for missing/null ISBNs.

### Limitations
`MockMvc` runs through Spring's `DispatcherServlet` in-process without opening a real TCP socket/embedded Tomcat network port, and `@WithMockUser` bypasses the full HTTP `/login` form-authentication flow (which is separately verified in `SecurityControllerTest` and our Task A1 live `curl` check).

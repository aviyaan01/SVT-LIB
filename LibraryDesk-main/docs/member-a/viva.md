# Member A — Viva Preparation (15 Questions & Answers)

1. **Why did you refactor `LibraryService` to use constructor injection?**
   Constructor injection makes `LibraryRepository` an explicit dependency that tests can replace with a Mockito mock via `new LibraryService(mockRepo)`. This isolates business logic from disk I/O, makes tests faster and deterministic, and lets us simulate `IOException` failures to verify rollback behaviour without starting Spring.

2. **Why did you put `@Autowired` on only one constructor in `LibraryService`?**
   Spring fails to start if a bean has multiple constructors and none (or more than one) is marked `@Autowired`. Marking only `LibraryService(@Value("${library.file:library.json}") String filePath)` tells Spring unambiguously how to wire the bean while keeping `LibraryService()` and `LibraryService(LibraryRepository)` available for plain Java and unit tests.

3. **What does cyclomatic complexity `V(G)` mean, and how did you compute it for `returnBook`?**
   `V(G)` is the number of linearly independent paths through a method's control flow graph—and therefore the minimum number of basis-path tests needed for full branch coverage. Using `V(G) = D + 1` (counting each binary decision including short-circuit `&&`/`||`), `returnBook` + `returnBookWithDetails` has 7 binary decisions (`book==null`, `student==null`, `returnDate==null`, loop condition `i < size`, `isbn` match, `studentId` match, and `saveLibrary()` outcome), giving `V(G) = 7 + 1 = 8`.

4. **How does path coverage differ from branch coverage?**
   Branch coverage requires every `true` and `false` outcome of each decision to execute at least once. Path coverage requires executing distinct end-to-end combinations of decisions (including loop iterations such as 0, 1, and 2+ records); achieving 100% branch coverage does not guarantee every path combination is tested, which is why we tested both 1st-record and 2nd-record matches (`WB-09`, `WB-10`).

5. **Why was one branch in `LibraryRepository.load()` unreachable (5/6 branches = 83.33%)?**
   Line 66 checks `if (root == null || !root.isObject())`. In Jackson 2.18 (Spring Boot 3.4.5), `ObjectMapper.readTree(File)` returns `MissingNode` for an empty 0-byte file and `NullNode` for JSON `null`, never Java `null`. Both are handled by `!root.isObject()`, making the `root == null` true branch structurally unreachable.

6. **What real defect did your white-box tests uncover (`A-BUG-01`)?**
   `WB-03` passed `returnDate = null` to `returnBook(book, student, null)`. Instead of throwing `ValidationException`, `ChronoUnit.DAYS.between` threw an unhandled `NullPointerException: temporal`. We saved the failing trace to `docs/member-a/evidence/A-BUG-01-failure.txt`, logged `A-BUG-01`, added a 3-line `returnDate == null` guard in `returnBookWithDetails`, and verified `WB-03` green.

7. **What is the difference between a Mock and a Stub in Mockito?**
   A **stub** provides canned responses or throws configured exceptions so the unit under test can run down a chosen path (`when(repo.load()).thenReturn(sample)` or `doThrow(...).when(repo).save(any())`). A **mock** verifies behaviour/interactions after the call (`verify(repo, times(1)).save(any())` or `verify(repo, never()).save(any())`).

8. **What does `verify(repository, never()).save(any())` prove?**
   It proves a negative side-effect contract: when validation or business rules reject an operation (such as issuing a book with 0 copies in `MK-03` or adding a book with negative copies in `MK-06`), `LibraryService` never writes corrupted or partial state to `LibraryRepository`.

9. **Why did you use `ArgumentCaptor<Library>` in `MK-02` and `MK-04`?**
   Simply verifying `save(any())` only proves `save()` was called, not *what* was saved. `ArgumentCaptor<Library>` captures the exact `Library` instance passed to `repository.save(...)` so we can assert that `copiesAvailable` was decremented/restored and the `IssueRecord` was added or moved to `history`.

10. **Why did `@InjectMocks` work on `LibraryService` even though it has three constructors?**
    Mockito's `@InjectMocks` selects the constructor with the highest number of parameters whose types match available `@Mock` fields. Between the two 1-arg constructors (`String` and `LibraryRepository`), only `LibraryService(LibraryRepository)` matches `@Mock LibraryRepository`, so Mockito resolved it unambiguously.

11. **What does `@TempDir` do in JUnit 5, and why is it important here?**
    `@TempDir` creates a fresh temporary directory before each test and deletes it automatically afterwards. Using it in `LibraryServiceWhiteBoxTest` ensures every test starts with an isolated JSON file, runs in parallel/any order without cross-test pollution, and never modifies the project's real `library.json`.

12. **Why is `MockMvc` with `@SpringBootTest` considered an integration test rather than a unit test?**
    Because it boots the full Spring application context and wires real `SecurityFilterChain`, `DispatcherServlet`, Jackson serialization, `@Valid` validation, `LibraryController`, `LibraryService`, `GlobalExceptionHandler`, `LibraryRepository`, and real JSON file I/O together—testing cross-layer integration rather than a single isolated class.

13. **Why did you use `@DynamicPropertySource` in `LibraryApiIntegrationTest`?**
    `@DynamicPropertySource` injects dynamically generated properties (our `Files.createTempDirectory` JSON path) into the Spring `Environment` before the application context starts. Setting both `library.file` and `library.file-path` guarantees integration tests never touch the workspace's `library.json`.

14. **How did you verify that data survives an application restart in `IT-10`?**
    After creating a book, student, and issue via `MockMvc`, `IT-10` first reads the temporary JSON file directly with Jackson's `ObjectMapper` + `JavaTimeModule` to assert on-disk persistence, then instantiates a brand-new `LibraryService(tempFile)` and calls `loadLibrary()` to simulate a fresh JVM boot and verify the state reloads intact.

15. **What were your two design observations (`O-A-01` and `O-A-02`)?**
    `O-A-01` (`MK-08`) notes that while CRUD/issue/return/`updateSettings` auto-save via `saveOrRollback()`, individual setters (`setLateFeePerDay`, `setLoanPeriodDays`, `setMaxBooksPerStudent`) mutate memory without saving. `O-A-02` (`IT-03`, `IT-04`, `IT-07`) documents that `GlobalExceptionHandler` already returns proper REST status codes (`404 Not Found` for unknown entities and `409 Conflict` for duplicates) with structured JSON bodies.

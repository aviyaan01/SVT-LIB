# Member 2 — Viva Preparation (10 Questions & Answers)

1. **What is the difference between statement, branch, and path coverage?**
   - **Statement coverage** executes every executable line at least once, but can miss empty `else` paths or short-circuit conditions.
   - **Branch coverage** requires both the `true` and `false` outcome of every decision predicate (including each side of `&&` and `||`) to execute at least once.
   - **Path coverage** tests distinct end-to-end sequences of branches, including loop iteration counts (0, 1, and 2+ records). For `getOverdueIssues(LocalDate)`, we covered 0 records (`WB2-26`), 1 record on boundary and overdue (`WB2-27`, `WB2-28`), and 2+ mixed records including a `null` `dueDate` (`WB2-29`).

2. **How did you compute cyclomatic complexity `V(G)` for `deleteBook`?**
   Using `V(G) = D + 1`, `deleteBook(String isbn)` has 4 binary decisions:
   1. `isbn` is null or blank (`requireNonBlank`),
   2. `findBookOrThrow(cleanIsbn)` finds the book vs throws `NotFoundException`,
   3. `hasActiveIssue` (`issueRecords.stream().anyMatch(r -> r.getIsbn().equals(cleanIsbn))`), and
   4. `saveLibrary()` succeeds vs throws inside `saveOrRollback`.
   Therefore `V(G) = 4 + 1 = 5`, matching our 5 basis-path tests (`WB2-09`–`WB2-13`).

3. **Why do rollback tests matter in `LibraryService`, and why did `WB2-13` / `WB2-24` check the exact index?**
   `LibraryService` mutates its in-memory `Library` *before* calling `repository.save(library)`. If disk persistence fails (`IOException`) and rollback is buggy, memory diverges permanently from disk. In `deleteBook` and `deleteStudent`, the rollback lambda uses `add(index, existing)` rather than `add(existing)` to preserve list ordering; testing removal of a middle element (`index == 1`) catches mutations that append to the end instead (confirmed by mutation **M4** killing `WB2-13` and `MK2-06`).

4. **What is the difference between a stub and a mock in Mockito?**
   A **stub** controls *indirect inputs* to the unit under test by returning canned values or throwing exceptions (`when(repository.load()).thenReturn(sample)` or `doThrow(new IOException("disk full")).when(repository).save(any())`). A **mock** verifies *indirect outputs* (interactions) after the test runs (`verify(repository, times(1)).save(...)`, `verify(repository, never()).save(any())`).

5. **Why does Mockito's strict stubbing (`UnnecessaryStubbingException`) matter?**
   With `@ExtendWith(MockitoExtension.class)`, Mockito fails any test that declares a stub never invoked during execution. This eliminates stale setup code, exposes typos in stubbed argument matchers, and alerts you immediately if refactored production code silently stops calling a collaborator.

6. **Why use `ArgumentCaptor<Library>` instead of just `verify(repository).save(any())`?**
   `verify(repository).save(any())` only checks *that* `save()` was called, not *what data* was passed. `ArgumentCaptor<Library>` captures the exact `Library` instance passed to `repository.save(...)` so we can assert updated book fields (`MK2-01`), verify a deleted ISBN is absent (`MK2-04`), or verify `assertSame` on `saveLibrary()` (`MK2-12`).

7. **How does `InOrder` work, and why did `MK2-14` pair it with `doAnswer` snapshots?**
   `InOrder inOrder = inOrder(repository)` verifies that collaborator calls happened in a strict temporal sequence (`load()` followed by 3 `save()` calls for `addBook`, `updateBook`, `deleteBook`). Because `LibraryService` mutates and passes the *same* `Library` reference on every `save()`, capturing references after the fact would only show the final empty state; `doAnswer` records a state snapshot at each invocation (`Clean Code:2` -> `Clean Code 2nd Ed:4` -> `empty`) to verify the payload at every step in order.

8. **What does `verify(repository, never()).save(any())` guarantee?**
   It enforces a negative side-effect contract: rejected operations (blank title, negative copies, active issue blocking delete in `MK2-02`, `MK2-05`, `MK2-08`, `MK2-09`) and read-only queries (`getAllBooks`, `getAllStudents`, `getOverdueIssues`, `getStats` in `MK2-13`) must *never* trigger unnecessary or corrupting writes to storage.

9. **When would you choose `argThat(...)` and `verifyNoMoreInteractions(...)`?**
   `argThat(...)` lets you verify inline predicates directly inside `verify(...)` (used in `MK2-07` and `MK2-10` to assert the updated or remaining student inside the saved `Library` without declaring an extra captor). `verifyNoMoreInteractions(repository)` guarantees no hidden or redundant `load()`/`save()` calls occurred beyond the explicitly verified ones.

10. **Why does constructor injection (`LibraryService(LibraryRepository)`) improve testability?**
    When `LibraryService` creates its own `new LibraryRepository(filePath)` internally, unit tests are forced to touch the filesystem and cannot easily inject I/O faults. Exposing `LibraryService(LibraryRepository)` lets Mockito tests inject `@Mock LibraryRepository` directly and lets white-box rollback tests inject a deterministic flaky subclass (`serviceWithFailingSaveAfter`) without reflection or Spring context startup.

# Member 2 — Control Flow Graphs, Cyclomatic Complexity & Basis Paths

White-box structural analysis for Member 2's 6 target methods in `LibraryService`:
`updateBook`, `deleteBook`, `updateStudent`, `deleteStudent`, `getOverdueIssues(LocalDate)`, and `getStats`.

Cyclomatic complexity formula used throughout: **`V(G) = D + 1`** (where `D` is the number of binary decision predicates, counting each short-circuit boolean operator `&&` / `||`, helper throw guard, loop predicate, and `saveLibrary()` success/failure branch).

---

## 1. `LibraryService.updateBook(String isbn, Book updatedBook)`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry updateBook(isbn, updatedBook)"] --> N2{"2: isbn null or blank?"}
    N2 -->|T| N3["3: throw ValidationException (Book ISBN cannot be empty.)"]
    N2 -->|F| N4{"4: updatedBook == null?"}
    N4 -->|T| N5["5: throw ValidationException (Book cannot be null.)"]
    N4 -->|F| N6{"6: title null or blank?"}
    N6 -->|T| N7["7: throw ValidationException (Book title cannot be empty.)"]
    N6 -->|F| N8{"8: author null or blank?"}
    N8 -->|T| N9["9: throw ValidationException (Book author cannot be empty.)"]
    N8 -->|F| N10{"10: copiesAvailable < 0?"}
    N10 -->|T| N11["11: throw ValidationException (Copies available cannot be negative.)"]
    N10 -->|F| N12{"12: findBookOrThrow(cleanIsbn) found?"}
    N12 -->|F| N13["13: throw NotFoundException (Book not found)"]
    N12 -->|T| N14["14: snapshot old fields & apply new title, author, copies"]
    N14 --> N15{"15: saveLibrary() succeeds?"}
    N15 -->|F| N16["16: rollback old fields & throw RuntimeException (Failed to save library)"]
    N15 -->|T| N17["17: return existing Book"]
```

### Decision List & Cyclomatic Complexity

Binary decision predicates inside `updateBook` (including inline validation/lookup guards and `saveOrRollback`):
1. `isbn` is null or blank (`requireNonBlank`, N2)
2. `updatedBook == null` (N4)
3. `updatedBook.getTitle()` is null or blank (`requireNonBlank`, N6)
4. `updatedBook.getAuthor()` is null or blank (`requireNonBlank`, N8)
5. `updatedBook.getCopiesAvailable() < 0` (N10)
6. `findBookOrThrow(cleanIsbn)` finds existing book vs throws `NotFoundException` (N12)
7. `saveLibrary()` succeeds vs throws inside `saveOrRollback` (N15)

- **`V(G) = D + 1 = 7 + 1 = 8`**

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB2-01 | 1 → 2 → 3 | `isbn = null` or `"   "` | `ValidationException("Book ISBN cannot be empty.")` |
| WB2-02 | 1 → 2 → 4 → 5 | valid `isbn`, `updatedBook = null` | `ValidationException("Book cannot be null.")` |
| WB2-03 | 1 → 2 → 4 → 6 → 7 | valid `isbn`, `title = "   "` or `null` | `ValidationException("Book title cannot be empty.")` |
| WB2-04 | 1 → 2 → 4 → 6 → 8 → 9 | valid `isbn` & `title`, `author = "  "` or `null` | `ValidationException("Book author cannot be empty.")` |
| WB2-05 | 1 → 2 → 4 → 6 → 8 → 10 → 11 | `copiesAvailable = -1` | `ValidationException("Copies available cannot be negative.")` |
| WB2-06 | 1 → 2 → 4 → 6 → 8 → 10 → 12 → 13 | valid payload, unknown `isbn = "ISBN-999"` | `NotFoundException("Book not found")` |
| WB2-07 | 1 → 2 → 4 → 6 → 8 → 10 → 12 → 14 → 15 → 17 | existing `isbn` (padded), valid padded title/author, `copies = 5`, different payload ISBN | Stored book updated & trimmed, ISBN unchanged, returned object `==` stored object |
| WB2-08 | 1 → 2 → 4 → 6 → 8 → 10 → 12 → 14 → 15 → 16 | valid update, repository `save()` throws `IOException` | `RuntimeException("Failed to save library")`; old title, author, copies restored |

---

## 2. `LibraryService.deleteBook(String isbn)`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry deleteBook(isbn)"] --> N2{"2: isbn null or blank?"}
    N2 -->|T| N3["3: throw ValidationException (Book ISBN cannot be empty.)"]
    N2 -->|F| N4{"4: findBookOrThrow(cleanIsbn) found?"}
    N4 -->|F| N5["5: throw NotFoundException (Book not found)"]
    N4 -->|T| N6{"6: any active issue matches cleanIsbn?"}
    N6 -->|T| N7["7: throw ValidationException (Cannot delete book while copies are currently issued.)"]
    N6 -->|F| N8["8: record index & remove book from list"]
    N8 --> N9{"9: saveLibrary() succeeds?"}
    N9 -->|F| N10["10: re-insert book at index & throw RuntimeException (Failed to save library)"]
    N9 -->|T| N11["11: Exit (book deleted)"]
```

### Decision List & Cyclomatic Complexity

Binary decision predicates inside `deleteBook`:
1. `isbn` is null or blank (`requireNonBlank`, N2)
2. `findBookOrThrow(cleanIsbn)` finds book vs throws `NotFoundException` (N4)
3. `hasActiveIssue` (`issueRecords.stream().anyMatch(r -> r.getIsbn().equals(cleanIsbn))`, N6)
4. `saveLibrary()` succeeds vs throws inside `saveOrRollback` (N9)

- **`V(G) = D + 1 = 4 + 1 = 5`**

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB2-09 | 1 → 2 → 3 | `isbn = null` or `"   "` | `ValidationException("Book ISBN cannot be empty.")` |
| WB2-10 | 1 → 2 → 4 → 5 | unknown `isbn = "ISBN-404"` | `NotFoundException("Book not found")` |
| WB2-11 | 1 → 2 → 4 → 6 → 7 | `ISBN-001` currently issued to `S001` | `ValidationException("Cannot delete book while copies are currently issued.")`; book stays in list |
| WB2-12 | 1 → 2 → 4 → 6 → 8 → 9 → 11 | delete middle book `" ISBN-002 "` from 3-book list while `ISBN-001` is issued | `ISBN-002` removed; `ISBN-001` and `ISBN-003` remain in order |
| WB2-13 | 1 → 2 → 4 → 6 → 8 → 9 → 10 | delete middle book `ISBN-002` when `save()` throws `IOException` | `RuntimeException("Failed to save library")`; `ISBN-002` restored at index `1` |

---

## 3. Summary of Remaining Target Methods

### 3.1 `LibraryService.updateStudent(String studentId, Student updatedStudent)`

- **Decisions (`D = 5`):** `studentId` blank/null, `updatedStudent == null`, `studentName` blank/null, `findStudentOrThrow` not found, `saveLibrary()` failure.
- **`V(G) = 5 + 1 = 6`**
- **Basis Paths:** `WB2-14` (blank/null ID), `WB2-15` (null student), `WB2-16` (blank/null name), `WB2-17` (not found), `WB2-18` (valid update trims name, preserves ID, returns stored instance), `WB2-19` (save failure rolls back old name).

### 3.2 `LibraryService.deleteStudent(String studentId)`

- **Decisions (`D = 4`):** `studentId` blank/null, `findStudentOrThrow` not found, `hasActiveIssue` (`r.getStudentId().equals(cleanId)`), `saveLibrary()` failure.
- **`V(G) = 4 + 1 = 5`**
- **Basis Paths:** `WB2-20` (blank/null ID), `WB2-21` (not found), `WB2-22` (blocked by active issue), `WB2-23` (middle-of-list delete succeeds while another student holds a book), `WB2-24` (save failure restores student at exact same index `1`).

### 3.3 `LibraryService.getOverdueIssues(LocalDate asOfDate)`

- **Decisions (`D = 4`):** `asOfDate == null`, `for` loop (`0` vs `1+` records), `record.getDueDate() != null`, `asOfDate.isAfter(record.getDueDate())`.
- **`V(G) = 4 + 1 = 5`**
- **Basis Paths:** `WB2-25` (null date), `WB2-26` (0 records), `WB2-27` (1 record, `dueDate == asOf` and `dueDate - 1` boundary — not overdue), `WB2-28` (1 record, `asOf == dueDate + 1` — overdue), `WB2-29` (2+ mixed records: overdue, due today, future, and `null` `dueDate`).

### 3.4 `LibraryService.getStats()`

- **Decisions (`D = 0`):** Linear aggregation delegating overdue calculation to `getOverdueIssues(LocalDate.now())`.
- **`V(G) = 0 + 1 = 1`**
- **Test Scenarios:** `WB2-30` (empty library — all zeros), `WB2-31` (2 books / 3 copies / 1 student / 1 active non-overdue issue), `WB2-32` (active record with far-past `dueDate = 2020-01-15` vs far-future `2099-12-31` -> `overdueCount = 1`).

---

## 4. Measured JaCoCo Coverage on Target Methods

Measured without modifying `pom.xml` via:
```bash
mvn clean org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.12:report
```

| Method | Baseline Line | After Member 2 Line | Baseline Branch | After Member 2 Branch |
|---|---:|---:|---:|---:|
| `updateBook(String, Book)` | 87.50% (14/16) | **100.00% (16/16)** | 50.00% (2/4) | **100.00% (4/4)** |
| `updateBook` rollback lambda (`lambda$updateBook$1`) | 0.00% (0/4) | **100.00% (4/4)** | n/a | n/a |
| `deleteBook(String)` | 100.00% (10/10) | **100.00% (10/10)** | 100.00% (2/2) | **100.00% (2/2)** |
| `deleteBook` rollback lambda (`lambda$deleteBook$3`) | 0.00% (0/1) | **100.00% (1/1)** | n/a | n/a |
| `updateStudent(String, Student)` | 88.89% (8/9) | **100.00% (9/9)** | 50.00% (1/2) | **100.00% (2/2)** |
| `updateStudent` rollback lambda (`lambda$updateStudent$5`) | 0.00% (0/1) | **100.00% (1/1)** | n/a | n/a |
| `deleteStudent(String)` | 100.00% (10/10) | **100.00% (10/10)** | 100.00% (2/2) | **100.00% (2/2)** |
| `deleteStudent` rollback lambda (`lambda$deleteStudent$7`) | 0.00% (0/1) | **100.00% (1/1)** | n/a | n/a |
| `getOverdueIssues(LocalDate)` | 87.50% (7/8) | **100.00% (8/8)** | 75.00% (6/8) | **100.00% (8/8)** |
| `getStats()` | 100.00% (14/14) | **100.00% (14/14)** | n/a | n/a |
| `loadLibrary()` / `saveLibrary()` | 100.00% (4/4) | **100.00% (4/4)** | n/a | n/a |

# Member A — Control Flow Graphs, Cyclomatic Complexity & Basis Paths

White-box structural analysis for the 5 target methods in `LibraryService` and `LibraryRepository`.
Cyclomatic complexity formula used throughout: **`V(G) = D + 1`** (where `D` is the number of binary decision predicates, counting each short-circuit boolean operator `&&` / `||` as a separate binary decision).

---

## 1. `LibraryService.returnBook(Book, Student, LocalDate)` (delegating to `returnBookWithDetails`)

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry returnBook(book, student, returnDate)"] --> N2{"2: book == null?"}
    N2 -->|T| N3["3: throw ValidationException (null book/student)"]
    N2 -->|F| N4{"4: student == null?"}
    N4 -->|T| N3
    N4 -->|F| N5{"5: returnDate == null?"}
    N5 -->|T| N6["6: throw ValidationException (null returnDate)"]
    N5 -->|F| N7["7: requireNonBlank(isbn, studentId) & findBookOrThrow & findStudentOrThrow"]
    N7 --> N8{"8: i < activeRecords.size()?"}
    N8 -->|F| N9["9: throw NotFoundException (no active issue record)"]
    N8 -->|T| N10{"10: record.isbn == cleanIsbn?"}
    N10 -->|F| N11["11: i++"]
    N11 --> N8
    N10 -->|T| N12{"12: record.studentId == cleanStudentId?"}
    N12 -->|F| N11
    N12 -->|T| N13["13: compute rawDaysLate, daysLate = max(0, raw), lateFee = daysLate * rate"]
    N13 --> N14["14: increment copies, remove active record, set returnedDate, add to history"]
    N14 --> N15{"15: saveLibrary() succeeds?"}
    N15 -->|F| N16["16: rollback state & throw RuntimeException"]
    N15 -->|T| N17["17: return lateFee"]
```

### Cyclomatic Complexity

- Binary decision predicates inside `returnBook` + `returnBookWithDetails`:
  1. `book == null` (N2)
  2. `student == null` (N4)
  3. `returnDate == null` (N5) *(revealed as A-BUG-01 before fix)*
  4. `i < activeRecords.size()` (N8)
  5. `record.getIsbn().equals(cleanIsbn)` (N10)
  6. `record.getStudentId().equals(cleanStudentId)` (N12)
  7. `saveLibrary()` throws vs succeeds (N15)
- **`V(G) = 7 + 1 = 8`** (excluding helper throws in `requireNonBlank` / `findBookOrThrow` / `findStudentOrThrow`, which are also exercised by WB-04).

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB-01 | 1 → 2 → 3 | `book = null` | `ValidationException("Book and student must not be null.")` |
| WB-02 | 1 → 2 → 4 → 3 | valid `book`, `student = null` | `ValidationException("Book and student must not be null.")` |
| WB-03 | 1 → 2 → 4 → 5 → 6 | valid `book`, valid `student`, `returnDate = null` | `ValidationException("Return date cannot be null.")` *(A-BUG-01)* |
| WB-04 | 1 → 2 → 4 → 5 → 7 (throw) | unregistered book or student | `NotFoundException` |
| WB-05 | 1 → 2 → 4 → 5 → 7 → 8 → 9 | registered book & student, no active issue record | `NotFoundException("No active issue record found for this book and student.")` |
| WB-06 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 12 → 13 → 14 → 15 → 17 | active issue, `returnDate == dueDate` (on time) | `lateFee == 0.0`, copies restored, moved to history |
| WB-07 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 12 → 13 → 14 → 15 → 17 | active issue, `returnDate == dueDate + 1 day` | `lateFee == 5.0` (1 day late) |
| WB-08 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 12 → 13 → 14 → 15 → 17 | active issue, `returnDate == dueDate + 10 days` (early & many days late also verified) | `lateFee == 50.0` (many days late) |
| WB-09 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 11 → 8 → 10 → 12 → 13 → 14 → 15 → 17 | 2 active records (different ISBN first, target second) | Matches 2nd record, `lateFee == 0.0`, 1st record remains active |
| WB-10 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 12 → 11 → 8 → 10 → 12 → 13 → 14 → 15 → 17 | 2 active records for same ISBN (different student first, target second) | Matches 2nd record (`&&` T/F then T/T), 1st student's record remains active |
| WB-11 | 1 → 2 → 4 → 5 → 7 → 8 → 10 → 12 → 13 → 14 → 15 → 16 | repository `save()` throws `IOException` | `RuntimeException("Failed to save library")`; copies, active records, history & `returnedDate` rolled back |

---

## 2. `LibraryService.addBook(Book)`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry addBook(book)"] --> N2{"2: book == null?"}
    N2 -->|T| N3["3: throw ValidationException"]
    N2 -->|F| N4["4: validate & trim title, author, isbn"]
    N4 --> N5{"5: copiesAvailable < 0?"}
    N5 -->|T| N6["6: throw ValidationException"]
    N5 -->|F| N7["7: set trimmed fields"]
    N7 --> N8{"8: more existingBooks?"}
    N8 -->|T| N9{"9: existingBook.isbn == isbn?"}
    N9 -->|T| N10["10: throw DuplicateException"]
    N9 -->|F| N8
    N8 -->|F| N11["11: library.books.add(book)"]
    N11 --> N12{"12: saveLibrary() succeeds?"}
    N12 -->|F| N13["13: rollback remove(book) & throw RuntimeException"]
    N12 -->|T| N14["14: Exit"]
```

### Cyclomatic Complexity

- Binary decision predicates:
  1. `book == null` (N2)
  2. `copiesAvailable < 0` (N5)
  3. `for (Book existingBook : library.getBooks())` (N8)
  4. `existingBook.getIsbn().equals(isbn)` (N9)
  5. `saveLibrary()` succeeds vs throws (N12)
- **`V(G) = 5 + 1 = 6`**

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB-12 | 1 → 2 → 3 | `book = null` | `ValidationException("Book cannot be null.")` |
| WB-13 | 1 → 2 → 4 (throw) | blank title / blank author / blank ISBN | `ValidationException` |
| WB-14 | 1 → 2 → 4 → 5 → 6 | valid fields, `copiesAvailable = -1` | `ValidationException("Copies available cannot be negative.")` |
| WB-15 | 1 → 2 → 4 → 5 → 7 → 8 → 11 → 12 → 14 | valid book on empty library | Book trimmed, added & saved |
| WB-16 | 1 → 2 → 4 → 5 → 7 → 8 → 9 → 8 → 11 → 12 → 14 | second book with distinct ISBN | Both books stored |
| WB-17 | 1 → 2 → 4 → 5 → 7 → 8 → 9 → 10 | book with duplicate ISBN | `DuplicateException("Book with this ISBN already exists.")` |
| WB-18 | 1 → 2 → 4 → 5 → 7 → 8 → 11 → 12 → 13 | repository `save()` throws `IOException` | `RuntimeException("Failed to save library")`, book rolled back |

---

## 3. `LibraryService.addStudent(Student)`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry addStudent(student)"] --> N2{"2: student == null?"}
    N2 -->|T| N3["3: throw ValidationException"]
    N2 -->|F| N4["4: validate & trim studentId, studentName; set trimmed fields"]
    N4 --> N5{"5: more existingStudents?"}
    N5 -->|T| N6{"6: existingStudent.id == studentId?"}
    N6 -->|T| N7["7: throw DuplicateException"]
    N6 -->|F| N5
    N5 -->|F| N8["8: library.students.add(student)"]
    N8 --> N9{"9: saveLibrary() succeeds?"}
    N9 -->|F| N10["10: rollback remove(student) & throw RuntimeException"]
    N9 -->|T| N11["11: Exit"]
```

### Cyclomatic Complexity

- Binary decision predicates:
  1. `student == null` (N2)
  2. `for (Student existingStudent : library.getStudents())` (N5)
  3. `existingStudent.getStudentId().equals(studentId)` (N6)
  4. `saveLibrary()` succeeds vs throws (N9)
- **`V(G) = 4 + 1 = 5`**

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB-19 | 1 → 2 → 3 | `student = null` | `ValidationException("Student cannot be null.")` |
| WB-20 | 1 → 2 → 4 (throw) | blank `studentId` or blank `studentName` | `ValidationException` |
| WB-21 | 1 → 2 → 4 → 5 → 8 → 9 → 11 | valid student on empty library | Student trimmed, added & saved |
| WB-22 | 1 → 2 → 4 → 5 → 6 → 5 → 8 → 9 → 11 | second student with distinct ID | Both students stored |
| WB-23 | 1 → 2 → 4 → 5 → 6 → 7 | student with duplicate ID | `DuplicateException("Student with this ID already exists.")` |
| WB-24 | 1 → 2 → 4 → 5 → 8 → 9 → 10 | repository `save()` throws `IOException` | `RuntimeException("Failed to save library")`, student rolled back |

---

## 4. `LibraryService.issueBook(String, String)` & `issueBook(Book, Student)`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry issueBook(isbn, studentId)"] --> N2["2: requireNonBlank & findBookOrThrow & findStudentOrThrow"]
    N2 --> N3{"3: book.copiesAvailable <= 0?"}
    N3 -->|T| N4["4: throw ValidationException (no copies)"]
    N3 -->|F| N5{"5: alreadyIssued (isbn & studentId match)?"}
    N5 -->|T| N6["6: throw DuplicateException"]
    N5 -->|F| N7{"7: activeCount >= maxBooksPerStudent?"}
    N7 -->|T| N8["8: throw ValidationException (max limit)"]
    N7 -->|F| N9["9: decrement copies, create IssueRecord, add to activeRecords"]
    N9 --> N10{"10: saveLibrary() succeeds?"}
    N10 -->|F| N11["11: rollback record & copies, throw RuntimeException"]
    N10 -->|T| N12["12: return issueRecord"]
```

### Cyclomatic Complexity

- Binary decision predicates in `issueBook(String, String)`:
  1. `book.getCopiesAvailable() <= 0` (N3)
  2. `r.getIsbn().equals(cleanIsbn)` (inside `anyMatch`, N5a)
  3. `r.getStudentId().equals(cleanStudentId)` (inside `anyMatch`, N5b)
  4. `if (alreadyIssued)` (N5)
  5. `activeCount >= maxBooksPerStudent` (N7)
  6. `saveLibrary()` succeeds vs throws (N10)
- **`V(G) = 6 + 1 = 7`** (plus 2 null checks in 2-arg `issueBook(Book, Student)`).

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB-25 | 2-arg overload null guard | `issueBook((Book) null, student)` or `issueBook(book, null)` | `ValidationException("Book and student must not be null.")` |
| WB-26 | 1 → 2 (throw) | missing book ISBN or missing student ID | `NotFoundException` |
| WB-27 | 1 → 2 → 3 → 4 | book with `copiesAvailable == 0` | `ValidationException("No copies available for this book.")` |
| WB-28 | 1 → 2 → 3 → 5 → 6 | same book already issued to same student | `DuplicateException("This book is already issued to this student.")` |
| WB-29 | 1 → 2 → 3 → 5(F) → 7 → 8 | student already holds `maxBooksPerStudent` active books | `ValidationException("Student has reached the maximum limit...")` |
| WB-30 | 1 → 2 → 3 → 5(F) → 7(F) → 9 → 10 → 12 | valid book & student (including same book already issued to a different student) | Copies decremented, `IssueRecord` returned with `dueDate = issueDate + loanPeriodDays` |
| WB-31 | 1 → 2 → 3 → 5(F) → 7(F) → 9 → 10 → 11 | repository `save()` throws `IOException` | `RuntimeException("Failed to save library")`; copies & active records rolled back |

---

## 5. `LibraryRepository.load()`

### Control Flow Graph

```mermaid
flowchart TD
    N1["1: Entry load()"] --> N2{"2: !Files.exists(targetPath)?"}
    N2 -->|T| N3["3: return new Library()"]
    N2 -->|F| N4["4: root = objectMapper.readTree(file)"]
    N4 --> N5{"5: root == null?"}
    N5 -->|T| N7["7: throw IOException (not an object)"]
    N5 -->|F| N6{"6: !root.isObject()?"}
    N6 -->|T| N7
    N6 -->|F| N8["8: migrateLegacyIssueRecords(root) & treeToValue(root, Library)"]
    N8 --> N9["9: return loaded Library"]
    N4 -. "IOException (malformed JSON)" .-> N10["10: catch IOException -> log warn"]
    N7 --> N10
    N10 --> N11{"11: Files.move(target, .bak) succeeds?"}
    N11 -->|T| N12["12: return new Library()"]
    N11 -->|F| N13["13: catch moveEx -> log warn"]
    N13 --> N12
```

### Cyclomatic Complexity

- Binary decision predicates in `load()`:
  1. `!Files.exists(targetPath)` (N2)
  2. `root == null` (N5)
  3. `!root.isObject()` (N6)
  4. `try / catch (IOException ex)` (N4/N7 → N10)
  5. `try / catch (IOException moveEx)` (N11 → N13)
- **`V(G) = 5 + 1 = 6`**

### Independent Basis Paths

| Path ID | Node Sequence | Input Trigger | Expected Result |
|---|---|---|---|
| WB-32 | 1 → 2 → 3 | JSON file does not exist | Returns fresh empty `Library` |
| WB-33 | 1 → 2 → 4 → 5 → 6 → 8 → 9 | valid modern JSON object | Returns populated `Library` |
| WB-34 | 1 → 2 → 4 → 5 → 7 → 10 → 11 → 12 | empty (0-byte) JSON file (`root == null`) | File backed up to `.bak`, returns empty `Library` |
| WB-35 | 1 → 2 → 4 → 5 → 6 → 7 → 10 → 11 → 12 | non-object JSON (e.g. `[1, 2, 3]`) | File backed up to `.bak`, returns empty `Library` |
| WB-36 | 1 → 2 → 4 → 10 → 11 → 12 | malformed JSON syntax (`{ broken`) | File backed up to `.bak`, returns empty `Library` |
| WB-37 | 1 → 2 → 4 → 10 → 11 → 13 → 12 | malformed JSON + `.bak` path is a non-empty directory | Move fails gracefully (logged), still returns empty `Library` |
| WB-38 | 1 → 2 → 4 → 5 → 6 → 8 (legacy) → 9 | legacy JSON with nested `book`/`student` objects & non-object array entries | Migrates `isbn`/`studentId` cleanly and ignores non-object entries |

---

## JaCoCo Coverage Summary

Measured without modifying `pom.xml` using:
```bash
mvn org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent test org.jacoco:jacoco-maven-plugin:0.8.12:report
```
Report inspected at `LibraryDesk-main/target/site/jacoco/` (Date: 2026-12-05, 92/92 tests passing).

### Class-Level Coverage

| Class | Line Coverage | Branch Coverage |
|---|---:|---:|
| `com.librarydesk.LibraryService` | **95.49%** (233 / 244) | **90.28%** (65 / 72) |
| `com.librarydesk.LibraryRepository` | **90.16%** (55 / 61) | **66.67%** (28 / 42) |

### Target Method Coverage

| Method | Line Coverage | Branch Coverage | Reachable Branch Coverage |
|---|---:|---:|---:|
| `LibraryService.returnBook(Book, Student, LocalDate)` | 100.00% (3 / 3) | 100.00% (4 / 4) | 100% |
| `LibraryService.returnBookWithDetails(String, String, LocalDate)` | 100.00% (21 / 21) | 100.00% (8 / 8) | 100% |
| `LibraryService.addBook(Book)` | 100.00% (16 / 16) | 100.00% (8 / 8) | 100% |
| `LibraryService.addStudent(Student)` | 100.00% (12 / 12) | 100.00% (6 / 6) | 100% |
| `LibraryService.issueBook(String, String)` (+ `alreadyIssued` lambda) | 100.00% (22 / 22) | 100.00% (10 / 10) | 100% |
| `LibraryService.issueBook(Book, Student)` | 100.00% (4 / 4) | 100.00% (4 / 4) | 100% |
| `LibraryRepository.load()` | 100.00% (16 / 16) | 83.33% (5 / 6) | 100% (5 / 5) |

### Unreachable Branches

- **`LibraryRepository.java:66` (`if (root == null || !root.isObject())` — `root == null` true branch):** Unreachable with Jackson 2.18 (`Spring Boot 3.4.5`). `ObjectMapper.readTree(File)` returns `MissingNode.getInstance()` for an empty 0-byte file and `NullNode.getInstance()` for literal `null` JSON, never a Java `null` reference; both cases are caught by `!root.isObject()`.

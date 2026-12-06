# Member A — Bug Reports

| ID | Title | Severity | Found by test ID | Steps | Expected | Actual | Status |
|---|---|---|---|---|---|---|---|
| A-BUG-01 | `NullPointerException` when `returnDate` is `null` in `LibraryService.returnBook` / `returnBookWithDetails` | Major | `WB-03` | 1. Add a book (`ISBN-001`) and student (`S001`).<br>2. Issue the book to the student.<br>3. Call `service.returnBook(book, student, null)`. | Throws `ValidationException("Return date cannot be null.")` consistent with other input validation guards. | Throws unguarded `java.lang.NullPointerException: temporal` inside `ChronoUnit.DAYS.between(record.getDueDate(), returnDate)` at `LibraryService.java:378`. (See `docs/member-a/evidence/A-BUG-01-failure.txt`.) | New -> Open -> Assign -> Test -> Verified -> Closed |

## Design Observations

| ID | Title | Severity | Observed by test ID | Details |
|---|---|---|---|---|
| O-A-01 | Persistence responsibility split in `LibraryService` (CRUD/issue/return auto-save vs unpersisted setters) | Minor (Observation) | `MK-08` | Unlike earlier versions where `LibraryController` triggered persistence, `LibraryService` now owns persistence for `addBook`, `addStudent`, `issueBook`, `returnBookWithDetails`, and `updateSettings` via `saveOrRollback()`. However, the individual setter methods (`setLateFeePerDay`, `setLoanPeriodDays`, `setMaxBooksPerStudent`) mutate in-memory state *without* calling `repository.save()`, creating an inconsistent persistence boundary within `LibraryService`. |
| O-A-02 | REST HTTP status codes for unknown entities (`404 Not Found`) and duplicates (`409 Conflict`) | Minor (Observation) | `IT-03`, `IT-04`, `IT-07` | Verified via `GlobalExceptionHandler`: unknown ISBN / student on `POST /api/issue` already returns proper `404 Not Found` (`NotFoundException`) rather than `400 Bad Request`, duplicate ISBN/student returns `409 Conflict` (`DuplicateException`), and `POST` endpoints return structured JSON bodies (`201 Created` / `200 OK`) rather than plain text. |

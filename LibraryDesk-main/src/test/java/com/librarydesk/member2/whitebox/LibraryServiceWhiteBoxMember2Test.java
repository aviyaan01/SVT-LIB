package com.librarydesk.member2.whitebox;

import com.librarydesk.Library;
import com.librarydesk.LibraryRepository;
import com.librarydesk.LibraryService;
import com.librarydesk.exception.NotFoundException;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LibraryServiceWhiteBoxMember2Test {

    @TempDir
    Path tempDir;

    private Path libraryFile;
    private LibraryService service;

    @BeforeEach
    void setUp() {
        libraryFile = tempDir.resolve("wb2-library.json");
        service = new LibraryService(libraryFile.toString());
    }

    private LibraryService serviceWithFailingSaveAfter(int allowedSaves) {
        LibraryRepository flakyRepo = new LibraryRepository(libraryFile.toString()) {
            private int saves = 0;

            @Override
            public void save(Library library) throws IOException {
                if (saves >= allowedSaves) {
                    throw new IOException("Simulated disk failure");
                }
                saves++;
                super.save(library);
            }
        };
        return new LibraryService(flakyRepo);
    }

    // ==================== 1. updateBook (V(G) = 8) ====================

    @Test
    @DisplayName("WB2-01 updateBook: blank or null ISBN -> ValidationException")
    void wb2_01_updateBookBlankOrNullIsbn() {
        Book payload = new Book("Refactoring", "Martin Fowler", "ISBN-001", 3);

        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.updateBook(null, payload));
        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.updateBook("   ", payload));

        assertAll(
                () -> assertEquals("Book ISBN cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Book ISBN cannot be empty.", blankEx.getMessage())
        );
    }

    @Test
    @DisplayName("WB2-02 updateBook: null updatedBook -> ValidationException")
    void wb2_02_updateBookNullUpdatedBook() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", null));

        assertEquals("Book cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB2-03 updateBook: blank or null title -> ValidationException")
    void wb2_03_updateBookBlankTitle() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("   ", "Robert Martin", "ISBN-001", 2)));
        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book(null, "Robert Martin", "ISBN-001", 2)));

        assertAll(
                () -> assertEquals("Book title cannot be empty.", blankEx.getMessage()),
                () -> assertEquals("Book title cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Clean Code", service.getAllBooks().get(0).getTitle())
        );
    }

    @Test
    @DisplayName("WB2-04 updateBook: blank or null author -> ValidationException")
    void wb2_04_updateBookBlankAuthor() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("Clean Architecture", "  ", "ISBN-001", 2)));
        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("Clean Architecture", null, "ISBN-001", 2)));

        assertAll(
                () -> assertEquals("Book author cannot be empty.", blankEx.getMessage()),
                () -> assertEquals("Book author cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Robert Martin", service.getAllBooks().get(0).getAuthor())
        );
    }

    @Test
    @DisplayName("WB2-05 updateBook: negative copiesAvailable -> ValidationException")
    void wb2_05_updateBookNegativeCopies() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("Clean Code", "Robert Martin", "ISBN-001", -1)));

        assertAll(
                () -> assertEquals("Copies available cannot be negative.", ex.getMessage()),
                () -> assertEquals(2, service.getAllBooks().get(0).getCopiesAvailable())
        );
    }

    @Test
    @DisplayName("WB2-06 updateBook: book not found -> NotFoundException")
    void wb2_06_updateBookNotFound() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.updateBook("ISBN-999", new Book("Other", "Author", "ISBN-999", 1)));

        assertEquals("Book not found", ex.getMessage());
    }

    @Test
    @DisplayName("WB2-07 updateBook: valid update trims fields, keeps ISBN unchanged, returns stored instance")
    void wb2_07_updateBookSuccess() {
        Book original = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        service.addBook(original);

        Book payload = new Book("  Clean Architecture  ", "  Uncle Bob  ", "IGNORED-ISBN", 5);
        Book updated = service.updateBook(" ISBN-001 ", payload);

        Book stored = service.getAllBooks().get(0);
        assertAll(
                () -> assertSame(stored, updated),
                () -> assertSame(original, updated),
                () -> assertEquals("ISBN-001", updated.getIsbn()),
                () -> assertEquals("Clean Architecture", updated.getTitle()),
                () -> assertEquals("Uncle Bob", updated.getAuthor()),
                () -> assertEquals(5, updated.getCopiesAvailable())
        );
    }

    @Test
    @DisplayName("WB2-08 updateBook: save failure rolls back title, author, and copies")
    void wb2_08_updateBookSaveFailureRollsBack() {
        LibraryService flaky = serviceWithFailingSaveAfter(1);
        flaky.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.updateBook("ISBN-001", new Book("New Title", "New Author", "ISBN-001", 9)));

        Book stored = flaky.getAllBooks().get(0);
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals("Clean Code", stored.getTitle()),
                () -> assertEquals("Robert Martin", stored.getAuthor()),
                () -> assertEquals(2, stored.getCopiesAvailable())
        );
    }

    // ==================== 2. deleteBook (V(G) = 5) ====================

    @Test
    @DisplayName("WB2-09 deleteBook: blank or null ISBN -> ValidationException")
    void wb2_09_deleteBookBlankOrNullIsbn() {
        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.deleteBook(null));
        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.deleteBook("   "));

        assertAll(
                () -> assertEquals("Book ISBN cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Book ISBN cannot be empty.", blankEx.getMessage())
        );
    }

    @Test
    @DisplayName("WB2-10 deleteBook: book not found -> NotFoundException")
    void wb2_10_deleteBookNotFound() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.deleteBook("ISBN-404"));

        assertAll(
                () -> assertEquals("Book not found", ex.getMessage()),
                () -> assertEquals(1, service.getAllBooks().size())
        );
    }

    @Test
    @DisplayName("WB2-11 deleteBook: active issue blocks deletion -> ValidationException")
    void wb2_11_deleteBookWithActiveIssueBlocked() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        service.issueBook("ISBN-001", "S001");

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.deleteBook("ISBN-001"));

        assertAll(
                () -> assertEquals("Cannot delete book while copies are currently issued.", ex.getMessage()),
                () -> assertEquals(1, service.getAllBooks().size()),
                () -> assertEquals("ISBN-001", service.getAllBooks().get(0).getIsbn())
        );
    }

    @Test
    @DisplayName("WB2-12 deleteBook: removes book in middle of list while another book is issued")
    void wb2_12_deleteBookMiddleOfListSuccess() {
        service.addBook(new Book("Book One", "Author A", "ISBN-001", 2));
        service.addBook(new Book("Book Two", "Author B", "ISBN-002", 1));
        service.addBook(new Book("Book Three", "Author C", "ISBN-003", 3));
        service.addStudent(new Student("S001", "Alice"));
        // Active issue on ISBN-001 exercises non-matching predicate branch when deleting ISBN-002.
        service.issueBook("ISBN-001", "S001");

        service.deleteBook(" ISBN-002 ");

        List<Book> remaining = service.getAllBooks();
        assertAll(
                () -> assertEquals(2, remaining.size()),
                () -> assertEquals("ISBN-001", remaining.get(0).getIsbn()),
                () -> assertEquals("ISBN-003", remaining.get(1).getIsbn())
        );
    }

    @Test
    @DisplayName("WB2-13 deleteBook: save failure restores book at exact same index")
    void wb2_13_deleteBookSaveFailureRestoresAtSameIndex() {
        LibraryService flaky = serviceWithFailingSaveAfter(3);
        flaky.addBook(new Book("Book One", "Author A", "ISBN-001", 2));
        flaky.addBook(new Book("Book Two", "Author B", "ISBN-002", 1));
        flaky.addBook(new Book("Book Three", "Author C", "ISBN-003", 3));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.deleteBook("ISBN-002"));

        List<Book> books = flaky.getAllBooks();
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(3, books.size()),
                () -> assertEquals("ISBN-001", books.get(0).getIsbn()),
                () -> assertEquals("ISBN-002", books.get(1).getIsbn()),
                () -> assertEquals("ISBN-003", books.get(2).getIsbn())
        );
    }

    // ==================== 3. updateStudent (V(G) = 6) ====================

    @Test
    @DisplayName("WB2-14 updateStudent: blank or null studentId -> ValidationException")
    void wb2_14_updateStudentBlankOrNullId() {
        Student payload = new Student("S001", "Alice");

        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.updateStudent(null, payload));
        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.updateStudent("   ", payload));

        assertAll(
                () -> assertEquals("Student ID cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Student ID cannot be empty.", blankEx.getMessage())
        );
    }

    @Test
    @DisplayName("WB2-15 updateStudent: null updatedStudent -> ValidationException")
    void wb2_15_updateStudentNullStudent() {
        service.addStudent(new Student("S001", "Alice"));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.updateStudent("S001", null));

        assertEquals("Student cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB2-16 updateStudent: blank or null studentName -> ValidationException")
    void wb2_16_updateStudentBlankName() {
        service.addStudent(new Student("S001", "Alice"));

        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.updateStudent("S001", new Student("S001", "   ")));
        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.updateStudent("S001", new Student("S001", null)));

        assertAll(
                () -> assertEquals("Student name cannot be empty.", blankEx.getMessage()),
                () -> assertEquals("Student name cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Alice", service.getAllStudents().get(0).getStudentName())
        );
    }

    @Test
    @DisplayName("WB2-17 updateStudent: student not found -> NotFoundException")
    void wb2_17_updateStudentNotFound() {
        service.addStudent(new Student("S001", "Alice"));

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.updateStudent("S999", new Student("S999", "Bob")));

        assertEquals("Student not found", ex.getMessage());
    }

    @Test
    @DisplayName("WB2-18 updateStudent: valid update trims name, keeps ID unchanged, returns stored instance")
    void wb2_18_updateStudentSuccess() {
        Student original = new Student("S001", "Alice");
        service.addStudent(original);

        Student updated = service.updateStudent(" S001 ", new Student("IGNORED-ID", "  Alice Rahman  "));

        Student stored = service.getAllStudents().get(0);
        assertAll(
                () -> assertSame(stored, updated),
                () -> assertSame(original, updated),
                () -> assertEquals("S001", updated.getStudentId()),
                () -> assertEquals("Alice Rahman", updated.getStudentName())
        );
    }

    @Test
    @DisplayName("WB2-19 updateStudent: save failure rolls back studentName to old value")
    void wb2_19_updateStudentSaveFailureRollsBack() {
        LibraryService flaky = serviceWithFailingSaveAfter(1);
        flaky.addStudent(new Student("S001", "Alice"));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.updateStudent("S001", new Student("S001", "Alice Renamed")));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals("Alice", flaky.getAllStudents().get(0).getStudentName())
        );
    }

    // ==================== 4. deleteStudent (V(G) = 5) ====================

    @Test
    @DisplayName("WB2-20 deleteStudent: blank or null studentId -> ValidationException")
    void wb2_20_deleteStudentBlankOrNullId() {
        ValidationException nullEx = assertThrows(ValidationException.class,
                () -> service.deleteStudent(null));
        ValidationException blankEx = assertThrows(ValidationException.class,
                () -> service.deleteStudent("   "));

        assertAll(
                () -> assertEquals("Student ID cannot be empty.", nullEx.getMessage()),
                () -> assertEquals("Student ID cannot be empty.", blankEx.getMessage())
        );
    }

    @Test
    @DisplayName("WB2-21 deleteStudent: student not found -> NotFoundException")
    void wb2_21_deleteStudentNotFound() {
        service.addStudent(new Student("S001", "Alice"));

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.deleteStudent("S404"));

        assertAll(
                () -> assertEquals("Student not found", ex.getMessage()),
                () -> assertEquals(1, service.getAllStudents().size())
        );
    }

    @Test
    @DisplayName("WB2-22 deleteStudent: active issue blocks deletion -> ValidationException")
    void wb2_22_deleteStudentWithActiveIssueBlocked() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        service.issueBook("ISBN-001", "S001");

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.deleteStudent("S001"));

        assertAll(
                () -> assertEquals("Cannot delete student with active book issues.", ex.getMessage()),
                () -> assertEquals(1, service.getAllStudents().size()),
                () -> assertEquals("S001", service.getAllStudents().get(0).getStudentId())
        );
    }

    @Test
    @DisplayName("WB2-23 deleteStudent: removes student in middle of list while another student holds a book")
    void wb2_23_deleteStudentMiddleOfListSuccess() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        service.addStudent(new Student("S002", "Bob"));
        service.addStudent(new Student("S003", "Charlie"));
        // Active issue on S001 exercises non-matching predicate branch when deleting S002.
        service.issueBook("ISBN-001", "S001");

        service.deleteStudent(" S002 ");

        List<Student> remaining = service.getAllStudents();
        assertAll(
                () -> assertEquals(2, remaining.size()),
                () -> assertEquals("S001", remaining.get(0).getStudentId()),
                () -> assertEquals("S003", remaining.get(1).getStudentId())
        );
    }

    @Test
    @DisplayName("WB2-24 deleteStudent: save failure restores student at exact same index")
    void wb2_24_deleteStudentSaveFailureRestoresAtSameIndex() {
        LibraryService flaky = serviceWithFailingSaveAfter(3);
        flaky.addStudent(new Student("S001", "Alice"));
        flaky.addStudent(new Student("S002", "Bob"));
        flaky.addStudent(new Student("S003", "Charlie"));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.deleteStudent("S002"));

        List<Student> students = flaky.getAllStudents();
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(3, students.size()),
                () -> assertEquals("S001", students.get(0).getStudentId()),
                () -> assertEquals("S002", students.get(1).getStudentId()),
                () -> assertEquals("S003", students.get(2).getStudentId())
        );
    }

    // ==================== 5. getOverdueIssues(LocalDate) (V(G) = 5) ====================

    @Test
    @DisplayName("WB2-25 getOverdueIssues(LocalDate): null asOfDate -> ValidationException")
    void wb2_25_getOverdueIssuesNullDate() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.getOverdueIssues(null));

        assertEquals("As-of date cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB2-26 getOverdueIssues(LocalDate): 0 active records (loop 0 iterations) -> empty list")
    void wb2_26_getOverdueIssuesNoRecords() {
        List<IssueRecord> overdue = service.getOverdueIssues(LocalDate.of(2026, 6, 1));

        assertTrue(overdue.isEmpty());
    }

    @Test
    @DisplayName("WB2-27 getOverdueIssues(LocalDate): 1 record where dueDate == asOf (boundary, NOT overdue)")
    void wb2_27_getOverdueIssuesBoundaryOnDueDateNotOverdue() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        IssueRecord record = service.issueBook("ISBN-001", "S001");
        LocalDate dueDate = record.getDueDate();

        assertAll(
                () -> assertTrue(service.getOverdueIssues(dueDate).isEmpty()),
                () -> assertTrue(service.getOverdueIssues(dueDate.minusDays(1)).isEmpty())
        );
    }

    @Test
    @DisplayName("WB2-28 getOverdueIssues(LocalDate): 1 record where asOf is 1 day after dueDate (overdue)")
    void wb2_28_getOverdueIssuesOneDayAfterDueDate() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        IssueRecord record = service.issueBook("ISBN-001", "S001");
        LocalDate asOf = record.getDueDate().plusDays(1);

        List<IssueRecord> overdue = service.getOverdueIssues(asOf);

        assertAll(
                () -> assertEquals(1, overdue.size()),
                () -> assertSame(record, overdue.get(0))
        );
    }

    @Test
    @DisplayName("WB2-29 getOverdueIssues(LocalDate): 2+ mixed records (overdue, due today, future, null dueDate)")
    void wb2_29_getOverdueIssuesMixedRecordsLoopTwoPlus() throws IOException {
        Library seed = new Library();
        seed.getBooks().add(new Book("Book 1", "Author 1", "ISBN-001", 1));
        seed.getBooks().add(new Book("Book 2", "Author 2", "ISBN-002", 1));
        seed.getBooks().add(new Book("Book 3", "Author 3", "ISBN-003", 1));
        seed.getBooks().add(new Book("Book 4", "Author 4", "ISBN-004", 1));
        seed.getStudents().add(new Student("S001", "Alice"));

        LocalDate asOf = LocalDate.of(2026, 6, 15);
        seed.getIssueRecords().add(new IssueRecord("ISBN-001", "S001", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 15)));
        seed.getIssueRecords().add(new IssueRecord("ISBN-002", "S001", LocalDate.of(2026, 6, 1), asOf));
        seed.getIssueRecords().add(new IssueRecord("ISBN-003", "S001", LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 24)));
        seed.getIssueRecords().add(new IssueRecord("ISBN-004", "S001", LocalDate.of(2026, 6, 1), null));

        LibraryRepository repo = new LibraryRepository(libraryFile.toString());
        repo.save(seed);
        service.loadLibrary();

        List<IssueRecord> overdue = service.getOverdueIssues(asOf);

        assertAll(
                () -> assertEquals(1, overdue.size()),
                () -> assertEquals("ISBN-001", overdue.get(0).getIsbn()),
                () -> assertEquals("S001", overdue.get(0).getStudentId())
        );
    }

    // ==================== 6. getStats (V(G) = 1) ====================

    @Test
    @DisplayName("WB2-30 getStats: empty library returns all zeros")
    void wb2_30_getStatsEmptyLibrary() {
        Map<String, Object> stats = service.getStats();

        assertAll(
                () -> assertEquals(0, stats.get("totalBooks")),
                () -> assertEquals(0, stats.get("totalCopies")),
                () -> assertEquals(0, stats.get("totalStudents")),
                () -> assertEquals(0, stats.get("activeIssues")),
                () -> assertEquals(0, stats.get("overdueCount"))
        );
    }

    @Test
    @DisplayName("WB2-31 getStats: populated library (2 books, 3 copies, 1 student, 1 active issue, 0 overdue)")
    void wb2_31_getStatsPopulatedLibrary() {
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2));
        service.addBook(new Book("Refactoring", "Martin Fowler", "ISBN-002", 2));
        service.addStudent(new Student("S001", "Alice"));
        service.issueBook("ISBN-001", "S001"); // ISBN-001 drops to 1 copy -> 1 + 2 = 3 copies

        Map<String, Object> stats = service.getStats();

        assertAll(
                () -> assertEquals(2, stats.get("totalBooks")),
                () -> assertEquals(3, stats.get("totalCopies")),
                () -> assertEquals(1, stats.get("totalStudents")),
                () -> assertEquals(1, stats.get("activeIssues")),
                () -> assertEquals(0, stats.get("overdueCount"))
        );
    }

    @Test
    @DisplayName("WB2-32 getStats: overdueCount counts active issue with dueDate far in the past")
    void wb2_32_getStatsOverdueCountWithPastDueDate() throws IOException {
        Library seed = new Library();
        seed.getBooks().add(new Book("Legacy Code", "Michael Feathers", "ISBN-001", 1));
        seed.getBooks().add(new Book("Future Spec", "Jane Doe", "ISBN-002", 2));
        seed.getStudents().add(new Student("S001", "Alice"));
        seed.getIssueRecords().add(new IssueRecord("ISBN-001", "S001",
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 15)));
        seed.getIssueRecords().add(new IssueRecord("ISBN-002", "S001",
                LocalDate.of(2026, 1, 1), LocalDate.of(2099, 12, 31)));

        LibraryRepository repo = new LibraryRepository(libraryFile.toString());
        repo.save(seed);
        service.loadLibrary();

        Map<String, Object> stats = service.getStats();

        assertAll(
                () -> assertEquals(2, stats.get("totalBooks")),
                () -> assertEquals(3, stats.get("totalCopies")),
                () -> assertEquals(1, stats.get("totalStudents")),
                () -> assertEquals(2, stats.get("activeIssues")),
                () -> assertEquals(1, stats.get("overdueCount"))
        );
    }
}

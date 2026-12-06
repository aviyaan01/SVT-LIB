package com.librarydesk.whitebox;

import com.librarydesk.Library;
import com.librarydesk.LibraryRepository;
import com.librarydesk.LibraryService;
import com.librarydesk.exception.DuplicateException;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LibraryServiceWhiteBoxTest {

    @TempDir
    Path tempDir;

    private Path libraryFile;
    private LibraryService service;

    @BeforeEach
    void setUp() {
        libraryFile = tempDir.resolve("wb-library.json");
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

    // ==================== returnBook (3-arg) & returnBookWithDetails ====================

    @Test
    @DisplayName("WB-01 returnBook: null book -> ValidationException")
    void wb01_returnBookNullBook() {
        Student student = new Student("S001", "Alice");
        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.returnBook(null, student, LocalDate.now()));
        assertEquals("Book and student must not be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-02 returnBook: null student -> ValidationException")
    void wb02_returnBookNullStudent() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.returnBook(book, null, LocalDate.now()));
        assertEquals("Book and student must not be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-03 returnBook: null returnDate -> ValidationException")
    void wb03_returnBookNullReturnDate() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(book);
        service.addStudent(student);
        service.issueBook(book, student);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.returnBook(book, student, null));
        assertEquals("Return date cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-04 returnBook: unregistered book or student -> NotFoundException")
    void wb04_returnBookMissingBookOrStudent() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(book);

        NotFoundException missingStudent = assertThrows(NotFoundException.class,
                () -> service.returnBook(book, student, LocalDate.now()));
        NotFoundException missingBook = assertThrows(NotFoundException.class,
                () -> service.returnBook(new Book("Other", "Auth", "ISBN-999", 1), student, LocalDate.now()));

        assertAll(
                () -> assertEquals("Student not found", missingStudent.getMessage()),
                () -> assertEquals("Book not found", missingBook.getMessage())
        );
    }

    @Test
    @DisplayName("WB-05 returnBook: no matching active record -> NotFoundException")
    void wb05_returnBookNoMatchingRecord() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(book);
        service.addStudent(student);

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.returnBook(book, student, LocalDate.now()));
        assertEquals("No active issue record found for this book and student.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-06 returnBook: returned on time (on dueDate) -> fee 0.0")
    void wb06_returnBookOnTime() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(book);
        service.addStudent(student);
        IssueRecord issued = service.issueBook("ISBN-001", "S001");

        double fee = assertDoesNotThrow(() -> service.returnBook(book, student, issued.getDueDate()));

        assertAll(
                () -> assertEquals(0.0, fee, 0.001),
                () -> assertEquals(2, book.getCopiesAvailable()),
                () -> assertTrue(service.getAllIssueRecords().isEmpty()),
                () -> assertEquals(1, service.getHistory().size()),
                () -> assertEquals(issued.getDueDate(), service.getHistory().get(0).getReturnedDate())
        );
    }

    @Test
    @DisplayName("WB-07 returnBook: 1 day late -> fee equals lateFeePerDay (5.0)")
    void wb07_returnBookOneDayLate() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(book);
        service.addStudent(student);
        IssueRecord issued = service.issueBook("ISBN-001", "S001");

        LocalDate oneDayLate = issued.getDueDate().plusDays(1);
        double fee = service.returnBook(book, student, oneDayLate);

        assertAll(
                () -> assertEquals(5.0, fee, 0.001),
                () -> assertEquals(2, book.getCopiesAvailable()),
                () -> assertEquals(oneDayLate, service.getHistory().get(0).getReturnedDate())
        );
    }

    @Test
    @DisplayName("WB-08 returnBook: many days late (10 days) and early return (-3 days)")
    void wb08_returnBookManyDaysLateAndEarly() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 3);
        Student s1 = new Student("S001", "Alice");
        Student s2 = new Student("S002", "Bob");
        service.addBook(book);
        service.addStudent(s1);
        service.addStudent(s2);

        IssueRecord r1 = service.issueBook("ISBN-001", "S001");
        IssueRecord r2 = service.issueBook("ISBN-001", "S002");

        double lateFee = service.returnBook(book, s1, r1.getDueDate().plusDays(10));
        double earlyFee = service.returnBook(book, s2, r2.getDueDate().minusDays(3));

        assertAll(
                () -> assertEquals(50.0, lateFee, 0.001),
                () -> assertEquals(0.0, earlyFee, 0.001),
                () -> assertEquals(3, book.getCopiesAvailable()),
                () -> assertEquals(2, service.getHistory().size())
        );
    }

    @Test
    @DisplayName("WB-09 returnBook: match on 2nd record (1st record has different ISBN)")
    void wb09_returnBookMatchesSecondRecordDifferentIsbn() {
        Book b1 = new Book("Book One", "Author A", "ISBN-001", 2);
        Book b2 = new Book("Book Two", "Author B", "ISBN-002", 2);
        Student student = new Student("S001", "Alice");
        service.addBook(b1);
        service.addBook(b2);
        service.addStudent(student);

        IssueRecord first = service.issueBook("ISBN-001", "S001");
        IssueRecord second = service.issueBook("ISBN-002", "S001");

        double fee = service.returnBook(b2, student, second.getDueDate());

        assertAll(
                () -> assertEquals(0.0, fee, 0.001),
                () -> assertEquals(1, service.getAllIssueRecords().size()),
                () -> assertSame(first, service.getAllIssueRecords().get(0)),
                () -> assertSame(second, service.getHistory().get(0))
        );
    }

    @Test
    @DisplayName("WB-10 returnBook: match on 2nd record (same ISBN, different student first)")
    void wb10_returnBookMatchesSecondRecordSameIsbnDifferentStudent() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 3);
        Student s1 = new Student("S001", "Alice");
        Student s2 = new Student("S002", "Bob");
        service.addBook(book);
        service.addStudent(s1);
        service.addStudent(s2);

        IssueRecord first = service.issueBook("ISBN-001", "S001");
        IssueRecord second = service.issueBook("ISBN-001", "S002");

        double fee = service.returnBook(book, s2, second.getDueDate().plusDays(2));

        assertAll(
                () -> assertEquals(10.0, fee, 0.001),
                () -> assertEquals(1, service.getAllIssueRecords().size()),
                () -> assertEquals("S001", service.getAllIssueRecords().get(0).getStudentId()),
                () -> assertSame(first, service.getAllIssueRecords().get(0)),
                () -> assertNotSame(first, service.getHistory().get(0))
        );
    }

    @Test
    @DisplayName("WB-11 returnBook: save failure rolls back state and throws RuntimeException")
    void wb11_returnBookSaveFailureRollsBack() {
        // Allow 3 saves: addBook, addStudent, issueBook; 4th save (returnBook) fails
        LibraryService flaky = serviceWithFailingSaveAfter(3);
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        flaky.addBook(book);
        flaky.addStudent(student);
        IssueRecord issued = flaky.issueBook("ISBN-001", "S001");

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.returnBook(book, student, issued.getDueDate().plusDays(1)));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(1, book.getCopiesAvailable()),
                () -> assertEquals(1, flaky.getAllIssueRecords().size()),
                () -> assertTrue(flaky.getHistory().isEmpty()),
                () -> assertNull(issued.getReturnedDate())
        );
    }

    // ==================== addBook ====================

    @Test
    @DisplayName("WB-12 addBook: null book -> ValidationException")
    void wb12_addBookNull() {
        ValidationException ex = assertThrows(ValidationException.class, () -> service.addBook(null));
        assertEquals("Book cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-13 addBook: blank title, author, or ISBN -> ValidationException")
    void wb13_addBookBlankFields() {
        assertAll(
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.addBook(new Book("   ", "Author", "ISBN-1", 1)));
                    assertEquals("Book title cannot be empty.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.addBook(new Book("Title", null, "ISBN-1", 1)));
                    assertEquals("Book author cannot be empty.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.addBook(new Book("Title", "Author", "", 1)));
                    assertEquals("Book ISBN cannot be empty.", ex.getMessage());
                }
        );
    }

    @Test
    @DisplayName("WB-14 addBook: negative copies -> ValidationException")
    void wb14_addBookNegativeCopies() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.addBook(new Book("Title", "Author", "ISBN-1", -1)));
        assertEquals("Copies available cannot be negative.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-15 addBook: valid book on empty list trims fields and persists")
    void wb15_addBookValidEmptyList() {
        Book book = new Book("  Effective Java  ", "  Joshua Bloch  ", "  ISBN-EJ  ", 0);
        assertDoesNotThrow(() -> service.addBook(book));

        List<Book> books = service.getAllBooks();
        assertAll(
                () -> assertEquals(1, books.size()),
                () -> assertSame(book, books.get(0)),
                () -> assertEquals("Effective Java", book.getTitle()),
                () -> assertEquals("Joshua Bloch", book.getAuthor()),
                () -> assertEquals("ISBN-EJ", book.getIsbn()),
                () -> assertTrue(Files.exists(libraryFile))
        );
    }

    @Test
    @DisplayName("WB-16 addBook: second book with distinct ISBN passes duplicate loop")
    void wb16_addBookDistinctIsbn() {
        service.addBook(new Book("Book 1", "Author 1", "ISBN-001", 1));
        service.addBook(new Book("Book 2", "Author 2", "ISBN-002", 2));
        assertEquals(2, service.getAllBooks().size());
    }

    @Test
    @DisplayName("WB-17 addBook: duplicate ISBN -> DuplicateException")
    void wb17_addBookDuplicateIsbn() {
        service.addBook(new Book("Book 1", "Author 1", "ISBN-001", 1));
        DuplicateException ex = assertThrows(DuplicateException.class,
                () -> service.addBook(new Book("Book 2", "Author 2", " ISBN-001 ", 3)));
        assertEquals("Book with this ISBN already exists.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-18 addBook: save failure rolls back book addition")
    void wb18_addBookSaveFailureRollsBack() {
        LibraryService flaky = serviceWithFailingSaveAfter(0);
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.addBook(new Book("Book 1", "Author 1", "ISBN-001", 1)));
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertTrue(flaky.getAllBooks().isEmpty())
        );
    }

    // ==================== addStudent ====================

    @Test
    @DisplayName("WB-19 addStudent: null student -> ValidationException")
    void wb19_addStudentNull() {
        ValidationException ex = assertThrows(ValidationException.class, () -> service.addStudent(null));
        assertEquals("Student cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-20 addStudent: blank studentId or studentName -> ValidationException")
    void wb20_addStudentBlankFields() {
        assertAll(
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.addStudent(new Student("  ", "Alice")));
                    assertEquals("Student ID cannot be empty.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.addStudent(new Student("S001", null)));
                    assertEquals("Student name cannot be empty.", ex.getMessage());
                }
        );
    }

    @Test
    @DisplayName("WB-21 addStudent: valid student on empty list trims fields and persists")
    void wb21_addStudentValidEmptyList() {
        Student student = new Student("  S001  ", "  Alice Smith  ");
        assertDoesNotThrow(() -> service.addStudent(student));

        List<Student> students = service.getAllStudents();
        assertAll(
                () -> assertEquals(1, students.size()),
                () -> assertSame(student, students.get(0)),
                () -> assertEquals("S001", student.getStudentId()),
                () -> assertEquals("Alice Smith", student.getStudentName())
        );
    }

    @Test
    @DisplayName("WB-22 addStudent: second student with distinct ID passes duplicate loop")
    void wb22_addStudentDistinctId() {
        service.addStudent(new Student("S001", "Alice"));
        service.addStudent(new Student("S002", "Bob"));
        assertEquals(2, service.getAllStudents().size());
    }

    @Test
    @DisplayName("WB-23 addStudent: duplicate studentId -> DuplicateException")
    void wb23_addStudentDuplicateId() {
        service.addStudent(new Student("S001", "Alice"));
        DuplicateException ex = assertThrows(DuplicateException.class,
                () -> service.addStudent(new Student(" S001 ", "Alicia")));
        assertEquals("Student with this ID already exists.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-24 addStudent: save failure rolls back student addition")
    void wb24_addStudentSaveFailureRollsBack() {
        LibraryService flaky = serviceWithFailingSaveAfter(0);
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.addStudent(new Student("S001", "Alice")));
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertTrue(flaky.getAllStudents().isEmpty())
        );
    }

    // ==================== issueBook ====================

    @Test
    @DisplayName("WB-25 issueBook(Book, Student): null book or null student -> ValidationException")
    void wb25_issueBookNullBookOrStudent() {
        Book book = new Book("Book", "Author", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");

        assertAll(
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.issueBook((Book) null, student));
                    assertEquals("Book and student must not be null.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.issueBook(book, null));
                    assertEquals("Book and student must not be null.", ex.getMessage());
                }
        );
    }

    @Test
    @DisplayName("WB-26 issueBook: missing book or missing student -> NotFoundException")
    void wb26_issueBookMissingBookOrStudent() {
        service.addBook(new Book("Book", "Author", "ISBN-001", 2));
        NotFoundException missingBook = assertThrows(NotFoundException.class,
                () -> service.issueBook("MISSING", "S001"));
        NotFoundException missingStudent = assertThrows(NotFoundException.class,
                () -> service.issueBook("ISBN-001", "MISSING"));
        assertAll(
                () -> assertEquals("Book not found", missingBook.getMessage()),
                () -> assertEquals("Student not found", missingStudent.getMessage())
        );
    }

    @Test
    @DisplayName("WB-27 issueBook: zero copies available -> ValidationException")
    void wb27_issueBookZeroCopies() {
        service.addBook(new Book("Book", "Author", "ISBN-001", 0));
        service.addStudent(new Student("S001", "Alice"));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.issueBook("ISBN-001", "S001"));
        assertEquals("No copies available for this book.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-28 issueBook: already issued to same student -> DuplicateException")
    void wb28_issueBookAlreadyIssued() {
        service.addBook(new Book("Book", "Author", "ISBN-001", 2));
        service.addStudent(new Student("S001", "Alice"));
        service.issueBook("ISBN-001", "S001");

        DuplicateException ex = assertThrows(DuplicateException.class,
                () -> service.issueBook("ISBN-001", "S001"));
        assertEquals("This book is already issued to this student.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-29 issueBook: student at maxBooksPerStudent limit -> ValidationException")
    void wb29_issueBookMaxLimitReached() {
        service.setMaxBooksPerStudent(2);
        service.addStudent(new Student("S001", "Alice"));
        service.addBook(new Book("B1", "A1", "ISBN-1", 2));
        service.addBook(new Book("B2", "A2", "ISBN-2", 2));
        service.addBook(new Book("B3", "A3", "ISBN-3", 2));

        service.issueBook("ISBN-1", "S001");
        service.issueBook("ISBN-2", "S001");

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.issueBook("ISBN-3", "S001"));
        assertEquals("Student has reached the maximum limit of 2 active books.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-30 issueBook: valid issue including same ISBN issued to a different student")
    void wb30_issueBookValidAndDifferentStudentSameIsbn() {
        Book book = new Book("Book", "Author", "ISBN-001", 2);
        Student s1 = new Student("S001", "Alice");
        Student s2 = new Student("S002", "Bob");
        service.addBook(book);
        service.addStudent(s1);
        service.addStudent(s2);

        IssueRecord r1 = service.issueBook("ISBN-001", "S001");
        IssueRecord r2 = service.issueBook("ISBN-001", "S002");

        assertAll(
                () -> assertNotSame(r1, r2),
                () -> assertEquals(0, book.getCopiesAvailable()),
                () -> assertEquals(r2.getIssueDate().plusDays(service.getLoanPeriodDays()), r2.getDueDate()),
                () -> assertEquals(2, service.getAllIssueRecords().size())
        );
    }

    @Test
    @DisplayName("WB-31 issueBook: save failure rolls back copies and active issue record")
    void wb31_issueBookSaveFailureRollsBack() {
        // Allow 2 saves: addBook, addStudent; 3rd save (issueBook) fails
        LibraryService flaky = serviceWithFailingSaveAfter(2);
        Book book = new Book("Book", "Author", "ISBN-001", 2);
        Student student = new Student("S001", "Alice");
        flaky.addBook(book);
        flaky.addStudent(student);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.issueBook("ISBN-001", "S001"));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(2, book.getCopiesAvailable()),
                () -> assertTrue(flaky.getAllIssueRecords().isEmpty())
        );
    }

    // ==================== LibraryRepository.load ====================

    @Test
    @DisplayName("WB-32 LibraryRepository.load: missing file -> returns empty Library")
    void wb32_repoLoadMissingFile() throws IOException {
        Path missing = tempDir.resolve("does-not-exist.json");
        LibraryRepository repo = new LibraryRepository(missing.toString());

        Library loaded = repo.load();
        assertAll(
                () -> assertNotNull(loaded),
                () -> assertTrue(loaded.getBooks().isEmpty()),
                () -> assertTrue(loaded.getStudents().isEmpty()),
                () -> assertFalse(Files.exists(missing))
        );
    }

    @Test
    @DisplayName("WB-33 LibraryRepository.load: valid modern JSON -> returns populated Library")
    void wb33_repoLoadValidModernJson() throws IOException {
        LibraryRepository repo = new LibraryRepository(libraryFile.toString());
        Library original = new Library();
        original.getBooks().add(new Book("Clean Code", "Robert Martin", "ISBN-001", 3));
        original.getStudents().add(new Student("S001", "Alice"));
        repo.save(original);

        Library loaded = repo.load();
        assertAll(
                () -> assertNotSame(original, loaded),
                () -> assertEquals(1, loaded.getBooks().size()),
                () -> assertEquals("ISBN-001", loaded.getBooks().get(0).getIsbn()),
                () -> assertEquals(1, loaded.getStudents().size())
        );
    }

    @Test
    @DisplayName("WB-34 LibraryRepository.load: empty 0-byte file (root == null) -> backs up to .bak")
    void wb34_repoLoadEmptyFile() throws IOException {
        Files.writeString(libraryFile, "");
        LibraryRepository repo = new LibraryRepository(libraryFile.toString());

        Library loaded = repo.load();
        assertAll(
                () -> assertTrue(loaded.getBooks().isEmpty()),
                () -> assertTrue(Files.exists(Path.of(libraryFile + ".bak")))
        );
    }

    @Test
    @DisplayName("WB-35 LibraryRepository.load: non-object JSON array -> backs up to .bak")
    void wb35_repoLoadNonObjectJson() throws IOException {
        Files.writeString(libraryFile, "[1, 2, 3]");
        LibraryRepository repo = new LibraryRepository(libraryFile.toString());

        Library loaded = repo.load();
        assertAll(
                () -> assertTrue(loaded.getBooks().isEmpty()),
                () -> assertTrue(Files.exists(Path.of(libraryFile + ".bak")))
        );
    }

    @Test
    @DisplayName("WB-36 LibraryRepository.load: malformed JSON syntax -> backs up to .bak")
    void wb36_repoLoadMalformedJson() throws IOException {
        Files.writeString(libraryFile, "{ broken json");
        LibraryRepository repo = new LibraryRepository(libraryFile.toString());

        Library loaded = repo.load();
        assertAll(
                () -> assertTrue(loaded.getBooks().isEmpty()),
                () -> assertTrue(Files.exists(Path.of(libraryFile + ".bak")))
        );
    }

    @Test
    @DisplayName("WB-37 LibraryRepository.load: backup move fails (non-empty .bak dir) -> returns empty Library")
    void wb37_repoLoadBackupMoveFails() throws IOException {
        Files.writeString(libraryFile, "{ broken json");
        Path bakDir = Path.of(libraryFile + ".bak");
        Files.createDirectory(bakDir);
        Files.writeString(bakDir.resolve("blocker.txt"), "keep dir non-empty");

        LibraryRepository repo = new LibraryRepository(libraryFile.toString());
        Library loaded = assertDoesNotThrow(repo::load);

        assertAll(
                () -> assertNotNull(loaded),
                () -> assertTrue(loaded.getBooks().isEmpty()),
                () -> assertTrue(Files.isDirectory(bakDir))
        );
    }

    @Test
    @DisplayName("WB-38 LibraryRepository.load: legacy JSON with nested book/student & mixed entries migrates cleanly")
    void wb38_repoLoadLegacyMigration() throws IOException {
        String legacyJson = """
                {
                  "books": [{ "title": "Java", "author": "Gosling", "isbn": "ISBN-1", "copiesAvailable": 2 }],
                  "students": [{ "studentId": "S1", "studentName": "Alice" }],
                  "issueRecords": [
                    {
                      "book": { "isbn": "ISBN-1" },
                      "student": { "studentId": "S1" },
                      "issueDate": "2026-01-01",
                      "dueDate": "2026-01-15"
                    },
                    {
                      "isbn": "ISBN-ALREADY",
                      "studentId": "S-ALREADY",
                      "book": { "isbn": null },
                      "student": { "studentId": null },
                      "issueDate": "2026-01-02",
                      "dueDate": "2026-01-16"
                    }
                  ],
                  "lateFeePerDay": 5.0,
                  "loanPeriodDays": 14
                }
                """;
        Files.writeString(libraryFile, legacyJson);
        LibraryRepository repo = new LibraryRepository(libraryFile.toString());

        Library loaded = repo.load();
        assertAll(
                () -> assertEquals(2, loaded.getIssueRecords().size()),
                () -> assertEquals("ISBN-1", loaded.getIssueRecords().get(0).getIsbn()),
                () -> assertEquals("S1", loaded.getIssueRecords().get(0).getStudentId()),
                () -> assertEquals("ISBN-ALREADY", loaded.getIssueRecords().get(1).getIsbn()),
                () -> assertEquals("S-ALREADY", loaded.getIssueRecords().get(1).getStudentId())
        );
    }

    // ==================== Coverage-Gap Tests (Review Follow-Up) ====================

    @Test
    @DisplayName("WB-39 getOverdueIssues: null asOfDate -> ValidationException")
    void wb39_getOverdueIssuesNullDate() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.getOverdueIssues(null));
        assertEquals("As-of date cannot be null.", ex.getMessage());
    }

    @Test
    @DisplayName("WB-40 updateSettings: rejects invalid fee/loan/maxBooks and rolls back on save failure")
    void wb40_updateSettingsValidationAndRollback() {
        assertAll(
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.updateSettings(-1.0, 14, 3));
                    assertEquals("Late fee per day cannot be negative.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.updateSettings(5.0, 0, 3));
                    assertEquals("Loan period days must be at least 1.", ex.getMessage());
                },
                () -> {
                    ValidationException ex = assertThrows(ValidationException.class,
                            () -> service.updateSettings(5.0, 14, 0));
                    assertEquals("Max books per student must be at least 1.", ex.getMessage());
                }
        );

        LibraryService flaky = serviceWithFailingSaveAfter(0);
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> flaky.updateSettings(9.0, 21, 5));
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(5.0, flaky.getLateFeePerDay(), 0.001),
                () -> assertEquals(14, flaky.getLoanPeriodDays()),
                () -> assertEquals(3, flaky.getMaxBooksPerStudent())
        );
    }

    @Test
    @DisplayName("WB-41 issueBook after return: same student can re-borrow returned book")
    void wb41_reissueBookAfterReturn() {
        Book book = new Book("Clean Code", "Robert Martin", "ISBN-001", 1);
        Student student = new Student("S001", "Alice");
        service.addBook(book);
        service.addStudent(student);

        IssueRecord first = service.issueBook("ISBN-001", "S001");
        service.returnBook(book, student, first.getDueDate());
        IssueRecord second = assertDoesNotThrow(() -> service.issueBook("ISBN-001", "S001"));

        assertAll(
                () -> assertNotSame(first, second),
                () -> assertEquals(0, book.getCopiesAvailable()),
                () -> assertEquals(1, service.getAllIssueRecords().size()),
                () -> assertEquals(1, service.getHistory().size())
        );
    }
}

package com.librarydesk;

import com.librarydesk.exception.DuplicateException;
import com.librarydesk.exception.NotFoundException;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class LibraryTest {

    @TempDir
    Path tempDir;

    private Path libraryFile;
    private LibraryService service;

    @BeforeEach
    void setUp() {
        libraryFile = tempDir.resolve("test-library.json");
        service = new LibraryService(libraryFile.toString());
    }

    @Test
    void shouldAddBookAndTrimInputs() {
        Book book = new Book("  Java Programming  ", "  James Gosling  ", "  ISBN001  ", 5);
        service.addBook(book);

        assertEquals(1, service.getAllBooks().size());
        Book saved = service.getAllBooks().get(0);
        assertEquals("Java Programming", saved.getTitle());
        assertEquals("James Gosling", saved.getAuthor());
        assertEquals("ISBN001", saved.getIsbn());
    }

    @Test
    void shouldAddStudentAndTrimInputs() {
        Student student = new Student("  S001  ", "  Anusha  ");
        service.addStudent(student);

        assertEquals(1, service.getAllStudents().size());
        assertEquals("S001", service.getAllStudents().get(0).getStudentId());
        assertEquals("Anusha", service.getAllStudents().get(0).getStudentName());
    }

    @Test
    void shouldIssueBook() {
        Book book = new Book("Java Programming", "James Gosling", "ISBN001", 5);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        service.issueBook(book, student);

        assertEquals(4, book.getCopiesAvailable());
        assertEquals(1, service.getAllIssueRecords().size());
        IssueRecord record = service.getAllIssueRecords().get(0);
        assertEquals("ISBN001", record.getIsbn());
        assertEquals("S001", record.getStudentId());
        assertNull(record.getReturnedDate());
    }

    @Test
    void shouldNotIssueBookWhenNoCopiesAvailable() {
        Book book = new Book("Java Programming", "James Gosling", "ISBN001", 0);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        assertThrows(ValidationException.class, () -> service.issueBook(book, student));
    }

    @Test
    void shouldNotIssueSameBookToSameStudentTwice() {
        Book book = new Book("Java Programming", "James Gosling", "ISBN001", 5);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        service.issueBook(book, student);
        assertThrows(DuplicateException.class, () -> service.issueBook(book, student));
    }

    @Test
    void shouldEnforceMaxActiveBooksPerStudent() {
        Student student = new Student("S001", "Anusha");
        service.addStudent(student);
        service.setMaxBooksPerStudent(3);

        for (int i = 1; i <= 4; i++) {
            service.addBook(new Book("Book " + i, "Author " + i, "ISBN00" + i, 2));
        }

        service.issueBook("ISBN001", "S001");
        service.issueBook("ISBN002", "S001");
        service.issueBook("ISBN003", "S001");

        assertThrows(ValidationException.class, () -> service.issueBook("ISBN004", "S001"));
    }

    @Test
    void shouldReturnBookAndMoveRecordToHistory() {
        Book book = new Book("Java Programming", "James Gosling", "ISBN001", 5);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        service.issueBook(book, student);
        double lateFee = service.returnBook(book, student);

        assertEquals(5, book.getCopiesAvailable());
        assertEquals(0, service.getAllIssueRecords().size());
        assertEquals(1, service.getHistory().size());
        assertNotNull(service.getHistory().get(0).getReturnedDate());
        assertEquals(0.0, lateFee);
    }

    @Test
    void shouldCalculateLateFeeWithDefaultAndCustomRate() {
        assertEquals(5.0, service.getLateFeePerDay());

        Book book = new Book("Java Programming", "James Gosling", "ISBN001", 5);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);
        service.setLoanPeriodDays(14);

        service.issueBook(book, student);
        LocalDate dueDate = service.getAllIssueRecords().get(0).getDueDate();
        LocalDate returnDate = dueDate.plusDays(3);

        double defaultFee = service.returnBook(book, student, returnDate);
        assertEquals(15.0, defaultFee, 0.001);

        service.setLateFeePerDay(10.0);
        service.issueBook(book, student);
        LocalDate secondDueDate = service.getAllIssueRecords().get(0).getDueDate();
        double customFee = service.returnBook(book, student, secondDueDate.plusDays(3));
        assertEquals(30.0, customFee, 0.001);
    }

    @Test
    void shouldNotAllowDuplicateISBN() {
        service.addBook(new Book("Java Programming", "James Gosling", "ISBN001", 5));
        assertThrows(DuplicateException.class,
                () -> service.addBook(new Book("Advanced Java", "James Gosling", "ISBN001", 3)));
    }

    @Test
    void shouldNotAllowDuplicateStudentId() {
        service.addStudent(new Student("S010", "Anusha"));
        assertThrows(DuplicateException.class,
                () -> service.addStudent(new Student("S010", "Ravi")));
    }

    @Test
    void shouldRejectBlankBookAndStudentFieldsAndNegativeCopies() {
        assertThrows(ValidationException.class, () -> service.addBook(new Book("", "Author", "ISBN1", 1)));
        assertThrows(ValidationException.class, () -> service.addBook(new Book("Title", "  ", "ISBN1", 1)));
        assertThrows(ValidationException.class, () -> service.addBook(new Book("Title", "Author", null, 1)));
        assertThrows(ValidationException.class, () -> service.addBook(new Book("Title", "Author", "ISBN1", -1)));
        assertThrows(ValidationException.class, () -> service.addStudent(new Student("", "Anusha")));
        assertThrows(ValidationException.class, () -> service.addStudent(new Student("S006", "   ")));
    }

    @Test
    void shouldUpdateAndDeleteBookAndBlockDeleteWhenIssued() {
        Book book = new Book("Java", "Gosling", "ISBN001", 2);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        Book updated = service.updateBook("ISBN001", new Book("Java 21", "James Gosling", "ISBN001", 4));
        assertEquals("Java 21", updated.getTitle());
        assertEquals(4, updated.getCopiesAvailable());

        service.issueBook("ISBN001", "S001");
        assertThrows(ValidationException.class, () -> service.deleteBook("ISBN001"));

        service.returnBook(book, student);
        service.deleteBook("ISBN001");
        assertEquals(0, service.getAllBooks().size());
    }

    @Test
    void shouldUpdateAndDeleteStudentAndBlockDeleteWhenHasActiveIssues() {
        Book book = new Book("Java", "Gosling", "ISBN001", 2);
        Student student = new Student("S001", "Anusha");
        service.addBook(book);
        service.addStudent(student);

        Student updated = service.updateStudent("S001", new Student("S001", "Anusha K"));
        assertEquals("Anusha K", updated.getStudentName());

        service.issueBook("ISBN001", "S001");
        assertThrows(ValidationException.class, () -> service.deleteStudent("S001"));

        service.returnBook(book, student);
        service.deleteStudent("S001");
        assertEquals(0, service.getAllStudents().size());
    }

    @Test
    void shouldReturnOverdueIssuesAndStats() {
        Book b1 = new Book("Book 1", "Author 1", "ISBN001", 3);
        Book b2 = new Book("Book 2", "Author 2", "ISBN002", 2);
        Student s1 = new Student("S001", "Anusha");
        service.addBook(b1);
        service.addBook(b2);
        service.addStudent(s1);

        service.issueBook("ISBN001", "S001");
        LocalDate dueDate = service.getAllIssueRecords().get(0).getDueDate();
        assertEquals(0, service.getOverdueIssues(dueDate).size());
        assertEquals(1, service.getOverdueIssues(dueDate.plusDays(1)).size());

        Map<String, Object> stats = service.getStats();
        assertEquals(2, stats.get("totalBooks"));
        assertEquals(4, stats.get("totalCopies"));
        assertEquals(1, stats.get("totalStudents"));
        assertEquals(1, stats.get("activeIssues"));
        assertEquals(0, stats.get("overdueCount"));
    }

    @Test
    void shouldSaveAndLoadLibrary() throws Exception {
        LibraryRepository repository = new LibraryRepository(libraryFile.toString());
        Library library = new Library();
        library.getBooks().add(new Book("Java Programming", "James Gosling", "ISBN001", 5));
        library.getStudents().add(new Student("S001", "Anusha"));

        repository.save(library);
        assertTrue(Files.exists(libraryFile));

        Library loadedLibrary = repository.load();
        assertEquals(1, loadedLibrary.getBooks().size());
        assertEquals(1, loadedLibrary.getStudents().size());
        assertEquals("Java Programming", loadedLibrary.getBooks().get(0).getTitle());
        assertEquals("S001", loadedLibrary.getStudents().get(0).getStudentId());
    }

    @Test
    void shouldPersistIssueAndReturn() throws Exception {
        Book book = new Book("Java Programming", "James Gosling", "ISBN002", 5);
        Student student = new Student("S002", "Test Student");
        service.addBook(book);
        service.addStudent(student);
        service.issueBook(book, student);

        LibraryService loadedService = new LibraryService(libraryFile.toString());
        loadedService.loadLibrary();

        assertEquals(1, loadedService.getAllIssueRecords().size());
        assertEquals(4, loadedService.getAllBooks().get(0).getCopiesAvailable());
        assertEquals("ISBN002", loadedService.getAllIssueRecords().get(0).getIsbn());
        assertEquals("S002", loadedService.getAllIssueRecords().get(0).getStudentId());

        loadedService.returnBook(loadedService.getAllBooks().get(0), loadedService.getAllStudents().get(0));

        LibraryService finalService = new LibraryService(libraryFile.toString());
        finalService.loadLibrary();

        assertEquals(0, finalService.getAllIssueRecords().size());
        assertEquals(1, finalService.getHistory().size());
        assertEquals(5, finalService.getAllBooks().get(0).getCopiesAvailable());
    }

    @Test
    void shouldMigrateLegacyIssueRecordsOnLoad() throws Exception {
        String legacyJson = """
                {
                  "books": [
                    { "title": "Java", "author": "Gosling", "isbn": "ISBN001", "copiesAvailable": 4 }
                  ],
                  "students": [
                    { "studentId": "S001", "studentName": "Anusha" }
                  ],
                  "issueRecords": [
                    {
                      "book": { "title": "Java", "author": "Gosling", "isbn": "ISBN001", "copiesAvailable": 4 },
                      "student": { "studentId": "S001", "studentName": "Anusha" },
                      "issueDate": "2026-01-01",
                      "dueDate": "2026-01-15"
                    }
                  ],
                  "lateFeePerDay": 5.0,
                  "loanPeriodDays": 14
                }
                """;
        Files.writeString(libraryFile, legacyJson);

        LibraryService loaded = new LibraryService(libraryFile.toString());
        loaded.loadLibrary();

        assertEquals(1, loaded.getAllIssueRecords().size());
        IssueRecord record = loaded.getAllIssueRecords().get(0);
        assertEquals("ISBN001", record.getIsbn());
        assertEquals("S001", record.getStudentId());
        assertEquals(LocalDate.of(2026, 1, 1), record.getIssueDate());
        assertEquals(LocalDate.of(2026, 1, 15), record.getDueDate());
    }

    @Test
    void shouldBackupCorruptLibraryFileAndStartEmpty() throws Exception {
        Files.writeString(libraryFile, "{ this is not valid json !!!");

        LibraryRepository repository = new LibraryRepository(libraryFile.toString());
        Library loaded = repository.load();

        assertTrue(loaded.getBooks().isEmpty());
        assertTrue(loaded.getStudents().isEmpty());
        assertTrue(Files.exists(Path.of(libraryFile.toString() + ".bak")));
    }

    @Test
    void shouldRollbackInMemoryStateWhenSaveFails() {
        LibraryRepository failingRepo = new LibraryRepository(libraryFile.toString()) {
            @Override
            public void save(Library library) throws IOException {
                throw new IOException("Disk full");
            }
        };

        LibraryService failingService = new LibraryService(failingRepo);
        Book book = new Book("Java", "Gosling", "ISBN001", 2);

        assertThrows(RuntimeException.class, () -> failingService.addBook(book));
        assertTrue(failingService.getAllBooks().isEmpty());
    }

    @Test
    void shouldThrowNotFoundForMissingBookOrStudent() {
        assertThrows(NotFoundException.class, () -> service.deleteBook("MISSING"));
        assertThrows(NotFoundException.class, () -> service.deleteStudent("MISSING"));
        assertThrows(NotFoundException.class, () -> service.issueBook("MISSING", "S001"));
    }
}

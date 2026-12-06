package com.librarydesk.parameterized;

import com.librarydesk.LibraryService;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Parameterized tests for {@link LibraryService} book operations covering
 * {@code @ValueSource}, {@code @NullSource}, {@code @NullAndEmptySource},
 * {@code @CsvSource}, {@code @CsvFileSource}, and same-class/external {@code @MethodSource}.
 */
@Tag("parameterized")
@DisplayName("Stage 2: Book Parameterized Tests")
class BookParameterizedTest {

    @TempDir
    Path tempDir;

    private LibraryService service;

    @BeforeEach
    void setUp() {
        service = new LibraryService(tempDir.resolve("book-param-library.json").toString());
    }

    @ParameterizedTest(name = "{index}: copies={0} throws ValidationException")
    @ValueSource(ints = {-5, -1})
    @DisplayName("addBook rejects negative copiesAvailable via @ValueSource(ints)")
    void addBook_negativeCopies_throwsValidationException(int invalidCopies) {
        // VIVA: @ValueSource supplies primitive ints one by one into the same parameterized test method.
        Book book = new Book("Clean Code", "Robert C. Martin", "978-0132350884", invalidCopies);

        ValidationException ex = assertThrows(ValidationException.class, () -> service.addBook(book));
        assertEquals("Copies available cannot be negative.", ex.getMessage());
    }

    @ParameterizedTest(name = "{index}: blank=\"{0}\" throws ValidationException")
    @ValueSource(strings = {"", " ", "\t"})
    @DisplayName("addBook rejects blank title, author, and ISBN via @ValueSource(strings)")
    void addBook_blankRequiredFields_throwsValidationException(String blankValue) {
        Book blankTitle = new Book(blankValue, "Robert C. Martin", "978-0132350884", 2);
        Book blankAuthor = new Book("Clean Code", blankValue, "978-0132350884", 2);
        Book blankIsbn = new Book("Clean Code", "Robert C. Martin", blankValue, 2);

        ValidationException titleEx = assertThrows(ValidationException.class, () -> service.addBook(blankTitle));
        ValidationException authorEx = assertThrows(ValidationException.class, () -> service.addBook(blankAuthor));
        ValidationException isbnEx = assertThrows(ValidationException.class, () -> service.addBook(blankIsbn));

        assertEquals("Book title cannot be empty.", titleEx.getMessage());
        assertEquals("Book author cannot be empty.", authorEx.getMessage());
        assertEquals("Book ISBN cannot be empty.", isbnEx.getMessage());
    }

    @ParameterizedTest(name = "{index}: null Book throws ValidationException")
    @NullSource
    @DisplayName("addBook rejects null Book via @NullSource")
    void addBook_nullBook_throwsValidationException(Book nullBook) {
        ValidationException ex = assertThrows(ValidationException.class, () -> service.addBook(nullBook));
        assertEquals("Book cannot be null.", ex.getMessage());
    }

    @ParameterizedTest(name = "{index}: isbn={0} throws ValidationException")
    @NullAndEmptySource
    @DisplayName("issueBook rejects null and empty ISBN via @NullAndEmptySource")
    void issueBook_nullOrEmptyIsbn_throwsValidationException(String invalidIsbn) {
        // VIVA: @NullAndEmptySource combines @NullSource + @EmptySource to pass null and "" to one test method.
        ValidationException ex = assertThrows(ValidationException.class, () -> service.issueBook(invalidIsbn, "S001"));
        assertEquals("Book ISBN cannot be empty.", ex.getMessage());
    }

    @ParameterizedTest(name = "{index}: daysAfterDue={0}, rate={1} -> fee={2}")
    @CsvSource({
            "-3, 5.0, 0.0",
            "0, 5.0, 0.0",
            "1, 5.0, 5.0",
            "3, 5.0, 15.0",
            "7, 1.25, 8.75",
            "10, 2.5, 25.0",
            "30, 0.0, 0.0"
    })
    @DisplayName("returnBook computes late fees across early, on-time, and overdue cases via @CsvSource")
    void returnBook_lateFeeTable_matchesExpectedFee(
            int daysAfterDue,
            double ratePerDay,
            double expectedFee
    ) {
        // VIVA: @CsvSource tests multiple tabular combinations; returnDate is derived from record.getDueDate() for determinism.
        Book book = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 2);
        Student student = new Student("S001", "Alice Smith");
        service.addBook(book);
        service.addStudent(student);
        service.updateSettings(ratePerDay, 14, 3);

        IssueRecord record = service.issueBook(book.getIsbn(), student.getStudentId());
        LocalDate returnDate = record.getDueDate().plusDays(daysAfterDue);

        double actualFee = service.returnBook(book, student, returnDate);

        assertEquals(expectedFee, actualFee, 0.001);
    }

    @ParameterizedTest(name = "{index}: CSV title={0}, isbn={2}, copies={3}")
    @CsvFileSource(resources = "/member1-books.csv", numLinesToSkip = 1)
    @DisplayName("addBook accepts and trims all valid books loaded from member1-books.csv via @CsvFileSource")
    void addBook_validCsvRows_addsAndTrimsBooks(
            String title,
            String author,
            String isbn,
            int copiesAvailable
    ) {
        Book book = new Book(title, author, isbn, copiesAvailable);
        service.addBook(book);

        assertEquals(1, service.getAllBooks().size());
        Book saved = service.getAllBooks().get(0);
        assertEquals(title.trim(), saved.getTitle());
        assertEquals(author.trim(), saved.getAuthor());
        assertEquals(isbn.trim(), saved.getIsbn());
        assertEquals(copiesAvailable, saved.getCopiesAvailable());
    }

    @ParameterizedTest(name = "{index}: {0} -> shouldSucceed={2}")
    @MethodSource("sameClassBookCases")
    @DisplayName("addBook matches expected outcome using same-class @MethodSource")
    void addBook_sameClassMethodSource_matchesExpectedOutcome(
            String caseDescription,
            Book book,
            boolean shouldSucceed
    ) {
        assertAddBookOutcome(book, shouldSucceed);
    }

    static Stream<Arguments> sameClassBookCases() {
        return Stream.of(
                Arguments.of(
                        "valid book Clean Code",
                        new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3),
                        true
                ),
                Arguments.of(
                        "valid book boundary with zero copies",
                        new Book("Effective Java", "Joshua Bloch", "978-0134685991", 0),
                        true
                ),
                Arguments.of(
                        "invalid book with blank ISBN",
                        new Book("Refactoring", "Martin Fowler", "   ", 2),
                        false
                ),
                Arguments.of(
                        "invalid book with negative copies",
                        new Book("Refactoring", "Martin Fowler", "978-0134757599", -1),
                        false
                )
        );
    }

    @ParameterizedTest(name = "{index}: {0} -> shouldSucceed={2}")
    @MethodSource("com.librarydesk.parameterized.BookTestData#externalBookCases")
    @DisplayName("addBook matches expected outcome using external @MethodSource")
    void addBook_externalMethodSource_matchesExpectedOutcome(
            String caseDescription,
            Book book,
            boolean shouldSucceed
    ) {
        assertAddBookOutcome(book, shouldSucceed);
    }

    private void assertAddBookOutcome(Book book, boolean shouldSucceed) {
        if (shouldSucceed) {
            String expectedIsbn = book.getIsbn().trim();
            service.addBook(book);
            assertEquals(1, service.getAllBooks().size());
            assertEquals(expectedIsbn, service.getAllBooks().get(0).getIsbn());
        } else {
            assertThrows(ValidationException.class, () -> service.addBook(book));
            assertEquals(0, service.getAllBooks().size());
        }
    }
}

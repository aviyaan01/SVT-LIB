package com.librarydesk.assertions;

import com.librarydesk.LibraryService;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertLinesMatch;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Demonstrates JUnit 5 grouped, identity, collection, line-matching, and timeout
 * assertions on LibraryDesk domain models and {@link LibraryService}.
 */
@Tag("assertions")
@DisplayName("Stage 1: Domain Model & Collection Assertions")
class ModelAssertionsTest {

    @TempDir
    Path tempDir;

    @Nested
    @DisplayName("Book, Student, and IssueRecord field assertions")
    class ModelFieldAssertionsTests {

        @Test
        @DisplayName("assertAll verifies every field of a newly constructed Book at once")
        void bookConstructor_allFieldsSet_matchesEveryFieldInGroupedAssertion() {
            // VIVA: assertAll executes every lambda and reports all field failures together instead of stopping at the first failure.
            Book book = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 5);

            assertAll("Clean Code book fields",
                    () -> assertEquals("Clean Code", book.getTitle()),
                    () -> assertEquals("Robert C. Martin", book.getAuthor()),
                    () -> assertEquals("978-0132350884", book.getIsbn()),
                    () -> assertEquals(5, book.getCopiesAvailable()),
                    () -> assertNotNull(book.toString()));
        }

        @Test
        @DisplayName("Student and IssueRecord fields verify null returnedDate before return and LocalDate values after return")
        void studentAndIssueRecord_issuedAndReturned_matchFieldsNullAndDates() {
            LibraryService service = new LibraryService(tempDir.resolve("model-fields.json").toString());
            Book book = new Book("Effective Java", "Joshua Bloch", "978-0134685991", 2);
            Student student = new Student("S001", "Alice Smith");
            service.addBook(book);
            service.addStudent(student);

            IssueRecord activeRecord = service.issueBook(book.getIsbn(), student.getStudentId());

            assertEquals("S001", student.getStudentId());
            assertEquals("Alice Smith", student.getStudentName());
            assertFalse(student.getStudentName().isBlank());
            assertTrue(book.getCopiesAvailable() > 0);

            assertEquals("978-0134685991", activeRecord.getIsbn());
            assertEquals("S001", activeRecord.getStudentId());
            assertNotNull(activeRecord.getIssueDate());
            // VIVA: Derive expected LocalDate from the IssueRecord rather than calling LocalDate.now() twice (avoids midnight rollover flakiness).
            assertEquals(activeRecord.getIssueDate().plusDays(14), activeRecord.getDueDate(),
                    () -> "Expected default 14-day loan period from issueDate " + activeRecord.getIssueDate());
            assertNull(activeRecord.getReturnedDate());

            LocalDate returnDate = activeRecord.getDueDate().plusDays(2);
            double lateFee = service.returnBook(book, student, returnDate);

            IssueRecord historyRecord = service.getHistory().get(0);
            assertEquals(10.0, lateFee, 0.001);
            assertEquals(returnDate, historyRecord.getReturnedDate());
        }

        @Test
        @DisplayName("assertNotSame and assertNotEquals distinguish separate Book objects while assertSame matches same reference")
        void bookIdentity_sameDataVsSameReference_distinguishesReferenceEquality() {
            Book firstCopy = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3);
            Book secondCopy = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3);
            Book sameReference = firstCopy;

            // VIVA: Book does not override equals(), so assertNotEquals passes for two separate instances with identical field values.
            assertNotSame(firstCopy, secondCopy);
            assertNotEquals(firstCopy, secondCopy);
            assertSame(firstCopy, sameReference);
            assertEquals(firstCopy, sameReference);
            assertEquals(firstCopy.getIsbn(), secondCopy.getIsbn());
        }
    }

    @Nested
    @DisplayName("Collection, line-matching, and performance assertions")
    class CollectionAndPerformanceTests {

        @Test
        @DisplayName("assertArrayEquals checks ISBN array and assertIterableEquals checks title list from service.getAllBooks()")
        void getAllBooks_isbnsAndTitles_matchExpectedArrayAndIterable() {
            LibraryService service = new LibraryService(tempDir.resolve("collection.json").toString());
            service.addBook(new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3));
            service.addBook(new Book("Effective Java", "Joshua Bloch", "978-0134685991", 4));
            service.addBook(new Book("Refactoring", "Martin Fowler", "978-0134757599", 2));

            List<Book> storedBooks = service.getAllBooks();

            String[] expectedIsbns = {"978-0132350884", "978-0134685991", "978-0134757599"};
            String[] actualIsbns = storedBooks.stream().map(Book::getIsbn).toArray(String[]::new);
            assertArrayEquals(expectedIsbns, actualIsbns);

            List<String> expectedTitles = List.of("Clean Code", "Effective Java", "Refactoring");
            List<String> actualTitles = storedBooks.stream().map(Book::getTitle).toList();
            assertIterableEquals(expectedTitles, actualTitles);
        }

        @Test
        @DisplayName("assertLinesMatch verifies stored book titles including a regex pattern line")
        void getAllBooks_titlesWithEditionPattern_matchesExactAndRegexLines() {
            LibraryService service = new LibraryService(tempDir.resolve("lines.json").toString());
            service.addBook(new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3));
            service.addBook(new Book("Effective Java", "Joshua Bloch", "978-0134685991", 4));
            service.addBook(new Book("Refactoring (2nd Edition)", "Martin Fowler", "978-0134757599", 2));

            List<String> expectedPatterns = List.of(
                    "Clean Code",
                    "Effective Java",
                    "Refactoring \\(\\d+nd Edition\\)");
            List<String> actualTitles = service.getAllBooks().stream().map(Book::getTitle).toList();

            // VIVA: assertLinesMatch supports exact line matches and regular-expression lines in expected order.
            assertLinesMatch(expectedPatterns, actualTitles);
        }

        @Test
        @DisplayName("assertTimeout confirms adding 50 books to LibraryService completes within 3 seconds")
        void addBook_fiftyBooks_completesWithinThreeSeconds() {
            // Warm up Jackson ObjectMapper and file-persistence path once before measuring the 50-book batch.
            LibraryService warmupService = new LibraryService(tempDir.resolve("warmup.json").toString());
            warmupService.addBook(new Book("Warmup Book", "Author", "ISBN-WARMUP", 1));

            LibraryService service = new LibraryService(tempDir.resolve("perf-50.json").toString());

            // VIVA: assertTimeout runs the executable on the calling thread and verifies total elapsed duration stays under 3 seconds.
            assertTimeout(Duration.ofSeconds(3), () -> {
                for (int i = 1; i <= 50; i++) {
                    service.addBook(new Book("Catalog Book " + i, "Author " + i, "ISBN-PERF-" + i, 2));
                }
            });

            assertEquals(50, service.getAllBooks().size());
        }
    }
}

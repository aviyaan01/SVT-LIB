package com.librarydesk.assertions;

import com.librarydesk.LibraryService;
import com.librarydesk.exception.DuplicateException;
import com.librarydesk.exception.NotFoundException;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Demonstrates exception, type, fail-guard, and non-throwing assertions on
 * {@link LibraryService} and the three custom domain exceptions.
 */
@Tag("assertions")
@DisplayName("Stage 1: Service Guard-Clause & Exception Assertions")
class ServiceAssertionsTest {

    @TempDir
    Path tempDir;

    private LibraryService service;

    @BeforeEach
    void setUp() {
        service = new LibraryService(tempDir.resolve("service-assertions.json").toString());
    }

    @Test
    @DisplayName("LibraryService throws ValidationException, DuplicateException, and NotFoundException with exact messages")
    void serviceOperations_invalidDuplicateAndMissingInputs_throwExpectedExceptionsWithExactMessages() {
        ValidationException nullBookEx = assertThrows(
                ValidationException.class,
                () -> service.addBook(null));
        assertEquals("Book cannot be null.", nullBookEx.getMessage());
        assertInstanceOf(RuntimeException.class, nullBookEx);

        ValidationException negativeCopiesEx = assertThrows(
                ValidationException.class,
                () -> service.addBook(new Book("Clean Code", "Robert C. Martin", "978-0132350884", -1)));
        assertEquals("Copies available cannot be negative.", negativeCopiesEx.getMessage());
        assertInstanceOf(RuntimeException.class, negativeCopiesEx);

        service.addBook(new Book("Clean Code", "Robert C. Martin", "978-0132350884", 2));
        DuplicateException duplicateBookEx = assertThrows(
                DuplicateException.class,
                () -> service.addBook(new Book("Clean Code Copy", "Robert C. Martin", "978-0132350884", 1)));
        assertEquals("Book with this ISBN already exists.", duplicateBookEx.getMessage());
        assertInstanceOf(RuntimeException.class, duplicateBookEx);

        NotFoundException missingBookEx = assertThrows(
                NotFoundException.class,
                () -> service.issueBook("MISSING-ISBN", "S001"));
        assertEquals("Book not found", missingBookEx.getMessage());
        assertInstanceOf(RuntimeException.class, missingBookEx);

        NotFoundException missingStudentEx = assertThrows(
                NotFoundException.class,
                () -> service.issueBook("978-0132350884", "MISSING-STU"));
        assertEquals("Student not found", missingStudentEx.getMessage());
        assertInstanceOf(RuntimeException.class, missingStudentEx);
    }

    @Test
    @DisplayName("issueBook with blank student ID throws ValidationException before reaching fail()")
    void issueBook_blankStudentId_triggersValidationExceptionBeforeFailGuard() {
        // VIVA: Classic try/fail/catch pattern fails explicitly if the guarded call returns normally without throwing.
        try {
            service.issueBook("978-0132350884", "   ");
            fail("This line must not be reached because blank student ID must throw ValidationException");
        } catch (ValidationException expected) {
            assertEquals("Student ID cannot be empty.", expected.getMessage());
        }
    }

    @Test
    @DisplayName("Valid Book and Student do not throw and all three custom exceptions preserve their messages")
    void customExceptionsAndValidModels_constructedAndAdded_preserveMessagesAndDoNotThrow() {
        assertDoesNotThrow(() -> {
            Book validBook = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3);
            Student validStudent = new Student("S001", "Alice Smith");
            service.addBook(validBook);
            service.addStudent(validStudent);
        });

        ValidationException validation = assertThrows(ValidationException.class, () -> {
            throw new ValidationException("Book ISBN cannot be empty.");
        });
        assertInstanceOf(ValidationException.class, validation);
        assertEquals("Book ISBN cannot be empty.", validation.getMessage());

        DuplicateException duplicate = assertThrows(DuplicateException.class, () -> {
            throw new DuplicateException("Student with this ID already exists.");
        });
        assertInstanceOf(DuplicateException.class, duplicate);
        assertEquals("Student with this ID already exists.", duplicate.getMessage());

        NotFoundException notFound = assertThrows(NotFoundException.class, () -> {
            throw new NotFoundException("Book not found");
        });
        assertInstanceOf(NotFoundException.class, notFound);
        assertEquals("Book not found", notFound.getMessage());
    }
}

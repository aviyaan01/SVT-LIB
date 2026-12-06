package com.librarydesk.member2.mockito;

import com.librarydesk.Library;
import com.librarydesk.LibraryRepository;
import com.librarydesk.LibraryService;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibraryServiceMockitoMember2Test {

    // Mock: test double whose interactions (load/save calls) we verify with verify(...).
    @Mock
    private LibraryRepository repository;

    private LibraryService service;

    @BeforeEach
    void setUp() {
        // Explicit constructor injection; stubs are configured per test to satisfy strict stubbing.
        service = new LibraryService(repository);
    }

    private Library sampleLibrary() {
        Library lib = new Library();
        lib.getBooks().add(new Book("Clean Code", "Robert Martin", "ISBN-001", 3));
        lib.getBooks().add(new Book("Refactoring", "Martin Fowler", "ISBN-002", 2));
        lib.getStudents().add(new Student("S001", "Alice"));
        lib.getStudents().add(new Student("S002", "Bob"));
        return lib;
    }

    private Library loadSample(Library sample) throws IOException {
        when(repository.load()).thenReturn(sample);
        service.loadLibrary();
        return sample;
    }

    @Test
    @DisplayName("MK2-01 updateBook success: calls save() once and captured Library holds new values")
    void mk2_01_updateBookSuccessSavesCapturedLibrary() throws IOException {
        loadSample(sampleLibrary());

        Book updated = service.updateBook("ISBN-001",
                new Book("Clean Architecture", "Uncle Bob", "IGNORED", 7));

        ArgumentCaptor<Library> captor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(captor.capture());

        Book persisted = captor.getValue().getBooks().get(0);
        assertAll(
                () -> assertSame(persisted, updated),
                () -> assertEquals("ISBN-001", persisted.getIsbn()),
                () -> assertEquals("Clean Architecture", persisted.getTitle()),
                () -> assertEquals("Uncle Bob", persisted.getAuthor()),
                () -> assertEquals(7, persisted.getCopiesAvailable())
        );

        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-02 updateBook validation failure (blank title, negative copies): never calls save()")
    void mk2_02_updateBookValidationFailureNeverSaves() throws IOException {
        loadSample(sampleLibrary());

        ValidationException blankTitle = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("   ", "Author", "ISBN-001", 2)));
        ValidationException negativeCopies = assertThrows(ValidationException.class,
                () -> service.updateBook("ISBN-001", new Book("Valid Title", "Author", "ISBN-001", -1)));

        assertAll(
                () -> assertEquals("Book title cannot be empty.", blankTitle.getMessage()),
                () -> assertEquals("Copies available cannot be negative.", negativeCopies.getMessage()),
                () -> assertEquals("Clean Code", service.getAllBooks().get(0).getTitle()),
                () -> assertEquals(3, service.getAllBooks().get(0).getCopiesAvailable())
        );

        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-03 updateBook save failure: doThrow IOException throws RuntimeException and restores old values")
    void mk2_03_updateBookSaveFailureRollsBack() throws IOException {
        loadSample(sampleLibrary());
        doThrow(new IOException("disk full")).when(repository).save(any());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.updateBook("ISBN-001", new Book("New Title", "New Author", "ISBN-001", 9)));

        Book book = service.getAllBooks().get(0);
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals("disk full", ex.getCause().getMessage()),
                () -> assertEquals("Clean Code", book.getTitle()),
                () -> assertEquals("Robert Martin", book.getAuthor()),
                () -> assertEquals(3, book.getCopiesAvailable())
        );

        verify(repository, times(1)).load();
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-04 deleteBook success: calls save() once and captured Library no longer contains the book")
    void mk2_04_deleteBookSuccessSavesWithoutDeletedBook() throws IOException {
        loadSample(sampleLibrary());

        service.deleteBook("ISBN-001");

        ArgumentCaptor<Library> captor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(captor.capture());

        List<Book> savedBooks = captor.getValue().getBooks();
        assertAll(
                () -> assertEquals(1, savedBooks.size()),
                () -> assertEquals("ISBN-002", savedBooks.get(0).getIsbn()),
                () -> assertTrue(savedBooks.stream().noneMatch(b -> "ISBN-001".equals(b.getIsbn())))
        );

        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-05 deleteBook blocked by active issue: throws ValidationException and never calls save()")
    void mk2_05_deleteBookBlockedByActiveIssueNeverSaves() throws IOException {
        Library sample = sampleLibrary();
        sample.getIssueRecords().add(new IssueRecord("ISBN-001", "S001",
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 15)));
        loadSample(sample);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.deleteBook("ISBN-001"));

        assertAll(
                () -> assertEquals("Cannot delete book while copies are currently issued.", ex.getMessage()),
                () -> assertEquals(2, service.getAllBooks().size())
        );

        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-06 deleteBook save failure: throws RuntimeException and restores book in getAllBooks()")
    void mk2_06_deleteBookSaveFailureRestoresBook() throws IOException {
        loadSample(sampleLibrary());
        doThrow(new IOException("disk full")).when(repository).save(any());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.deleteBook("ISBN-001"));

        List<Book> books = service.getAllBooks();
        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals(2, books.size()),
                () -> assertEquals("ISBN-001", books.get(0).getIsbn()),
                () -> assertEquals("ISBN-002", books.get(1).getIsbn())
        );

        verify(repository, times(1)).load();
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-07 updateStudent success: calls save() once with matching argThat Library state")
    void mk2_07_updateStudentSuccessVerifiesWithArgThat() throws IOException {
        loadSample(sampleLibrary());

        Student updated = service.updateStudent("S001", new Student("S001", "Alice Rahman"));

        assertEquals("Alice Rahman", updated.getStudentName());

        verify(repository, times(1)).load();
        verify(repository, times(1)).save(argThat(lib ->
                lib != null
                        && lib.getStudents().size() == 2
                        && "S001".equals(lib.getStudents().get(0).getStudentId())
                        && "Alice Rahman".equals(lib.getStudents().get(0).getStudentName())
        ));
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-08 updateStudent failure: invalid name never saves; save failure rolls back old name")
    void mk2_08_updateStudentFailureNeverSavesOrRollsBack() throws IOException {
        loadSample(sampleLibrary());

        ValidationException invalidEx = assertThrows(ValidationException.class,
                () -> service.updateStudent("S001", new Student("S001", "   ")));
        assertEquals("Student name cannot be empty.", invalidEx.getMessage());
        verify(repository, never()).save(any());

        doThrow(new IOException("disk full")).when(repository).save(any());
        RuntimeException saveEx = assertThrows(RuntimeException.class,
                () -> service.updateStudent("S001", new Student("S001", "Alice Changed")));

        assertAll(
                () -> assertEquals("Failed to save library", saveEx.getMessage()),
                () -> assertInstanceOf(IOException.class, saveEx.getCause()),
                () -> assertEquals("Alice", service.getAllStudents().get(0).getStudentName())
        );

        verify(repository, times(1)).load();
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-09 deleteStudent blocked by active issue: throws ValidationException and never calls save()")
    void mk2_09_deleteStudentBlockedByActiveIssueNeverSaves() throws IOException {
        Library sample = sampleLibrary();
        sample.getIssueRecords().add(new IssueRecord("ISBN-001", "S001",
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 15)));
        loadSample(sample);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.deleteStudent("S001"));

        assertAll(
                () -> assertEquals("Cannot delete student with active book issues.", ex.getMessage()),
                () -> assertEquals(2, service.getAllStudents().size())
        );

        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-10 deleteStudent success: calls save() once with student removed (argThat)")
    void mk2_10_deleteStudentSuccessSavesOnce() throws IOException {
        loadSample(sampleLibrary());

        service.deleteStudent("S001");

        verify(repository, times(1)).load();
        verify(repository, times(1)).save(argThat(lib ->
                lib != null
                        && lib.getStudents().size() == 1
                        && "S002".equals(lib.getStudents().get(0).getStudentId())
                        && lib.getStudents().stream().noneMatch(s -> "S001".equals(s.getStudentId()))
        ));
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-11 loadLibrary failure: thenThrow IOException propagates and leaves existing state unchanged")
    void mk2_11_loadLibraryFailurePropagatesAndPreservesState() throws IOException {
        Library initial = sampleLibrary();
        when(repository.load())
                .thenReturn(initial)
                .thenThrow(new IOException("corrupt"));

        service.loadLibrary();

        IOException ex = assertThrows(IOException.class, () -> service.loadLibrary());

        assertAll(
                () -> assertEquals("corrupt", ex.getMessage()),
                () -> assertEquals(2, service.getAllBooks().size()),
                () -> assertEquals("Clean Code", service.getAllBooks().get(0).getTitle()),
                () -> assertEquals(2, service.getAllStudents().size())
        );

        verify(repository, times(2)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-12 saveLibrary: delegates exactly once to repository.save with the current Library")
    void mk2_12_saveLibraryDelegatesOnceWithCurrentLibrary() throws IOException {
        Library loaded = loadSample(sampleLibrary());

        service.saveLibrary();

        ArgumentCaptor<Library> captor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(captor.capture());

        assertAll(
                () -> assertSame(loaded, captor.getValue()),
                () -> assertEquals(2, captor.getValue().getBooks().size()),
                () -> assertEquals(2, captor.getValue().getStudents().size())
        );

        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-13 read-only methods (getAllBooks, getAllStudents, getOverdueIssues, getStats): never call save()")
    void mk2_13_readOnlyMethodsNeverSave() throws IOException {
        Library sample = sampleLibrary();
        sample.getIssueRecords().add(new IssueRecord("ISBN-001", "S001",
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 15)));
        loadSample(sample);

        List<Book> books = service.getAllBooks();
        List<Student> students = service.getAllStudents();
        List<IssueRecord> overdue = service.getOverdueIssues(LocalDate.of(2026, 6, 1));
        Map<String, Object> stats = service.getStats();

        assertAll(
                () -> assertEquals(2, books.size()),
                () -> assertEquals(2, students.size()),
                () -> assertEquals(1, overdue.size()),
                () -> assertEquals(2, stats.get("totalBooks")),
                () -> assertEquals(5, stats.get("totalCopies")),
                () -> assertEquals(2, stats.get("totalStudents")),
                () -> assertEquals(1, stats.get("activeIssues")),
                () -> assertEquals(1, stats.get("overdueCount"))
        );

        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK2-14 InOrder: addBook then updateBook then deleteBook on same ISBN calls save() 3 times in order")
    void mk2_14_inOrderAddUpdateDeleteCallsSaveThreeTimesInOrder() throws IOException {
        when(repository.load()).thenReturn(new Library());
        List<String> saveSnapshots = new ArrayList<>();
        doAnswer(invocation -> {
            Library lib = invocation.getArgument(0, Library.class);
            if (lib.getBooks().isEmpty()) {
                saveSnapshots.add("empty");
            } else {
                Book b = lib.getBooks().get(0);
                saveSnapshots.add(b.getIsbn() + ":" + b.getTitle() + ":" + b.getCopiesAvailable());
            }
            return null;
        }).when(repository).save(any(Library.class));

        service.loadLibrary();
        service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-ORD", 2));
        service.updateBook("ISBN-ORD", new Book("Clean Code 2nd Ed", "Robert Martin", "ISBN-ORD", 4));
        service.deleteBook("ISBN-ORD");

        InOrder inOrder = inOrder(repository);
        inOrder.verify(repository, times(1)).load();
        inOrder.verify(repository, times(3)).save(any(Library.class));
        inOrder.verifyNoMoreInteractions();

        assertEquals(
                List.of("ISBN-ORD:Clean Code:2", "ISBN-ORD:Clean Code 2nd Ed:4", "empty"),
                saveSnapshots
        );
    }
}

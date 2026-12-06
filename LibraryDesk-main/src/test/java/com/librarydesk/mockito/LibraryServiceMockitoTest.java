package com.librarydesk.mockito;

import com.librarydesk.Library;
import com.librarydesk.LibraryRepository;
import com.librarydesk.LibraryService;
import com.librarydesk.exception.NotFoundException;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibraryServiceMockitoTest {

    // Mock: test double whose interactions (save/load calls) we verify with verify(...).
    @Mock
    private LibraryRepository repository;

    // Mockito resolves LibraryService(LibraryRepository) unambiguously because among the
    // two 1-arg constructors (String vs LibraryRepository), only LibraryRepository matches @Mock.
    @InjectMocks
    private LibraryService service;

    private Library sampleLibraryWithBookAndStudent(int copies) {
        Library lib = new Library();
        lib.getBooks().add(new Book("Clean Code", "Robert Martin", "ISBN-001", copies));
        lib.getStudents().add(new Student("S001", "Alice"));
        return lib;
    }

    @Test
    @DisplayName("MK-01 loadLibrary: stubbed repository.load() populates service state")
    void mk01_loadLibraryReturnsStubbedData() throws IOException {
        Library sample = sampleLibraryWithBookAndStudent(4);
        // Stub: configure repository.load() to return canned data without touching disk.
        when(repository.load()).thenReturn(sample);

        service.loadLibrary();

        assertAll(
                () -> assertEquals(1, service.getAllBooks().size()),
                () -> assertEquals("Clean Code", service.getAllBooks().get(0).getTitle()),
                () -> assertEquals(1, service.getAllStudents().size()),
                () -> assertEquals("S001", service.getAllStudents().get(0).getStudentId())
        );

        // Mock: verify repository.load() was called once and no unexpected interactions occurred.
        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-02 issueBook success: calls save() once with decremented copies and new IssueRecord")
    void mk02_issueBookSuccessSavesUpdatedLibrary() throws IOException {
        // Stub: load initial library state from mocked repository.
        when(repository.load()).thenReturn(sampleLibraryWithBookAndStudent(3));
        service.loadLibrary();

        IssueRecord record = service.issueBook("ISBN-001", "S001");

        // Mock: verify save() was invoked exactly once and inspect the captured Library argument.
        ArgumentCaptor<Library> libraryCaptor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(libraryCaptor.capture());

        Library savedLibrary = libraryCaptor.getValue();
        assertAll(
                () -> assertEquals(2, savedLibrary.getBooks().get(0).getCopiesAvailable()),
                () -> assertEquals(1, savedLibrary.getIssueRecords().size()),
                () -> assertSame(record, savedLibrary.getIssueRecords().get(0)),
                () -> assertEquals("ISBN-001", record.getIsbn()),
                () -> assertEquals("S001", record.getStudentId())
        );

        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-03 issueBook with no copies: throws ValidationException and never calls save()")
    void mk03_issueBookNoCopiesNeverSaves() throws IOException {
        // Stub: load library where the target book has 0 copies available.
        when(repository.load()).thenReturn(sampleLibraryWithBookAndStudent(0));
        service.loadLibrary();

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.issueBook("ISBN-001", "S001"));
        assertEquals("No copies available for this book.", ex.getMessage());

        // Mock: verify save() was never called when issuing is rejected.
        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-04 returnBook success: calls save() once with restored copies and history record")
    void mk04_returnBookSuccessSavesOnce() throws IOException {
        Library sample = sampleLibraryWithBookAndStudent(2);
        LocalDate issueDate = LocalDate.of(2026, 1, 1);
        LocalDate dueDate = issueDate.plusDays(14);
        sample.getIssueRecords().add(new IssueRecord("ISBN-001", "S001", issueDate, dueDate));
        // Stub: return pre-populated library with one active issue record.
        when(repository.load()).thenReturn(sample);
        service.loadLibrary();

        Book book = service.getAllBooks().get(0);
        Student student = service.getAllStudents().get(0);
        double lateFee = service.returnBook(book, student, dueDate.plusDays(2));

        // Mock: verify save() is called once with updated library state.
        ArgumentCaptor<Library> libraryCaptor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(libraryCaptor.capture());

        Library savedLibrary = libraryCaptor.getValue();
        assertAll(
                () -> assertEquals(10.0, lateFee, 0.001),
                () -> assertEquals(3, savedLibrary.getBooks().get(0).getCopiesAvailable()),
                () -> assertTrue(savedLibrary.getIssueRecords().isEmpty()),
                () -> assertEquals(1, savedLibrary.getHistory().size()),
                () -> assertEquals(dueDate.plusDays(2), savedLibrary.getHistory().get(0).getReturnedDate())
        );

        verify(repository, times(1)).load();
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-05 returnBook with no active record: throws NotFoundException and never calls save()")
    void mk05_returnBookNoRecordNeverSaves() throws IOException {
        // Stub: load library with book and student but no active issue record.
        when(repository.load()).thenReturn(sampleLibraryWithBookAndStudent(2));
        service.loadLibrary();

        Book book = service.getAllBooks().get(0);
        Student student = service.getAllStudents().get(0);

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> service.returnBook(book, student, LocalDate.now()));
        assertEquals("No active issue record found for this book and student.", ex.getMessage());

        // Mock: verify save() was never invoked.
        verify(repository, times(1)).load();
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-06 addBook validation failure: throws ValidationException and never calls save()")
    void mk06_addBookValidationFailureNeverSaves() throws IOException {
        assertAll(
                () -> assertThrows(ValidationException.class,
                        () -> service.addBook(new Book("   ", "Author", "ISBN-1", 1))),
                () -> assertThrows(ValidationException.class,
                        () -> service.addBook(new Book("Title", "Author", "ISBN-1", -1)))
        );

        // Mock: verify no persistence interaction happened on invalid input.
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-07 addStudent validation failure: throws ValidationException and never calls save()")
    void mk07_addStudentValidationFailureNeverSaves() throws IOException {
        assertAll(
                () -> assertThrows(ValidationException.class, () -> service.addStudent(null)),
                () -> assertThrows(ValidationException.class, () -> service.addStudent(new Student("", "Alice")))
        );

        // Mock: verify no persistence interaction happened on invalid input.
        verify(repository, never()).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-08 O-A-01 persistence responsibility: addBook calls save(), whereas setter mutations do not")
    void mk08_persistenceResponsibilityAddBookVsSetters() throws IOException {
        // Setters mutate in-memory Library settings without calling repository.save().
        service.setLateFeePerDay(7.5);
        service.setLoanPeriodDays(21);
        // Mock: verify setters did not persist to the repository.
        verify(repository, never()).save(any());

        // In contrast, addBook() directly triggers repository.save() via saveOrRollback().
        service.addBook(new Book("Domain-Driven Design", "Eric Evans", "ISBN-DDD", 2));

        // Mock: verify addBook() persisted exactly once.
        ArgumentCaptor<Library> captor = ArgumentCaptor.forClass(Library.class);
        verify(repository, times(1)).save(captor.capture());
        assertEquals(1, captor.getValue().getBooks().size());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-09 issueBook save failure: throws RuntimeException and rolls back in-memory state")
    void mk09_issueBookSaveFailureRollsBackState() throws IOException {
        // Stub: load valid library and force save() to throw IOException ("disk full").
        when(repository.load()).thenReturn(sampleLibraryWithBookAndStudent(3));
        service.loadLibrary();
        doThrow(new IOException("disk full")).when(repository).save(any());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.issueBook("ISBN-001", "S001"));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertInstanceOf(IOException.class, ex.getCause()),
                () -> assertEquals("disk full", ex.getCause().getMessage()),
                () -> assertEquals(3, service.getAllBooks().get(0).getCopiesAvailable()),
                () -> assertTrue(service.getAllIssueRecords().isEmpty())
        );

        // Mock: verify save() was attempted once before rollback.
        verify(repository, times(1)).load();
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-10 returnBook save failure: throws RuntimeException and rolls back in-memory state")
    void mk10_returnBookSaveFailureRollsBackState() throws IOException {
        Library sample = sampleLibraryWithBookAndStudent(2);
        LocalDate issueDate = LocalDate.of(2026, 1, 1);
        LocalDate dueDate = issueDate.plusDays(14);
        IssueRecord active = new IssueRecord("ISBN-001", "S001", issueDate, dueDate);
        sample.getIssueRecords().add(active);

        // Stub: load library with active issue and force save() to throw IOException.
        when(repository.load()).thenReturn(sample);
        service.loadLibrary();
        doThrow(new IOException("disk full")).when(repository).save(any());

        Book book = service.getAllBooks().get(0);
        Student student = service.getAllStudents().get(0);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.returnBook(book, student, dueDate.plusDays(1)));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertEquals(2, book.getCopiesAvailable()),
                () -> assertEquals(1, service.getAllIssueRecords().size()),
                () -> assertSame(active, service.getAllIssueRecords().get(0)),
                () -> assertNull(active.getReturnedDate()),
                () -> assertTrue(service.getHistory().isEmpty())
        );

        // Mock: verify save() was attempted once before rollback.
        verify(repository, times(1)).load();
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("MK-11 addBook save failure: throws RuntimeException and rolls back book list")
    void mk11_addBookSaveFailureRollsBackState() throws IOException {
        // Stub: force repository.save() to fail with IOException.
        doThrow(new IOException("disk full")).when(repository).save(any());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.addBook(new Book("Clean Code", "Robert Martin", "ISBN-001", 2)));

        assertAll(
                () -> assertEquals("Failed to save library", ex.getMessage()),
                () -> assertTrue(service.getAllBooks().isEmpty())
        );

        // Mock: verify save() was called once and nothing else.
        verify(repository, times(1)).save(any());
        verifyNoMoreInteractions(repository);
    }
}

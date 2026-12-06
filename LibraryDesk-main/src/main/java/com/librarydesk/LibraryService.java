package com.librarydesk;

import com.librarydesk.exception.DuplicateException;
import com.librarydesk.exception.NotFoundException;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class LibraryService {

    public record ReturnResult(double lateFee, long daysLate) {
    }

    private Library library;
    private LibraryRepository repository;

    private String filePath = "library.json";

    @Value("${library.max-books-per-student:3}")
    private int maxBooksPerStudent = 3;

    @Value("${library.late-fee-per-day:5.0}")
    private double defaultLateFeePerDay = 5.0;

    @Value("${library.loan-period-days:14}")
    private int defaultLoanPeriodDays = 14;

    public LibraryService() {
        this("library.json");
    }

    @Autowired
    public LibraryService(@Value("${library.file-path:${library.file:library.json}}") String filePath) {
        this.filePath = filePath;
        this.library = new Library();
        this.repository = new LibraryRepository(filePath);
    }

    public LibraryService(LibraryRepository repository) {
        this.library = new Library();
        this.repository = repository;
    }

    @PostConstruct
    public synchronized void init() {
        this.repository = new LibraryRepository(this.filePath);
        boolean existedBeforeLoad = Files.exists(Path.of(this.filePath));
        try {
            loadLibrary();
            if (!existedBeforeLoad || !Files.exists(Path.of(this.filePath))) {
                library.setLateFeePerDay(defaultLateFeePerDay);
                library.setLoanPeriodDays(defaultLoanPeriodDays);
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to initialize library", ex);
        }
    }

    public synchronized void loadLibrary() throws IOException {
        this.library = repository.load();
    }

    public synchronized void saveLibrary() throws IOException {
        repository.save(library);
    }

    public synchronized void addBook(Book book) {
        if (book == null) {
            throw new ValidationException("Book cannot be null.");
        }

        String title = requireNonBlank(book.getTitle(), "Book title cannot be empty.");
        String author = requireNonBlank(book.getAuthor(), "Book author cannot be empty.");
        String isbn = requireNonBlank(book.getIsbn(), "Book ISBN cannot be empty.");

        if (book.getCopiesAvailable() < 0) {
            throw new ValidationException("Copies available cannot be negative.");
        }

        book.setTitle(title);
        book.setAuthor(author);
        book.setIsbn(isbn);

        for (Book existingBook : library.getBooks()) {
            if (isbn.equals(existingBook.getIsbn())) {
                throw new DuplicateException("Book with this ISBN already exists.");
            }
        }

        library.getBooks().add(book);
        saveOrRollback(() -> library.getBooks().remove(book));
    }

    public synchronized Book updateBook(String isbn, Book updatedBook) {
        String cleanIsbn = requireNonBlank(isbn, "Book ISBN cannot be empty.");
        if (updatedBook == null) {
            throw new ValidationException("Book cannot be null.");
        }

        String title = requireNonBlank(updatedBook.getTitle(), "Book title cannot be empty.");
        String author = requireNonBlank(updatedBook.getAuthor(), "Book author cannot be empty.");
        if (updatedBook.getCopiesAvailable() < 0) {
            throw new ValidationException("Copies available cannot be negative.");
        }

        Book existing = findBookOrThrow(cleanIsbn);
        String oldTitle = existing.getTitle();
        String oldAuthor = existing.getAuthor();
        int oldCopies = existing.getCopiesAvailable();

        existing.setTitle(title);
        existing.setAuthor(author);
        existing.setCopiesAvailable(updatedBook.getCopiesAvailable());

        saveOrRollback(() -> {
            existing.setTitle(oldTitle);
            existing.setAuthor(oldAuthor);
            existing.setCopiesAvailable(oldCopies);
        });

        return existing;
    }

    public synchronized void deleteBook(String isbn) {
        String cleanIsbn = requireNonBlank(isbn, "Book ISBN cannot be empty.");
        Book existing = findBookOrThrow(cleanIsbn);

        boolean hasActiveIssue = library.getIssueRecords().stream()
                .anyMatch(r -> r.getIsbn().equals(cleanIsbn));
        if (hasActiveIssue) {
            throw new ValidationException("Cannot delete book while copies are currently issued.");
        }

        int index = library.getBooks().indexOf(existing);
        library.getBooks().remove(index);
        saveOrRollback(() -> library.getBooks().add(index, existing));
    }

    public synchronized void addStudent(Student student) {
        if (student == null) {
            throw new ValidationException("Student cannot be null.");
        }

        String studentId = requireNonBlank(student.getStudentId(), "Student ID cannot be empty.");
        String studentName = requireNonBlank(student.getStudentName(), "Student name cannot be empty.");

        student.setStudentId(studentId);
        student.setStudentName(studentName);

        for (Student existingStudent : library.getStudents()) {
            if (studentId.equals(existingStudent.getStudentId())) {
                throw new DuplicateException("Student with this ID already exists.");
            }
        }

        library.getStudents().add(student);
        saveOrRollback(() -> library.getStudents().remove(student));
    }

    public synchronized Student updateStudent(String studentId, Student updatedStudent) {
        String cleanId = requireNonBlank(studentId, "Student ID cannot be empty.");
        if (updatedStudent == null) {
            throw new ValidationException("Student cannot be null.");
        }

        String studentName = requireNonBlank(updatedStudent.getStudentName(), "Student name cannot be empty.");
        Student existing = findStudentOrThrow(cleanId);
        String oldName = existing.getStudentName();

        existing.setStudentName(studentName);
        saveOrRollback(() -> existing.setStudentName(oldName));

        return existing;
    }

    public synchronized void deleteStudent(String studentId) {
        String cleanId = requireNonBlank(studentId, "Student ID cannot be empty.");
        Student existing = findStudentOrThrow(cleanId);

        boolean hasActiveIssue = library.getIssueRecords().stream()
                .anyMatch(r -> r.getStudentId().equals(cleanId));
        if (hasActiveIssue) {
            throw new ValidationException("Cannot delete student with active book issues.");
        }

        int index = library.getStudents().indexOf(existing);
        library.getStudents().remove(index);
        saveOrRollback(() -> library.getStudents().add(index, existing));
    }

    public synchronized List<Book> getAllBooks() {
        return new ArrayList<>(library.getBooks());
    }

    public synchronized List<Student> getAllStudents() {
        return new ArrayList<>(library.getStudents());
    }

    public synchronized List<IssueRecord> getAllIssueRecords() {
        return new ArrayList<>(library.getIssueRecords());
    }

    public synchronized List<IssueRecord> getHistory() {
        return new ArrayList<>(library.getHistory());
    }

    public synchronized List<IssueRecord> getOverdueIssues() {
        return getOverdueIssues(LocalDate.now());
    }

    public synchronized List<IssueRecord> getOverdueIssues(LocalDate asOfDate) {
        if (asOfDate == null) {
            throw new ValidationException("As-of date cannot be null.");
        }
        List<IssueRecord> overdue = new ArrayList<>();
        for (IssueRecord record : library.getIssueRecords()) {
            if (record.getDueDate() != null && asOfDate.isAfter(record.getDueDate())) {
                overdue.add(record);
            }
        }
        return overdue;
    }

    public synchronized Map<String, Object> getStats() {
        int totalBooks = library.getBooks().size();
        int totalCopies = library.getBooks().stream()
                .mapToInt(Book::getCopiesAvailable)
                .sum();
        int totalStudents = library.getStudents().size();
        int activeIssues = library.getIssueRecords().size();
        int overdueCount = getOverdueIssues(LocalDate.now()).size();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalBooks", totalBooks);
        stats.put("totalCopies", totalCopies);
        stats.put("totalStudents", totalStudents);
        stats.put("activeIssues", activeIssues);
        stats.put("overdueCount", overdueCount);
        return stats;
    }

    public synchronized void setLateFeePerDay(double lateFeePerDay) {
        library.setLateFeePerDay(lateFeePerDay);
    }

    public synchronized double getLateFeePerDay() {
        return library.getLateFeePerDay();
    }

    public synchronized void setLoanPeriodDays(int loanPeriodDays) {
        library.setLoanPeriodDays(loanPeriodDays);
    }

    public synchronized int getLoanPeriodDays() {
        return library.getLoanPeriodDays();
    }

    public synchronized void setMaxBooksPerStudent(int maxBooksPerStudent) {
        this.maxBooksPerStudent = maxBooksPerStudent;
    }

    public synchronized int getMaxBooksPerStudent() {
        return maxBooksPerStudent;
    }

    public synchronized Map<String, Object> getSettings() {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("lateFeePerDay", library.getLateFeePerDay());
        settings.put("loanPeriodDays", library.getLoanPeriodDays());
        settings.put("maxBooksPerStudent", maxBooksPerStudent);
        return settings;
    }

    public synchronized Map<String, Object> updateSettings(double lateFeePerDay, int loanPeriodDays, int maxBooksPerStudent) {
        if (lateFeePerDay < 0) {
            throw new ValidationException("Late fee per day cannot be negative.");
        }
        if (loanPeriodDays < 1) {
            throw new ValidationException("Loan period days must be at least 1.");
        }
        if (maxBooksPerStudent < 1) {
            throw new ValidationException("Max books per student must be at least 1.");
        }

        double oldFee = library.getLateFeePerDay();
        int oldLoan = library.getLoanPeriodDays();
        int oldMax = this.maxBooksPerStudent;

        library.setLateFeePerDay(lateFeePerDay);
        library.setLoanPeriodDays(loanPeriodDays);
        this.maxBooksPerStudent = maxBooksPerStudent;

        saveOrRollback(() -> {
            library.setLateFeePerDay(oldFee);
            library.setLoanPeriodDays(oldLoan);
            this.maxBooksPerStudent = oldMax;
        });

        return getSettings();
    }

    public synchronized IssueRecord issueBook(String isbn, String studentId) {
        String cleanIsbn = requireNonBlank(isbn, "Book ISBN cannot be empty.");
        String cleanStudentId = requireNonBlank(studentId, "Student ID cannot be empty.");

        Book book = findBookOrThrow(cleanIsbn);
        findStudentOrThrow(cleanStudentId);

        if (book.getCopiesAvailable() <= 0) {
            throw new ValidationException("No copies available for this book.");
        }

        boolean alreadyIssued = library.getIssueRecords().stream()
                .anyMatch(r -> r.getIsbn().equals(cleanIsbn) && r.getStudentId().equals(cleanStudentId));
        if (alreadyIssued) {
            throw new DuplicateException("This book is already issued to this student.");
        }

        long activeCount = library.getIssueRecords().stream()
                .filter(r -> r.getStudentId().equals(cleanStudentId))
                .count();
        if (activeCount >= maxBooksPerStudent) {
            throw new ValidationException("Student has reached the maximum limit of " + maxBooksPerStudent + " active books.");
        }

        book.setCopiesAvailable(book.getCopiesAvailable() - 1);

        LocalDate issueDate = LocalDate.now();
        LocalDate dueDate = issueDate.plusDays(library.getLoanPeriodDays());
        IssueRecord issueRecord = new IssueRecord(cleanIsbn, cleanStudentId, issueDate, dueDate);

        library.getIssueRecords().add(issueRecord);

        saveOrRollback(() -> {
            library.getIssueRecords().remove(issueRecord);
            book.setCopiesAvailable(book.getCopiesAvailable() + 1);
        });

        return issueRecord;
    }

    public synchronized void issueBook(Book book, Student student) {
        if (book == null || student == null) {
            throw new ValidationException("Book and student must not be null.");
        }
        issueBook(book.getIsbn(), student.getStudentId());
    }

    public synchronized ReturnResult returnBookWithDetails(String isbn, String studentId) {
        return returnBookWithDetails(isbn, studentId, LocalDate.now());
    }

    public synchronized ReturnResult returnBookWithDetails(String isbn, String studentId, LocalDate returnDate) {
        String cleanIsbn = requireNonBlank(isbn, "Book ISBN cannot be empty.");
        String cleanStudentId = requireNonBlank(studentId, "Student ID cannot be empty.");
        if (returnDate == null) {
            throw new ValidationException("Return date cannot be null.");
        }

        Book book = findBookOrThrow(cleanIsbn);
        findStudentOrThrow(cleanStudentId);

        List<IssueRecord> activeRecords = library.getIssueRecords();
        for (int i = 0; i < activeRecords.size(); i++) {
            IssueRecord record = activeRecords.get(i);
            if (record.getIsbn().equals(cleanIsbn) && record.getStudentId().equals(cleanStudentId)) {
                long rawDaysLate = ChronoUnit.DAYS.between(record.getDueDate(), returnDate);
                long daysLate = Math.max(0L, rawDaysLate);
                double lateFee = daysLate * library.getLateFeePerDay();

                int index = i;
                book.setCopiesAvailable(book.getCopiesAvailable() + 1);
                activeRecords.remove(index);
                record.setReturnedDate(returnDate);
                library.getHistory().add(record);

                saveOrRollback(() -> {
                    library.getHistory().remove(record);
                    record.setReturnedDate(null);
                    activeRecords.add(index, record);
                    book.setCopiesAvailable(book.getCopiesAvailable() - 1);
                });

                return new ReturnResult(lateFee, daysLate);
            }
        }

        throw new NotFoundException("No active issue record found for this book and student.");
    }

    public synchronized double returnBook(Book book, Student student) {
        return returnBook(book, student, LocalDate.now());
    }

    public synchronized double returnBook(Book book, Student student, LocalDate returnDate) {
        if (book == null || student == null) {
            throw new ValidationException("Book and student must not be null.");
        }
        return returnBookWithDetails(book.getIsbn(), student.getStudentId(), returnDate).lateFee();
    }

    private Book findBookOrThrow(String isbn) {
        return library.getBooks().stream()
                .filter(b -> b.getIsbn().equals(isbn))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Book not found"));
    }

    private Student findStudentOrThrow(String studentId) {
        return library.getStudents().stream()
                .filter(s -> s.getStudentId().equals(studentId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Student not found"));
    }

    private String requireNonBlank(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private void saveOrRollback(Runnable rollbackAction) {
        try {
            saveLibrary();
        } catch (Exception ex) {
            rollbackAction.run();
            throw new RuntimeException("Failed to save library", ex);
        }
    }
}

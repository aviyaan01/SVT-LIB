package com.librarydesk;

import com.librarydesk.model.Book;
import com.librarydesk.model.IssueRecord;
import com.librarydesk.model.Student;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LibraryController {

    private final LibraryService libraryService;

    public LibraryController(LibraryService libraryService) {
        this.libraryService = libraryService;
    }

    @PostMapping("/books")
    public ResponseEntity<Map<String, Object>> addBook(@Valid @RequestBody Book book) {
        libraryService.addBook(book);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Book added successfully");
        body.put("book", book);
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/books")
    public List<Book> getBooks() {
        return libraryService.getAllBooks();
    }

    public record BookUpdateRequest(
            @NotBlank(message = "Book title cannot be empty.") String title,
            @NotBlank(message = "Book author cannot be empty.") String author,
            @Min(value = 0, message = "Copies available cannot be negative.") int copiesAvailable
    ) {}

    public record StudentUpdateRequest(
            @NotBlank(message = "Student name cannot be empty.") String studentName
    ) {}

    @PutMapping("/books/{isbn}")
    public ResponseEntity<Map<String, Object>> updateBook(
            @PathVariable String isbn,
            @Valid @RequestBody BookUpdateRequest request) {
        Book updated = libraryService.updateBook(isbn, new Book(request.title(), request.author(), isbn, request.copiesAvailable()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Book updated successfully");
        body.put("book", updated);
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/books/{isbn}")
    public ResponseEntity<Map<String, Object>> deleteBook(@PathVariable String isbn) {
        libraryService.deleteBook(isbn);
        return ResponseEntity.ok(Map.of("message", "Book deleted successfully"));
    }

    @PostMapping("/students")
    public ResponseEntity<Map<String, Object>> addStudent(@Valid @RequestBody Student student) {
        libraryService.addStudent(student);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Student added successfully");
        body.put("student", student);
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/students")
    public List<Student> getStudents() {
        return libraryService.getAllStudents();
    }

    @PutMapping("/students/{id}")
    public ResponseEntity<Map<String, Object>> updateStudent(
            @PathVariable String id,
            @Valid @RequestBody StudentUpdateRequest request) {
        Student updated = libraryService.updateStudent(id, new Student(id, request.studentName()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Student updated successfully");
        body.put("student", updated);
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/students/{id}")
    public ResponseEntity<Map<String, Object>> deleteStudent(@PathVariable String id) {
        libraryService.deleteStudent(id);
        return ResponseEntity.ok(Map.of("message", "Student deleted successfully"));
    }

    @GetMapping("/issues")
    public List<IssueRecord> getIssueRecords() {
        return libraryService.getAllIssueRecords();
    }

    @GetMapping("/issues/overdue")
    public List<IssueRecord> getOverdueIssues() {
        return libraryService.getOverdueIssues();
    }

    @GetMapping("/history")
    public List<IssueRecord> getHistory() {
        return libraryService.getHistory();
    }

    @GetMapping("/stats")
    public Map<String, Object> getStats() {
        return libraryService.getStats();
    }

    @GetMapping("/auth/csrf")
    public Map<String, String> getCsrfToken(CsrfToken token) {
        return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
    }

    @GetMapping("/auth/me")
    public Map<String, String> getCurrentUser(Authentication authentication) {
        String role = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .findFirst()
                .orElse("LIBRARIAN");
        return Map.of("username", authentication.getName(), "role", role);
    }

    public record SettingsRequest(
            @DecimalMin(value = "0.0", message = "Late fee per day cannot be negative.") double lateFeePerDay,
            @Min(value = 1, message = "Loan period days must be at least 1.") int loanPeriodDays,
            @Min(value = 1, message = "Max books per student must be at least 1.") int maxBooksPerStudent
    ) {}

    @GetMapping("/settings")
    public Map<String, Object> getSettings() {
        return libraryService.getSettings();
    }

    @PutMapping("/settings")
    public ResponseEntity<Map<String, Object>> updateSettings(@Valid @RequestBody SettingsRequest request) {
        Map<String, Object> updated = libraryService.updateSettings(
                request.lateFeePerDay(),
                request.loanPeriodDays(),
                request.maxBooksPerStudent()
        );
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Settings updated successfully");
        body.put("settings", updated);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/issue")
    public ResponseEntity<Map<String, Object>> issueBook(
            @RequestParam String isbn,
            @RequestParam String studentId) {
        IssueRecord record = libraryService.issueBook(isbn, studentId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Book issued successfully");
        body.put("issueRecord", record);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/return")
    public ResponseEntity<Map<String, Object>> returnBook(
            @RequestParam String isbn,
            @RequestParam String studentId) {
        LibraryService.ReturnResult result = libraryService.returnBookWithDetails(isbn, studentId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Book returned successfully");
        body.put("lateFee", result.lateFee());
        body.put("daysLate", result.daysLate());
        return ResponseEntity.ok(body);
    }
}

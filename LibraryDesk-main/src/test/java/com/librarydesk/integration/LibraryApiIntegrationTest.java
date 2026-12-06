package com.librarydesk.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.librarydesk.Library;
import com.librarydesk.LibraryService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "admin", roles = "ADMIN")
class LibraryApiIntegrationTest {

    private static final Path TEMP_DIR;
    private static final Path TEMP_LIBRARY_FILE;

    static {
        try {
            TEMP_DIR = Files.createTempDirectory("librarydesk-it-");
            TEMP_LIBRARY_FILE = TEMP_DIR.resolve("it-library.json");
        } catch (IOException ex) {
            throw new RuntimeException("Failed to create temp directory for integration tests", ex);
        }
    }

    @DynamicPropertySource
    static void registerTempLibraryFile(DynamicPropertyRegistry registry) {
        String path = TEMP_LIBRARY_FILE.toAbsolutePath().toString();
        registry.add("library.file", () -> path);
        registry.add("library.file-path", () -> path);
    }

    @AfterAll
    static void cleanUpTempDir() throws IOException {
        Files.deleteIfExists(TEMP_LIBRARY_FILE);
        Files.deleteIfExists(Path.of(TEMP_LIBRARY_FILE + ".bak"));
        Files.deleteIfExists(TEMP_DIR);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LibraryService libraryService;

    @BeforeEach
    void resetTempLibrary() throws IOException {
        Files.deleteIfExists(TEMP_LIBRARY_FILE);
        libraryService.init();
    }

    @Test
    @DisplayName("IT-01 POST /api/books then GET /api/books contains the added book")
    void it01_addAndGetBook() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Refactoring",
                                  "author": "Martin Fowler",
                                  "isbn": "IT-ISBN-01",
                                  "copiesAvailable": 4
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Book added successfully"))
                .andExpect(jsonPath("$.book.isbn").value("IT-ISBN-01"));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-01')].title", hasItem("Refactoring")))
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-01')].copiesAvailable", hasItem(4)));
    }

    @Test
    @DisplayName("IT-02 POST /api/students then GET /api/students contains the added student")
    void it02_addAndGetStudent() throws Exception {
        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "IT-STU-02",
                                  "studentName": "Nadia"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Student added successfully"))
                .andExpect(jsonPath("$.student.studentId").value("IT-STU-02"));

        mockMvc.perform(get("/api/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.studentId == 'IT-STU-02')].studentName", hasItem("Nadia")));
    }

    @Test
    @DisplayName("IT-03 duplicate ISBN returns 409 Conflict with JSON error message")
    void it03_duplicateIsbnReturnsConflict() throws Exception {
        String body = """
                {
                  "title": "Effective Java",
                  "author": "Joshua Bloch",
                  "isbn": "IT-ISBN-03",
                  "copiesAvailable": 2
                }
                """;
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Book with this ISBN already exists."));
    }

    @Test
    @DisplayName("IT-04 duplicate student ID returns 409 Conflict with JSON error message")
    void it04_duplicateStudentIdReturnsConflict() throws Exception {
        String body = """
                {
                  "studentId": "IT-STU-04",
                  "studentName": "Tariq"
                }
                """;
        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Student with this ID already exists."));
    }

    @Test
    @DisplayName("IT-05 full flow: add book + student -> issue -> verify copies-1 -> return -> restored & lateFee")
    void it05_fullIssueAndReturnFlow() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Design Patterns",
                                  "author": "GoF",
                                  "isbn": "IT-ISBN-05",
                                  "copiesAvailable": 3
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "IT-STU-05",
                                  "studentName": "Farah"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "IT-ISBN-05")
                        .param("studentId", "IT-STU-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Book issued successfully"))
                .andExpect(jsonPath("$.issueRecord.isbn").value("IT-ISBN-05"))
                .andExpect(jsonPath("$.issueRecord.studentId").value("IT-STU-05"));

        mockMvc.perform(get("/api/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-05' && @.studentId == 'IT-STU-05')]", hasSize(1)));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-05')].copiesAvailable", hasItem(2)));

        mockMvc.perform(post("/api/return").with(csrf())
                        .param("isbn", "IT-ISBN-05")
                        .param("studentId", "IT-STU-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Book returned successfully"))
                .andExpect(jsonPath("$.lateFee").value(0.0))
                .andExpect(jsonPath("$.daysLate").value(0));

        mockMvc.perform(get("/api/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-05' && @.studentId == 'IT-STU-05')]", hasSize(0)));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.isbn == 'IT-ISBN-05')].copiesAvailable", hasItem(3)));
    }

    @Test
    @DisplayName("IT-06 POST /api/issue with 0 copies -> 400 Bad Request")
    void it06_issueWhenNoCopiesReturns400() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Out Of Stock",
                                  "author": "Author",
                                  "isbn": "IT-ISBN-06",
                                  "copiesAvailable": 0
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "IT-STU-06",
                                  "studentName": "Imran"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "IT-ISBN-06")
                        .param("studentId", "IT-STU-06"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("No copies available for this book."));
    }

    @Test
    @DisplayName("IT-07 O-A-02 POST /api/issue with unknown ISBN or unknown student -> 404 Not Found")
    void it07_unknownIsbnOrStudentReturns404() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Existing Book",
                                  "author": "Author",
                                  "isbn": "IT-ISBN-07",
                                  "copiesAvailable": 1
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "UNKNOWN-ISBN")
                        .param("studentId", "IT-STU-UNKNOWN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Book not found"));

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "IT-ISBN-07")
                        .param("studentId", "UNKNOWN-STUDENT"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Student not found"));
    }

    @Test
    @DisplayName("IT-08 malformed JSON body -> 400 Bad Request (4xx, never 500)")
    void it08_malformedJsonReturns4xx() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ malformed json"))
                .andExpect(status().is4xxClientError())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request body."));
    }

    @Test
    @DisplayName("IT-09 POST /api/books with missing/null ISBN -> 400 Bad Request (never 500)")
    void it09_addBookWithMissingOrNullIsbnReturns400() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "No ISBN Book",
                                  "author": "Author",
                                  "copiesAvailable": 1
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("Book ISBN cannot be empty.")));

        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Null ISBN Book",
                                  "author": "Author",
                                  "isbn": null,
                                  "copiesAvailable": 1
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("Book ISBN cannot be empty.")));
    }

    @Test
    @DisplayName("IT-10 persistence & restart simulation: JSON file content and fresh LibraryService.loadLibrary()")
    void it10_persistenceAndRestartSimulation() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Persisted Book",
                                  "author": "Persisted Author",
                                  "isbn": "IT-ISBN-10",
                                  "copiesAvailable": 2
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "IT-STU-10",
                                  "studentName": "Sadia"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "IT-ISBN-10")
                        .param("studentId", "IT-STU-10"))
                .andExpect(status().isOk());

        assertTrue(Files.exists(TEMP_LIBRARY_FILE), "Temp JSON persistence file must exist");

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        Library persisted = mapper.readValue(TEMP_LIBRARY_FILE.toFile(), Library.class);

        assertAll(
                () -> assertTrue(persisted.getBooks().stream()
                        .anyMatch(b -> "IT-ISBN-10".equals(b.getIsbn()) && b.getCopiesAvailable() == 1)),
                () -> assertTrue(persisted.getStudents().stream()
                        .anyMatch(s -> "IT-STU-10".equals(s.getStudentId()))),
                () -> assertTrue(persisted.getIssueRecords().stream()
                        .anyMatch(r -> "IT-ISBN-10".equals(r.getIsbn()) && "IT-STU-10".equals(r.getStudentId())))
        );

        // Restart simulation: construct a fresh LibraryService pointing at the same temp JSON file
        LibraryService restartedService = new LibraryService(TEMP_LIBRARY_FILE.toString());
        restartedService.loadLibrary();

        assertAll(
                () -> assertTrue(restartedService.getAllBooks().stream()
                        .anyMatch(b -> "IT-ISBN-10".equals(b.getIsbn()) && b.getCopiesAvailable() == 1)),
                () -> assertTrue(restartedService.getAllStudents().stream()
                        .anyMatch(s -> "IT-STU-10".equals(s.getStudentId()))),
                () -> assertTrue(restartedService.getAllIssueRecords().stream()
                        .anyMatch(r -> "IT-ISBN-10".equals(r.getIsbn()) && "IT-STU-10".equals(r.getStudentId())))
        );
    }

    @Test
    @DisplayName("IT-11 GET /api/settings returns current library settings JSON")
    void it11_getSettingsReturnsJson() throws Exception {
        mockMvc.perform(get("/api/settings"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.lateFeePerDay").value(5.0))
                .andExpect(jsonPath("$.loanPeriodDays").value(14))
                .andExpect(jsonPath("$.maxBooksPerStudent").value(3));
    }

    @Test
    @DisplayName("IT-12 POST /api/issue with missing required param -> 400 Bad Request JSON")
    void it12_missingRequestParamReturns400() throws Exception {
        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("studentId", "IT-STU-12"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Missing required parameter: isbn"));
    }
}

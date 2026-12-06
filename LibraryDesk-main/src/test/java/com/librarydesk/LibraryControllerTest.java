package com.librarydesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "library.file-path=target/test-mvc-library.json",
        "library.max-books-per-student=3",
        "library.late-fee-per-day=5.0"
})
@WithMockUser(username = "admin", roles = "ADMIN")
public class LibraryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LibraryService libraryService;

    @BeforeEach
    void resetLibrary() throws Exception {
        Files.deleteIfExists(Path.of("target/test-mvc-library.json"));
        libraryService.init();
    }

    @Test
    void shouldAddGetUpdateAndDeleteBook() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Clean Code",
                                  "author": "Robert Martin",
                                  "isbn": "ISBN001",
                                  "copiesAvailable": 3
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Book added successfully"))
                .andExpect(jsonPath("$.book.isbn").value("ISBN001"));

        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Clean Code",
                                  "author": "Robert Martin",
                                  "isbn": "ISBN001",
                                  "copiesAvailable": 3
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Clean Code"));

        mockMvc.perform(put("/api/books/ISBN001").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Clean Code 2nd Ed",
                                  "author": "Robert C. Martin",
                                  "copiesAvailable": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.book.title").value("Clean Code 2nd Ed"))
                .andExpect(jsonPath("$.book.copiesAvailable").value(5));

        mockMvc.perform(delete("/api/books/ISBN001").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Book deleted successfully"));

        mockMvc.perform(delete("/api/books/ISBN001").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldAddGetUpdateAndDeleteStudent() throws Exception {
        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "S001",
                                  "studentName": "Anusha"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Student added successfully"))
                .andExpect(jsonPath("$.student.studentId").value("S001"));

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": "S001",
                                  "studentName": "Ravi"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Student with this ID already exists."));

        mockMvc.perform(get("/api/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/students/S001").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentName": "Anusha K"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.studentName").value("Anusha K"));

        mockMvc.perform(delete("/api/students/S001").with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/students/S001").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentName": "Nobody"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Student not found"));
    }

    @Test
    void shouldIssueReturnAndQueryIssuesHistoryOverdueAndStats() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Java", "author": "Gosling", "isbn": "ISBN001", "copiesAvailable": 2 }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": "S001", "studentName": "Anusha" }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Book issued successfully"))
                .andExpect(jsonPath("$.issueRecord.isbn").value("ISBN001"))
                .andExpect(jsonPath("$.issueRecord.studentId").value("S001"));

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("This book is already issued to this student."));

        mockMvc.perform(delete("/api/books/ISBN001").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Cannot delete book while copies are currently issued."));
        mockMvc.perform(delete("/api/students/S001").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Cannot delete student with active book issues."));

        mockMvc.perform(get("/api/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/issues/overdue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBooks").value(1))
                .andExpect(jsonPath("$.totalCopies").value(1))
                .andExpect(jsonPath("$.totalStudents").value(1))
                .andExpect(jsonPath("$.activeIssues").value(1))
                .andExpect(jsonPath("$.overdueCount").value(0));

        mockMvc.perform(post("/api/return").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Book returned successfully"))
                .andExpect(jsonPath("$.lateFee").value(0.0))
                .andExpect(jsonPath("$.daysLate").value(0));

        mockMvc.perform(get("/api/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].returnedDate").isNotEmpty());

        mockMvc.perform(post("/api/return").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn400ForValidationAndMalformedJson() throws Exception {
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "", "author": "Author", "isbn": "ISBN1", "copiesAvailable": -1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request body."));
    }
}

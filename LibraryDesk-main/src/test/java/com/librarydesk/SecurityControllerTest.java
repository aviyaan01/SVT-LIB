package com.librarydesk;

import com.librarydesk.model.Book;
import com.librarydesk.model.Student;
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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "library.file-path=target/test-security-library.json"
})
public class SecurityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LibraryService libraryService;

    @BeforeEach
    void resetLibrary() throws Exception {
        Files.deleteIfExists(Path.of("target/test-security-library.json"));
        libraryService.init();
    }

    @Test
    void shouldAllowPublicAssetsAndRedirectOrReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/login.html")).andExpect(status().isOk());
        mockMvc.perform(get("/style.css")).andExpect(status().isOk());
        mockMvc.perform(get("/script.js")).andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk());

        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login.html"));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required."));
    }

    @Test
    void shouldAuthenticateWithConfiguredBCryptUsers() throws Exception {
        mockMvc.perform(formLogin("/login").user("admin").password("admin123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        mockMvc.perform(formLogin("/login").user("librarian").password("librarian123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        mockMvc.perform(formLogin("/login").user("admin").password("wrongpass"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login.html?error=true"));
    }

    @Test
    @WithMockUser(username = "librarian", roles = "LIBRARIAN")
    void shouldAllowLibrarianToViewAndIssueReturnButForbidAdminActions() throws Exception {
        libraryService.addBook(new Book("Java", "Gosling", "ISBN001", 2));
        libraryService.addStudent(new Student("S001", "Anusha"));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("librarian"))
                .andExpect(jsonPath("$.role").value("LIBRARIAN"));

        mockMvc.perform(get("/api/books")).andExpect(status().isOk());
        mockMvc.perform(get("/api/students")).andExpect(status().isOk());
        mockMvc.perform(get("/api/issues")).andExpect(status().isOk());
        mockMvc.perform(get("/api/history")).andExpect(status().isOk());
        mockMvc.perform(get("/api/stats")).andExpect(status().isOk());

        mockMvc.perform(post("/api/issue").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/return").with(csrf())
                        .param("isbn", "ISBN001")
                        .param("studentId", "S001"))
                .andExpect(status().isOk());

        // Forbidden admin actions return 403 JSON
        mockMvc.perform(post("/api/books").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "X", "author": "Y", "isbn": "ISBN002", "copiesAvailable": 1 }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(put("/api/books/ISBN001").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "X", "author": "Y", "copiesAvailable": 1 }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/books/ISBN001").with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/students").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": "S002", "studentName": "Bob" }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/students/S001").with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "lateFeePerDay": 10.0, "loanPeriodDays": 7, "maxBooksPerStudent": 5 }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void shouldRejectMissingCsrfAndAllowAdminSettingsUpdate() throws Exception {
        mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "X", "author": "Y", "isbn": "ISBN002", "copiesAvailable": 1 }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(put("/api/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "lateFeePerDay": 10.0, "loanPeriodDays": 7, "maxBooksPerStudent": 5 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.lateFeePerDay").value(10.0));
    }
}

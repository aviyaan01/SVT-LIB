package com.librarydesk.parameterized;

import com.librarydesk.LibraryService;
import com.librarydesk.exception.ValidationException;
import com.librarydesk.model.Book;
import com.librarydesk.model.Student;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Parameterized tests for {@link LibraryService} student operations and Jakarta Bean Validation
 * constraints on {@link Student} and {@link Book}.
 */
@Tag("parameterized")
@DisplayName("Stage 2: Student & Bean Validation Parameterized Tests")
class StudentParameterizedTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @TempDir
    Path tempDir;

    private LibraryService service;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @BeforeEach
    void setUp() {
        service = new LibraryService(tempDir.resolve("student-param-library.json").toString());
    }

    @ParameterizedTest(name = "{index}: blank=\"{0}\" throws ValidationException")
    @ValueSource(strings = {"", " ", "\t"})
    @DisplayName("addStudent rejects blank studentId and studentName via @ValueSource")
    void addStudent_blankRequiredFields_throwsValidationException(String blankValue) {
        Student blankId = new Student(blankValue, "Alice Smith");
        Student blankName = new Student("S001", blankValue);

        ValidationException idEx = assertThrows(ValidationException.class, () -> service.addStudent(blankId));
        ValidationException nameEx = assertThrows(ValidationException.class, () -> service.addStudent(blankName));

        assertEquals("Student ID cannot be empty.", idEx.getMessage());
        assertEquals("Student name cannot be empty.", nameEx.getMessage());
    }

    @ParameterizedTest(name = "{index}: studentId={0}, studentName={1} -> valid={2}")
    @CsvSource(nullValues = "NULL", value = {
            "S001, Alice Smith, true",
            "S002, Bob Johnson, true",
            "'', Alice Smith, false",
            "'   ', Alice Smith, false",
            "NULL, Alice Smith, false",
            "S001, '', false",
            "S001, '   ', false",
            "S001, NULL, false"
    })
    @DisplayName("Student Bean Validation @NotBlank annotations match @CsvSource table")
    void validateStudent_notBlankFieldsCsv_matchesValidator(
            String studentId,
            String studentName,
            boolean expectedValid
    ) {
        // VIVA: Jakarta Validator validates @NotBlank constraints directly in a plain unit test without booting Spring.
        Student student = new Student(studentId, studentName);
        Set<ConstraintViolation<Student>> violations = validator.validate(student);

        assertEquals(expectedValid, violations.isEmpty());
    }

    @ParameterizedTest(name = "{index}: copiesAvailable={0} -> valid={1}")
    @CsvSource({
            "-10, false",
            "-1, false",
            "0, true",
            "1, true",
            "25, true"
    })
    @DisplayName("Book Bean Validation @Min(0) on copiesAvailable matches @CsvSource table")
    void validateBook_copiesAvailableMinZeroCsv_matchesValidator(
            int copiesAvailable,
            boolean expectedValid
    ) {
        Book book = new Book("Clean Code", "Robert C. Martin", "978-0132350884", copiesAvailable);
        Set<ConstraintViolation<Book>> violations = validator.validate(book);

        assertEquals(expectedValid, violations.isEmpty());
    }

    @ParameterizedTest(name = "{index}: CSV studentId={0}, studentName={1}")
    @CsvFileSource(resources = "/member1-students.csv", numLinesToSkip = 1)
    @DisplayName("addStudent accepts and trims all valid students loaded from member1-students.csv via @CsvFileSource")
    void addStudent_validCsvRows_addsAndTrimsStudents(
            String studentId,
            String studentName
    ) {
        Student student = new Student(studentId, studentName);
        service.addStudent(student);

        assertEquals(1, service.getAllStudents().size());
        Student saved = service.getAllStudents().get(0);
        assertEquals(studentId.trim(), saved.getStudentId());
        assertEquals(studentName.trim(), saved.getStudentName());
    }
}

# 📚 LibraryDesk

A full-stack library management system built with **Spring Boot 3.4.5**, **Spring Security**, **Java 21**, and a **vanilla HTML/CSS/JavaScript** frontend. LibraryDesk manages books, students, active issues, return history, overdue tracking, and late fees — backed by atomic JSON file persistence (`library.json`).

---

## Features

- **Dashboard** — live summary cards for total books, available copies, total students, active issues, and overdue count (`/api/stats`)
- **Book & Student management** — add, edit (modal), delete (confirm dialog, blocked if active issues exist), debounced search, column sorting, 10-per-page pagination, and `Low stock` / `Out of stock` badges
- **Issue & Return workflow** — searchable dropdowns, duplicate-issue prevention, configurable max active books per student (default `3`), automatic `dueDate` calculation, automatic late fee calculation (default `5.0`/day), and return history retention
- **Overdue tracking & History** — `All` / `Overdue` filter with red overdue row highlighting and a dedicated History tab for returned books
- **Authentication & RBAC** — session-based Spring Security with `ADMIN` and `LIBRARIAN` roles, BCrypt-hashed passwords, and cookie-based CSRF protection (`XSRF-TOKEN` / `X-XSRF-TOKEN`)
- **Atomic JSON persistence & migration** — temp-file + atomic move writes with in-memory rollback on save failure, corrupt-file backup (`library.json.bak`), and automatic one-time migration of legacy `issueRecords`
- **API documentation** — interactive OpenAPI / Swagger UI at `/swagger-ui.html`
- **Automated tests** — 28 JUnit 5 & `MockMvc` tests covering service rules, persistence/migration, REST endpoints, and security/CSRF

---

## Technologies Used

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Build tool | Maven |
| Backend framework | Spring Boot 3.4.5 (Web, Security, Validation) |
| API Docs | springdoc-openapi (`swagger-ui.html`) |
| Persistence | Jackson (`ObjectMapper` + `JavaTimeModule`) → `library.json` |
| Testing | JUnit 5 + Spring Boot Test (`MockMvc`) + Spring Security Test |
| Frontend | Vanilla HTML, CSS, JavaScript |
| Containers & CI | Docker, Docker Compose, GitHub Actions |

---

## Project Structure

```text
LibraryDesk
├── .github/workflows/ci.yml
├── src
│   ├── main
│   │   ├── java/com/librarydesk
│   │   │   ├── exception
│   │   │   │   ├── DuplicateException.java
│   │   │   │   ├── NotFoundException.java
│   │   │   │   └── ValidationException.java
│   │   │   ├── model
│   │   │   │   ├── Book.java
│   │   │   │   ├── IssueRecord.java
│   │   │   │   └── Student.java
│   │   │   ├── security
│   │   │   │   ├── PasswordHashGenerator.java
│   │   │   │   ├── SecurityConfig.java
│   │   │   │   └── SecurityProperties.java
│   │   │   ├── GlobalExceptionHandler.java
│   │   │   ├── Library.java
│   │   │   ├── LibraryController.java
│   │   │   ├── LibraryDeskApplication.java
│   │   │   ├── LibraryRepository.java
│   │   │   └── LibraryService.java
│   │   └── resources
│   │       ├── static
│   │       │   ├── index.html
│   │       │   ├── login.html
│   │       │   ├── script.js
│   │       │   └── style.css
│   │       └── application.properties
│   └── test
│       └── java/com/librarydesk
│           ├── LibraryControllerTest.java
│           ├── LibraryTest.java
│           └── SecurityControllerTest.java
├── .dockerignore
├── .gitignore
├── ARCHITECTURE.md
├── Dockerfile
├── docker-compose.yml
├── library.sample.json
├── pom.xml
└── README.md
```

---

## Configuration (`application.properties`)

| Property | Default | Description |
|---|---|---|
| `server.port` | `${PORT:8080}` | HTTP server port |
| `library.file-path` | `${LIBRARY_FILE_PATH:library.json}` | Path to the JSON data file |
| `library.max-books-per-student` | `3` | Maximum active issues allowed per student |
| `library.late-fee-per-day` | `5.0` | Default daily late fee |
| `library.loan-period-days` | `14` | Default loan duration in days |
| `library.security.users[i].username` | `admin`, `librarian` | Username for configured account |
| `library.security.users[i].password` | *(BCrypt hashes)* | BCrypt-encoded password |
| `library.security.users[i].role` | `ADMIN`, `LIBRARIAN` | Role (`ADMIN` or `LIBRARIAN`) |

---

## Authentication & Default Credentials

LibraryDesk uses session-based Spring Security (`POST /login`, `POST /logout`) with BCrypt-hashed passwords:

| Username | Password | Role | Permissions |
|---|---|---|---|
| `admin` | `admin123` | `ADMIN` | Full access (manage books, students, settings, issue/return, view) |
| `librarian` | `librarian123` | `LIBRARIAN` | View dashboard/lists/history and issue/return books |

### Generating a BCrypt Password Hash

```bash
mvn -q compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt
java -cp "target/classes:$(cat target/cp.txt)" com.librarydesk.security.PasswordHashGenerator yourNewPassword
```
*(On Windows PowerShell, replace `:` with `;` and `$(cat target/cp.txt)` with `$(Get-Content target/cp.txt -Raw)`.)*

---

## How to Run

### Local (Maven)
**Prerequisites:** Java 21, Maven

1. Optional seed data: copy `library.sample.json` to `library.json` if you want starter books/students (otherwise an empty `library.json` is created on first save).
2. Start the application:
   ```bash
   mvn spring-boot:run
   ```
3. Open `http://localhost:8080` (you will be redirected to `/login.html`).
4. Swagger UI is available at `http://localhost:8080/swagger-ui.html`.

### Docker Compose
```bash
docker compose up --build
```
This builds the multi-stage image (`maven:3.9.9-eclipse-temurin-21` → `eclipse-temurin:21-jre`) and persists data in `./data/library.json`.

---

## API Endpoints

All `/api/**` endpoints require authentication (returning `401` JSON if unauthenticated, `403` JSON if unauthorized or missing `X-XSRF-TOKEN` on mutating requests).

| Method | Endpoint | Roles | Description |
|---|---|---|---|
| `GET` | `/api/auth/csrf` | Public | Returns CSRF token & sets `XSRF-TOKEN` cookie |
| `GET` | `/api/auth/me` | `ADMIN`, `LIBRARIAN` | Returns current `{ username, role }` |
| `GET` | `/api/stats` | `ADMIN`, `LIBRARIAN` | Dashboard counts (`totalBooks`, `totalCopies`, `totalStudents`, `activeIssues`, `overdueCount`) |
| `GET` | `/api/books` | `ADMIN`, `LIBRARIAN` | List all books |
| `POST` | `/api/books` | `ADMIN` | Add a book (`201 Created`) |
| `PUT` | `/api/books/{isbn}` | `ADMIN` | Update a book (`200 OK`) |
| `DELETE` | `/api/books/{isbn}` | `ADMIN` | Delete a book (blocked if issued) |
| `GET` | `/api/students` | `ADMIN`, `LIBRARIAN` | List all students |
| `POST` | `/api/students` | `ADMIN` | Add a student (`201 Created`) |
| `PUT` | `/api/students/{id}` | `ADMIN` | Update a student (`200 OK`) |
| `DELETE` | `/api/students/{id}` | `ADMIN` | Delete a student (blocked if has active issues) |
| `GET` | `/api/issues` | `ADMIN`, `LIBRARIAN` | List active issue records |
| `GET` | `/api/issues/overdue` | `ADMIN`, `LIBRARIAN` | List overdue active issue records |
| `GET` | `/api/history` | `ADMIN`, `LIBRARIAN` | List returned issue records |
| `POST` | `/api/issue?isbn={isbn}&studentId={id}` | `ADMIN`, `LIBRARIAN` | Issue a book |
| `POST` | `/api/return?isbn={isbn}&studentId={id}` | `ADMIN`, `LIBRARIAN` | Return a book (`lateFee`, `daysLate`) |
| `GET` | `/api/settings` | `ADMIN`, `LIBRARIAN` | View library settings |
| `PUT` | `/api/settings` | `ADMIN` | Update `lateFeePerDay`, `loanPeriodDays`, `maxBooksPerStudent` |

**Example — Add a book (`POST /api/books`):**
```json
{
  "title": "Clean Code",
  "author": "Robert Martin",
  "isbn": "ISBN003",
  "copiesAvailable": 2
}
```
Response (`201 Created`):
```json
{
  "message": "Book added successfully",
  "book": {
    "title": "Clean Code",
    "author": "Robert Martin",
    "isbn": "ISBN003",
    "copiesAvailable": 2
  }
}
```

**Example — Return a book (`POST /api/return?isbn=ISBN001&studentId=S001`):**
Response (`200 OK`):
```json
{
  "message": "Book returned successfully",
  "lateFee": 10.0,
  "daysLate": 2
}
```

**Example — Error response (`400` / `401` / `403` / `404` / `409` / `500`):**
```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Book with this ISBN already exists."
}
```

---

## Data Migration & Recovery

- **Legacy `IssueRecord` migration**: Older `library.json` files that stored embedded `book` and `student` objects inside `issueRecords` are automatically migrated on load (`LibraryRepository.load()`): `book.isbn` → `isbn` and `student.studentId` → `studentId`.
- **Corrupt JSON recovery**: If `library.json` cannot be parsed, `LibraryRepository.load()` moves it to `library.json.bak`, logs a warning, and initializes an empty `Library`.

---

## Running Tests

```bash
mvn clean test
```

The test suite contains **28 tests**:
- `LibraryTest` (20 unit tests using `@TempDir`): business rules, trimming, duplicate/limit checks, late fees, update/delete guards, stats, legacy JSON migration, corrupt-file backup, and save-failure rollback.
- `LibraryControllerTest` (4 `MockMvc` tests): all REST endpoints, status codes (`200`, `201`, `400`, `404`, `409`), Bean Validation, and malformed JSON handling.
- `SecurityControllerTest` (4 `MockMvc` tests): public assets, `401` JSON, BCrypt form login, `ADMIN` vs `LIBRARIAN` RBAC (`403` JSON), and CSRF enforcement.

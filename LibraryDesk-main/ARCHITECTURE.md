# LibraryDesk — Architecture

This document describes the internal architecture of LibraryDesk: its layers, security model, persistence guarantees, and request flow.

---

## High-Level Overview

LibraryDesk uses a layered architecture backed by JSON file persistence (`library.json`):

```text
Browser (index.html / login.html / style.css / script.js)
            ↓  Session Cookie + X-XSRF-TOKEN (fetch)
Spring Security Filter Chain (SecurityConfig)
            ↓  Authenticated & Authorized (ADMIN / LIBRARIAN)
REST Controller   (LibraryController) + GlobalExceptionHandler
            ↓  Synchronized service calls
Service Layer     (LibraryService)
            ↓  Atomic save / load + migration
Repository        (LibraryRepository)
            ↓  Jackson ObjectMapper + atomic Files.move
library.json (with library.json.bak on corrupt recovery)
```

---

## Layer-by-Layer Breakdown

### 1. Frontend — `src/main/resources/static/`
- **`login.html`**: Static login form matching the application theme, reading `XSRF-TOKEN` (or `/api/auth/csrf`) into a hidden `_csrf` field.
- **`index.html`, `style.css`, `script.js`**: Vanilla HTML/CSS/JS SPA served by Spring Boot.
  - Uses relative `API_BASE = "/api"` and a shared `apiFetch()` helper that attaches `X-XSRF-TOKEN` on mutating requests, redirects to `/login.html` on `401`, and surfaces backend JSON errors via toast notifications.
  - Renders user data exclusively with `textContent` (no `innerHTML` with untrusted values) and encodes all URL parameters with `encodeURIComponent`.
  - Hides admin-only actions (Add/Edit/Delete Book & Student) when `/api/auth/me` reports `LIBRARIAN`.

### 2. Security — `com.librarydesk.security`
- **`SecurityProperties`**: Binds `library.security.users[*]` (`username`, `password`, `role`) from `application.properties`.
- **`SecurityConfig`**:
  - Uses `BCryptPasswordEncoder` and `InMemoryUserDetailsManager`.
  - Session-based `formLogin` (`/login.html` → `/login`) and `/logout`.
  - Cookie-based CSRF (`CookieCsrfTokenRepository.withHttpOnlyFalse()`) with `CsrfTokenRequestAttributeHandler` and `CsrfCookieFilter` so SPA `fetch` calls receive and echo `XSRF-TOKEN`.
  - Role rules: `ADMIN` + `LIBRARIAN` can read `/api/**` and `POST /api/issue` or `/api/return`; only `ADMIN` can mutate `/api/books/**`, `/api/students/**`, or `/api/settings`.
  - Custom `AuthenticationEntryPoint` and `AccessDeniedHandler` return structured JSON `401`/`403` for `/api/**` instead of HTML redirects/pages.
- **`PasswordHashGenerator`**: CLI helper for generating BCrypt hashes.

### 3. REST Controller & Exception Handling
- **`LibraryController`** (`@RestController`, `@RequestMapping("/api")`):
  - Thin HTTP layer with `@Valid` Bean Validation on request payloads (`Book`, `Student`, `BookUpdateRequest`, `StudentUpdateRequest`, `SettingsRequest`).
  - Does not call persistence directly; delegates all operations to `LibraryService`.
  - Returns JSON bodies for all endpoints with appropriate status codes (`201` on resource creation, `200` on queries/updates/deletes/issue/return).
- **`GlobalExceptionHandler`** (`@RestControllerAdvice`):
  - Maps `NotFoundException` → `404`, `DuplicateException` → `409`, `ValidationException` / `MethodArgumentNotValidException` / `HttpMessageNotReadableException` / `MissingServletRequestParameterException` → `400`, and generic `Exception` → `500` clean JSON (never exposing stack traces).

### 4. Service Layer — `LibraryService.java`
- Initializes state on startup via `@PostConstruct` (`init()`), applying configured defaults (`library.max-books-per-student`, `library.late-fee-per-day`, `library.loan-period-days`) when no persisted file exists.
- All public methods are `synchronized` for thread-safe in-memory state and serialized disk writes.
- Enforces all business rules:
  - Trims and validates non-blank `title`, `author`, `isbn`, `studentId`, `studentName`, and `copiesAvailable >= 0`.
  - Prevents duplicate ISBNs, duplicate student IDs, and issuing the same book to the same student twice.
  - Enforces configurable max active books per student (default `3`).
  - Moves returned `IssueRecord` entries into `history` with `returnedDate` populated.
  - Blocks deleting books/students with active issues.
- **Transactional rollback**: Every mutating method persists via `saveOrRollback(...)`; if `LibraryRepository.save()` throws an `IOException`, the in-memory mutation is reverted before rethrowing.

### 5. Repository — `LibraryRepository.java`
- Uses Jackson `ObjectMapper` with `JavaTimeModule` (ISO-8601 dates, `WRITE_DATES_AS_TIMESTAMPS` disabled).
- **Atomic writes**: Serializes to a temporary file in the target directory (`Files.createTempFile`), then atomically replaces the target using `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` (falling back to `REPLACE_EXISTING` if the filesystem does not support atomic moves).
- **Legacy migration**: On `load()`, inspects `issueRecords` as a `JsonNode` tree; if legacy embedded `book` or `student` objects are found, extracts `isbn` and `studentId` and removes the embedded objects before deserializing `Library`.
- **Corrupt file recovery**: If `load()` encounters invalid JSON, it moves the corrupt file to `<filePath>.bak`, logs a warning, and returns an empty `Library`.

### 6. Data Models — `com.librarydesk.model` & `Library`
- **`Book`**: `title`, `author`, `isbn`, `copiesAvailable` (with Jakarta Bean Validation annotations).
- **`Student`**: `studentId`, `studentName` (with Jakarta Bean Validation annotations).
- **`IssueRecord`**: `isbn`, `studentId`, `issueDate`, `dueDate`, `returnedDate` (`null` while active).
- **`Library`**: `books`, `students`, `issueRecords` (active), `history` (returned), `lateFeePerDay`, `loanPeriodDays`.

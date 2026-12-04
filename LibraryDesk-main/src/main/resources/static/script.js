const API_BASE = "/api";
const PAGE_SIZE = 10;
const ACTIVE_TAB_KEY = "librarydesk.activeTab";

// ---------- STATE ----------
const state = {
    currentUser: null,
    books: [],
    students: [],
    issues: [],
    history: [],
    bookSearch: "",
    studentSearch: "",
    booksSort: { key: "title", dir: "asc" },
    studentsSort: { key: "studentId", dir: "asc" },
    booksPage: 1,
    studentsPage: 1,
    recordsFilter: "all"
};

function isAdmin() {
    return state.currentUser?.role === "ADMIN";
}

function getCookie(name) {
    const match = document.cookie.split("; ").find(row => row.startsWith(name + "="));
    return match ? decodeURIComponent(match.split("=")[1]) : "";
}

// ---------- SAFE HELPERS ----------
function escapeHtml(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

function debounce(fn, delayMs) {
    let timer = null;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), delayMs);
    };
}

async function apiFetch(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = { Accept: "application/json", ...(options.headers || {}) };
    if (options.body !== undefined && !headers["Content-Type"]) {
        headers["Content-Type"] = "application/json";
    }

    if (["POST", "PUT", "DELETE", "PATCH"].includes(method)) {
        let csrfToken = getCookie("XSRF-TOKEN");
        if (!csrfToken) {
            await fetch(`${API_BASE}/auth/csrf`, { credentials: "same-origin" }).catch(() => {});
            csrfToken = getCookie("XSRF-TOKEN");
        }
        if (csrfToken) {
            headers["X-XSRF-TOKEN"] = csrfToken;
        }
    }

    let response;
    try {
        response = await fetch(`${API_BASE}${path}`, {
            ...options,
            headers,
            credentials: "same-origin"
        });
    } catch (err) {
        throw new Error("Network error: unable to reach server.");
    }

    if (response.status === 401) {
        window.location.href = "/login.html";
        throw new Error("Authentication required.");
    }

    const text = await response.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch {
            data = null;
        }
    }

    if (!response.ok) {
        const msg = data?.message || data?.error || `Request failed (${response.status})`;
        throw new Error(msg);
    }

    return data;
}

function showToast(message, type = "info") {
    const container = document.getElementById("toastContainer");
    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
        toast.remove();
    }, 3500);
}

async function withBusyButton(btn, fn) {
    if (!btn) return fn();
    const originalText = btn.textContent;
    btn.disabled = true;
    btn.textContent = "Working...";
    try {
        return await fn();
    } finally {
        btn.disabled = false;
        btn.textContent = originalText;
    }
}

function createCell(label, text) {
    const td = document.createElement("td");
    td.dataset.label = label;
    td.textContent = text ?? "";
    return td;
}

function createBadge(text, variant) {
    const span = document.createElement("span");
    span.className = `badge badge-${variant}`;
    span.textContent = text;
    return span;
}

function setLoadingRow(tbody, colSpan, message = "Loading...") {
    tbody.replaceChildren();
    const tr = document.createElement("tr");
    const td = document.createElement("td");
    td.colSpan = colSpan;
    td.className = "empty-state";
    td.textContent = message;
    tr.appendChild(td);
    tbody.appendChild(tr);
}

function setEmptyRow(tbody, colSpan, message) {
    setLoadingRow(tbody, colSpan, message);
}

// ---------- TABS & KEYBOARD NAV ----------
const tabButtons = Array.from(document.querySelectorAll(".tab-btn"));
const tabSections = Array.from(document.querySelectorAll(".tab-section"));

function activateTab(tabName) {
    const targetBtn = tabButtons.find(b => b.dataset.tab === tabName) || tabButtons[0];
    const resolvedTab = targetBtn.dataset.tab;

    tabButtons.forEach(btn => {
        const active = btn.dataset.tab === resolvedTab;
        btn.classList.toggle("active", active);
        btn.setAttribute("aria-selected", String(active));
        btn.tabIndex = active ? 0 : -1;
    });

    tabSections.forEach(section => {
        section.classList.toggle("active", section.id === resolvedTab);
    });

    localStorage.setItem(ACTIVE_TAB_KEY, resolvedTab);

    if (resolvedTab === "dashboard") loadStats();
    if (resolvedTab === "books") loadBooks();
    if (resolvedTab === "students") loadStudents();
    if (resolvedTab === "issue") loadIssueDropdowns();
    if (resolvedTab === "return") loadReturnDropdowns();
    if (resolvedTab === "records") loadRecords();
    if (resolvedTab === "history") loadHistory();
}

tabButtons.forEach((btn, index) => {
    btn.addEventListener("click", () => activateTab(btn.dataset.tab));
    btn.addEventListener("keydown", (e) => {
        if (e.key === "ArrowRight" || e.key === "ArrowLeft") {
            e.preventDefault();
            const dir = e.key === "ArrowRight" ? 1 : -1;
            const nextIndex = (index + dir + tabButtons.length) % tabButtons.length;
            tabButtons[nextIndex].focus();
            activateTab(tabButtons[nextIndex].dataset.tab);
        }
    });
});

// ---------- DASHBOARD ----------
async function loadStats() {
    try {
        const stats = await apiFetch("/stats");
        document.getElementById("statTotalBooks").textContent = stats.totalBooks ?? 0;
        document.getElementById("statTotalCopies").textContent = stats.totalCopies ?? 0;
        document.getElementById("statTotalStudents").textContent = stats.totalStudents ?? 0;
        document.getElementById("statActiveIssues").textContent = stats.activeIssues ?? 0;
        document.getElementById("statOverdueCount").textContent = stats.overdueCount ?? 0;
    } catch (err) {
        showToast(err.message, "error");
    }
}

document.getElementById("refreshDashboardBtn").addEventListener("click", loadStats);

// ---------- SORTING & PAGINATION HELPERS ----------
function sortItems(items, sortState) {
    const { key, dir } = sortState;
    const factor = dir === "asc" ? 1 : -1;
    return [...items].sort((a, b) => {
        const av = a[key];
        const bv = b[key];
        if (typeof av === "number" && typeof bv === "number") {
            return (av - bv) * factor;
        }
        return String(av ?? "").localeCompare(String(bv ?? ""), undefined, { sensitivity: "base" }) * factor;
    });
}

function updateSortIndicators(tableName, sortState) {
    document.querySelectorAll(`th.sortable[data-table="${tableName}"]`).forEach(th => {
        const indicator = th.querySelector(".sort-indicator");
        if (th.dataset.sort === sortState.key) {
            th.setAttribute("aria-sort", sortState.dir === "asc" ? "ascending" : "descending");
            indicator.textContent = sortState.dir === "asc" ? "▲" : "▼";
        } else {
            th.setAttribute("aria-sort", "none");
            indicator.textContent = "";
        }
    });
}

function renderPagination(containerId, totalItems, currentPage, onPageChange) {
    const container = document.getElementById(containerId);
    container.replaceChildren();

    const totalPages = Math.max(1, Math.ceil(totalItems / PAGE_SIZE));
    if (totalItems <= PAGE_SIZE) {
        return;
    }

    const info = document.createElement("span");
    info.textContent = `Page ${currentPage} of ${totalPages} (${totalItems} items)`;

    const controls = document.createElement("div");
    controls.className = "pagination-controls";

    const prevBtn = document.createElement("button");
    prevBtn.type = "button";
    prevBtn.className = "btn-secondary btn-sm";
    prevBtn.textContent = "Previous";
    prevBtn.disabled = currentPage <= 1;
    prevBtn.addEventListener("click", () => onPageChange(currentPage - 1));

    const nextBtn = document.createElement("button");
    nextBtn.type = "button";
    nextBtn.className = "btn-secondary btn-sm";
    nextBtn.textContent = "Next";
    nextBtn.disabled = currentPage >= totalPages;
    nextBtn.addEventListener("click", () => onPageChange(currentPage + 1));

    controls.append(prevBtn, nextBtn);
    container.append(info, controls);
}

document.querySelectorAll("th.sortable").forEach(th => {
    const toggleSort = () => {
        const tableName = th.dataset.table;
        const sortKey = th.dataset.sort;
        const sortState = tableName === "books" ? state.booksSort : state.studentsSort;

        if (sortState.key === sortKey) {
            sortState.dir = sortState.dir === "asc" ? "desc" : "asc";
        } else {
            sortState.key = sortKey;
            sortState.dir = "asc";
        }

        if (tableName === "books") {
            state.booksPage = 1;
            renderBooks();
        } else {
            state.studentsPage = 1;
            renderStudents();
        }
    };

    th.addEventListener("click", toggleSort);
    th.addEventListener("keydown", (e) => {
        if (e.key === "Enter" || e.key === " ") {
            e.preventDefault();
            toggleSort();
        }
    });
});

// ---------- BOOKS ----------
async function loadBooks() {
    const tbody = document.getElementById("booksTableBody");
    setLoadingRow(tbody, 5);
    try {
        state.books = await apiFetch("/books");
        renderBooks();
    } catch (err) {
        setEmptyRow(tbody, 5, "Failed to load books.");
        showToast(err.message, "error");
    }
}

function renderBooks() {
    const tbody = document.getElementById("booksTableBody");
    tbody.replaceChildren();
    updateSortIndicators("books", state.booksSort);

    const query = state.bookSearch.toLowerCase();
    const filtered = state.books.filter(book =>
        book.title.toLowerCase().includes(query) ||
        book.author.toLowerCase().includes(query) ||
        book.isbn.toLowerCase().includes(query)
    );

    const sorted = sortItems(filtered, state.booksSort);
    const totalPages = Math.max(1, Math.ceil(sorted.length / PAGE_SIZE));
    if (state.booksPage > totalPages) state.booksPage = totalPages;

    const start = (state.booksPage - 1) * PAGE_SIZE;
    const pageItems = sorted.slice(start, start + PAGE_SIZE);

    if (pageItems.length === 0) {
        setEmptyRow(tbody, 5, "No books found.");
        renderPagination("booksPagination", 0, 1, () => {});
        return;
    }

    pageItems.forEach(book => {
        const tr = document.createElement("tr");
        tr.appendChild(createCell("Title", book.title));
        tr.appendChild(createCell("Author", book.author));
        tr.appendChild(createCell("ISBN", book.isbn));

        const copiesTd = createCell("Copies Available", String(book.copiesAvailable));
        if (book.copiesAvailable === 0) {
            copiesTd.appendChild(createBadge("Out of stock", "danger"));
        } else if (book.copiesAvailable <= 1) {
            copiesTd.appendChild(createBadge("Low stock", "warning"));
        }
        tr.appendChild(copiesTd);

        const actionsTd = document.createElement("td");
        actionsTd.dataset.label = "Actions";
        if (isAdmin()) {
            const actionGroup = document.createElement("div");
            actionGroup.className = "action-group";

            const editBtn = document.createElement("button");
            editBtn.type = "button";
            editBtn.className = "btn-secondary btn-sm";
            editBtn.textContent = "Edit";
            editBtn.addEventListener("click", () => openEditBookModal(book));

            const deleteBtn = document.createElement("button");
            deleteBtn.type = "button";
            deleteBtn.className = "btn-danger btn-sm";
            deleteBtn.textContent = "Delete";
            deleteBtn.addEventListener("click", () => confirmDeleteBook(book));

            actionGroup.append(editBtn, deleteBtn);
            actionsTd.appendChild(actionGroup);
        } else {
            actionsTd.textContent = "View only";
        }
        tr.appendChild(actionsTd);

        tbody.appendChild(tr);
    });

    renderPagination("booksPagination", sorted.length, state.booksPage, (newPage) => {
        state.booksPage = newPage;
        renderBooks();
    });
}

document.getElementById("bookSearchInput").addEventListener("input", debounce((e) => {
    state.bookSearch = e.target.value.trim();
    state.booksPage = 1;
    renderBooks();
}, 250));

document.getElementById("showAddBookForm").addEventListener("click", () => {
    document.getElementById("addBookForm").classList.toggle("hidden");
});

document.getElementById("cancelAddBook").addEventListener("click", () => {
    document.getElementById("addBookForm").classList.add("hidden");
});

document.getElementById("addBookForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const title = document.getElementById("bookTitle").value.trim();
    const author = document.getElementById("bookAuthor").value.trim();
    const isbn = document.getElementById("bookIsbn").value.trim();
    const copiesAvailable = Number.parseInt(document.getElementById("bookCopies").value, 10);

    if (!title || !author || !isbn || Number.isNaN(copiesAvailable) || copiesAvailable < 0) {
        showToast("Please fill in all book fields with valid values.", "error");
        return;
    }

    const submitBtn = document.getElementById("submitAddBook");
    await withBusyButton(submitBtn, async () => {
        try {
            const res = await apiFetch("/books", {
                method: "POST",
                body: JSON.stringify({ title, author, isbn, copiesAvailable })
            });
            showToast(res?.message || "Book added successfully!", "success");
            e.target.reset();
            e.target.classList.add("hidden");
            await loadBooks();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
});

// ---------- STUDENTS ----------
async function loadStudents() {
    const tbody = document.getElementById("studentsTableBody");
    setLoadingRow(tbody, 3);
    try {
        state.students = await apiFetch("/students");
        renderStudents();
    } catch (err) {
        setEmptyRow(tbody, 3, "Failed to load students.");
        showToast(err.message, "error");
    }
}

function renderStudents() {
    const tbody = document.getElementById("studentsTableBody");
    tbody.replaceChildren();
    updateSortIndicators("students", state.studentsSort);

    const query = state.studentSearch.toLowerCase();
    const filtered = state.students.filter(student =>
        student.studentId.toLowerCase().includes(query) ||
        student.studentName.toLowerCase().includes(query)
    );

    const sorted = sortItems(filtered, state.studentsSort);
    const totalPages = Math.max(1, Math.ceil(sorted.length / PAGE_SIZE));
    if (state.studentsPage > totalPages) state.studentsPage = totalPages;

    const start = (state.studentsPage - 1) * PAGE_SIZE;
    const pageItems = sorted.slice(start, start + PAGE_SIZE);

    if (pageItems.length === 0) {
        setEmptyRow(tbody, 3, "No students found.");
        renderPagination("studentsPagination", 0, 1, () => {});
        return;
    }

    pageItems.forEach(student => {
        const tr = document.createElement("tr");
        tr.appendChild(createCell("Student ID", student.studentId));
        tr.appendChild(createCell("Student Name", student.studentName));

        const actionsTd = document.createElement("td");
        actionsTd.dataset.label = "Actions";
        if (isAdmin()) {
            const actionGroup = document.createElement("div");
            actionGroup.className = "action-group";

            const editBtn = document.createElement("button");
            editBtn.type = "button";
            editBtn.className = "btn-secondary btn-sm";
            editBtn.textContent = "Edit";
            editBtn.addEventListener("click", () => openEditStudentModal(student));

            const deleteBtn = document.createElement("button");
            deleteBtn.type = "button";
            deleteBtn.className = "btn-danger btn-sm";
            deleteBtn.textContent = "Delete";
            deleteBtn.addEventListener("click", () => confirmDeleteStudent(student));

            actionGroup.append(editBtn, deleteBtn);
            actionsTd.appendChild(actionGroup);
        } else {
            actionsTd.textContent = "View only";
        }
        tr.appendChild(actionsTd);

        tbody.appendChild(tr);
    });

    renderPagination("studentsPagination", sorted.length, state.studentsPage, (newPage) => {
        state.studentsPage = newPage;
        renderStudents();
    });
}

document.getElementById("studentSearchInput").addEventListener("input", debounce((e) => {
    state.studentSearch = e.target.value.trim();
    state.studentsPage = 1;
    renderStudents();
}, 250));

document.getElementById("showAddStudentForm").addEventListener("click", () => {
    document.getElementById("addStudentForm").classList.toggle("hidden");
});

document.getElementById("cancelAddStudent").addEventListener("click", () => {
    document.getElementById("addStudentForm").classList.add("hidden");
});

document.getElementById("addStudentForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const studentId = document.getElementById("studentIdInput").value.trim();
    const studentName = document.getElementById("studentNameInput").value.trim();

    if (!studentId || !studentName) {
        showToast("Please fill in both student fields.", "error");
        return;
    }

    const submitBtn = document.getElementById("submitAddStudent");
    await withBusyButton(submitBtn, async () => {
        try {
            const res = await apiFetch("/students", {
                method: "POST",
                body: JSON.stringify({ studentId, studentName })
            });
            showToast(res?.message || "Student added successfully!", "success");
            e.target.reset();
            e.target.classList.add("hidden");
            await loadStudents();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
});

// ---------- MODALS (EDIT & CONFIRM) ----------
const editModal = document.getElementById("editModal");
const editModalForm = document.getElementById("editModalForm");
const editModalFields = document.getElementById("editModalFields");
const editModalTitle = document.getElementById("editModalTitle");
let editSubmitHandler = null;

function openModalField(id, label, type, value, extraAttrs = {}) {
    const lbl = document.createElement("label");
    lbl.className = "field-label";
    lbl.htmlFor = id;
    lbl.textContent = label;

    const input = document.createElement("input");
    input.id = id;
    input.type = type;
    input.value = value ?? "";
    input.required = true;
    Object.entries(extraAttrs).forEach(([k, v]) => {
        input[k] = v;
    });

    editModalFields.append(lbl, input);
    return input;
}

function closeEditModal() {
    editModal.classList.add("hidden");
    editSubmitHandler = null;
}

function openEditBookModal(book) {
    editModalTitle.textContent = `Edit Book (${book.isbn})`;
    editModalFields.replaceChildren();
    const titleInput = openModalField("editBookTitle", "Title", "text", book.title);
    const authorInput = openModalField("editBookAuthor", "Author", "text", book.author);
    const copiesInput = openModalField("editBookCopies", "Copies Available", "number", book.copiesAvailable, { min: "0" });

    editSubmitHandler = async () => {
        const title = titleInput.value.trim();
        const author = authorInput.value.trim();
        const copiesAvailable = Number.parseInt(copiesInput.value, 10);
        if (!title || !author || Number.isNaN(copiesAvailable) || copiesAvailable < 0) {
            showToast("Please enter valid book details.", "error");
            return;
        }
        const saveBtn = document.getElementById("editModalSave");
        await withBusyButton(saveBtn, async () => {
            try {
                const res = await apiFetch(`/books/${encodeURIComponent(book.isbn)}`, {
                    method: "PUT",
                    body: JSON.stringify({ title, author, copiesAvailable })
                });
                showToast(res?.message || "Book updated!", "success");
                closeEditModal();
                await loadBooks();
            } catch (err) {
                showToast(err.message, "error");
            }
        });
    };

    editModal.classList.remove("hidden");
    titleInput.focus();
}

function openEditStudentModal(student) {
    editModalTitle.textContent = `Edit Student (${student.studentId})`;
    editModalFields.replaceChildren();
    const nameInput = openModalField("editStudentName", "Student Name", "text", student.studentName);

    editSubmitHandler = async () => {
        const studentName = nameInput.value.trim();
        if (!studentName) {
            showToast("Student name cannot be empty.", "error");
            return;
        }
        const saveBtn = document.getElementById("editModalSave");
        await withBusyButton(saveBtn, async () => {
            try {
                const res = await apiFetch(`/students/${encodeURIComponent(student.studentId)}`, {
                    method: "PUT",
                    body: JSON.stringify({ studentName })
                });
                showToast(res?.message || "Student updated!", "success");
                closeEditModal();
                await loadStudents();
            } catch (err) {
                showToast(err.message, "error");
            }
        });
    };

    editModal.classList.remove("hidden");
    nameInput.focus();
}

editModalForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (editSubmitHandler) await editSubmitHandler();
});
document.getElementById("editModalCancel").addEventListener("click", closeEditModal);

const confirmModal = document.getElementById("confirmModal");
let confirmHandler = null;

function openConfirmModal(message, onConfirm) {
    document.getElementById("confirmModalMessage").textContent = message;
    confirmHandler = onConfirm;
    confirmModal.classList.remove("hidden");
    document.getElementById("confirmModalOk").focus();
}

function closeConfirmModal() {
    confirmModal.classList.add("hidden");
    confirmHandler = null;
}

document.getElementById("confirmModalCancel").addEventListener("click", closeConfirmModal);
document.getElementById("confirmModalOk").addEventListener("click", async () => {
    if (!confirmHandler) return;
    const okBtn = document.getElementById("confirmModalOk");
    await withBusyButton(okBtn, async () => {
        await confirmHandler();
        closeConfirmModal();
    });
});

document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
        if (!editModal.classList.contains("hidden")) closeEditModal();
        if (!confirmModal.classList.contains("hidden")) closeConfirmModal();
    }
});

function confirmDeleteBook(book) {
    openConfirmModal(`Delete "${book.title}" (${book.isbn})?`, async () => {
        try {
            const res = await apiFetch(`/books/${encodeURIComponent(book.isbn)}`, { method: "DELETE" });
            showToast(res?.message || "Book deleted.", "success");
            await loadBooks();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
}

function confirmDeleteStudent(student) {
    openConfirmModal(`Delete student "${student.studentName}" (${student.studentId})?`, async () => {
        try {
            const res = await apiFetch(`/students/${encodeURIComponent(student.studentId)}`, { method: "DELETE" });
            showToast(res?.message || "Student deleted.", "success");
            await loadStudents();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
}

// ---------- ISSUE & RETURN DROPDOWNS ----------
async function ensureReferenceData() {
    const [books, students, issues] = await Promise.all([
        apiFetch("/books"),
        apiFetch("/students"),
        apiFetch("/issues")
    ]);
    state.books = books;
    state.students = students;
    state.issues = issues;
}

function populateDatalist(datalistId, items, valueFn, labelFn) {
    const dl = document.getElementById(datalistId);
    dl.replaceChildren();
    items.forEach(item => {
        const opt = document.createElement("option");
        opt.value = valueFn(item);
        opt.textContent = labelFn(item);
        dl.appendChild(opt);
    });
}

async function loadIssueDropdowns() {
    try {
        await ensureReferenceData();
        populateDatalist(
            "issueBooksList",
            state.books,
            b => b.isbn,
            b => `${b.title} (${b.isbn}) - ${b.copiesAvailable} copies`
        );
        populateDatalist(
            "issueStudentsList",
            state.students,
            s => s.studentId,
            s => `${s.studentName} (${s.studentId})`
        );
    } catch (err) {
        showToast(err.message, "error");
    }
}

async function loadReturnDropdowns() {
    try {
        await ensureReferenceData();
        populateDatalist(
            "returnStudentsList",
            state.students,
            s => s.studentId,
            s => `${s.studentName} (${s.studentId})`
        );
        updateReturnBooksForStudent();
    } catch (err) {
        showToast(err.message, "error");
    }
}

function updateReturnBooksForStudent() {
    const studentId = document.getElementById("returnStudentId").value.trim();
    const helper = document.getElementById("returnBookHelper");
    const bookMap = new Map(state.books.map(b => [b.isbn, b]));

    if (!studentId) {
        populateDatalist("returnBooksList", [], b => b.isbn, b => b.title);
        helper.textContent = "Pick a student to see their currently issued books.";
        return;
    }

    const studentIssues = state.issues.filter(r => r.studentId === studentId);
    if (studentIssues.length === 0) {
        populateDatalist("returnBooksList", [], b => b.isbn, b => b.title);
        helper.textContent = "This student has no active issued books.";
        return;
    }

    populateDatalist(
        "returnBooksList",
        studentIssues,
        r => r.isbn,
        r => {
            const book = bookMap.get(r.isbn);
            const title = book ? book.title : r.isbn;
            return `${title} (${r.isbn}) - Due ${r.dueDate}`;
        }
    );
    helper.textContent = `${studentIssues.length} active issued book(s) found for ${studentId}.`;
}

document.getElementById("returnStudentId").addEventListener("input", updateReturnBooksForStudent);

function showResultCard(cardId, title, lines) {
    const card = document.getElementById(cardId);
    card.replaceChildren();
    const heading = document.createElement("h4");
    heading.textContent = title;
    card.appendChild(heading);
    lines.forEach(line => {
        const p = document.createElement("p");
        p.textContent = line;
        card.appendChild(p);
    });
    card.classList.remove("hidden");
}

document.getElementById("issueForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const isbn = document.getElementById("issueIsbn").value.trim();
    const studentId = document.getElementById("issueStudentId").value.trim();
    if (!isbn || !studentId) {
        showToast("Please select both a book and a student.", "error");
        return;
    }

    const submitBtn = document.getElementById("submitIssue");
    await withBusyButton(submitBtn, async () => {
        try {
            const data = await apiFetch(
                `/issue?isbn=${encodeURIComponent(isbn)}&studentId=${encodeURIComponent(studentId)}`,
                { method: "POST" }
            );
            showToast(data?.message || "Book issued successfully!", "success");
            const rec = data?.issueRecord;
            showResultCard("issueResultCard", "Book Issued", [
                `Book ISBN: ${rec?.isbn ?? isbn}`,
                `Student ID: ${rec?.studentId ?? studentId}`,
                `Issue Date: ${rec?.issueDate ?? "Today"}`,
                `Due Date: ${rec?.dueDate ?? "—"}`
            ]);
            e.target.reset();
            await loadIssueDropdowns();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
});

document.getElementById("returnForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const isbn = document.getElementById("returnIsbn").value.trim();
    const studentId = document.getElementById("returnStudentId").value.trim();
    if (!isbn || !studentId) {
        showToast("Please select both a student and an issued book.", "error");
        return;
    }

    const submitBtn = document.getElementById("submitReturn");
    await withBusyButton(submitBtn, async () => {
        try {
            const data = await apiFetch(
                `/return?isbn=${encodeURIComponent(isbn)}&studentId=${encodeURIComponent(studentId)}`,
                { method: "POST" }
            );
            const lateFee = data?.lateFee ?? 0;
            const daysLate = data?.daysLate ?? 0;
            const feeText = daysLate > 0
                ? `Late fee: ৳${lateFee} for ${daysLate} day${daysLate === 1 ? "" : "s"}`
                : "Returned on time — Late fee: ৳0";

            showToast(data?.message || "Book returned successfully!", "success");
            showResultCard("returnResultCard", "Book Returned", [
                `Book ISBN: ${isbn}`,
                `Student ID: ${studentId}`,
                feeText
            ]);
            e.target.reset();
            await loadReturnDropdowns();
        } catch (err) {
            showToast(err.message, "error");
        }
    });
});

// ---------- ISSUE RECORDS & HISTORY ----------
function daysBetweenDueAndToday(dueDateStr) {
    if (!dueDateStr) return 0;
    const today = new Date();
    const todayUtc = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
    const [y, m, d] = dueDateStr.split("-").map(Number);
    const dueUtc = Date.UTC(y, m - 1, d);
    return Math.floor((todayUtc - dueUtc) / 86400000);
}

async function loadRecords() {
    const tbody = document.getElementById("recordsTableBody");
    setLoadingRow(tbody, 6);
    try {
        const endpoint = state.recordsFilter === "overdue" ? "/issues/overdue" : "/issues";
        const [records, books, students] = await Promise.all([
            apiFetch(endpoint),
            apiFetch("/books"),
            apiFetch("/students")
        ]);
        state.books = books;
        state.students = students;
        state.issues = records;

        const bookMap = new Map(books.map(b => [b.isbn, b]));
        const studentMap = new Map(students.map(s => [s.studentId, s]));

        tbody.replaceChildren();
        if (records.length === 0) {
            setEmptyRow(
                tbody,
                6,
                state.recordsFilter === "overdue" ? "No overdue books." : "No active issue records."
            );
            return;
        }

        records.forEach(record => {
            const book = bookMap.get(record.isbn);
            const student = studentMap.get(record.studentId);
            const daysOverdue = daysBetweenDueAndToday(record.dueDate);

            const tr = document.createElement("tr");
            if (daysOverdue > 0) {
                tr.classList.add("row-overdue");
            }

            tr.appendChild(createCell("Book Title", book ? book.title : record.isbn));
            tr.appendChild(createCell("ISBN", record.isbn));
            tr.appendChild(createCell("Student", student ? `${student.studentName} (${record.studentId})` : record.studentId));
            tr.appendChild(createCell("Issue Date", record.issueDate));
            tr.appendChild(createCell("Due Date", record.dueDate));

            const statusTd = document.createElement("td");
            statusTd.dataset.label = "Status";
            if (daysOverdue > 0) {
                statusTd.appendChild(createBadge(`${daysOverdue} day${daysOverdue === 1 ? "" : "s"} overdue`, "danger"));
            } else {
                statusTd.appendChild(createBadge("Active", "success"));
            }
            tr.appendChild(statusTd);

            tbody.appendChild(tr);
        });
    } catch (err) {
        setEmptyRow(tbody, 6, "Failed to load issue records.");
        showToast(err.message, "error");
    }
}

document.getElementById("filterAllRecords").addEventListener("click", () => {
    state.recordsFilter = "all";
    document.getElementById("filterAllRecords").classList.add("active");
    document.getElementById("filterOverdueRecords").classList.remove("active");
    loadRecords();
});

document.getElementById("filterOverdueRecords").addEventListener("click", () => {
    state.recordsFilter = "overdue";
    document.getElementById("filterOverdueRecords").classList.add("active");
    document.getElementById("filterAllRecords").classList.remove("active");
    loadRecords();
});

async function loadHistory() {
    const tbody = document.getElementById("historyTableBody");
    setLoadingRow(tbody, 6);
    try {
        const [history, books, students] = await Promise.all([
            apiFetch("/history"),
            apiFetch("/books"),
            apiFetch("/students")
        ]);
        const bookMap = new Map(books.map(b => [b.isbn, b]));
        const studentMap = new Map(students.map(s => [s.studentId, s]));

        tbody.replaceChildren();
        if (history.length === 0) {
            setEmptyRow(tbody, 6, "No return history yet.");
            return;
        }

        [...history].reverse().forEach(record => {
            const book = bookMap.get(record.isbn);
            const student = studentMap.get(record.studentId);
            const tr = document.createElement("tr");
            tr.appendChild(createCell("Book Title", book ? book.title : record.isbn));
            tr.appendChild(createCell("ISBN", record.isbn));
            tr.appendChild(createCell("Student", student ? `${student.studentName} (${record.studentId})` : record.studentId));
            tr.appendChild(createCell("Issue Date", record.issueDate));
            tr.appendChild(createCell("Due Date", record.dueDate));
            tr.appendChild(createCell("Returned Date", record.returnedDate ?? "—"));
            tbody.appendChild(tr);
        });
    } catch (err) {
        setEmptyRow(tbody, 6, "Failed to load history.");
        showToast(err.message, "error");
    }
}

// ---------- AUTH & INITIAL LOAD ----------
document.getElementById("logoutBtn").addEventListener("click", async () => {
    let csrfToken = getCookie("XSRF-TOKEN");
    if (!csrfToken) {
        await fetch(`${API_BASE}/auth/csrf`, { credentials: "same-origin" }).catch(() => {});
        csrfToken = getCookie("XSRF-TOKEN");
    }
    const headers = csrfToken ? { "X-XSRF-TOKEN": csrfToken } : {};
    await fetch("/logout", { method: "POST", headers, credentials: "same-origin" }).catch(() => {});
    window.location.href = "/login.html?logout=true";
});

async function initApp() {
    try {
        state.currentUser = await apiFetch("/auth/me");
        const badge = document.getElementById("currentUserBadge");
        badge.textContent = `${state.currentUser.username} (${state.currentUser.role})`;
        badge.classList.remove("hidden");

        if (!isAdmin()) {
            document.getElementById("showAddBookForm").classList.add("hidden");
            document.getElementById("showAddStudentForm").classList.add("hidden");
        }

        const savedTab = localStorage.getItem(ACTIVE_TAB_KEY) || "dashboard";
        activateTab(savedTab);
    } catch {
        // apiFetch already handles 401 redirect
    }
}

initApp();

package com.librarydesk.model;

import java.time.LocalDate;

public class IssueRecord {

    private String isbn;
    private String studentId;
    private LocalDate issueDate;
    private LocalDate dueDate;
    private LocalDate returnedDate;

    public IssueRecord() {
    }

    public IssueRecord(String isbn, String studentId, LocalDate issueDate, LocalDate dueDate) {
        this(isbn, studentId, issueDate, dueDate, null);
    }

    public IssueRecord(String isbn, String studentId, LocalDate issueDate, LocalDate dueDate, LocalDate returnedDate) {
        this.isbn = isbn;
        this.studentId = studentId;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.returnedDate = returnedDate;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(LocalDate issueDate) {
        this.issueDate = issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public LocalDate getReturnedDate() {
        return returnedDate;
    }

    public void setReturnedDate(LocalDate returnedDate) {
        this.returnedDate = returnedDate;
    }

    @Override
    public String toString() {
        return "IssueRecord{" +
                "isbn='" + isbn + '\'' +
                ", studentId='" + studentId + '\'' +
                ", issueDate=" + issueDate +
                ", dueDate=" + dueDate +
                ", returnedDate=" + returnedDate +
                '}';
    }
}

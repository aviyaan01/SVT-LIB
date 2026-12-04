package com.librarydesk.model;

import jakarta.validation.constraints.NotBlank;

public class Student {

    @NotBlank(message = "Student ID cannot be empty.")
    private String studentId;

    @NotBlank(message = "Student name cannot be empty.")
    private String studentName;

    public Student() {
    }

    public Student(String studentId, String studentName) {
        this.studentId = studentId;
        this.studentName = studentName;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    @Override
    public String toString() {
        return "Student{" +
                "studentId='" + studentId + '\'' +
                ", studentName='" + studentName + '\'' +
                '}';
    }
}

package com.libralends.model;

import java.util.Objects;

public final class Student {

    private final String studentId;
    private String firstName;
    private String lastName;
    private String course;
    private String contactNo;

    public Student(String studentId, String firstName, String lastName, String course, String contactNo) {
        this.studentId = requireNonBlank(studentId, "studentId");
        this.firstName = requireNonBlank(firstName, "firstName");
        this.lastName = requireNonBlank(lastName, "lastName");
        this.course = requireNonBlank(course, "course");
        this.contactNo = requireNonBlank(contactNo, "contactNo");
    }

    public String getStudentId() {
        return studentId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getCourse() {
        return course;
    }

    public String getContactNo() {
        return contactNo;
    }

    public void setFirstName(String firstName) {
        this.firstName = requireNonBlank(firstName, "firstName");
    }

    public void setLastName(String lastName) {
        this.lastName = requireNonBlank(lastName, "lastName");
    }

    public void setCourse(String course) {
        this.course = requireNonBlank(course, "course");
    }

    public void setContactNo(String contactNo) {
        this.contactNo = requireNonBlank(contactNo, "contactNo");
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    private static String requireNonBlank(String value, String fieldName) {
        Objects.requireNonNull(value, fieldName + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof Student)) {
            return false;
        }

        Student other = (Student) obj;

        return this.studentId.equals(other.studentId);
    }

    @Override
    public int hashCode() {
        return studentId.hashCode();
    }

    @Override
    public String toString() {
        return studentId + " - " + getFullName();
    }

}

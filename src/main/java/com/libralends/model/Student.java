package com.libralends.model;

public final class Student {

    private final String studentId;
    private String firstName;
    private String lastName;
    private String course;
    private String contactNo;

    public Student(String studentId, String firstName, String lastName, String course, String contactNo) {
        this.studentId = studentId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.course = course;
        this.contactNo = contactNo;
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
        this.firstName = firstName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public void setCourse(String course) {
        this.course = course;
    }

    public void setContactNo(String contactNo) {
        this.contactNo = contactNo;
    }
}

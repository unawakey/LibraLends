/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.libralends.model;

/**
 *
 * @author k
 */

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class StudentTest {

    private Student student;

    @BeforeEach
    void setUp() {
        student = new Student(
                "S001", "Juan", "Dela Cruz",
                "BSIT", "09123456789"
        );
    }

    @Test
    void studentIsInitializedCorrectly() {
        assertEquals("S001", student.getStudentId());
        assertEquals("Juan", student.getFirstName());
        assertEquals("Dela Cruz", student.getLastName());
        assertEquals("BSIT", student.getCourse());
        assertEquals("09123456789", student.getContactNo());
    }

    @Test
    void firstNameCanBeUpdated() {
        student.setFirstName("Pedro");

        assertEquals("Pedro", student.getFirstName());
    }

    @Test
    void lastNameCanBeUpdated() {
        student.setLastName("Santos");

        assertEquals("Santos", student.getLastName());
    }

    @Test
    void courseCanBeUpdated() {
        student.setCourse("BSCS");

        assertEquals("BSCS", student.getCourse());
    }

    @Test
    void contactNoCanBeUpdated() {
        student.setContactNo("09987654321");

        assertEquals("09987654321", student.getContactNo());
    }
}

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
    void fullNameCombinesFirstAndLastName() {
        assertEquals("Juan Dela Cruz", student.getFullName());
    }

    @Test
    void firstNameCanBeUpdated() {
        student.setFirstName("Pedro");

        assertEquals("Pedro", student.getFirstName());
        assertEquals("Pedro Dela Cruz", student.getFullName());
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

    @Test
    void nullStudentIdIsRejected() {
        assertThrows(NullPointerException.class, () -> {
            new Student(null, "Juan", "Dela Cruz",
                    "BSIT", "09123456789");
        });
    }

    @Test
    void blankStudentIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            new Student(" ", "Juan", "Dela Cruz",
                    "BSIT", "09123456789");
        });
    }

    @Test
    void nullFirstNameIsRejected() {
        assertThrows(NullPointerException.class, () -> {
            student.setFirstName(null);
        });

        assertEquals("Juan", student.getFirstName());
    }

    @Test
    void blankFirstNameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            student.setFirstName(" ");
        });

        assertEquals("Juan", student.getFirstName());
    }

    @Test
    void blankLastNameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            student.setLastName(" ");
        });

        assertEquals("Dela Cruz", student.getLastName());
    }

    @Test
    void blankCourseIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            student.setCourse(" ");
        });

        assertEquals("BSIT", student.getCourse());
    }

    @Test
    void blankContactNoIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            student.setContactNo(" ");
        });

        assertEquals("09123456789", student.getContactNo());
    }

    @Test
    void studentsWithSameIdAreEqual() {
        Student other = new Student(
                "S001", "Pedro", "Santos",
                "BSCS", "09987654321"
        );

        assertEquals(student, other);
    }

    @Test
    void studentsWithDifferentIdsAreNotEqual() {
        Student other = new Student(
                "S002", "Juan", "Dela Cruz",
                "BSIT", "09123456789"
        );

        assertNotEquals(student, other);
    }

    @Test
    void equalStudentsHaveSameHashCode() {
        Student other = new Student(
                "S001", "Pedro", "Santos",
                "BSCS", "09987654321"
        );

        assertEquals(student.hashCode(), other.hashCode());
    }

    @Test
    void studentIsEqualToItself() {
        assertEquals(student, student);
    }

    @Test
    void studentIsNotEqualToNull() {
        assertNotEquals(student, null);
    }

    @Test
    void studentIsNotEqualToDifferentObjectType() {
        assertNotEquals(student, "S001");
    }

    @Test
    void toStringContainsIdAndFullName() {
        assertEquals("S001 - Juan Dela Cruz", student.toString());
    }
}
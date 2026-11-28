package com.libralends.dao;

import com.libralends.model.Student;
import java.sql.Connection;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StudentDaoIT {

    private Connection connection;
    private StudentDao dao;
    private final String prefix = TestDatabase.fixtureId();

    @BeforeEach
    void setUp() throws Exception {
        connection = TestDatabase.getConnection();
        connection.setAutoCommit(false);
        dao = new StudentDao();
    }

    @AfterEach
    void tearDown() throws Exception {
        TestDatabase.rollbackAndClose(connection);
    }

    @Test
    void studentCanBeCreatedAndRetrieved() throws Exception {
        Student student = new Student(
                prefix, "Juan", "Dela Cruz",
                "BSIT", "09123456789"
        );

        assertTrue(dao.create(connection, student));

        Student retrieved = dao.findById(connection, student.getStudentId())
                .orElseThrow();

        assertEquals(student.getStudentId(), retrieved.getStudentId());
        assertEquals(student.getFirstName(), retrieved.getFirstName());
        assertEquals(student.getLastName(), retrieved.getLastName());
        assertEquals(student.getCourse(), retrieved.getCourse());
        assertEquals(student.getContactNo(), retrieved.getContactNo());
    }

    @Test
    void listsStudents() throws Exception {
        Student first = createStudent("A", "Juan");
        Student second = createStudent("B", "Maria");
        assertEquals(List.of(first, second), dao.findAll(connection).stream()
                .filter(student -> student.getStudentId().startsWith(prefix)).toList());
    }

    @Test
    void updatesStudentDetails() throws Exception {
        Student student = createStudent("A", "Juan");
        student.setFirstName("Maria");
        student.setLastName("Santos");
        student.setCourse("BSCS");
        student.setContactNo("09987654321");
        assertTrue(dao.update(connection, student));
        Student retrieved = dao.findById(connection, student.getStudentId()).orElseThrow();
        assertEquals("Maria", retrieved.getFirstName());
        assertEquals("Santos", retrieved.getLastName());
        assertEquals("BSCS", retrieved.getCourse());
        assertEquals("09987654321", retrieved.getContactNo());
    }

    @Test
    void deletesStudent() throws Exception {
        Student student = createStudent("A", "Juan");
        assertTrue(dao.delete(connection, student.getStudentId()));
        assertTrue(dao.findById(connection, student.getStudentId()).isEmpty());
    }

    @Test
    void searchesByIdAndName() throws Exception {
        Student match = createStudent("A", prefix);
        createStudent("B", "Maria");
        assertEquals(List.of(match), dao.search(connection, match.getStudentId()));
        assertEquals(List.of(match), dao.search(connection, match.getFullName()));
    }

    @Test
    void missingStudentReturnsEmpty() throws Exception {
        assertTrue(dao.findById(connection, prefix).isEmpty());
    }

    @Test
    void rejectsDuplicateStudentId() throws Exception {
        Student original = createStudent("A", "Juan");
        TestDatabase.assertIntegrityViolation(() -> dao.create(connection,
                new Student(original.getStudentId(), "Maria", "Santos", "BSCS", "09987654321")));
        assertEquals("Juan", dao.findById(connection, original.getStudentId()).orElseThrow().getFirstName());
    }

    private Student createStudent(String suffix, String firstName) throws Exception {
        Student student = new Student(prefix + suffix, firstName, "Dela Cruz", "BSIT", "09123456789");
        assertTrue(dao.create(connection, student));
        return student;
    }
}

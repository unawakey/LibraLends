package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class StudentDao {

    private static final String COLUMNS =
            "student_id, first_name, last_name, course, contact_no";

    public boolean create(Student student) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return create(connection, student);
        }
    }

    public boolean create(Connection connection, Student student) throws SQLException {
        String sql = "INSERT INTO student (student_id, first_name, last_name, course, contact_no) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setStudentFields(statement, student);
            return statement.executeUpdate() == 1;
        }
    }

    public Optional<Student> findById(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, studentId);
        }
    }

    public Optional<Student> findById(Connection connection, String studentId) throws SQLException {
        return findById(connection, studentId, "");
    }

    /** Locks the student row for the duration of the caller's transaction. */
    public Optional<Student> findByIdForUpdate(Connection connection, String studentId) throws SQLException {
        return findById(connection, studentId, " FOR UPDATE");
    }

    private Optional<Student> findById(Connection connection, String studentId, String lockClause)
            throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM student WHERE student_id = ?" + lockClause;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, studentId);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? Optional.of(mapStudent(results)) : Optional.empty();
            }
        }
    }

    public List<Student> findAll() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAll(connection);
        }
    }

    public List<Student> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM student ORDER BY student_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            return mapStudents(results);
        }
    }

    public boolean update(Student student) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return update(connection, student);
        }
    }

    public boolean update(Connection connection, Student student) throws SQLException {
        String sql = "UPDATE student SET first_name = ?, last_name = ?, course = ?, contact_no = ? "
                + "WHERE student_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, student.getFirstName());
            statement.setString(2, student.getLastName());
            statement.setString(3, student.getCourse());
            statement.setString(4, student.getContactNo());
            statement.setString(5, student.getStudentId());
            return statement.executeUpdate() == 1;
        }
    }

    public boolean delete(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return delete(connection, studentId);
        }
    }

    public boolean delete(Connection connection, String studentId) throws SQLException {
        String sql = "DELETE FROM student WHERE student_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, studentId);
            return statement.executeUpdate() == 1;
        }
    }

    public List<Student> search(String searchTerm) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return search(connection, searchTerm);
        }
    }

    public List<Student> search(Connection connection, String searchTerm) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM student "
                + "WHERE student_id LIKE ? OR first_name LIKE ? OR last_name LIKE ? "
                + "OR CONCAT(first_name, ' ', last_name) LIKE ? ORDER BY student_id";
        String pattern = "%" + searchTerm + "%";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 1; index <= 4; index++) {
                statement.setString(index, pattern);
            }
            try (ResultSet results = statement.executeQuery()) {
                return mapStudents(results);
            }
        }
    }

    private static void setStudentFields(PreparedStatement statement, Student student) throws SQLException {
        statement.setString(1, student.getStudentId());
        statement.setString(2, student.getFirstName());
        statement.setString(3, student.getLastName());
        statement.setString(4, student.getCourse());
        statement.setString(5, student.getContactNo());
    }

    private static List<Student> mapStudents(ResultSet results) throws SQLException {
        List<Student> students = new ArrayList<>();
        while (results.next()) {
            students.add(mapStudent(results));
        }
        return students;
    }

    static Student mapStudent(ResultSet results) throws SQLException {
        return new Student(
                results.getString("student_id"),
                results.getString("first_name"),
                results.getString("last_name"),
                results.getString("course"),
                results.getString("contact_no")
        );
    }
}

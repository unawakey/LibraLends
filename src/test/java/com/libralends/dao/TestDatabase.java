package com.libralends.dao;

import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.Student;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.function.Executable;
import static org.junit.jupiter.api.Assertions.*;

public final class TestDatabase {

    private TestDatabase() {
    }

    public static String fixtureId() {
        return "IT" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }

    public static Student createStudent(Connection connection, String id) throws SQLException {
        Student student = new Student(id, "Juan", "Dela Cruz", "BSIT", "09123456789");
        assertTrue(new StudentDao().create(connection, student));
        return student;
    }

    public static Book createBook(Connection connection, String id) throws SQLException {
        Author author = new Author(id + "A", "Ada", "Lovelace");
        Author coauthor = new Author(id + "B", "Grace", "Hopper");
        AuthorDao authors = new AuthorDao();
        assertTrue(authors.create(connection, author));
        assertTrue(authors.create(connection, coauthor));
        Book book = new Book(id, "Library " + id, null, "History", List.of(author, coauthor));
        assertTrue(new BookDao().create(connection, book));
        return book;
    }

    static void rollbackAndClose(Connection connection) throws SQLException {
        if (connection != null) {
            try (connection) {
                connection.rollback();
            }
        }
    }

    static void assertIntegrityViolation(Executable operation) {
        SQLException exception = assertThrows(SQLException.class, operation);
        String sqlState = exception.getSQLState();
        assertTrue(sqlState != null && sqlState.startsWith("23"),
                () -> "Expected an integrity constraint violation, SQLState was " + sqlState);
    }

    public static Connection getConnection() throws SQLException {
        Properties properties = new Properties();

        try (var input = Files.newInputStream(
                Path.of("database-test.properties"))) {
            properties.load(input);
        } catch (IOException exception) {
            throw new SQLException("Unable to read test database configuration.", exception);
        }

        String url = properties.getProperty("db.url");
        if (url == null || !url.matches("jdbc:mysql://[^/?#]+/libralends_test(?:\\?.*)?")) {
            throw new SQLException("The test JDBC URL must specify libralends_test.");
        }

        Connection connection = DriverManager.getConnection(
                url,
                properties.getProperty("db.username"),
                properties.getProperty("db.password")
        );

        if (!"libralends_test".equals(connection.getCatalog())) {
            connection.close();
            throw new SQLException("Not connected to the test database.");
        }

        return connection;
    }
}

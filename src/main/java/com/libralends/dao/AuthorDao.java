package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class AuthorDao {

    private static final String COLUMNS =
            "author_id, first_name AS author_first_name, last_name AS author_last_name";

    public boolean create(Author author) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return create(connection, author);
        }
    }

    public boolean create(Connection connection, Author author) throws SQLException {
        String sql = "INSERT INTO author (author_id, first_name, last_name) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, author.getAuthorId());
            statement.setString(2, author.getFirstName());
            statement.setString(3, author.getLastName());
            return statement.executeUpdate() == 1;
        }
    }

    public Optional<Author> findById(String authorId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, authorId);
        }
    }

    public Optional<Author> findById(Connection connection, String authorId) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM author WHERE author_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, authorId);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? Optional.of(mapAuthor(results)) : Optional.empty();
            }
        }
    }

    public List<Author> findAll() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAll(connection);
        }
    }

    public List<Author> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM author ORDER BY author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            return mapAuthors(results);
        }
    }

    public boolean update(Author author) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return update(connection, author);
        }
    }

    public boolean update(Connection connection, Author author) throws SQLException {
        String sql = "UPDATE author SET first_name = ?, last_name = ? WHERE author_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, author.getFirstName());
            statement.setString(2, author.getLastName());
            statement.setString(3, author.getAuthorId());
            return statement.executeUpdate() == 1;
        }
    }

    public boolean delete(String authorId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return delete(connection, authorId);
        }
    }

    public boolean delete(Connection connection, String authorId) throws SQLException {
        String sql = "DELETE FROM author WHERE author_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, authorId);
            return statement.executeUpdate() == 1;
        }
    }

    public List<Author> search(String searchTerm) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return search(connection, searchTerm);
        }
    }

    public List<Author> search(Connection connection, String searchTerm) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM author "
                + "WHERE author_id LIKE ? OR first_name LIKE ? OR last_name LIKE ? "
                + "OR CONCAT(first_name, ' ', last_name) LIKE ? ORDER BY author_id";
        String pattern = "%" + searchTerm + "%";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 1; index <= 4; index++) {
                statement.setString(index, pattern);
            }
            try (ResultSet results = statement.executeQuery()) {
                return mapAuthors(results);
            }
        }
    }

    private static List<Author> mapAuthors(ResultSet results) throws SQLException {
        List<Author> authors = new ArrayList<>();
        while (results.next()) {
            authors.add(mapAuthor(results));
        }
        return authors;
    }

    static Author mapAuthor(ResultSet results) throws SQLException {
        return new Author(
                results.getString("author_id"),
                results.getString("author_first_name"),
                results.getString("author_last_name")
        );
    }
}

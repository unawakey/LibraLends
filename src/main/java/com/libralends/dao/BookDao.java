package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;
import com.libralends.model.Book;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class BookDao {

    static final String BOOK_WITH_AUTHORS_COLUMNS = "b.book_id, b.title, b.isbn, b.genre, "
            + "a.author_id, a.first_name AS author_first_name, a.last_name AS author_last_name";
    static final String BOOK_WITH_AUTHORS_JOINS = " FROM book b "
            + "JOIN book_author ba ON ba.book_id = b.book_id "
            + "JOIN author a ON a.author_id = ba.author_id ";

    public boolean create(Book book) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                boolean created = create(connection, book);
                connection.commit();
                return created;
            } catch (SQLException | RuntimeException exception) {
                rollbackWithSuppressedException(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        }
    }

    /**
     * Uses the caller's transaction and leaves commit or rollback to the caller.
     */
    public boolean create(Connection connection, Book book) throws SQLException {
        requireCallerTransaction(connection);
        String bookSql = "INSERT INTO book (book_id, title, isbn, genre) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(bookSql)) {
            setBookFields(statement, book);
            if (statement.executeUpdate() != 1) {
                return false;
            }
        }
        insertAuthorAssociations(connection, book);
        return true;
    }

    public Optional<Book> findById(String bookId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, bookId);
        }
    }

    public Optional<Book> findById(Connection connection, String bookId) throws SQLException {
        String sql = "SELECT " + BOOK_WITH_AUTHORS_COLUMNS + BOOK_WITH_AUTHORS_JOINS
                + "WHERE b.book_id = ? ORDER BY a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, bookId);
            try (ResultSet results = statement.executeQuery()) {
                List<Book> books = mapBooks(results);
                return books.isEmpty() ? Optional.empty() : Optional.of(books.getFirst());
            }
        }
    }

    public List<Book> findAll() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAll(connection);
        }
    }

    public List<Book> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + BOOK_WITH_AUTHORS_COLUMNS + BOOK_WITH_AUTHORS_JOINS
                + "ORDER BY b.book_id, a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            return mapBooks(results);
        }
    }

    public boolean update(Book book) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                boolean updated = update(connection, book);
                connection.commit();
                return updated;
            } catch (SQLException | RuntimeException exception) {
                rollbackWithSuppressedException(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        }
    }

    /**
     * Uses the caller's transaction and leaves commit or rollback to the caller.
     */
    public boolean update(Connection connection, Book book) throws SQLException {
        requireCallerTransaction(connection);
        String bookSql = "UPDATE book SET title = ?, isbn = ?, genre = ? WHERE book_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(bookSql)) {
            statement.setString(1, book.getTitle());
            statement.setString(2, book.getIsbn());
            statement.setString(3, book.getGenre());
            statement.setString(4, book.getBookId());
            if (statement.executeUpdate() != 1) {
                return false;
            }
        }

        String deleteSql = "DELETE FROM book_author WHERE book_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(deleteSql)) {
            statement.setString(1, book.getBookId());
            statement.executeUpdate();
        }
        insertAuthorAssociations(connection, book);
        return true;
    }

    public boolean delete(String bookId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return delete(connection, bookId);
        }
    }

    public boolean delete(Connection connection, String bookId) throws SQLException {
        String sql = "DELETE FROM book WHERE book_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, bookId);
            return statement.executeUpdate() == 1;
        }
    }

    public List<Book> search(String searchTerm) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return search(connection, searchTerm);
        }
    }

    public List<Book> search(Connection connection, String searchTerm) throws SQLException {
        String sql = "SELECT " + BOOK_WITH_AUTHORS_COLUMNS + BOOK_WITH_AUTHORS_JOINS
                + "WHERE b.book_id IN ("
                + "SELECT DISTINCT searched_book.book_id FROM book searched_book "
                + "LEFT JOIN book_author searched_ba ON searched_ba.book_id = searched_book.book_id "
                + "LEFT JOIN author searched_author ON searched_author.author_id = searched_ba.author_id "
                + "WHERE searched_book.book_id LIKE ? OR searched_book.title LIKE ? "
                + "OR searched_book.isbn LIKE ? OR searched_author.first_name LIKE ? "
                + "OR searched_author.last_name LIKE ? "
                + "OR CONCAT(searched_author.first_name, ' ', searched_author.last_name) LIKE ?) "
                + "ORDER BY b.book_id, a.author_id";
        String pattern = "%" + searchTerm + "%";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 1; index <= 6; index++) {
                statement.setString(index, pattern);
            }
            try (ResultSet results = statement.executeQuery()) {
                return mapBooks(results);
            }
        }
    }

    private static void setBookFields(PreparedStatement statement, Book book) throws SQLException {
        statement.setString(1, book.getBookId());
        statement.setString(2, book.getTitle());
        statement.setString(3, book.getIsbn());
        statement.setString(4, book.getGenre());
    }

    private static void insertAuthorAssociations(Connection connection, Book book) throws SQLException {
        String sql = "INSERT INTO book_author (book_id, author_id) VALUES (?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Author author : book.getAuthors()) {
                statement.setString(1, book.getBookId());
                statement.setString(2, author.getAuthorId());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    static List<Book> mapBooks(ResultSet results) throws SQLException {
        Map<String, BookRow> rows = new LinkedHashMap<>();
        while (results.next()) {
            String bookId = results.getString("book_id");
            BookRow row = rows.get(bookId);
            if (row == null) {
                row = new BookRow(
                        bookId,
                        results.getString("title"),
                        results.getString("isbn"),
                        results.getString("genre")
                );
                rows.put(bookId, row);
            }
            row.authors().add(AuthorDao.mapAuthor(results));
        }

        List<Book> books = new ArrayList<>(rows.size());
        for (BookRow row : rows.values()) {
            books.add(new Book(row.bookId(), row.title(), row.isbn(), row.genre(), row.authors()));
        }
        return books;
    }

    private static void requireCallerTransaction(Connection connection) throws SQLException {
        if (connection.getAutoCommit()) {
            throw new SQLException("Creating or updating a book requires a connection with auto-commit disabled.");
        }
    }

    private static void rollbackWithSuppressedException(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            original.addSuppressed(rollbackException);
        }
    }

    private record BookRow(String bookId, String title, String isbn, String genre, List<Author> authors) {
        private BookRow(String bookId, String title, String isbn, String genre) {
            this(bookId, title, isbn, genre, new ArrayList<>());
        }
    }
}

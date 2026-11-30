package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;
import com.libralends.model.Book;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class BookDao {

    static final String BOOK_WITH_AUTHORS_COLUMNS = "b.book_id, b.title, b.isbn, b.genre, "
            + "a.author_id, a.first_name AS author_first_name, a.last_name AS author_last_name";
    static final String BOOK_WITH_AUTHORS_JOINS = " FROM book b "
            + "JOIN book_author ba ON ba.book_id = b.book_id "
            + "JOIN author a ON a.author_id = ba.author_id ";

    public Book create(Book book) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            // The book and its author links are one change.
            connection.setAutoCommit(false);
            try {
                Book created = create(connection, book);
                connection.commit();
                return created;
            } catch (SQLException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    /**
     * Uses the caller's transaction and leaves commit or rollback to the caller.
     */
    public Book create(Connection connection, Book book) throws SQLException {
        requireCallerTransaction(connection);
        String bookSql = "INSERT INTO book (title, isbn, genre) VALUES (?, ?, ?)";
        Book created;
        try (PreparedStatement statement = connection.prepareStatement(bookSql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, book.getTitle());
            statement.setString(2, book.getIsbn());
            statement.setString(3, book.getGenre());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Inserting the book did not affect exactly one row.");
            }
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The database did not return a generated book ID.");
                }
                created = new Book(keys.getInt(1), book.getTitle(), book.getIsbn(), book.getGenre(), book.getAuthors());
            }
        }
        insertAuthorAssociations(connection, created);
        return created;
    }

    public Optional<Book> findById(int bookId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, bookId);
        }
    }

    public Optional<Book> findById(Connection connection, int bookId) throws SQLException {
        String sql = "SELECT " + BOOK_WITH_AUTHORS_COLUMNS + BOOK_WITH_AUTHORS_JOINS
                + "WHERE b.book_id = ? ORDER BY a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, bookId);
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
            // Replacing the author links must succeed together with the book update.
            connection.setAutoCommit(false);
            try {
                boolean updated = update(connection, book);
                connection.commit();
                return updated;
            } catch (SQLException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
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
            statement.setInt(4, book.getBookId());
            if (statement.executeUpdate() != 1) {
                return false;
            }
        }

        String deleteSql = "DELETE FROM book_author WHERE book_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(deleteSql)) {
            statement.setInt(1, book.getBookId());
            statement.executeUpdate();
        }
        insertAuthorAssociations(connection, book);
        return true;
    }

    public boolean delete(int bookId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return delete(connection, bookId);
        }
    }

    public boolean delete(Connection connection, int bookId) throws SQLException {
        String sql = "DELETE FROM book WHERE book_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, bookId);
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
                + "WHERE CAST(searched_book.book_id AS CHAR) LIKE ? OR searched_book.title LIKE ? "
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

    private static void insertAuthorAssociations(Connection connection, Book book) throws SQLException {
        String sql = "INSERT INTO book_author (book_id, author_id) VALUES (?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Author author : book.getAuthors()) {
                statement.setInt(1, book.getBookId());
                statement.setInt(2, author.getAuthorId());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static List<Book> mapBooks(ResultSet results) throws SQLException {
        List<Book> books = new ArrayList<>();
        Book book = null;
        List<Author> authors = new ArrayList<>();

        // The query puts all rows for each book next to each other.
        while (results.next()) {
            int bookId = results.getInt("book_id");
            Author author = AuthorDao.mapAuthor(results);
            if (book == null || bookId != book.getBookId()) {
                if (book != null) {
                    book.setAuthors(authors);
                }
                book = mapBook(results, author);
                books.add(book);
                authors = new ArrayList<>();
            }
            authors.add(author);
        }
        // There is no next row to finish the last book.
        if (book != null) {
            book.setAuthors(authors);
        }
        return books;
    }

    static Book mapBook(ResultSet results, Author firstAuthor) throws SQLException {
        return new Book(results.getInt("book_id"), results.getString("title"),
                results.getString("isbn"), results.getString("genre"), List.of(firstAuthor));
    }

    private static void requireCallerTransaction(Connection connection) throws SQLException {
        if (connection.getAutoCommit()) {
            throw new SQLException("Creating or updating a book requires a connection with auto-commit disabled.");
        }
    }
}

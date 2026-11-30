package com.libralends.dao;

import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookDaoIT {
    private Connection connection;
    private final BookDao dao = new BookDao();
    private final String prefix = TestDatabase.fixtureId();

    @BeforeEach
    void setUp() throws Exception {
        connection = TestDatabase.getConnection();
        connection.setAutoCommit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        TestDatabase.rollbackAndClose(connection);
    }

    @Test
    void createsAndListsBooksWithCompleteAuthorLists() throws Exception {
        Author first = createAuthor("Ada");
        Author second = createAuthor("Grace");
        Book book = createBook("1", List.of(first, second));
        Book other = createBook("2", List.of(first));

        assertTrue(book.getBookId() > 0);
        assertTrue(other.getBookId() > 0);
        assertNotEquals(book.getBookId(), other.getBookId());
        assertBook(book, dao.findById(connection, book.getBookId()).orElseThrow());
        List<Book> results = new ArrayList<>();
        for (Book result : dao.findAll(connection)) {
            if (result.getTitle().endsWith(prefix)) {
                results.add(result);
            }
        }
        assertEquals(List.of(book, other), results);
        assertBook(book, results.getFirst());
        assertBook(other, results.getLast());
    }

    @Test
    void updatesBookDetailsAndReplacesAssociations() throws Exception {
        Author first = createAuthor("Ada");
        Author second = createAuthor("Grace");
        Book book = createBook("1", List.of(first));
        book.setTitle("Updated title");
        book.setIsbn(null);
        book.setGenre("Science");
        // The association uses the ID and must not change the stored author.
        book.setAuthors(List.of(new Author(second.getAuthorId(), "Changed", "Name")));
        assertTrue(dao.update(connection, book));

        Book retrieved = dao.findById(connection, book.getBookId()).orElseThrow();
        book.setAuthors(List.of(second));
        assertBook(book, retrieved);
        assertTrue(new AuthorDao().findById(connection, first.getAuthorId()).isPresent());
    }

    @Test
    void deletesBookAndItsAssociations() throws Exception {
        Author author = createAuthor("Ada");
        Book book = createBook("1", List.of(author));
        assertTrue(dao.delete(connection, book.getBookId()));
        assertFalse(bookRowExists(book.getBookId()));
        assertTrue(dao.findById(connection, book.getBookId()).isEmpty());
        assertTrue(new AuthorDao().delete(connection, author.getAuthorId()));
    }

    @Test
    void searchesByIdTitleIsbnAndAuthorWithoutDuplicatingOrDroppingAuthors() throws Exception {
        Author first = createAuthor("Ada " + prefix + "Coauthor");
        Author second = createAuthor("Grace " + prefix + "Coauthor");
        Book book = createBook("1", List.of(first, second));
        Book byId = dao.create(connection, new Book("Catalog lookup", null, "History",
                List.of(createAuthor("Other"), createAuthor("Another"))));
        for (String term : List.of(book.getTitle(), book.getIsbn(), first.getFullName())) {
            List<Book> results = dao.search(connection, term);
            assertEquals(1, results.size(), term);
            assertBook(book, results.getFirst());
        }
        List<Book> bothAuthorsMatch = dao.search(connection, prefix + "Coauthor");
        assertEquals(1, bothAuthorsMatch.size());
        assertBook(book, bothAuthorsMatch.getFirst());

        String id = byId.getBookId().toString();
        for (String term : List.of(id, id.substring(id.length() - 1))) {
            List<Book> results = dao.search(connection, term);
            int index = results.indexOf(byId);
            assertTrue(index >= 0, term);
            assertBook(byId, results.get(index));
        }
    }

    @Test
    void rejectsDeletingBookWithPhysicalCopy() throws Exception {
        Book book = createBook("1", List.of(createAuthor("Ada")));
        assertTrue(new BookCopyDao().create(connection, new BookCopy(prefix + "C", book)));
        TestDatabase.assertIntegrityViolation(() -> dao.delete(connection, book.getBookId()));
        assertBook(book, dao.findById(connection, book.getBookId()).orElseThrow());
    }

    @Test
    void rollsBackBookInsertWhenAuthorAssociationFails() throws Exception {
        Author first = createAuthor("Ada");
        Author missing = new Author(-1, "Missing", "Writer");
        Book invalid = new Book("Invalid book " + prefix, null, "History", List.of(first, missing));
        Savepoint beforeInsert = connection.setSavepoint();
        TestDatabase.assertIntegrityViolation(() -> dao.create(connection, invalid));
        connection.rollback(beforeInsert);

        // The DAO's inner join could hide an orphan book row.
        try (PreparedStatement statement = connection.prepareStatement("SELECT book_id FROM book WHERE title = ?")) {
            statement.setString(1, invalid.getTitle());
            try (ResultSet results = statement.executeQuery()) {
                assertFalse(results.next());
            }
        }
        assertTrue(new AuthorDao().findById(connection, first.getAuthorId()).isPresent());
    }

    @Test
    void rollsBackBookDetailsAndAssociationsWhenReplacementFails() throws Exception {
        Author first = createAuthor("Ada");
        Author replacement = createAuthor("Grace");
        Book original = createBook("1", List.of(first));
        Author missing = new Author(-1, "Missing", "Writer");
        Book invalid = new Book(original.getBookId(), "Changed title", null, "Science",
                List.of(replacement, missing));
        Savepoint beforeUpdate = connection.setSavepoint();
        TestDatabase.assertIntegrityViolation(() -> dao.update(connection, invalid));
        connection.rollback(beforeUpdate);

        assertBook(original, dao.findById(connection, original.getBookId()).orElseThrow());
    }

    private Author createAuthor(String firstName) throws Exception {
        return new AuthorDao().create(connection, new Author(firstName, "Writer"));
    }

    private Book createBook(String suffix, List<Author> authors) throws Exception {
        String isbn = new StringBuilder(prefix).reverse().toString() + suffix;
        Book book = new Book("Library " + suffix + " " + prefix, isbn, "History", authors);
        return dao.create(connection, book);
    }

    private boolean bookRowExists(int bookId) throws Exception {
        try (var statement = connection.prepareStatement("SELECT book_id FROM book WHERE book_id = ?")) {
            statement.setInt(1, bookId);
            try (var results = statement.executeQuery()) {
                return results.next();
            }
        }
    }

    private void assertBook(Book expected, Book actual) {
        assertEquals(expected.getBookId(), actual.getBookId());
        assertEquals(expected.getTitle(), actual.getTitle());
        assertEquals(expected.getIsbn(), actual.getIsbn());
        assertEquals(expected.getGenre(), actual.getGenre());
        assertEquals(expected.getAuthors(), actual.getAuthors());
        assertEquals(expected.getAuthors().stream().map(Author::getFullName).toList(),
                actual.getAuthors().stream().map(Author::getFullName).toList());
    }
}

package com.libralends.dao;

import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import java.sql.Savepoint;
import java.util.List;
import java.sql.Connection;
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
        Author first = createAuthor("A", "Ada");
        Author second = createAuthor("B", "Grace");
        Book book = createBook("1", List.of(first, second));
        Book other = createBook("2", List.of(first));

        assertBook(book, dao.findById(connection, book.getBookId()).orElseThrow());
        List<Book> results = dao.findAll(connection).stream()
                .filter(result -> result.getBookId().startsWith(prefix)).toList();
        assertEquals(List.of(book, other), results);
        assertBook(book, results.getFirst());
        assertBook(other, results.getLast());
    }

    @Test
    void updatesBookDetailsAndReplacesAssociations() throws Exception {
        Author first = createAuthor("A", "Ada");
        Author second = createAuthor("B", "Grace");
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
        Author author = createAuthor("A", "Ada");
        Book book = createBook("1", List.of(author));
        assertTrue(dao.delete(connection, book.getBookId()));
        assertFalse(bookRowExists(book.getBookId()));
        assertTrue(dao.findById(connection, book.getBookId()).isEmpty());
        assertTrue(new AuthorDao().delete(connection, author.getAuthorId()));
    }

    @Test
    void searchesByIdTitleIsbnAndAuthorWithoutDuplicatingOrDroppingAuthors() throws Exception {
        Author first = createAuthor("A", "Ada " + prefix + "Coauthor");
        Author second = createAuthor("B", "Grace " + prefix + "Coauthor");
        Book book = createBook("1", List.of(first, second));
        createBook("2", List.of(createAuthor("C", "Other")));
        for (String term : List.of(book.getBookId(), book.getTitle(), book.getIsbn(), first.getFullName())) {
            List<Book> results = dao.search(connection, term);
            assertEquals(1, results.size(), term);
            assertBook(book, results.getFirst());
        }
        List<Book> bothAuthorsMatch = dao.search(connection, prefix + "Coauthor");
        assertEquals(1, bothAuthorsMatch.size());
        assertBook(book, bothAuthorsMatch.getFirst());
    }

    @Test
    void rejectsDeletingBookWithPhysicalCopy() throws Exception {
        Book book = createBook("1", List.of(createAuthor("A", "Ada")));
        assertTrue(new BookCopyDao().create(connection, new BookCopy(prefix + "C", book)));
        TestDatabase.assertIntegrityViolation(() -> dao.delete(connection, book.getBookId()));
        assertBook(book, dao.findById(connection, book.getBookId()).orElseThrow());
    }

    @Test
    void rollsBackBookInsertWhenAuthorAssociationFails() throws Exception {
        Author first = createAuthor("A", "Ada");
        Author missing = new Author(prefix + "Z", "Missing", "Writer");
        Book invalid = new Book(prefix + "1", "Invalid book", null, "History", List.of(first, missing));
        Savepoint beforeInsert = connection.setSavepoint();
        TestDatabase.assertIntegrityViolation(() -> dao.create(connection, invalid));
        connection.rollback(beforeInsert);

        // The DAO's inner join could hide an orphan book row.
        assertFalse(bookRowExists(invalid.getBookId()));
        assertTrue(new AuthorDao().findById(connection, first.getAuthorId()).isPresent());
    }

    @Test
    void rollsBackBookDetailsAndAssociationsWhenReplacementFails() throws Exception {
        Author first = createAuthor("A", "Ada");
        Author replacement = createAuthor("B", "Grace");
        Book original = createBook("1", List.of(first));
        Author missing = new Author(prefix + "Z", "Missing", "Writer");
        Book invalid = new Book(original.getBookId(), "Changed title", null, "Science",
                List.of(replacement, missing));
        Savepoint beforeUpdate = connection.setSavepoint();
        TestDatabase.assertIntegrityViolation(() -> dao.update(connection, invalid));
        connection.rollback(beforeUpdate);

        assertBook(original, dao.findById(connection, original.getBookId()).orElseThrow());
    }

    private Author createAuthor(String suffix, String firstName) throws Exception {
        Author author = new Author(prefix + suffix, firstName, "Writer");
        assertTrue(new AuthorDao().create(connection, author));
        return author;
    }

    private Book createBook(String suffix, List<Author> authors) throws Exception {
        String isbn = new StringBuilder(prefix).reverse().toString() + suffix;
        Book book = new Book(prefix + suffix, "Library " + suffix + " " + prefix,
                isbn, "History", authors);
        assertTrue(dao.create(connection, book));
        return book;
    }

    private boolean bookRowExists(String bookId) throws Exception {
        try (var statement = connection.prepareStatement("SELECT book_id FROM book WHERE book_id = ?")) {
            statement.setString(1, bookId);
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

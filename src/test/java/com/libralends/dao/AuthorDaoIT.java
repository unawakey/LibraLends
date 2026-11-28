package com.libralends.dao;

import com.libralends.model.Author;
import com.libralends.model.Book;
import java.util.List;
import java.sql.Connection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthorDaoIT {
    private Connection connection;
    private final AuthorDao dao = new AuthorDao();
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
    void createsAndListsAuthors() throws Exception {
        Author first = author("A", "Ada", "Lovelace");
        Author second = author("B", "Grace", "Hopper");
        assertAuthor(first, dao.findById(connection, first.getAuthorId()).orElseThrow());
        assertEquals(List.of(first, second), dao.findAll(connection).stream()
                .filter(author -> author.getAuthorId().startsWith(prefix)).toList());
    }

    @Test
    void updatesAuthorNames() throws Exception {
        Author author = author("A", "Ada", "Lovelace");
        author.setFirstName("Augusta");
        author.setLastName("King");
        assertTrue(dao.update(connection, author));
        assertAuthor(author, dao.findById(connection, author.getAuthorId()).orElseThrow());
    }

    @Test
    void deletesUnreferencedAuthor() throws Exception {
        Author author = author("A", "Ada", "Lovelace");
        assertTrue(dao.delete(connection, author.getAuthorId()));
        assertTrue(dao.findById(connection, author.getAuthorId()).isEmpty());
    }

    @Test
    void searchesByIdAndName() throws Exception {
        Author match = author("A", prefix, "Lovelace");
        author("B", "Grace", "Hopper");
        for (String term : List.of(match.getAuthorId(), match.getFullName())) {
            List<Author> results = dao.search(connection, term);
            assertEquals(1, results.size(), term);
            assertAuthor(match, results.getFirst());
        }
    }

    @Test
    void missingAuthorReturnsEmpty() throws Exception {
        assertTrue(dao.findById(connection, prefix).isEmpty());
    }

    @Test
    void rejectsDuplicateAuthorId() throws Exception {
        Author original = author("A", "Ada", "Lovelace");
        TestDatabase.assertIntegrityViolation(() ->
                dao.create(connection, new Author(original.getAuthorId(), "Grace", "Hopper")));
        assertAuthor(original, dao.findById(connection, original.getAuthorId()).orElseThrow());
    }

    @Test
    void rejectsDeletionOfReferencedAuthor() throws Exception {
        Author author = author("A", "Ada", "Lovelace");
        Book book = new Book(prefix + "B", "Library book", null, "History", List.of(author));
        assertTrue(new BookDao().create(connection, book));
        TestDatabase.assertIntegrityViolation(() -> dao.delete(connection, author.getAuthorId()));
        assertAuthor(author, dao.findById(connection, author.getAuthorId()).orElseThrow());
        assertEquals(List.of(author), new BookDao().findById(connection, book.getBookId())
                .orElseThrow().getAuthors());
    }

    private Author author(String suffix, String firstName, String lastName) throws Exception {
        Author author = new Author(prefix + suffix, firstName, lastName);
        assertTrue(dao.create(connection, author));
        return author;
    }

    private void assertAuthor(Author expected, Author actual) {
        assertEquals(expected.getAuthorId(), actual.getAuthorId());
        assertEquals(expected.getFirstName(), actual.getFirstName());
        assertEquals(expected.getLastName(), actual.getLastName());
    }
}

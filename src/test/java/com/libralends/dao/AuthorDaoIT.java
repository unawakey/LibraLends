package com.libralends.dao;

import com.libralends.model.Author;
import com.libralends.model.Book;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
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
        Author first = createAuthor("Ada", "Lovelace " + prefix);
        Author second = createAuthor("Grace", "Hopper " + prefix);
        assertTrue(first.getAuthorId() > 0);
        assertTrue(second.getAuthorId() > 0);
        assertNotEquals(first.getAuthorId(), second.getAuthorId());
        assertAuthor(first, dao.findById(connection, first.getAuthorId()).orElseThrow());
        List<Author> results = new ArrayList<>();
        for (Author author : dao.findAll(connection)) {
            if (author.getLastName().endsWith(prefix)) {
                results.add(author);
            }
        }
        assertEquals(List.of(first, second), results);
    }

    @Test
    void updatesAuthorNames() throws Exception {
        Author author = createAuthor("Ada", "Lovelace");
        author.setFirstName("Augusta");
        author.setLastName("King");
        assertTrue(dao.update(connection, author));
        assertAuthor(author, dao.findById(connection, author.getAuthorId()).orElseThrow());
    }

    @Test
    void deletesUnreferencedAuthor() throws Exception {
        Author author = createAuthor("Ada", "Lovelace");
        assertTrue(dao.delete(connection, author.getAuthorId()));
        assertTrue(dao.findById(connection, author.getAuthorId()).isEmpty());
    }

    @Test
    void searchesByIdAndName() throws Exception {
        Author byName = createAuthor(prefix, "Lovelace");
        Author byId = createAuthor("Grace", "Hopper");
        List<Author> nameMatches = dao.search(connection, byName.getFullName());
        assertEquals(1, nameMatches.size());
        assertAuthor(byName, nameMatches.getFirst());

        String id = byId.getAuthorId().toString();
        for (String term : List.of(id, id.substring(id.length() - 1))) {
            List<Author> results = dao.search(connection, term);
            int index = results.indexOf(byId);
            assertTrue(index >= 0, term);
            assertAuthor(byId, results.get(index));
        }
    }

    @Test
    void missingAuthorReturnsEmpty() throws Exception {
        assertTrue(dao.findById(connection, -1).isEmpty());
    }

    @Test
    void rejectsDuplicateAuthorId() throws Exception {
        Author original = createAuthor("Ada", "Lovelace");
        String sql = "INSERT INTO author (author_id, first_name, last_name) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, original.getAuthorId());
            statement.setString(2, "Grace");
            statement.setString(3, "Hopper");
            TestDatabase.assertIntegrityViolation(() -> statement.executeUpdate());
        }
        assertAuthor(original, dao.findById(connection, original.getAuthorId()).orElseThrow());
    }

    @Test
    void rejectsDeletionOfReferencedAuthor() throws Exception {
        Author author = createAuthor("Ada", "Lovelace");
        Book book = new BookDao().create(connection, new Book("Library book", null, "History", List.of(author)));
        TestDatabase.assertIntegrityViolation(() -> dao.delete(connection, author.getAuthorId()));
        assertAuthor(author, dao.findById(connection, author.getAuthorId()).orElseThrow());
        assertEquals(List.of(author), new BookDao().findById(connection, book.getBookId())
                .orElseThrow().getAuthors());
    }

    private Author createAuthor(String firstName, String lastName) throws Exception {
        return dao.create(connection, new Author(firstName, lastName));
    }

    private void assertAuthor(Author expected, Author actual) {
        assertEquals(expected.getAuthorId(), actual.getAuthorId());
        assertEquals(expected.getFirstName(), actual.getFirstName());
        assertEquals(expected.getLastName(), actual.getLastName());
    }
}

package com.libralends.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookTest {

    private Author author;
    private Author coauthor;
    private Book book;

    @BeforeEach
    void setUp() {
        author = new Author(101, "Ursula", "Le Guin");
        coauthor = new Author(102, "Octavia", "Butler");
        book = new Book(201, "A Wizard of Earthsea", "9780547722023", "Fantasy", List.of(author));
    }

    @Test
    void bookIsInitializedCorrectly() {
        assertEquals(201, book.getBookId());
        assertEquals("A Wizard of Earthsea", book.getTitle());
        assertEquals("9780547722023", book.getIsbn());
        assertEquals("Fantasy", book.getGenre());
        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void newBooksHaveNoIdAndAreDistinct() {
        Book newBook = new Book("Kindred", null, "Fiction", List.of(coauthor));
        assertNull(newBook.getBookId());
        assertNotEquals(newBook, new Book("Kindred", null, "Fiction", List.of(coauthor)));
        assertEquals("Auto-generated - Kindred", newBook.toString());
    }

    @Test
    void isbnIsOptional() {
        Book withoutIsbn = new Book(202, "Kindred", null, "Fiction", List.of(coauthor));
        book.setIsbn(null);

        assertNull(withoutIsbn.getIsbn());
        assertNull(book.getIsbn());
    }

    @Test
    void titleCanBeUpdated() {
        book.setTitle("The Tombs of Atuan");

        assertEquals("The Tombs of Atuan", book.getTitle());
    }

    @Test
    void isbnCanBeUpdated() {
        book.setIsbn("9780547722014");

        assertEquals("9780547722014", book.getIsbn());
    }

    @Test
    void genreCanBeUpdated() {
        book.setGenre("Young Adult");

        assertEquals("Young Adult", book.getGenre());
    }

    @Test
    void authorsCanBeUpdatedInOrder() {
        book.setAuthors(List.of(coauthor, author));

        assertEquals(List.of(coauthor, author), book.getAuthors());
    }

    @Test
    void nullRequiredFieldsAreRejectedDuringConstruction() {
        assertThrows(NullPointerException.class, () ->
                new Book(201, null, null, "Fantasy", List.of(author)));
        assertThrows(NullPointerException.class, () ->
                new Book(201, "Title", null, null, List.of(author)));
    }

    @Test
    void blankRequiredFieldsAreRejectedDuringConstruction() {
        assertThrows(IllegalArgumentException.class, () ->
                new Book(201, " \t", null, "Fantasy", List.of(author)));
        assertThrows(IllegalArgumentException.class, () ->
                new Book(201, "Title", null, " \t", List.of(author)));
    }

    @Test
    void invalidTitleUpdatesPreserveExistingValue() {
        assertThrows(NullPointerException.class, () -> book.setTitle(null));
        assertEquals("A Wizard of Earthsea", book.getTitle());

        assertThrows(IllegalArgumentException.class, () -> book.setTitle(" \t"));
        assertEquals("A Wizard of Earthsea", book.getTitle());
    }

    @Test
    void invalidGenreUpdatesPreserveExistingValue() {
        assertThrows(NullPointerException.class, () -> book.setGenre(null));
        assertEquals("Fantasy", book.getGenre());

        assertThrows(IllegalArgumentException.class, () -> book.setGenre(" \t"));
        assertEquals("Fantasy", book.getGenre());
    }

    @Test
    void nullAuthorListRejectedWithoutChangingExistingAuthors() {
        List<Author> invalidAuthors = null;

        assertThrows(NullPointerException.class, () ->
                new Book(202, "Kindred", null, "Fiction", invalidAuthors));
        assertThrows(NullPointerException.class, () -> book.setAuthors(invalidAuthors));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void emptyAuthorListRejectedWithoutChangingExistingAuthors() {
        List<Author> invalidAuthors = List.of();

        assertThrows(IllegalArgumentException.class, () ->
                new Book(202, "Kindred", null, "Fiction", invalidAuthors));
        assertThrows(IllegalArgumentException.class, () -> book.setAuthors(invalidAuthors));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void duplicateAuthorRejectedWithoutChangingExistingAuthors() {
        List<Author> invalidAuthors = List.of(coauthor, coauthor);

        assertThrows(IllegalArgumentException.class, () ->
                new Book(202, "Kindred", null, "Fiction", invalidAuthors));
        assertThrows(IllegalArgumentException.class, () -> book.setAuthors(invalidAuthors));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void authorsWithTheSameIdRejectedWithoutChangingExistingAuthors() {
        Author sameId = new Author(101, "Ursula K.", "Le Guin");
        List<Author> invalidAuthors = List.of(author, sameId);

        assertThrows(IllegalArgumentException.class, () ->
                new Book(202, "Kindred", null, "Fiction", invalidAuthors));
        assertThrows(IllegalArgumentException.class, () -> book.setAuthors(invalidAuthors));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void nullAuthorEntryRejectedWithoutChangingExistingAuthors() {
        List<Author> invalidAuthors = Arrays.asList(coauthor, null);

        assertThrows(NullPointerException.class, () ->
                new Book(202, "Kindred", null, "Fiction", invalidAuthors));
        assertThrows(NullPointerException.class, () -> book.setAuthors(invalidAuthors));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void unsavedAuthorRejectedWithoutChangingExistingAuthors() {
        List<Author> invalidAuthors = List.of(new Author("Octavia", "Butler"));

        assertThrows(IllegalArgumentException.class, () -> book.setAuthors(invalidAuthors));
        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void constructorMakesDefensiveCopyOfAuthors() {
        List<Author> authors = new ArrayList<>(List.of(author));
        Book other = new Book(202, "The Tombs of Atuan", null, "Fantasy", authors);

        authors.add(coauthor);

        assertEquals(List.of(author), other.getAuthors());
    }

    @Test
    void setterMakesDefensiveCopyOfAuthors() {
        List<Author> authors = new ArrayList<>(List.of(coauthor));

        book.setAuthors(authors);
        authors.clear();

        assertEquals(List.of(coauthor), book.getAuthors());
    }

    @Test
    void returnedAuthorListIsUnmodifiable() {
        List<Author> authors = book.getAuthors();

        assertThrows(UnsupportedOperationException.class, () -> authors.add(coauthor));

        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void booksWithSameIdAreEqual() {
        Book other = new Book(201, "Kindred", null, "Fiction", List.of(coauthor));

        assertEquals(book, other);
        assertEquals(other, book);
        assertEquals(book.hashCode(), other.hashCode());
    }

    @Test
    void booksWithDifferentIdsAreNotEqual() {
        Book other = new Book(202, book.getTitle(), book.getIsbn(), book.getGenre(), book.getAuthors());

        assertNotEquals(book, other);
    }
}

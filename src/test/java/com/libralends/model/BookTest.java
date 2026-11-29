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
        author = new Author("A001", "Ursula", "Le Guin");
        coauthor = new Author("A002", "Octavia", "Butler");
        book = new Book("B001", "A Wizard of Earthsea", "9780547722023", "Fantasy", List.of(author));
    }

    @Test
    void bookIsInitializedCorrectly() {
        assertEquals("B001", book.getBookId());
        assertEquals("A Wizard of Earthsea", book.getTitle());
        assertEquals("9780547722023", book.getIsbn());
        assertEquals("Fantasy", book.getGenre());
        assertEquals(List.of(author), book.getAuthors());
    }

    @Test
    void isbnIsOptional() {
        Book withoutIsbn = new Book("B002", "Kindred", null, "Fiction", List.of(coauthor));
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
}

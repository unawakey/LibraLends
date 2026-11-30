package com.libralends.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthorTest {

    private Author author;

    @BeforeEach
    void setUp() {
        author = new Author(101, "Ursula", "Le Guin");
    }

    @Test
    void authorIsInitializedCorrectly() {
        assertEquals(101, author.getAuthorId());
        assertEquals("Ursula", author.getFirstName());
        assertEquals("Le Guin", author.getLastName());
    }

    @Test
    void newAuthorsHaveNoIdAndAreDistinct() {
        Author newAuthor = new Author("Ursula", "Le Guin");
        assertNull(newAuthor.getAuthorId());
        assertNotEquals(newAuthor, new Author("Ursula", "Le Guin"));
        assertEquals("Auto-generated - Ursula Le Guin", newAuthor.toString());
    }

    @Test
    void fullNameCombinesFirstAndLastName() {
        assertEquals("Ursula Le Guin", author.getFullName());
    }

    @Test
    void firstNameCanBeUpdated() {
        author.setFirstName("Ursula K.");

        assertEquals("Ursula K.", author.getFirstName());
        assertEquals("Ursula K. Le Guin", author.getFullName());
    }

    @Test
    void lastNameCanBeUpdated() {
        author.setLastName("Kroeber");

        assertEquals("Kroeber", author.getLastName());
        assertEquals("Ursula Kroeber", author.getFullName());
    }

    @Test
    void nullRequiredFieldsAreRejectedDuringConstruction() {
        assertThrows(NullPointerException.class, () -> new Author(101, null, "Le Guin"));
        assertThrows(NullPointerException.class, () -> new Author(101, "Ursula", null));
    }

    @Test
    void blankRequiredFieldsAreRejectedDuringConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new Author(101, " \t", "Le Guin"));
        assertThrows(IllegalArgumentException.class, () -> new Author(101, "Ursula", " \t"));
    }

    @Test
    void invalidFirstNameUpdatesPreserveExistingName() {
        assertThrows(NullPointerException.class, () -> author.setFirstName(null));
        assertEquals("Ursula", author.getFirstName());

        assertThrows(IllegalArgumentException.class, () -> author.setFirstName(" \t"));
        assertEquals("Ursula", author.getFirstName());
    }

    @Test
    void invalidLastNameUpdatesPreserveExistingName() {
        assertThrows(NullPointerException.class, () -> author.setLastName(null));
        assertEquals("Le Guin", author.getLastName());

        assertThrows(IllegalArgumentException.class, () -> author.setLastName(" \t"));
        assertEquals("Le Guin", author.getLastName());
    }

    @Test
    void authorsWithSameIdAreEqual() {
        Author other = new Author(101, "Octavia", "Butler");

        assertEquals(author, other);
        assertEquals(other, author);
        assertEquals(author.hashCode(), other.hashCode());
    }

    @Test
    void authorsWithDifferentIdsAreNotEqual() {
        Author other = new Author(102, "Ursula", "Le Guin");

        assertNotEquals(author, other);
    }

    @Test
    void toStringContainsIdAndCurrentFullName() {
        assertEquals("101 - Ursula Le Guin", author.toString());

        author.setFirstName("Ursula K.");

        assertEquals("101 - Ursula K. Le Guin", author.toString());
    }
}

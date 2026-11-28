package com.libralends.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthorTest {

    private Author author;

    @BeforeEach
    void setUp() {
        author = new Author("A001", "Ursula", "Le Guin");
    }

    @Test
    void authorIsInitializedCorrectly() {
        assertEquals("A001", author.getAuthorId());
        assertEquals("Ursula", author.getFirstName());
        assertEquals("Le Guin", author.getLastName());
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
        assertThrows(NullPointerException.class, () -> new Author(null, "Ursula", "Le Guin"));
        assertThrows(NullPointerException.class, () -> new Author("A001", null, "Le Guin"));
        assertThrows(NullPointerException.class, () -> new Author("A001", "Ursula", null));
    }

    @Test
    void blankRequiredFieldsAreRejectedDuringConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new Author(" \t", "Ursula", "Le Guin"));
        assertThrows(IllegalArgumentException.class, () -> new Author("A001", " \t", "Le Guin"));
        assertThrows(IllegalArgumentException.class, () -> new Author("A001", "Ursula", " \t"));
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
        Author other = new Author("A001", "Octavia", "Butler");

        assertEquals(author, other);
        assertEquals(other, author);
        assertEquals(author.hashCode(), other.hashCode());
    }

    @Test
    void authorsWithDifferentIdsAreNotEqual() {
        Author other = new Author("A002", "Ursula", "Le Guin");

        assertNotEquals(author, other);
    }

    @Test
    void toStringContainsIdAndCurrentFullName() {
        assertEquals("A001 - Ursula Le Guin", author.toString());

        author.setFirstName("Ursula K.");

        assertEquals("A001 - Ursula K. Le Guin", author.toString());
    }
}

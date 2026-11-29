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
    void firstNameCanBeUpdated() {
        author.setFirstName("Ursula K.");

        assertEquals("Ursula K.", author.getFirstName());
    }

    @Test
    void lastNameCanBeUpdated() {
        author.setLastName("Kroeber");

        assertEquals("Kroeber", author.getLastName());
    }
}

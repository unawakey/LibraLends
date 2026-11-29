package com.libralends.model;

import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookCopyTest {

    private Book book;
    private BookCopy bookCopy;

    @BeforeEach
    void setUp() {
        Author author = new Author("A001", "Ursula", "Le Guin");
        book = new Book("B001", "A Wizard of Earthsea", null, "Fantasy", List.of(author));
        bookCopy = new BookCopy("C001", book);
    }

    @Test
    void bookCopyIsInitializedCorrectly() {
        assertEquals("C001", bookCopy.getCopyId());
        assertSame(book, bookCopy.getBook());
    }

    @Test
    void bookCopyDefaultsToBorrowableAndGood() {
        assertEquals(CirculationPolicy.BORROWABLE, bookCopy.getCirculationPolicy());
        assertEquals(PhysicalCondition.GOOD, bookCopy.getPhysicalCondition());
    }

    @Test
    void explicitPolicyAndConditionAreRetained() {
        BookCopy other = new BookCopy("C002", book, CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.DAMAGED);

        assertEquals("C002", other.getCopyId());
        assertSame(book, other.getBook());
        assertEquals(CirculationPolicy.REFERENCE_ONLY, other.getCirculationPolicy());
        assertEquals(PhysicalCondition.DAMAGED, other.getPhysicalCondition());
    }

    @Test
    void circulationPolicyCanBeUpdated() {
        bookCopy.setCirculationPolicy(CirculationPolicy.REFERENCE_ONLY);

        assertEquals(CirculationPolicy.REFERENCE_ONLY, bookCopy.getCirculationPolicy());
    }

    @Test
    void physicalConditionCanBeUpdated() {
        bookCopy.setPhysicalCondition(PhysicalCondition.LOST);

        assertEquals(PhysicalCondition.LOST, bookCopy.getPhysicalCondition());
    }
}

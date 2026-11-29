package com.libralends.model;

import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.ReturnCondition;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BorrowingRecordTest {

    private static final LocalDateTime BORROW_DATE = LocalDateTime.of(2026, 1, 5, 9, 0);
    private static final LocalDateTime DUE_DATE = BORROW_DATE.plusWeeks(1);
    private static final LocalDateTime RETURN_DATE = BORROW_DATE.plusDays(2);

    private Student student;
    private BookCopy bookCopy;
    private BorrowingRecord record;

    @BeforeEach
    void setUp() {
        student = new Student("S001", "Juan", "Dela Cruz", "BSIT", "09123456789");
        Author author = new Author("A001", "Ursula", "Le Guin");
        Book book = new Book("B001", "A Wizard of Earthsea", null, "Fantasy", List.of(author));
        bookCopy = new BookCopy("C001", book);
        record = new BorrowingRecord(student, bookCopy, BORROW_DATE, DUE_DATE);
    }

    @Test
    void newBorrowingRecordIsInitializedCorrectly() {
        assertNull(record.getBorrowId());
        assertSame(student, record.getStudent());
        assertSame(bookCopy, record.getBookCopy());
        assertEquals(BORROW_DATE, record.getBorrowDate());
        assertEquals(DUE_DATE, record.getDueDate());
        assertEquals(BorrowingStatus.ACTIVE, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
        assertNull(record.getLibrarianNotes());
    }

    @Test
    void persistedBorrowingRecordIsInitializedCorrectly() {
        BorrowingRecord persisted = new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                RETURN_DATE, ReturnCondition.DAMAGED, BorrowingStatus.RETURNED, ObligationStatus.RESOLVED, "Repair paid");

        assertEquals(42, persisted.getBorrowId());
        assertSame(student, persisted.getStudent());
        assertSame(bookCopy, persisted.getBookCopy());
        assertEquals(BORROW_DATE, persisted.getBorrowDate());
        assertEquals(DUE_DATE, persisted.getDueDate());
        assertEquals(RETURN_DATE, persisted.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, persisted.getReturnCondition());
        assertEquals(BorrowingStatus.RETURNED, persisted.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, persisted.getObligationStatus());
        assertEquals("Repair paid", persisted.getLibrarianNotes());
    }
}

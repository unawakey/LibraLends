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

    @Test
    void nullBorrowingAndDueDatesAreRejected() {
        assertThrows(NullPointerException.class, () ->
                new BorrowingRecord(student, bookCopy, null, DUE_DATE));
        assertThrows(NullPointerException.class, () ->
                new BorrowingRecord(student, bookCopy, BORROW_DATE, null));
    }

    @Test
    void dueDateMustBeAfterBorrowingDate() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(student, bookCopy, BORROW_DATE, BORROW_DATE));
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(student, bookCopy, BORROW_DATE, BORROW_DATE.minusMinutes(1)));
    }

    @Test
    void nullLifecycleStatusesAreRejected() {
        assertThrows(NullPointerException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, null, null, ObligationStatus.PENDING, null));
        assertThrows(NullPointerException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, null, BorrowingStatus.ACTIVE, null, null));
    }

    @Test
    void activeRecordRequiresPendingObligation() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, null, BorrowingStatus.ACTIVE, ObligationStatus.RESOLVED, null));
    }

    @Test
    void activeRecordRejectsReturnDateAndCondition() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        RETURN_DATE, null, BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null));
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, ReturnCondition.GOOD, BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null));
    }

    @Test
    void lostRecordRejectsReturnDateAndCondition() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        RETURN_DATE, null, BorrowingStatus.LOST, ObligationStatus.PENDING, null));
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, ReturnCondition.GOOD, BorrowingStatus.LOST, ObligationStatus.PENDING, null));
    }

    @Test
    void returnedRecordRequiresReturnDateAndCondition() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        null, ReturnCondition.DAMAGED, BorrowingStatus.RETURNED, ObligationStatus.PENDING, null));
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        RETURN_DATE, null, BorrowingStatus.RETURNED, ObligationStatus.PENDING, null));
    }

    @Test
    void goodReturnRequiresResolvedObligation() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        RETURN_DATE, ReturnCondition.GOOD, BorrowingStatus.RETURNED, ObligationStatus.PENDING, null));
    }

    @Test
    void persistedReturnDateCannotPrecedeBorrowingDate() {
        assertThrows(IllegalArgumentException.class, () ->
                new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                        BORROW_DATE.minusMinutes(1), ReturnCondition.GOOD, BorrowingStatus.RETURNED, ObligationStatus.RESOLVED, null));
    }

    @Test
    void goodReturnResolvesObligation() {
        record.processReturn(BORROW_DATE, ReturnCondition.GOOD);

        assertEquals(BorrowingStatus.RETURNED, record.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, record.getObligationStatus());
        assertEquals(BORROW_DATE, record.getReturnDate());
        assertEquals(ReturnCondition.GOOD, record.getReturnCondition());
    }

    @Test
    void damagedReturnLeavesObligationPending() {
        record.processReturn(RETURN_DATE, ReturnCondition.DAMAGED);

        assertEquals(BorrowingStatus.RETURNED, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertEquals(RETURN_DATE, record.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, record.getReturnCondition());
    }

    @Test
    void activeRecordCanBeMarkedAsLost() {
        record.markAsLost();

        assertEquals(BorrowingStatus.LOST, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
    }

    @Test
    void damagedReturnObligationCanBeResolved() {
        record.processReturn(RETURN_DATE, ReturnCondition.DAMAGED);

        record.resolveObligation();

        assertEquals(BorrowingStatus.RETURNED, record.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, record.getObligationStatus());
        assertEquals(RETURN_DATE, record.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, record.getReturnCondition());
    }

    @Test
    void lostRecordObligationCanBeResolved() {
        record.markAsLost();

        record.resolveObligation();

        assertEquals(BorrowingStatus.LOST, record.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
    }

    @Test
    void activeRecordObligationCannotBeResolved() {
        assertThrows(IllegalStateException.class, () -> record.resolveObligation());

        assertEquals(BorrowingStatus.ACTIVE, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
    }

    @Test
    void earlyReturnDateIsRejectedWithoutChangingState() {
        assertThrows(IllegalArgumentException.class, () ->
                record.processReturn(BORROW_DATE.minusMinutes(1), ReturnCondition.GOOD));

        assertEquals(BorrowingStatus.ACTIVE, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
    }

    @Test
    void returnedRecordRejectsFurtherReturnAndLossTransitions() {
        record.processReturn(RETURN_DATE, ReturnCondition.DAMAGED);

        assertThrows(IllegalStateException.class, () ->
                record.processReturn(RETURN_DATE.plusDays(1), ReturnCondition.GOOD));

        assertEquals(BorrowingStatus.RETURNED, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertEquals(RETURN_DATE, record.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, record.getReturnCondition());

        assertThrows(IllegalStateException.class, () -> record.markAsLost());

        assertEquals(BorrowingStatus.RETURNED, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertEquals(RETURN_DATE, record.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, record.getReturnCondition());
    }

    @Test
    void lostRecordRejectsFurtherReturnAndLossTransitions() {
        record.markAsLost();

        assertThrows(IllegalStateException.class, () ->
                record.processReturn(RETURN_DATE.plusDays(1), ReturnCondition.GOOD));

        assertEquals(BorrowingStatus.LOST, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());

        assertThrows(IllegalStateException.class, () -> record.markAsLost());

        assertEquals(BorrowingStatus.LOST, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
    }

    @Test
    void persistedRecordsWithSameIdAreEqual() {
        BorrowingRecord persisted = new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                null, null, BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null);
        BorrowingRecord other = new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                RETURN_DATE, ReturnCondition.GOOD, BorrowingStatus.RETURNED, ObligationStatus.RESOLVED, null);

        assertEquals(persisted, other);
        assertEquals(other, persisted);
        assertEquals(persisted.hashCode(), other.hashCode());
    }

    @Test
    void persistedRecordsWithDifferentIdsAreNotEqual() {
        BorrowingRecord persisted = new BorrowingRecord(42, student, bookCopy, BORROW_DATE, DUE_DATE,
                null, null, BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null);
        BorrowingRecord other = new BorrowingRecord(43, student, bookCopy, BORROW_DATE, DUE_DATE,
                null, null, BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null);

        assertNotEquals(persisted, other);
    }

    @Test
    void distinctUnsavedRecordsAreNotEqual() {
        BorrowingRecord other = new BorrowingRecord(student, bookCopy, BORROW_DATE, DUE_DATE);

        assertNotEquals(record, other);
        assertNotEquals(other, record);
        assertEquals(record, record);
    }
}

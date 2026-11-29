package com.libralends.model;

import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.ReturnCondition;

import java.time.LocalDateTime;

public final class BorrowingRecord {

    private final Integer borrowId;
    private final Student student;
    private final BookCopy bookCopy;
    private final LocalDateTime borrowDate;
    private final LocalDateTime dueDate;
    private final LocalDateTime returnDate;
    private final ReturnCondition returnCondition;
    private final BorrowingStatus borrowingStatus;
    private final ObligationStatus obligationStatus;
    private String librarianNotes;

    public BorrowingRecord(Student student, BookCopy bookCopy,
                           LocalDateTime borrowDate, LocalDateTime dueDate) {
        this(null, student, bookCopy, borrowDate, dueDate, null, null,
                BorrowingStatus.ACTIVE, ObligationStatus.PENDING, null);
    }

    public BorrowingRecord(Integer borrowId, Student student, BookCopy bookCopy,
                           LocalDateTime borrowDate, LocalDateTime dueDate,
                           LocalDateTime returnDate, ReturnCondition returnCondition,
                           BorrowingStatus borrowingStatus, ObligationStatus obligationStatus,
                           String librarianNotes) {
        this.borrowId = borrowId;
        this.student = student;
        this.bookCopy = bookCopy;
        this.borrowDate = borrowDate;
        this.dueDate = dueDate;
        this.returnDate = returnDate;
        this.returnCondition = returnCondition;
        this.borrowingStatus = borrowingStatus;
        this.obligationStatus = obligationStatus;
        this.librarianNotes = librarianNotes;
    }

    public Integer getBorrowId() {
        return borrowId;
    }

    public Student getStudent() {
        return student;
    }

    public BookCopy getBookCopy() {
        return bookCopy;
    }

    public LocalDateTime getBorrowDate() {
        return borrowDate;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public LocalDateTime getReturnDate() {
        return returnDate;
    }

    public ReturnCondition getReturnCondition() {
        return returnCondition;
    }

    public BorrowingStatus getBorrowingStatus() {
        return borrowingStatus;
    }

    public ObligationStatus getObligationStatus() {
        return obligationStatus;
    }

    public String getLibrarianNotes() {
        return librarianNotes;
    }

    public void setLibrarianNotes(String librarianNotes) {
        this.librarianNotes = librarianNotes;
    }
}

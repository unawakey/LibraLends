package com.libralends.model;

import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.ReturnCondition;

import java.time.LocalDateTime;
import java.util.Objects;

public final class BorrowingRecord {

    private final Integer borrowId;
    private final Student student;
    private final BookCopy bookCopy;
    private final LocalDateTime borrowDate;
    private final LocalDateTime dueDate;
    private LocalDateTime returnDate;
    private ReturnCondition returnCondition;
    private BorrowingStatus borrowingStatus;
    private ObligationStatus obligationStatus;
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
        this.student = Objects.requireNonNull(student, "student");
        this.bookCopy = Objects.requireNonNull(bookCopy, "bookCopy");
        this.borrowDate = Objects.requireNonNull(borrowDate, "borrowDate");
        this.dueDate = Objects.requireNonNull(dueDate, "dueDate");
        if (!dueDate.isAfter(borrowDate)) {
            throw new IllegalArgumentException("Due date must be after the borrowing date");
        }
        updateLifecycle(borrowingStatus, returnDate, returnCondition, obligationStatus);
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

    public void processReturn(LocalDateTime returnDate, ReturnCondition returnCondition) {
        if (borrowingStatus != BorrowingStatus.ACTIVE) {
            throw new IllegalStateException("Only an active borrowing record can be returned");
        }
        ObligationStatus returnObligation = ObligationStatus.PENDING;
        if (returnCondition == ReturnCondition.GOOD) {
            returnObligation = ObligationStatus.RESOLVED;
        }
        updateLifecycle(BorrowingStatus.RETURNED, returnDate, returnCondition, returnObligation);
    }

    public void markAsLost() {
        if (borrowingStatus != BorrowingStatus.ACTIVE) {
            throw new IllegalStateException("Only an active borrowing record can be marked as lost");
        }
        updateLifecycle(BorrowingStatus.LOST, null, null, ObligationStatus.PENDING);
    }

    public void resolveObligation() {
        if (borrowingStatus == BorrowingStatus.ACTIVE) {
            throw new IllegalStateException("An active borrowing record must have a pending obligation");
        }
        obligationStatus = ObligationStatus.RESOLVED;
    }

    public void setLibrarianNotes(String librarianNotes) {
        this.librarianNotes = librarianNotes;
    }

    private void updateLifecycle(BorrowingStatus status, LocalDateTime returnDate,
                                 ReturnCondition returnCondition, ObligationStatus obligation) {
        Objects.requireNonNull(status, "borrowingStatus must not be null");
        Objects.requireNonNull(obligation, "obligationStatus must not be null");

        if (status == BorrowingStatus.RETURNED) {
            if (returnDate == null || returnCondition == null) {
                throw new IllegalArgumentException("A returned record requires a return date and condition");
            }
            if (returnDate.isBefore(borrowDate)) {
                throw new IllegalArgumentException("Return date cannot precede the borrowing date");
            }
            if (returnCondition == ReturnCondition.GOOD && obligation != ObligationStatus.RESOLVED) {
                throw new IllegalArgumentException("A good return requires a resolved obligation");
            }
        } else {
            if (returnDate != null || returnCondition != null) {
                throw new IllegalArgumentException("An " + status + " record cannot have a return date or condition");
            }
            if (status == BorrowingStatus.ACTIVE && obligation != ObligationStatus.PENDING) {
                throw new IllegalArgumentException("An active borrowing record must have a pending obligation");
            }
        }

        // Apply the new state only after checking the dates, condition and obligation together.
        this.borrowingStatus = status;
        this.returnDate = returnDate;
        this.returnCondition = returnCondition;
        this.obligationStatus = obligation;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof BorrowingRecord)) {
            return false;
        }

        BorrowingRecord other = (BorrowingRecord) obj;

        return borrowId != null && borrowId.equals(other.borrowId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(borrowId);
    }

    @Override
    public String toString() {
        return (borrowId == null ? "New borrowing record" : "Borrowing record " + borrowId)
                + " - " + student.getStudentId() + " / " + bookCopy.getCopyId()
                + " (" + borrowingStatus + ")";
    }

}

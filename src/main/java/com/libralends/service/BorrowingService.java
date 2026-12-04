package com.libralends.service;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public final class BorrowingService {

    public static final int MAX_ACTIVE_LOANS = 3;
    public static final int LOAN_DAYS = 7;

    private final StudentDao students = new StudentDao();
    private final BookCopyDao copies = new BookCopyDao();
    private final BorrowingRecordDao records = new BorrowingRecordDao();
    private final ConnectionFactory connections;

    public BorrowingService() {
        this(DatabaseConnection::getConnection);
    }

    /** The factory opens a fresh connection for each operation and transfers ownership to the service. */
    public BorrowingService(ConnectionFactory connections) {
        this.connections = Objects.requireNonNull(connections, "connections");
    }

    public BorrowingRecord borrowBook(String studentId, String copyId) throws SQLException, BorrowingException {
        return borrowBook(studentId, copyId, null);
    }

    public BorrowingRecord borrowBook(String studentId, String copyId, String notes)
            throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                // The student lock serializes loan-limit checks. The copy lock serializes
                // availability checks with other loans, returns and inventory changes.
                Optional<Student> studentResult = students.findByIdForUpdate(connection, studentId);
                if (studentResult.isEmpty()) {
                    throw studentNotFound(studentId);
                }
                Student student = studentResult.get();
                lockCopy(connection, copyId);

                // Start the repeatable-read snapshot after both locks, so these checks
                // include changes committed by transactions we waited for.
                Optional<BookCopy> copyResult = copies.findById(connection, copyId);
                if (copyResult.isEmpty()) {
                    throw copyNotFound(copyId);
                }
                BookCopy copy = copyResult.get();
                int activeLoans = records.countActiveByStudentId(connection, studentId);
                if (activeLoans >= MAX_ACTIVE_LOANS) {
                    throw new BorrowingException("The student already has the maximum of three active loans.");
                }
                if (records.hasOverdue(connection, studentId)) {
                    throw new BorrowingException("The student has an overdue loan.");
                }
                if (copy.getCirculationPolicy() != CirculationPolicy.BORROWABLE) {
                    throw new BorrowingException("This book copy is for reference only.");
                }
                if (copy.getPhysicalCondition() != PhysicalCondition.GOOD) {
                    String condition = copy.getPhysicalCondition().name().toLowerCase(Locale.ROOT);
                    throw new BorrowingException("This book copy is " + condition + " and cannot be borrowed.");
                }
                if (records.hasActiveLoanForCopy(connection, copyId)) {
                    throw new BorrowingException("This book copy is already on loan.");
                }

                LocalDateTime borrowedAt = currentTime();
                LocalDateTime dueDate = borrowedAt.plusDays(LOAN_DAYS);
                BorrowingRecord record = new BorrowingRecord(student, copy, borrowedAt, dueDate);
                appendNotes(record, notes);
                BorrowingRecord savedRecord = records.create(connection, record);
                connection.commit();
                return savedRecord;
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    public void returnBook(int borrowId, ReturnCondition condition) throws SQLException, BorrowingException {
        returnBook(borrowId, condition, null);
    }

    public void returnBook(int borrowId, ReturnCondition condition, String notes)
            throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                BorrowingRecord record = lockActiveRecordAndCopy(connection, borrowId);
                if (condition == null) {
                    throw new BorrowingException("Select a condition for the returned book copy.");
                }
                LocalDateTime returnedAt = currentTime();
                if (returnedAt.isBefore(record.getBorrowDate())) {
                    throw new BorrowingException("The return date cannot be before the borrowing date.");
                }
                record.processReturn(returnedAt, condition);
                appendNotes(record, notes);
                PhysicalCondition physicalCondition = switch (condition) {
                    case GOOD -> PhysicalCondition.GOOD;
                    case DAMAGED -> PhysicalCondition.DAMAGED;
                };
                // Commit the return and the new copy condition together.
                saveRecordAndCopyCondition(connection, record, physicalCondition);
                connection.commit();
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    public void markAsLost(int borrowId) throws SQLException, BorrowingException {
        markAsLost(borrowId, null);
    }

    public void markAsLost(int borrowId, String notes) throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                BorrowingRecord record = lockActiveRecordAndCopy(connection, borrowId);
                record.markAsLost();
                appendNotes(record, notes);
                saveRecordAndCopyCondition(connection, record, PhysicalCondition.LOST);
                connection.commit();
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    /** Resolves an obligation without notes. An already settled record is left as it is. */
    public void resolveObligation(int borrowId) throws SQLException, BorrowingException {
        resolveObligation(borrowId, null, false);
    }

    /** Resolves a pending obligation and appends any notes. Rejects an already settled record. */
    public void resolveObligation(int borrowId, String notes) throws SQLException, BorrowingException {
        resolveObligation(borrowId, notes, true);
    }

    private void resolveObligation(int borrowId, String notes, boolean rejectAlreadyResolved)
            throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                // Only one transaction may read and settle this obligation at a time.
                lockRecord(connection, borrowId);
                BorrowingRecord record = findRecord(connection, borrowId);
                if (record.getBorrowingStatus() == BorrowingStatus.ACTIVE) {
                    throw new BorrowingException("An active loan's obligation cannot be resolved.");
                }
                if (record.getObligationStatus() == ObligationStatus.RESOLVED) {
                    if (rejectAlreadyResolved) {
                        throw new BorrowingException("Borrowing record " + borrowId
                                + " has no pending damage or loss obligation.");
                    }
                } else {
                    record.resolveObligation();
                    appendNotes(record, notes);
                    saveRecord(connection, record);
                }
                connection.commit();
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    private static void appendNotes(BorrowingRecord record, String notes) {
        if (notes == null || notes.isBlank()) {
            return;
        }
        String savedNotes = record.getLibrarianNotes();
        if (savedNotes == null || savedNotes.isBlank()) {
            record.setLibrarianNotes(notes);
        } else {
            record.setLibrarianNotes(savedNotes + "\n\n" + notes);
        }
    }

    public boolean isCleared(String studentId) throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                Optional<Student> student = students.findById(connection, studentId);
                if (student.isEmpty()) {
                    throw studentNotFound(studentId);
                }
                boolean cleared = !records.hasPendingObligations(connection, studentId);
                connection.commit();
                return cleared;
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    private BorrowingRecord lockActiveRecordAndCopy(Connection connection, int borrowId)
            throws SQLException, BorrowingException {
        // Lifecycle updates lock the record first and the copy second. Borrow eligibility only reads records.
        String copyId = lockRecord(connection, borrowId);
        lockCopy(connection, copyId);
        BorrowingRecord record = findRecord(connection, borrowId);
        if (record.getBorrowingStatus() != BorrowingStatus.ACTIVE) {
            throw new BorrowingException("Borrowing record " + borrowId + " is no longer active.");
        }
        return record;
    }

    private String lockRecord(Connection connection, int borrowId) throws SQLException, BorrowingException {
        Optional<String> lockedCopyId = records.lockByIdAndGetCopyId(connection, borrowId);
        if (lockedCopyId.isEmpty()) {
            throw recordNotFound(borrowId);
        }
        return lockedCopyId.get();
    }

    private BorrowingRecord findRecord(Connection connection, int borrowId) throws SQLException, BorrowingException {
        Optional<BorrowingRecord> record = records.findById(connection, borrowId);
        if (record.isEmpty()) {
            throw recordNotFound(borrowId);
        }
        return record.get();
    }

    private void lockCopy(Connection connection, String copyId) throws SQLException, BorrowingException {
        if (!copies.lockById(connection, copyId)) {
            throw copyNotFound(copyId);
        }
    }

    private void saveRecordAndCopyCondition(Connection connection, BorrowingRecord record, PhysicalCondition condition)
            throws SQLException {
        // The same transaction saves the loan status, notes and physical condition.
        // If either update fails, the copy and its loan keep their previous state.
        saveRecord(connection, record);
        BookCopy copy = record.getBookCopy();
        if (copy.getPhysicalCondition() != condition) {
            copy.setPhysicalCondition(condition);
            if (!copies.update(connection, copy)) {
                throw new SQLException("The book copy condition could not be saved.");
            }
        }
    }

    private void saveRecord(Connection connection, BorrowingRecord record) throws SQLException {
        if (!records.update(connection, record)) {
            throw new SQLException("The borrowing record could not be saved.");
        }
    }

    private static LocalDateTime currentTime() {
        // Match the precision of the schema's DATETIME columns.
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private static BorrowingException studentNotFound(String studentId) {
        return new BorrowingException("Student " + studentId + " was not found.");
    }

    private static BorrowingException copyNotFound(String copyId) {
        return new BorrowingException("Book copy " + copyId + " was not found.");
    }

    private static BorrowingException recordNotFound(int borrowId) {
        return new BorrowingException("Borrowing record " + borrowId + " was not found.");
    }

    @FunctionalInterface
    public interface ConnectionFactory {
        Connection open() throws SQLException;
    }
}

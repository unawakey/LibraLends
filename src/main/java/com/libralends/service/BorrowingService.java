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

public final class BorrowingService {

    private static final int MAX_ACTIVE_LOANS = 3;
    private static final int LOAN_DAYS = 7;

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
        return inTransaction(connection -> {
            Student student = students.findByIdForUpdate(connection, studentId)
                    .orElseThrow(() -> studentNotFound(studentId));
            lockCopy(connection, copyId);

            // InnoDB establishes the repeatable-read snapshot at the first ordinary read.
            // Both single-row locking reads must happen before any eligibility query.
            BookCopy copy = copies.findById(connection, copyId).orElseThrow(() -> copyNotFound(copyId));
            if (records.countActiveByStudentId(connection, studentId) >= MAX_ACTIVE_LOANS) {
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
            if (records.findActiveByCopyId(connection, copyId).isPresent()) {
                throw new BorrowingException("This book copy is already on loan.");
            }

            LocalDateTime borrowedAt = currentTime();
            BorrowingRecord record = new BorrowingRecord(student, copy, borrowedAt, borrowedAt.plusDays(LOAN_DAYS));
            appendNotes(record, notes);
            return records.create(connection, record);
        });
    }

    public void returnBook(int borrowId, ReturnCondition condition) throws SQLException, BorrowingException {
        returnBook(borrowId, condition, null);
    }

    public void returnBook(int borrowId, ReturnCondition condition, String notes)
            throws SQLException, BorrowingException {
        inTransaction(connection -> {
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
            saveRecordAndCondition(connection, record, physicalCondition);
            return null;
        });
    }

    public void markAsLost(int borrowId) throws SQLException, BorrowingException {
        markAsLost(borrowId, null);
    }

    public void markAsLost(int borrowId, String notes) throws SQLException, BorrowingException {
        inTransaction(connection -> {
            BorrowingRecord record = lockActiveRecordAndCopy(connection, borrowId);
            record.markAsLost();
            appendNotes(record, notes);
            saveRecordAndCondition(connection, record, PhysicalCondition.LOST);
            return null;
        });
    }

    public void resolveObligation(int borrowId) throws SQLException, BorrowingException {
        resolveObligation(borrowId, null, false);
    }

    /** Resolves a pending obligation and appends any notes. Rejects an already settled record. */
    public void resolveObligation(int borrowId, String notes) throws SQLException, BorrowingException {
        resolveObligation(borrowId, notes, true);
    }

    private void resolveObligation(int borrowId, String notes, boolean requirePending)
            throws SQLException, BorrowingException {
        inTransaction(connection -> {
            lockRecord(connection, borrowId);
            BorrowingRecord record = findRecord(connection, borrowId);
            if (record.getBorrowingStatus() == BorrowingStatus.ACTIVE) {
                throw new BorrowingException("An active loan's obligation cannot be resolved.");
            }
            if (record.getObligationStatus() == ObligationStatus.PENDING) {
                record.resolveObligation();
                appendNotes(record, notes);
                saveRecord(connection, record);
            } else if (requirePending) {
                throw new BorrowingException("Borrowing record " + borrowId + " has no pending damage or loss obligation.");
            }
            return null;
        });
    }

    private static void appendNotes(BorrowingRecord record, String notes) {
        if (notes == null || notes.isBlank()) {
            return;
        }
        String existing = record.getLibrarianNotes();
        record.setLibrarianNotes(existing == null || existing.isBlank() ? notes : existing + "\n\n" + notes);
    }

    public boolean isCleared(String studentId) throws SQLException, BorrowingException {
        return inTransaction(connection -> {
            students.findById(connection, studentId).orElseThrow(() -> studentNotFound(studentId));
            return !records.hasPendingObligations(connection, studentId);
        });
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
        return records.lockByIdAndGetCopyId(connection, borrowId).orElseThrow(() -> recordNotFound(borrowId));
    }

    private BorrowingRecord findRecord(Connection connection, int borrowId) throws SQLException, BorrowingException {
        return records.findById(connection, borrowId).orElseThrow(() -> recordNotFound(borrowId));
    }

    private void lockCopy(Connection connection, String copyId) throws SQLException, BorrowingException {
        if (!copies.lockById(connection, copyId)) {
            throw copyNotFound(copyId);
        }
    }

    private void saveRecordAndCondition(Connection connection, BorrowingRecord record, PhysicalCondition condition)
            throws SQLException {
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

    private <T> T inTransaction(Transaction<T> transaction) throws SQLException, BorrowingException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                T result = transaction.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | BorrowingException | RuntimeException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                throw exception;
            }
        }
    }

    @FunctionalInterface
    public interface ConnectionFactory {
        Connection open() throws SQLException;
    }

    @FunctionalInterface
    private interface Transaction<T> {
        T execute(Connection connection) throws SQLException, BorrowingException;
    }
}

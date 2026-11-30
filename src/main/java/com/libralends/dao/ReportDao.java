package com.libralends.dao;

import com.libralends.dao.BorrowingRecordDao.ActiveLoanCounts;
import com.libralends.database.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ReportDao {

    public record ActiveBorrowingRow(int borrowId, String studentId, String studentName, String course,
            String copyId, String bookTitle, LocalDateTime borrowDate, LocalDateTime dueDate, boolean overdue) {
    }

    public record BookAvailabilityRow(String bookId, String bookTitle, long totalCopies,
            long availableCopies, long borrowedCopies) {

        public long unavailableCopies() {
            return totalCopies - availableCopies - borrowedCopies;
        }
    }

    public record ClearanceRow(String studentId, String studentName, String course, long activeBorrowings,
            long overdueBorrowings, long pendingObligations) {

        public boolean onHold() {
            return pendingObligations > 0;
        }
    }

    public record SummaryReports(long activeCount, long overdueCount, long studentsOnHold,
            List<ActiveBorrowingRow> activeBorrowings, List<BookAvailabilityRow> bookAvailability,
            List<ClearanceRow> clearance) {

        public SummaryReports {
            activeBorrowings = List.copyOf(activeBorrowings);
            bookAvailability = List.copyOf(bookAvailability);
            clearance = List.copyOf(clearance);
        }
    }

    public SummaryReports loadSummaryReports() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            SummaryReports reports = loadSummaryReports(connection);
            connection.commit();
            return reports;
        }
    }

    /** Uses the caller's transaction. Use repeatable read for a consistent snapshot across queries. */
    public SummaryReports loadSummaryReports(Connection connection) throws SQLException {
        ActiveLoanCounts loanCounts = new BorrowingRecordDao().countActiveLoans(connection);
        List<ActiveBorrowingRow> activeBorrowings = findActiveBorrowings(connection, loanCounts.asOf());
        List<BookAvailabilityRow> bookAvailability = findBookAvailability(connection);
        List<ClearanceRow> clearance = findClearance(connection, loanCounts.asOf());

        // Clearance already contains one row per student, including every student with a pending obligation.
        long studentsOnHold = 0;
        for (ClearanceRow student : clearance) {
            if (student.onHold()) {
                studentsOnHold++;
            }
        }
        return new SummaryReports(loanCounts.active(), loanCounts.overdue(), studentsOnHold,
                activeBorrowings, bookAvailability, clearance);
    }

    private List<ActiveBorrowingRow> findActiveBorrowings(Connection connection, LocalDateTime asOf)
            throws SQLException {
        String sql = """
                SELECT br.borrow_id, s.student_id, CONCAT(s.first_name, ' ', s.last_name) AS student_name,
                       s.course, br.copy_id, b.title, br.borrow_date, br.due_date, br.due_date < ? AS overdue
                FROM borrowing_record br
                JOIN student s ON s.student_id = br.student_id
                JOIN book_copy bc ON bc.copy_id = br.copy_id
                JOIN book b ON b.book_id = bc.book_id
                WHERE br.borrowing_status = 'ACTIVE'
                ORDER BY br.due_date, br.borrow_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, asOf);
            try (ResultSet results = statement.executeQuery()) {
                List<ActiveBorrowingRow> rows = new ArrayList<>();
                while (results.next()) {
                    rows.add(new ActiveBorrowingRow(results.getInt("borrow_id"), results.getString("student_id"),
                            results.getString("student_name"), results.getString("course"),
                            results.getString("copy_id"), results.getString("title"),
                            results.getObject("borrow_date", LocalDateTime.class),
                            results.getObject("due_date", LocalDateTime.class), results.getBoolean("overdue")));
                }
                return rows;
            }
        }
    }

    private List<BookAvailabilityRow> findBookAvailability(Connection connection) throws SQLException {
        // The unique active_copy_id joins at most one borrowing record to each physical copy.
        String sql = """
                SELECT b.book_id, b.title, COUNT(bc.copy_id) AS total_copies,
                       COUNT(CASE WHEN bc.circulation_policy = 'BORROWABLE'
                                  AND bc.physical_condition = 'GOOD'
                                  AND br.active_copy_id IS NULL THEN 1 END) AS available_copies,
                       COUNT(br.active_copy_id) AS borrowed_copies
                FROM book b
                LEFT JOIN book_copy bc ON bc.book_id = b.book_id
                LEFT JOIN borrowing_record br ON br.active_copy_id = bc.copy_id
                GROUP BY b.book_id, b.title
                ORDER BY b.title, b.book_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            List<BookAvailabilityRow> rows = new ArrayList<>();
            while (results.next()) {
                rows.add(new BookAvailabilityRow(results.getString("book_id"), results.getString("title"),
                        results.getLong("total_copies"), results.getLong("available_copies"),
                        results.getLong("borrowed_copies")));
            }
            return rows;
        }
    }

    private List<ClearanceRow> findClearance(Connection connection, LocalDateTime asOf) throws SQLException {
        String sql = """
                SELECT s.student_id, CONCAT(s.first_name, ' ', s.last_name) AS student_name, s.course,
                       COUNT(CASE WHEN br.borrowing_status = 'ACTIVE' THEN 1 END) AS active_count,
                       COUNT(CASE WHEN br.borrowing_status = 'ACTIVE' AND br.due_date < ? THEN 1 END) AS overdue_count,
                       COUNT(CASE WHEN br.obligation_status = 'PENDING' THEN 1 END) AS pending_count
                FROM borrowing_record br
                JOIN student s ON s.student_id = br.student_id
                WHERE br.borrowing_status = 'ACTIVE' OR br.obligation_status = 'PENDING'
                GROUP BY s.student_id, s.first_name, s.last_name, s.course
                HAVING pending_count > 0 OR overdue_count > 0
                ORDER BY s.last_name, s.first_name, s.student_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, asOf);
            try (ResultSet results = statement.executeQuery()) {
                List<ClearanceRow> rows = new ArrayList<>();
                while (results.next()) {
                    rows.add(new ClearanceRow(results.getString("student_id"), results.getString("student_name"),
                            results.getString("course"), results.getLong("active_count"),
                            results.getLong("overdue_count"), results.getLong("pending_count")));
                }
                return rows;
            }
        }
    }
}

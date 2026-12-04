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
import java.util.Objects;

public class ReportDao {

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
        BorrowingRecordDao borrowingRecords = new BorrowingRecordDao();
        ActiveLoanCounts loanCounts = borrowingRecords.countActiveLoans(connection);
        LocalDateTime asOf = loanCounts.asOf();
        List<ActiveBorrowingRow> activeBorrowings = findActiveBorrowings(connection, asOf);
        List<BookAvailabilityRow> bookAvailability = findBookAvailability(connection);
        List<ClearanceRow> clearance = findClearance(connection, asOf);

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
                    int borrowId = results.getInt("borrow_id");
                    String studentId = results.getString("student_id");
                    String studentName = results.getString("student_name");
                    String course = results.getString("course");
                    String copyId = results.getString("copy_id");
                    String bookTitle = results.getString("title");
                    LocalDateTime borrowDate = results.getObject("borrow_date", LocalDateTime.class);
                    LocalDateTime dueDate = results.getObject("due_date", LocalDateTime.class);
                    boolean overdue = results.getBoolean("overdue");
                    rows.add(new ActiveBorrowingRow(borrowId, studentId, studentName, course, copyId,
                            bookTitle, borrowDate, dueDate, overdue));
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
                int bookId = results.getInt("book_id");
                String bookTitle = results.getString("title");
                long totalCopies = results.getLong("total_copies");
                long availableCopies = results.getLong("available_copies");
                long borrowedCopies = results.getLong("borrowed_copies");
                rows.add(new BookAvailabilityRow(bookId, bookTitle, totalCopies, availableCopies, borrowedCopies));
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
                    String studentId = results.getString("student_id");
                    String studentName = results.getString("student_name");
                    String course = results.getString("course");
                    long activeBorrowings = results.getLong("active_count");
                    long overdueBorrowings = results.getLong("overdue_count");
                    long pendingObligations = results.getLong("pending_count");
                    rows.add(new ClearanceRow(studentId, studentName, course, activeBorrowings,
                            overdueBorrowings, pendingObligations));
                }
                return rows;
            }
        }
    }

    public static final class ActiveBorrowingRow {
        private final int borrowId;
        private final String studentId;
        private final String studentName;
        private final String course;
        private final String copyId;
        private final String bookTitle;
        private final LocalDateTime borrowDate;
        private final LocalDateTime dueDate;
        private final boolean overdue;

        public ActiveBorrowingRow(int borrowId, String studentId, String studentName, String course, String copyId,
                String bookTitle, LocalDateTime borrowDate, LocalDateTime dueDate, boolean overdue) {
            this.borrowId = borrowId;
            this.studentId = studentId;
            this.studentName = studentName;
            this.course = course;
            this.copyId = copyId;
            this.bookTitle = bookTitle;
            this.borrowDate = borrowDate;
            this.dueDate = dueDate;
            this.overdue = overdue;
        }

        public int borrowId() {
            return borrowId;
        }

        public String studentId() {
            return studentId;
        }

        public String studentName() {
            return studentName;
        }

        public String course() {
            return course;
        }

        public String copyId() {
            return copyId;
        }

        public String bookTitle() {
            return bookTitle;
        }

        public LocalDateTime borrowDate() {
            return borrowDate;
        }

        public LocalDateTime dueDate() {
            return dueDate;
        }

        public boolean overdue() {
            return overdue;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof ActiveBorrowingRow)) {
                return false;
            }
            ActiveBorrowingRow other = (ActiveBorrowingRow) obj;
            return borrowId == other.borrowId
                    && Objects.equals(studentId, other.studentId)
                    && Objects.equals(studentName, other.studentName)
                    && Objects.equals(course, other.course)
                    && Objects.equals(copyId, other.copyId)
                    && Objects.equals(bookTitle, other.bookTitle)
                    && Objects.equals(borrowDate, other.borrowDate)
                    && Objects.equals(dueDate, other.dueDate)
                    && overdue == other.overdue;
        }

        @Override
        public int hashCode() {
            int hash = Integer.hashCode(borrowId);
            hash = 31 * hash + Objects.hashCode(studentId);
            hash = 31 * hash + Objects.hashCode(studentName);
            hash = 31 * hash + Objects.hashCode(course);
            hash = 31 * hash + Objects.hashCode(copyId);
            hash = 31 * hash + Objects.hashCode(bookTitle);
            hash = 31 * hash + Objects.hashCode(borrowDate);
            hash = 31 * hash + Objects.hashCode(dueDate);
            hash = 31 * hash + Boolean.hashCode(overdue);
            return hash;
        }

        @Override
        public String toString() {
            return "ActiveBorrowingRow[borrowId=" + borrowId
                    + ", studentId=" + studentId
                    + ", studentName=" + studentName
                    + ", course=" + course
                    + ", copyId=" + copyId
                    + ", bookTitle=" + bookTitle
                    + ", borrowDate=" + borrowDate
                    + ", dueDate=" + dueDate
                    + ", overdue=" + overdue + ']';
        }
    }

    public static final class BookAvailabilityRow {
        private final int bookId;
        private final String bookTitle;
        private final long totalCopies;
        private final long availableCopies;
        private final long borrowedCopies;

        public BookAvailabilityRow(int bookId, String bookTitle, long totalCopies,
                                   long availableCopies, long borrowedCopies) {
            this.bookId = bookId;
            this.bookTitle = bookTitle;
            this.totalCopies = totalCopies;
            this.availableCopies = availableCopies;
            this.borrowedCopies = borrowedCopies;
        }

        public int bookId() {
            return bookId;
        }

        public String bookTitle() {
            return bookTitle;
        }

        public long totalCopies() {
            return totalCopies;
        }

        public long availableCopies() {
            return availableCopies;
        }

        public long borrowedCopies() {
            return borrowedCopies;
        }

        public long unavailableCopies() {
            return totalCopies - availableCopies - borrowedCopies;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof BookAvailabilityRow)) {
                return false;
            }
            BookAvailabilityRow other = (BookAvailabilityRow) obj;
            return bookId == other.bookId
                    && Objects.equals(bookTitle, other.bookTitle)
                    && totalCopies == other.totalCopies
                    && availableCopies == other.availableCopies
                    && borrowedCopies == other.borrowedCopies;
        }

        @Override
        public int hashCode() {
            int hash = Integer.hashCode(bookId);
            hash = 31 * hash + Objects.hashCode(bookTitle);
            hash = 31 * hash + Long.hashCode(totalCopies);
            hash = 31 * hash + Long.hashCode(availableCopies);
            hash = 31 * hash + Long.hashCode(borrowedCopies);
            return hash;
        }

        @Override
        public String toString() {
            return "BookAvailabilityRow[bookId=" + bookId
                    + ", bookTitle=" + bookTitle
                    + ", totalCopies=" + totalCopies
                    + ", availableCopies=" + availableCopies
                    + ", borrowedCopies=" + borrowedCopies + ']';
        }
    }

    public static final class ClearanceRow {
        private final String studentId;
        private final String studentName;
        private final String course;
        private final long activeBorrowings;
        private final long overdueBorrowings;
        private final long pendingObligations;

        public ClearanceRow(String studentId, String studentName, String course,
                long activeBorrowings, long overdueBorrowings, long pendingObligations) {
            this.studentId = studentId;
            this.studentName = studentName;
            this.course = course;
            this.activeBorrowings = activeBorrowings;
            this.overdueBorrowings = overdueBorrowings;
            this.pendingObligations = pendingObligations;
        }

        public String studentId() {
            return studentId;
        }

        public String studentName() {
            return studentName;
        }

        public String course() {
            return course;
        }

        public long activeBorrowings() {
            return activeBorrowings;
        }

        public long overdueBorrowings() {
            return overdueBorrowings;
        }

        public long pendingObligations() {
            return pendingObligations;
        }

        public boolean onHold() {
            return pendingObligations > 0;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof ClearanceRow)) {
                return false;
            }
            ClearanceRow other = (ClearanceRow) obj;
            return Objects.equals(studentId, other.studentId)
                    && Objects.equals(studentName, other.studentName)
                    && Objects.equals(course, other.course)
                    && activeBorrowings == other.activeBorrowings
                    && overdueBorrowings == other.overdueBorrowings
                    && pendingObligations == other.pendingObligations;
        }

        @Override
        public int hashCode() {
            int hash = Objects.hashCode(studentId);
            hash = 31 * hash + Objects.hashCode(studentName);
            hash = 31 * hash + Objects.hashCode(course);
            hash = 31 * hash + Long.hashCode(activeBorrowings);
            hash = 31 * hash + Long.hashCode(overdueBorrowings);
            hash = 31 * hash + Long.hashCode(pendingObligations);
            return hash;
        }

        @Override
        public String toString() {
            return "ClearanceRow[studentId=" + studentId
                    + ", studentName=" + studentName
                    + ", course=" + course
                    + ", activeBorrowings=" + activeBorrowings
                    + ", overdueBorrowings=" + overdueBorrowings
                    + ", pendingObligations=" + pendingObligations + ']';
        }
    }

    public static final class SummaryReports {
        private final long activeCount;
        private final long overdueCount;
        private final long studentsOnHold;
        private final List<ActiveBorrowingRow> activeBorrowings;
        private final List<BookAvailabilityRow> bookAvailability;
        private final List<ClearanceRow> clearance;

        public SummaryReports(long activeCount, long overdueCount, long studentsOnHold,
                List<ActiveBorrowingRow> activeBorrowings, List<BookAvailabilityRow> bookAvailability, List<ClearanceRow> clearance) {
            this.activeCount = activeCount;
            this.overdueCount = overdueCount;
            this.studentsOnHold = studentsOnHold;
            this.activeBorrowings = List.copyOf(activeBorrowings);
            this.bookAvailability = List.copyOf(bookAvailability);
            this.clearance = List.copyOf(clearance);
        }

        public long activeCount() {
            return activeCount;
        }

        public long overdueCount() {
            return overdueCount;
        }

        public long studentsOnHold() {
            return studentsOnHold;
        }

        public List<ActiveBorrowingRow> activeBorrowings() {
            return activeBorrowings;
        }

        public List<BookAvailabilityRow> bookAvailability() {
            return bookAvailability;
        }

        public List<ClearanceRow> clearance() {
            return clearance;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof SummaryReports)) {
                return false;
            }
            SummaryReports other = (SummaryReports) obj;
            return activeCount == other.activeCount
                    && overdueCount == other.overdueCount
                    && studentsOnHold == other.studentsOnHold
                    && Objects.equals(activeBorrowings, other.activeBorrowings)
                    && Objects.equals(bookAvailability, other.bookAvailability)
                    && Objects.equals(clearance, other.clearance);
        }

        @Override
        public int hashCode() {
            int hash = Long.hashCode(activeCount);
            hash = 31 * hash + Long.hashCode(overdueCount);
            hash = 31 * hash + Long.hashCode(studentsOnHold);
            hash = 31 * hash + Objects.hashCode(activeBorrowings);
            hash = 31 * hash + Objects.hashCode(bookAvailability);
            hash = 31 * hash + Objects.hashCode(clearance);
            return hash;
        }

        @Override
        public String toString() {
            return "SummaryReports[activeCount=" + activeCount
                    + ", overdueCount=" + overdueCount
                    + ", studentsOnHold=" + studentsOnHold
                    + ", activeBorrowings=" + activeBorrowings
                    + ", bookAvailability=" + bookAvailability
                    + ", clearance=" + clearance + ']';
        }
    }
}

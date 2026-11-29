package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class BorrowingRecordDao {

    public record ActiveLoanCounts(long active, long overdue, LocalDateTime asOf) {
    }

    public record ActiveLoanRow(int borrowId, String studentName, String copyId, String bookTitle,
                                LocalDateTime dueDate, boolean overdue) {
    }

    private static final String RECORD_COLUMNS = "br.borrow_id, br.borrow_date, br.due_date, "
            + "br.return_date, br.return_condition, br.borrowing_status, br.obligation_status, "
            + "br.librarian_notes, "
            + "s.student_id, s.first_name, s.last_name, s.course, s.contact_no, "
            + BookCopyDao.COPY_WITH_BOOK_COLUMNS;
    private static final String RECORD_JOINS = " FROM borrowing_record br "
            + "JOIN student s ON s.student_id = br.student_id "
            + "JOIN book_copy bc ON bc.copy_id = br.copy_id "
            + "JOIN book b ON b.book_id = bc.book_id "
            + "JOIN book_author ba ON ba.book_id = b.book_id "
            + "JOIN author a ON a.author_id = ba.author_id ";

    public BorrowingRecord create(BorrowingRecord record) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return create(connection, record);
        }
    }

    public BorrowingRecord create(Connection connection, BorrowingRecord record) throws SQLException {
        String sql = "INSERT INTO borrowing_record "
                + "(student_id, copy_id, borrow_date, due_date, return_date, return_condition, "
                + "borrowing_status, obligation_status, librarian_notes) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, record.getStudent().getStudentId());
            statement.setString(2, record.getBookCopy().getCopyId());
            statement.setTimestamp(3, Timestamp.valueOf(record.getBorrowDate()));
            statement.setTimestamp(4, Timestamp.valueOf(record.getDueDate()));
            setNullableTimestamp(statement, 5, record.getReturnDate());
            setNullableEnum(statement, 6, record.getReturnCondition());
            statement.setString(7, record.getBorrowingStatus().name());
            statement.setString(8, record.getObligationStatus().name());
            statement.setString(9, record.getLibrarianNotes());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Inserting the borrowing record did not affect exactly one row.");
            }
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The database did not return a generated borrowing ID.");
                }
                return copyWithId(record, keys.getInt(1));
            }
        }
    }

    public Optional<BorrowingRecord> findById(int borrowId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, borrowId);
        }
    }

    public Optional<BorrowingRecord> findById(Connection connection, int borrowId) throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.borrow_id = ? ORDER BY a.author_id";
        List<BorrowingRecord> records = queryRecords(connection, sql, statement -> statement.setInt(1, borrowId));
        return records.isEmpty() ? Optional.empty() : Optional.of(records.getFirst());
    }

    /** Locks the borrowing record in the caller's transaction and returns its immutable copy ID. */
    public Optional<String> lockByIdAndGetCopyId(Connection connection, int borrowId) throws SQLException {
        String sql = "SELECT copy_id FROM borrowing_record WHERE borrow_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, borrowId);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? Optional.of(results.getString("copy_id")) : Optional.empty();
            }
        }
    }

    public List<BorrowingRecord> findAll() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAll(connection);
        }
    }

    public List<BorrowingRecord> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "ORDER BY br.borrow_id, a.author_id";
        return queryRecords(connection, sql, statement -> { });
    }

    /** Finds damage and loss obligations. A null status includes both pending and resolved records. */
    public List<BorrowingRecord> findObligations(Connection connection, ObligationStatus status)
            throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE (br.borrowing_status = 'LOST' "
                + "OR (br.borrowing_status = 'RETURNED' AND br.return_condition = 'DAMAGED')) "
                + (status == null ? "" : "AND br.obligation_status = ? ")
                + "ORDER BY br.borrow_id DESC, a.author_id";
        return queryRecords(connection, sql, statement -> {
            if (status != null) {
                statement.setString(1, status.name());
            }
        });
    }

    public List<BorrowingRecord> findByStudentId(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findByStudentId(connection, studentId);
        }
    }

    public List<BorrowingRecord> findByStudentId(Connection connection, String studentId) throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.student_id = ? ORDER BY br.borrow_date DESC, br.borrow_id DESC, a.author_id";
        return queryRecords(connection, sql, statement -> statement.setString(1, studentId));
    }

    public List<BorrowingRecord> findActive() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findActive(connection);
        }
    }

    public List<BorrowingRecord> findActive(Connection connection) throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.borrowing_status = 'ACTIVE' ORDER BY br.due_date, br.borrow_id, a.author_id";
        return queryRecords(connection, sql, statement -> { });
    }

    public ActiveLoanCounts countActiveLoans(Connection connection) throws SQLException {
        String sql = """
                SELECT COUNT(*) AS active_count,
                       COUNT(CASE WHEN due_date < CURRENT_TIMESTAMP THEN 1 END) AS overdue_count,
                       CURRENT_TIMESTAMP AS as_of
                FROM borrowing_record
                WHERE borrowing_status = 'ACTIVE'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            results.next();
            return new ActiveLoanCounts(results.getLong("active_count"), results.getLong("overdue_count"),
                    results.getObject("as_of", LocalDateTime.class));
        }
    }

    public List<ActiveLoanRow> findActiveLoanRows(Connection connection, LocalDateTime asOf)
            throws SQLException {
        String sql = """
                SELECT br.borrow_id, CONCAT(s.first_name, ' ', s.last_name) AS student_name,
                       br.copy_id, b.title, br.due_date, br.due_date < ? AS overdue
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
                List<ActiveLoanRow> rows = new ArrayList<>();
                while (results.next()) {
                    rows.add(new ActiveLoanRow(results.getInt("borrow_id"), results.getString("student_name"),
                            results.getString("copy_id"), results.getString("title"),
                            results.getObject("due_date", LocalDateTime.class), results.getBoolean("overdue")));
                }
                return rows;
            }
        }
    }

    public List<BorrowingRecord> findActiveByStudentId(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findActiveByStudentId(connection, studentId);
        }
    }

    public List<BorrowingRecord> findActiveByStudentId(Connection connection, String studentId)
            throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.borrowing_status = 'ACTIVE' AND br.student_id = ? "
                + "ORDER BY br.due_date, br.borrow_id, a.author_id";
        return queryRecords(connection, sql, statement -> statement.setString(1, studentId));
    }

    public Optional<BorrowingRecord> findActiveByCopyId(String copyId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findActiveByCopyId(connection, copyId);
        }
    }

    public Optional<BorrowingRecord> findActiveByCopyId(Connection connection, String copyId)
            throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.borrowing_status = 'ACTIVE' AND br.copy_id = ? "
                + "ORDER BY br.borrow_id, a.author_id";
        List<BorrowingRecord> records = queryRecords(connection, sql, statement -> statement.setString(1, copyId));
        return records.isEmpty() ? Optional.empty() : Optional.of(records.getFirst());
    }

    public List<BorrowingRecord> findOverdue() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findOverdue(connection);
        }
    }

    public List<BorrowingRecord> findOverdue(Connection connection) throws SQLException {
        String sql = "SELECT " + RECORD_COLUMNS + RECORD_JOINS
                + "WHERE br.borrowing_status = 'ACTIVE' AND br.due_date < CURRENT_TIMESTAMP "
                + "ORDER BY br.due_date, br.borrow_id, a.author_id";
        return queryRecords(connection, sql, statement -> { });
    }

    public int countActiveByStudentId(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return countActiveByStudentId(connection, studentId);
        }
    }

    public int countActiveByStudentId(Connection connection, String studentId) throws SQLException {
        String sql = "SELECT COUNT(*) AS active_count FROM borrowing_record "
                + "WHERE student_id = ? AND borrowing_status = 'ACTIVE'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, studentId);
            try (ResultSet results = statement.executeQuery()) {
                results.next();
                return results.getInt("active_count");
            }
        }
    }

    public boolean hasOverdue(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return hasOverdue(connection, studentId);
        }
    }

    public boolean hasOverdue(Connection connection, String studentId) throws SQLException {
        String sql = "SELECT EXISTS(SELECT 1 FROM borrowing_record "
                + "WHERE student_id = ? AND borrowing_status = 'ACTIVE' "
                + "AND due_date < CURRENT_TIMESTAMP) AS has_overdue";
        return queryBoolean(connection, sql, studentId, "has_overdue");
    }

    public boolean hasPendingObligations(String studentId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return hasPendingObligations(connection, studentId);
        }
    }

    public boolean hasPendingObligations(Connection connection, String studentId) throws SQLException {
        String sql = "SELECT EXISTS(SELECT 1 FROM borrowing_record "
                + "WHERE student_id = ? AND obligation_status = 'PENDING') AS has_pending";
        return queryBoolean(connection, sql, studentId, "has_pending");
    }

    /** Returns the IDs from the student table so they match the IDs loaded by StudentDao. */
    public Set<String> findStudentIdsWithPendingObligations(Connection connection) throws SQLException {
        String sql = "SELECT DISTINCT s.student_id FROM student s "
                + "JOIN borrowing_record br ON br.student_id = s.student_id "
                + "WHERE br.obligation_status = 'PENDING'";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            Set<String> studentIds = new HashSet<>();
            while (results.next()) {
                studentIds.add(results.getString("student_id"));
            }
            return studentIds;
        }
    }

    public boolean update(BorrowingRecord record) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return update(connection, record);
        }
    }

    public boolean update(Connection connection, BorrowingRecord record) throws SQLException {
        if (record.getBorrowId() == null) {
            throw new IllegalArgumentException("A borrowing record must have an ID before it can be updated.");
        }
        String sql = "UPDATE borrowing_record SET return_date = ?, return_condition = ?, "
                + "borrowing_status = ?, obligation_status = ?, librarian_notes = ? WHERE borrow_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setNullableTimestamp(statement, 1, record.getReturnDate());
            setNullableEnum(statement, 2, record.getReturnCondition());
            statement.setString(3, record.getBorrowingStatus().name());
            statement.setString(4, record.getObligationStatus().name());
            statement.setString(5, record.getLibrarianNotes());
            statement.setInt(6, record.getBorrowId());
            return statement.executeUpdate() == 1;
        }
    }

    public boolean updateLibrarianNotes(int borrowId, String notes) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return updateLibrarianNotes(connection, borrowId, notes);
        }
    }

    public boolean updateLibrarianNotes(Connection connection, int borrowId, String notes) throws SQLException {
        String sql = "UPDATE borrowing_record SET librarian_notes = ? WHERE borrow_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, notes);
            statement.setInt(2, borrowId);
            return statement.executeUpdate() == 1;
        }
    }

    private static List<BorrowingRecord> queryRecords(Connection connection, String sql,
                                                       StatementBinder binder) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet results = statement.executeQuery()) {
                return mapRecords(results);
            }
        }
    }

    private static boolean queryBoolean(Connection connection, String sql, String studentId,
                                        String column) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, studentId);
            try (ResultSet results = statement.executeQuery()) {
                results.next();
                return results.getBoolean(column);
            }
        }
    }

    private static List<BorrowingRecord> mapRecords(ResultSet results) throws SQLException {
        Map<Integer, RecordRow> rows = new LinkedHashMap<>();
        while (results.next()) {
            int borrowId = results.getInt("borrow_id");
            RecordRow row = rows.get(borrowId);
            if (row == null) {
                Timestamp returnTimestamp = results.getTimestamp("return_date");
                String returnCondition = results.getString("return_condition");
                row = new RecordRow(
                        borrowId,
                        StudentDao.mapStudent(results),
                        results.getString("copy_id"),
                        CirculationPolicy.valueOf(results.getString("circulation_policy")),
                        PhysicalCondition.valueOf(results.getString("physical_condition")),
                        results.getString("book_id"),
                        results.getString("title"),
                        results.getString("isbn"),
                        results.getString("genre"),
                        results.getTimestamp("borrow_date").toLocalDateTime(),
                        results.getTimestamp("due_date").toLocalDateTime(),
                        returnTimestamp == null ? null : returnTimestamp.toLocalDateTime(),
                        returnCondition == null ? null : ReturnCondition.valueOf(returnCondition),
                        BorrowingStatus.valueOf(results.getString("borrowing_status")),
                        ObligationStatus.valueOf(results.getString("obligation_status")),
                        results.getString("librarian_notes")
                );
                rows.put(borrowId, row);
            }
            row.authors().add(AuthorDao.mapAuthor(results));
        }

        List<BorrowingRecord> records = new ArrayList<>(rows.size());
        for (RecordRow row : rows.values()) {
            Book book = new Book(row.bookId(), row.title(), row.isbn(), row.genre(), row.authors());
            BookCopy copy = new BookCopy(row.copyId(), book, row.policy(), row.condition());
            records.add(new BorrowingRecord(
                    row.borrowId(), row.student(), copy, row.borrowDate(), row.dueDate(),
                    row.returnDate(), row.returnCondition(), row.status(), row.obligationStatus(), row.notes()
            ));
        }
        return records;
    }

    private static BorrowingRecord copyWithId(BorrowingRecord record, int borrowId) {
        return new BorrowingRecord(
                borrowId, record.getStudent(), record.getBookCopy(), record.getBorrowDate(),
                record.getDueDate(), record.getReturnDate(), record.getReturnCondition(),
                record.getBorrowingStatus(), record.getObligationStatus(), record.getLibrarianNotes()
        );
    }

    private static void setNullableTimestamp(PreparedStatement statement, int index,
                                             java.time.LocalDateTime value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.TIMESTAMP);
        } else {
            statement.setTimestamp(index, Timestamp.valueOf(value));
        }
    }

    private static void setNullableEnum(PreparedStatement statement, int index, Enum<?> value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value.name());
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private record RecordRow(int borrowId, Student student, String copyId,
                             CirculationPolicy policy, PhysicalCondition condition,
                             String bookId, String title, String isbn, String genre,
                             java.time.LocalDateTime borrowDate, java.time.LocalDateTime dueDate,
                             java.time.LocalDateTime returnDate, ReturnCondition returnCondition,
                             BorrowingStatus status, ObligationStatus obligationStatus,
                             String notes, List<Author> authors) {
        private RecordRow(int borrowId, Student student, String copyId,
                          CirculationPolicy policy, PhysicalCondition condition,
                          String bookId, String title, String isbn, String genre,
                          java.time.LocalDateTime borrowDate, java.time.LocalDateTime dueDate,
                          java.time.LocalDateTime returnDate, ReturnCondition returnCondition,
                          BorrowingStatus status, ObligationStatus obligationStatus, String notes) {
            this(borrowId, student, copyId, policy, condition, bookId, title, isbn, genre,
                    borrowDate, dueDate, returnDate, returnCondition, status, obligationStatus,
                    notes, new ArrayList<>());
        }
    }
}

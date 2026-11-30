package com.libralends.dao;

import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class BookCopyDao {

    static final String COPY_WITH_BOOK_COLUMNS = "bc.copy_id, bc.circulation_policy, "
            + "bc.physical_condition, " + BookDao.BOOK_WITH_AUTHORS_COLUMNS;
    static final String COPY_WITH_BOOK_JOINS = " FROM book_copy bc "
            + "JOIN book b ON b.book_id = bc.book_id "
            + "JOIN book_author ba ON ba.book_id = b.book_id "
            + "JOIN author a ON a.author_id = ba.author_id ";
    private static final String LOAN_STATE_COLUMNS = ", EXISTS (SELECT 1 FROM borrowing_record br "
            + "WHERE br.active_copy_id = bc.copy_id) AS actively_borrowed, "
            + "EXISTS (SELECT 1 FROM borrowing_record br WHERE br.copy_id = bc.copy_id "
            + "AND br.obligation_status = 'PENDING') AS pending_obligation";

    public record InventoryEntry(BookCopy copy, boolean activelyBorrowed, boolean pendingObligation) {
    }

    public record CopyCounts(long total, long available) {
    }

    public enum InventoryUpdateResult {
        UPDATED, MISSING, BORROWED, CHANGED, LOSS_WORKFLOW_REQUIRED, PENDING_OBLIGATION
    }

    public boolean create(BookCopy copy) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return create(connection, copy);
        }
    }

    public boolean create(Connection connection, BookCopy copy) throws SQLException {
        String sql = "INSERT INTO book_copy "
                + "(copy_id, book_id, circulation_policy, physical_condition) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copy.getCopyId());
            statement.setString(2, copy.getBook().getBookId());
            statement.setString(3, copy.getCirculationPolicy().name());
            statement.setString(4, copy.getPhysicalCondition().name());
            return statement.executeUpdate() == 1;
        }
    }

    public Optional<BookCopy> findById(String copyId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findById(connection, copyId);
        }
    }

    public Optional<BookCopy> findById(Connection connection, String copyId) throws SQLException {
        String sql = "SELECT " + COPY_WITH_BOOK_COLUMNS + COPY_WITH_BOOK_JOINS
                + "WHERE bc.copy_id = ? ORDER BY a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copyId);
            List<BookCopy> copies = readCopies(statement);
            return copies.isEmpty() ? Optional.empty() : Optional.of(copies.getFirst());
        }
    }

    /** Locks the physical copy row in the caller's transaction and reports whether it exists. */
    public boolean lockById(Connection connection, String copyId) throws SQLException {
        String sql = "SELECT copy_id FROM book_copy WHERE copy_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copyId);
            try (ResultSet results = statement.executeQuery()) {
                return results.next();
            }
        }
    }

    public List<BookCopy> findAll() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAll(connection);
        }
    }

    public List<BookCopy> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + COPY_WITH_BOOK_COLUMNS + COPY_WITH_BOOK_JOINS
                + "ORDER BY bc.copy_id, a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            return readCopies(statement);
        }
    }

    public List<InventoryEntry> findInventory(Connection connection) throws SQLException {
        String sql = "SELECT " + COPY_WITH_BOOK_COLUMNS + LOAN_STATE_COLUMNS + COPY_WITH_BOOK_JOINS
                + "ORDER BY bc.copy_id, a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            List<InventoryEntry> inventory = new ArrayList<>();
            BookCopy copy = null;
            List<Author> authors = new ArrayList<>();

            // Each copy's rows are together, with one row per author.
            while (results.next()) {
                String copyId = results.getString("copy_id");
                Author author = AuthorDao.mapAuthor(results);
                if (copy == null || !copyId.equals(copy.getCopyId())) {
                    if (copy != null) {
                        copy.getBook().setAuthors(authors);
                    }
                    copy = mapCopy(results, author);
                    inventory.add(new InventoryEntry(copy, results.getBoolean("actively_borrowed"),
                            results.getBoolean("pending_obligation")));
                    authors = new ArrayList<>();
                }
                authors.add(author);
            }
            if (copy != null) {
                copy.getBook().setAuthors(authors);
            }
            return List.copyOf(inventory);
        }
    }

    public List<BookCopy> findByBookId(String bookId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findByBookId(connection, bookId);
        }
    }

    public List<BookCopy> findByBookId(Connection connection, String bookId) throws SQLException {
        String sql = "SELECT " + COPY_WITH_BOOK_COLUMNS + COPY_WITH_BOOK_JOINS
                + "WHERE bc.book_id = ? ORDER BY bc.copy_id, a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, bookId);
            return readCopies(statement);
        }
    }

    public boolean update(BookCopy copy) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return update(connection, copy);
        }
    }

    public boolean update(Connection connection, BookCopy copy) throws SQLException {
        String sql = "UPDATE book_copy SET circulation_policy = ?, physical_condition = ? "
                + "WHERE copy_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copy.getCirculationPolicy().name());
            statement.setString(2, copy.getPhysicalCondition().name());
            statement.setString(3, copy.getCopyId());
            return statement.executeUpdate() == 1;
        }
    }

    public InventoryUpdateResult updateInventory(BookCopy expected, CirculationPolicy policy,
                                                 PhysicalCondition condition) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                InventoryUpdateResult result = updateInventory(connection, expected, policy, condition);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException exception) {
                DatabaseConnection.rollback(connection, exception);
                throw exception;
            }
        }
    }

    /** Uses the caller's read-committed transaction. The caller commits or rolls back. */
    InventoryUpdateResult updateInventory(Connection connection, BookCopy expected, CirculationPolicy policy,
                                          PhysicalCondition condition) throws SQLException {
        if (connection.getAutoCommit()
                || connection.getTransactionIsolation() != Connection.TRANSACTION_READ_COMMITTED) {
            throw new SQLException("Inventory updates require a read-committed transaction.");
        }
        String copyId = expected.getCopyId();
        // Circulation also locks this row. Read the committed loan state after acquiring the lock
        // without locking borrowing records, which returns and losses lock before the copy.
        if (!lockById(connection, copyId)) {
            return InventoryUpdateResult.MISSING;
        }
        String sql = "SELECT bc.book_id, bc.circulation_policy, bc.physical_condition"
                + LOAN_STATE_COLUMNS + " FROM book_copy bc WHERE bc.copy_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copyId);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) {
                    return InventoryUpdateResult.MISSING;
                }
                if (results.getBoolean("actively_borrowed")) {
                    return InventoryUpdateResult.BORROWED;
                }
                CirculationPolicy currentPolicy = CirculationPolicy.valueOf(results.getString("circulation_policy"));
                PhysicalCondition currentCondition = PhysicalCondition.valueOf(results.getString("physical_condition"));
                if (currentPolicy != expected.getCirculationPolicy()
                        || currentCondition != expected.getPhysicalCondition()
                        || !expected.getBook().getBookId().equals(results.getString("book_id"))) {
                    return InventoryUpdateResult.CHANGED;
                }
                if (condition != currentCondition) {
                    if (condition == PhysicalCondition.LOST || currentCondition == PhysicalCondition.LOST) {
                        return InventoryUpdateResult.LOSS_WORKFLOW_REQUIRED;
                    }
                    if (results.getBoolean("pending_obligation")) {
                        return InventoryUpdateResult.PENDING_OBLIGATION;
                    }
                } else if (policy == currentPolicy) {
                    return InventoryUpdateResult.UPDATED;
                }
            }
        }
        if (!update(connection, new BookCopy(copyId, expected.getBook(), policy, condition))) {
            throw new SQLException("The book copy inventory update did not affect exactly one row.");
        }
        return InventoryUpdateResult.UPDATED;
    }

    public boolean delete(String copyId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return delete(connection, copyId);
        }
    }

    public boolean delete(Connection connection, String copyId) throws SQLException {
        String sql = "DELETE FROM book_copy WHERE copy_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, copyId);
            return statement.executeUpdate() == 1;
        }
    }

    public List<BookCopy> findAvailable() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return findAvailable(connection);
        }
    }

    public List<BookCopy> findAvailable(Connection connection) throws SQLException {
        String sql = "SELECT " + COPY_WITH_BOOK_COLUMNS + COPY_WITH_BOOK_JOINS
                + "WHERE bc.circulation_policy = 'BORROWABLE' "
                + "AND bc.physical_condition = 'GOOD' "
                + "AND NOT EXISTS (SELECT 1 FROM borrowing_record br "
                + "WHERE br.copy_id = bc.copy_id AND br.borrowing_status = 'ACTIVE') "
                + "ORDER BY bc.copy_id, a.author_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            return readCopies(statement);
        }
    }

    public CopyCounts countInventory(Connection connection) throws SQLException {
        String sql = """
                SELECT COUNT(*) AS total_copies,
                       COUNT(CASE WHEN bc.circulation_policy = 'BORROWABLE'
                                   AND bc.physical_condition = 'GOOD'
                                   AND br.active_copy_id IS NULL THEN 1 END) AS available_copies
                FROM book_copy bc
                LEFT JOIN borrowing_record br ON br.active_copy_id = bc.copy_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            results.next();
            return new CopyCounts(results.getLong("total_copies"), results.getLong("available_copies"));
        }
    }

    private static List<BookCopy> readCopies(PreparedStatement statement) throws SQLException {
        try (ResultSet results = statement.executeQuery()) {
            List<BookCopy> copies = new ArrayList<>();
            BookCopy copy = null;
            List<Author> authors = new ArrayList<>();

            // Each copy's rows are together, with one row per author.
            while (results.next()) {
                String copyId = results.getString("copy_id");
                Author author = AuthorDao.mapAuthor(results);
                if (copy == null || !copyId.equals(copy.getCopyId())) {
                    if (copy != null) {
                        copy.getBook().setAuthors(authors);
                    }
                    copy = mapCopy(results, author);
                    copies.add(copy);
                    authors = new ArrayList<>();
                }
                authors.add(author);
            }
            if (copy != null) {
                copy.getBook().setAuthors(authors);
            }
            return copies;
        }
    }

    static BookCopy mapCopy(ResultSet results, Author firstAuthor) throws SQLException {
        String copyId = results.getString("copy_id");
        Book book = BookDao.mapBook(results, firstAuthor);
        CirculationPolicy policy = CirculationPolicy.valueOf(results.getString("circulation_policy"));
        PhysicalCondition condition = PhysicalCondition.valueOf(results.getString("physical_condition"));
        return new BookCopy(copyId, book, policy, condition);
    }
}

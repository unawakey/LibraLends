package com.libralends.dao;

import com.libralends.dao.ReportDao.ActiveBorrowingRow;
import com.libralends.dao.ReportDao.BookAvailabilityRow;
import com.libralends.dao.ReportDao.ClearanceRow;
import com.libralends.dao.ReportDao.SummaryReports;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportDaoIT {

    private static final LocalDateTime PAST = LocalDateTime.of(2020, 1, 6, 9, 30);
    private static final LocalDateTime FUTURE = LocalDateTime.of(2099, 1, 6, 9, 30);

    private final ReportDao reports = new ReportDao();
    private final BookCopyDao copies = new BookCopyDao();
    private final BorrowingRecordDao loans = new BorrowingRecordDao();
    private final String prefix = TestDatabase.fixtureId();
    private Connection connection;

    @BeforeEach
    void setUp() throws SQLException {
        connection = TestDatabase.getConnection();
        connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        connection.setAutoCommit(false);
    }

    @AfterEach
    void tearDown() throws SQLException {
        TestDatabase.rollbackAndClose(connection);
    }

    @Test
    void emptyDatabaseReturnsZeroCountsAndEmptyReports() throws SQLException {
        // Empty the report sources only within this test transaction.
        try (var clearLoans = connection.prepareStatement("DELETE FROM borrowing_record");
             var clearCopies = connection.prepareStatement("DELETE FROM book_copy");
             var clearBooks = connection.prepareStatement("DELETE FROM book")) {
            clearLoans.executeUpdate();
            clearCopies.executeUpdate();
            clearBooks.executeUpdate();
        }
        assertEquals(new SummaryReports(0, 0, 0, List.of(), List.of(), List.of()),
                reports.loadSummaryReports(connection));
    }

    @Test
    void countsAndOrdersActiveLoansUsingDueDates() throws SQLException {
        var before = reports.loadSummaryReports(connection);
        Book book = TestDatabase.createBook(connection, prefix + "B");
        Student first = TestDatabase.createStudent(connection, prefix + "S1");
        Student second = TestDatabase.createStudent(connection, prefix + "S2");
        BorrowingRecord later = borrow(first, goodCopy(book, "C1"), FUTURE.plusDays(1));
        BorrowingRecord overdue = borrow(first, goodCopy(book, "C2"), PAST);
        BorrowingRecord sooner = borrow(second, goodCopy(book, "C3"), FUTURE);

        var result = reports.loadSummaryReports(connection);
        assertEquals(before.activeCount() + 3, result.activeCount());
        assertEquals(before.overdueCount() + 1, result.overdueCount());
        assertEquals(before.studentsOnHold() + 2, result.studentsOnHold());
        assertEquals(List.of(row(overdue, true), row(sooner, false), row(later, false)),
                result.activeBorrowings().stream().filter(row -> row.studentId().startsWith(prefix)).toList());
        assertEquals(List.of(clearance(first, 2, 1, 2), clearance(second, 1, 0, 1)), fixtureClearance(result));
    }

    @Test
    void groupsInventoryByBookAndCountsEachPhysicalCopyOnce() throws SQLException {
        Book stock = TestDatabase.createBook(connection, prefix + "B1");
        Book empty = TestDatabase.createBook(connection, prefix + "B2");
        Student student = TestDatabase.createStudent(connection, prefix + "S");
        BookCopy available = goodCopy(stock, "C1");
        BookCopy borrowed = goodCopy(stock, "C2");
        createCopy(stock, "C3", CirculationPolicy.BORROWABLE, PhysicalCondition.DAMAGED);
        createCopy(stock, "C4", CirculationPolicy.BORROWABLE, PhysicalCondition.LOST);
        createCopy(stock, "C5", CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.GOOD);

        for (BookCopy copy : List.of(available, borrowed)) {
            returnCopy(borrow(student, copy, PAST), ReturnCondition.GOOD);
            returnCopy(borrow(student, copy, PAST.plusDays(7)), ReturnCondition.GOOD);
        }
        borrow(student, borrowed, FUTURE);

        var result = reports.loadSummaryReports(connection);
        List<BookAvailabilityRow> inventory = new ArrayList<>();
        for (BookAvailabilityRow row : result.bookAvailability()) {
            if (row.bookTitle().startsWith("Library " + prefix)) {
                inventory.add(row);
            }
        }
        assertEquals(List.of(new BookAvailabilityRow(stock.getBookId(), stock.getTitle(), 5, 1, 1),
                new BookAvailabilityRow(empty.getBookId(), empty.getTitle(), 0, 0, 0)), inventory);
        assertEquals(3, inventory.getFirst().unavailableCopies());
        assertEquals(0, inventory.getLast().unavailableCopies());
        for (var row : inventory) {
            assertEquals(row.totalCopies(), row.availableCopies() + row.borrowedCopies() + row.unavailableCopies());
        }
    }

    @Test
    void groupsDamagedAndLostObligationsWithoutActiveLoansAndExcludesResolvedObligations() throws SQLException {
        var before = reports.loadSummaryReports(connection);
        Book book = TestDatabase.createBook(connection, prefix + "B");
        Student damaged = TestDatabase.createStudent(connection, prefix + "S1");
        Student lost = TestDatabase.createStudent(connection, prefix + "S2");
        Student cleared = TestDatabase.createStudent(connection, prefix + "S3");
        returnCopy(borrow(damaged, goodCopy(book, "C1"), PAST), ReturnCondition.DAMAGED);
        var lostRecord = borrow(lost, goodCopy(book, "C2"), PAST);
        lostRecord.markAsLost();
        assertTrue(loans.update(connection, lostRecord));
        var anotherLoss = borrow(damaged, goodCopy(book, "C3"), PAST);
        anotherLoss.markAsLost();
        assertTrue(loans.update(connection, anotherLoss));

        var resolved = borrow(damaged, goodCopy(book, "C4"), PAST);
        returnCopy(resolved, ReturnCondition.DAMAGED);
        resolved.resolveObligation();
        assertTrue(loans.update(connection, resolved));
        returnCopy(borrow(cleared, goodCopy(book, "C5"), PAST), ReturnCondition.GOOD);

        var result = reports.loadSummaryReports(connection);
        assertEquals(before.activeCount(), result.activeCount());
        assertEquals(before.overdueCount(), result.overdueCount());
        assertEquals(before.studentsOnHold() + 2, result.studentsOnHold());
        assertEquals(List.of(clearance(damaged, 0, 0, 2), clearance(lost, 0, 0, 1)), fixtureClearance(result));
        assertTrue(fixtureClearance(result).stream().allMatch(ClearanceRow::onHold));

        lostRecord.resolveObligation();
        assertTrue(loans.update(connection, lostRecord));
        var afterResolution = reports.loadSummaryReports(connection);
        assertEquals(before.studentsOnHold() + 1, afterResolution.studentsOnHold());
        assertEquals(List.of(clearance(damaged, 0, 0, 2)), fixtureClearance(afterResolution));
    }

    private BookCopy goodCopy(Book book, String suffix) throws SQLException {
        return createCopy(book, suffix, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD);
    }

    private BookCopy createCopy(Book book, String suffix, CirculationPolicy policy, PhysicalCondition condition)
            throws SQLException {
        BookCopy copy = new BookCopy(prefix + suffix, book, policy, condition);
        assertTrue(copies.create(connection, copy));
        return copy;
    }

    private BorrowingRecord borrow(Student student, BookCopy copy, LocalDateTime borrowDate) throws SQLException {
        return loans.create(connection, new BorrowingRecord(student, copy, borrowDate, borrowDate.plusDays(7)));
    }

    private void returnCopy(BorrowingRecord record, ReturnCondition condition) throws SQLException {
        record.processReturn(record.getBorrowDate().plusDays(1), condition);
        assertTrue(loans.update(connection, record));
    }

    private ActiveBorrowingRow row(BorrowingRecord record, boolean overdue) {
        Student student = record.getStudent();
        BookCopy copy = record.getBookCopy();
        return new ActiveBorrowingRow(record.getBorrowId(), student.getStudentId(), student.getFullName(),
                student.getCourse(), copy.getCopyId(), copy.getBook().getTitle(),
                record.getBorrowDate(), record.getDueDate(), overdue);
    }

    private ClearanceRow clearance(Student student, long active, long overdue, long pending) {
        return new ClearanceRow(student.getStudentId(), student.getFullName(), student.getCourse(),
                active, overdue, pending);
    }

    private List<ClearanceRow> fixtureClearance(SummaryReports result) {
        return result.clearance().stream().filter(row -> row.studentId().startsWith(prefix)).toList();
    }
}

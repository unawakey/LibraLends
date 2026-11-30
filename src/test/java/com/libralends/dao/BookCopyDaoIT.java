package com.libralends.dao;

import com.libralends.dao.BookCopyDao.InventoryUpdateResult;
import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;
import java.time.LocalDateTime;
import java.util.List;
import java.sql.Connection;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookCopyDaoIT {
    private Connection connection;
    private final BookCopyDao dao = new BookCopyDao();
    private final String prefix = TestDatabase.fixtureId();

    @BeforeEach
    void setUp() throws Exception {
        connection = TestDatabase.getConnection();
        connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        connection.setAutoCommit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        TestDatabase.rollbackAndClose(connection);
    }

    @Test
    void createsAndListsCopiesByBook() throws Exception {
        Book book = TestDatabase.createBook(connection, prefix + "B1");
        Book other = TestDatabase.createBook(connection, prefix + "B2");
        BookCopy first = createCopy("C1", book);
        BookCopy second = createCopy("C2", book);
        BookCopy unrelated = createCopy("C3", other);

        BookCopy retrieved = dao.findById(connection, first.getCopyId()).orElseThrow();
        assertEquals(first.getCopyId(), retrieved.getCopyId());
        assertEquals(book.getBookId(), retrieved.getBook().getBookId());
        assertEquals(book.getTitle(), retrieved.getBook().getTitle());
        assertEquals(book.getAuthors(), retrieved.getBook().getAuthors());
        assertEquals(CirculationPolicy.BORROWABLE, retrieved.getCirculationPolicy());
        assertEquals(PhysicalCondition.GOOD, retrieved.getPhysicalCondition());
        assertEquals(List.of(first, second), dao.findByBookId(connection, book.getBookId()));
        assertEquals(List.of(first, second, unrelated), dao.findAll(connection).stream()
                .filter(copy -> copy.getCopyId().startsWith(prefix)).toList());
    }

    @Test
    void updatesPolicyAndCondition() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        copy.setCirculationPolicy(CirculationPolicy.REFERENCE_ONLY);
        copy.setPhysicalCondition(PhysicalCondition.DAMAGED);
        assertTrue(dao.update(connection, copy));
        BookCopy retrieved = dao.findById(connection, copy.getCopyId()).orElseThrow();
        assertEquals(CirculationPolicy.REFERENCE_ONLY, retrieved.getCirculationPolicy());
        assertEquals(PhysicalCondition.DAMAGED, retrieved.getPhysicalCondition());
        assertEquals(copy.getBook().getBookId(), retrieved.getBook().getBookId());
    }

    @Test
    void deletesCopyWithoutHistory() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        assertTrue(dao.delete(connection, copy.getCopyId()));
        assertTrue(dao.findById(connection, copy.getCopyId()).isEmpty());
    }

    @Test
    void availableCopiesRequireBorrowableGoodAndNoActiveLoan() throws Exception {
        var before = dao.countInventory(connection);
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BookCopy available = createCopy("C1", book);
        BookCopy reference = createCopy("C2", book);
        BookCopy damaged = createCopy("C3", book);
        BookCopy lost = createCopy("C4", book);
        BookCopy borrowed = createCopy("C5", book);
        BookCopy returned = createCopy("C6", book);
        reference.setCirculationPolicy(CirculationPolicy.REFERENCE_ONLY);
        damaged.setPhysicalCondition(PhysicalCondition.DAMAGED);
        lost.setPhysicalCondition(PhysicalCondition.LOST);
        assertTrue(dao.update(connection, reference));
        assertTrue(dao.update(connection, damaged));
        assertTrue(dao.update(connection, lost));
        borrow(borrowed);
        returnInGoodCondition(borrow(returned));

        assertEquals(List.of(available, returned), dao.findAvailable(connection).stream()
                .filter(copy -> copy.getCopyId().startsWith(prefix)).toList());
        assertEquals(new BookCopyDao.CopyCounts(before.total() + 6, before.available() + 2),
                dao.countInventory(connection));
    }

    @Test
    void rejectsDeletingCopyWithCompletedBorrowingHistory() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        BorrowingRecord record = borrow(copy);
        returnInGoodCondition(record);
        TestDatabase.assertIntegrityViolation(() -> dao.delete(connection, copy.getCopyId()));
        assertTrue(dao.findById(connection, copy.getCopyId()).isPresent());
        assertTrue(new BorrowingRecordDao().findById(connection, record.getBorrowId()).isPresent());
    }

    @Test
    void inventoryListsEachCopyOnceWithItsCurrentLoanState() throws Exception {
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BookCopy available = createCopy("C1", book);
        BookCopy borrowed = createCopy("C2", book);
        BookCopy returned = createCopy("C3", book);
        BookCopy damagedReturn = createCopy("C4", book);
        borrow(borrowed);
        returnInGoodCondition(borrow(returned));
        BorrowingRecord damagedLoan = borrow(damagedReturn);
        damagedLoan.processReturn(damagedLoan.getBorrowDate().plusDays(1), ReturnCondition.DAMAGED);
        assertTrue(new BorrowingRecordDao().update(connection, damagedLoan));
        damagedReturn.setPhysicalCondition(PhysicalCondition.DAMAGED);
        assertTrue(dao.update(connection, damagedReturn));

        var inventory = dao.findInventory(connection).stream()
                .filter(entry -> entry.copy().getCopyId().startsWith(prefix)).toList();
        assertEquals(List.of(available, borrowed, returned, damagedReturn),
                inventory.stream().map(BookCopyDao.InventoryEntry::copy).toList());
        assertEquals(List.of(false, true, false, false),
                inventory.stream().map(BookCopyDao.InventoryEntry::activelyBorrowed).toList());
        assertEquals(List.of(false, true, false, true),
                inventory.stream().map(BookCopyDao.InventoryEntry::pendingObligation).toList());
        assertEquals(book.getAuthors(), inventory.get(1).copy().getBook().getAuthors());
        assertEquals(PhysicalCondition.DAMAGED, inventory.get(3).copy().getPhysicalCondition());
    }

    @Test
    void inventoryEditsInStockCopiesAndRejectsStaleValuesAndMissingCopies() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        assertEquals(InventoryUpdateResult.UPDATED,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
        assertEquals(InventoryUpdateResult.UPDATED,
                dao.updateInventory(connection, copy, CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.DAMAGED));
        assertEquals(InventoryUpdateResult.CHANGED,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
        BookCopy stored = dao.findById(connection, copy.getCopyId()).orElseThrow();
        assertEquals(CirculationPolicy.REFERENCE_ONLY, stored.getCirculationPolicy());
        assertEquals(PhysicalCondition.DAMAGED, stored.getPhysicalCondition());
        assertEquals(copy.getBook(), stored.getBook());
        assertTrue(dao.delete(connection, copy.getCopyId()));
        assertEquals(InventoryUpdateResult.MISSING,
                dao.updateInventory(connection, stored, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
    }

    @Test
    void inventoryLeavesAnActiveLoanAndItsCopyUntouched() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        BorrowingRecord loan = borrow(copy);
        assertEquals(InventoryUpdateResult.BORROWED,
                dao.updateInventory(connection, copy, CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.DAMAGED));
        BookCopy stored = dao.findById(connection, copy.getCopyId()).orElseThrow();
        assertEquals(CirculationPolicy.BORROWABLE, stored.getCirculationPolicy());
        assertEquals(PhysicalCondition.GOOD, stored.getPhysicalCondition());
        assertEquals(loan.getBorrowId(), new BorrowingRecordDao()
                .findActiveByCopyId(connection, copy.getCopyId()).orElseThrow().getBorrowId());
    }

    @Test
    void inventoryCannotEditWhileCheckoutHoldsTheCopyLock() throws Exception {
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BookCopy copy = createCopy("C", book);
        connection.commit();
        try {
            assertTrue(dao.lockById(connection, copy.getCopyId()));
            borrow(copy);
            try (Connection inventory = TestDatabase.getConnection()) {
                inventory.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
                try (var statement = inventory.createStatement()) {
                    statement.execute("SET SESSION innodb_lock_wait_timeout = 1");
                }
                inventory.setAutoCommit(false);
                SQLException timeout = assertThrows(SQLException.class, () -> dao.updateInventory(inventory,
                        copy, CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.DAMAGED));
                assertEquals(1205, timeout.getErrorCode());

                connection.commit();
                assertEquals(InventoryUpdateResult.BORROWED, dao.updateInventory(inventory,
                        copy, CirculationPolicy.REFERENCE_ONLY, PhysicalCondition.DAMAGED));
                inventory.rollback();
            }
        } finally {
            connection.rollback();
            try (var delete = connection.prepareStatement(
                    "DELETE FROM borrowing_record WHERE copy_id = ? AND student_id = ?")) {
                delete.setString(1, copy.getCopyId());
                delete.setString(2, copy.getCopyId());
                delete.executeUpdate();
            }
            dao.delete(connection, copy.getCopyId());
            new BookDao().delete(connection, book.getBookId());
            AuthorDao authors = new AuthorDao();
            for (Author author : book.getAuthors()) {
                authors.delete(connection, author.getAuthorId());
            }
            new StudentDao().delete(connection, copy.getCopyId());
            connection.commit();
        }
    }

    @Test
    void inventoryCannotMarkCopiesLostOrRestoreLostCopies() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        assertEquals(InventoryUpdateResult.LOSS_WORKFLOW_REQUIRED,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.LOST));

        BorrowingRecord loan = borrow(copy);
        loan.markAsLost();
        loan.resolveObligation();
        assertTrue(new BorrowingRecordDao().update(connection, loan));
        copy.setPhysicalCondition(PhysicalCondition.LOST);
        assertTrue(dao.update(connection, copy));

        assertEquals(InventoryUpdateResult.LOSS_WORKFLOW_REQUIRED,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
        assertEquals(PhysicalCondition.LOST,
                dao.findById(connection, copy.getCopyId()).orElseThrow().getPhysicalCondition());
    }

    @Test
    void inventoryCannotChangePhysicalConditionBeforeAnObligationIsResolved() throws Exception {
        BookCopy copy = createCopy("C", TestDatabase.createBook(connection, prefix + "B"));
        BorrowingRecord loan = borrow(copy);
        loan.processReturn(loan.getBorrowDate().plusDays(1), ReturnCondition.DAMAGED);
        BorrowingRecordDao records = new BorrowingRecordDao();
        assertTrue(records.update(connection, loan));
        copy.setPhysicalCondition(PhysicalCondition.DAMAGED);
        assertTrue(dao.update(connection, copy));

        assertEquals(InventoryUpdateResult.PENDING_OBLIGATION,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
        loan.resolveObligation();
        assertTrue(records.update(connection, loan));
        assertEquals(InventoryUpdateResult.UPDATED,
                dao.updateInventory(connection, copy, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD));
    }

    private BookCopy createCopy(String suffix, Book book) throws Exception {
        BookCopy copy = new BookCopy(prefix + suffix, book);
        assertTrue(dao.create(connection, copy));
        return copy;
    }

    private BorrowingRecord borrow(BookCopy copy) throws Exception {
        LocalDateTime borrowed = LocalDateTime.of(2020, 1, 6, 10, 30);
        // Each fixture loan gets its own student.
        var student = TestDatabase.createStudent(connection, copy.getCopyId());
        return new BorrowingRecordDao().create(connection,
                new BorrowingRecord(student, copy, borrowed, borrowed.plusDays(7)));
    }

    private void returnInGoodCondition(BorrowingRecord record) throws Exception {
        record.processReturn(record.getBorrowDate().plusDays(1), ReturnCondition.GOOD);
        assertTrue(new BorrowingRecordDao().update(connection, record));
    }
}

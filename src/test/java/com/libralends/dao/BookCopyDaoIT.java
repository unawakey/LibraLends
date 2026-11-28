package com.libralends.dao;

import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;
import java.time.LocalDateTime;
import java.util.List;
import java.sql.Connection;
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

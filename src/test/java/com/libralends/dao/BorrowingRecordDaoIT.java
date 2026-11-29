package com.libralends.dao;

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
import java.sql.Savepoint;
import java.time.LocalDateTime;
import java.util.List;
import java.sql.Connection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BorrowingRecordDaoIT {
    private Connection connection;
    private static final LocalDateTime PAST = LocalDateTime.of(2020, 1, 6, 9, 30, 15);
    private static final LocalDateTime FUTURE = LocalDateTime.of(2099, 1, 6, 9, 30, 15);

    private final BorrowingRecordDao dao = new BorrowingRecordDao();
    private final BookCopyDao copies = new BookCopyDao();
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
    void generatesIdsAndMapsActiveRecordAndRelatedObjects() throws Exception {
        Student student = TestDatabase.createStudent(connection, prefix + "S");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BookCopy copy = createCopy(book, "C1");
        BorrowingRecord first = borrow(student, copy, PAST);
        BorrowingRecord second = borrow(student, createCopy(book, "C2"), PAST);
        assertNotNull(first.getBorrowId());
        assertNotNull(second.getBorrowId());
        assertTrue(first.getBorrowId() > 0);
        assertTrue(second.getBorrowId() > 0);
        assertNotEquals(first.getBorrowId(), second.getBorrowId());

        BorrowingRecord record = retrieve(first);
        assertEquals(first.getBorrowId(), record.getBorrowId());
        assertEquals(PAST, record.getBorrowDate());
        assertEquals(PAST.plusDays(7), record.getDueDate());
        assertEquals(BorrowingStatus.ACTIVE, record.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, record.getObligationStatus());
        assertNull(record.getReturnDate());
        assertNull(record.getReturnCondition());
        assertNull(record.getLibrarianNotes());
        Student relatedStudent = record.getStudent();
        assertEquals(student.getStudentId(), relatedStudent.getStudentId());
        assertEquals(student.getFirstName(), relatedStudent.getFirstName());
        assertEquals(student.getLastName(), relatedStudent.getLastName());
        assertEquals(student.getCourse(), relatedStudent.getCourse());
        assertEquals(student.getContactNo(), relatedStudent.getContactNo());
        BookCopy relatedCopy = record.getBookCopy();
        assertEquals(copy.getCopyId(), relatedCopy.getCopyId());
        assertEquals(CirculationPolicy.BORROWABLE, relatedCopy.getCirculationPolicy());
        assertEquals(PhysicalCondition.GOOD, relatedCopy.getPhysicalCondition());
        Book relatedBook = relatedCopy.getBook();
        assertEquals(book.getBookId(), relatedBook.getBookId());
        assertEquals(book.getTitle(), relatedBook.getTitle());
        assertEquals(book.getGenre(), relatedBook.getGenre());
        assertNull(relatedBook.getIsbn());
        assertEquals(book.getAuthors(), relatedBook.getAuthors());
        assertEquals(List.of("Ada Lovelace", "Grace Hopper"),
                relatedBook.getAuthors().stream().map(Author::getFullName).toList());
        assertEquals(List.of(first, second), fixtureRecords(dao.findAll(connection)));
    }

    @Test
    void dashboardCountsAndListsOnlyActiveLoansWithDerivedOverdueStatus() throws Exception {
        var before = dao.countActiveLoans(connection);
        Student student = TestDatabase.createStudent(connection, prefix + "S");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BorrowingRecord upcoming = borrow(student, createCopy(book, "C1"), FUTURE);
        BorrowingRecord overdue = borrow(student, createCopy(book, "C2"), PAST);
        BorrowingRecord returned = borrow(student, createCopy(book, "C3"), PAST);
        returned.processReturn(PAST.plusDays(1), ReturnCondition.GOOD);
        assertTrue(dao.update(connection, returned));
        BorrowingRecord lost = borrow(student, createCopy(book, "C4"), PAST);
        lost.markAsLost();
        assertTrue(dao.update(connection, lost));

        var counts = dao.countActiveLoans(connection);
        assertEquals(before.active() + 2, counts.active());
        assertEquals(before.overdue() + 1, counts.overdue());

        var rows = dao.findActiveLoanRows(connection, counts.asOf()).stream()
                .filter(row -> row.copyId().startsWith(prefix)).toList();
        assertEquals(List.of(
                new BorrowingRecordDao.ActiveLoanRow(overdue.getBorrowId(), student.getFullName(),
                        overdue.getBookCopy().getCopyId(), book.getTitle(), overdue.getDueDate(), true),
                new BorrowingRecordDao.ActiveLoanRow(upcoming.getBorrowId(), student.getFullName(),
                        upcoming.getBookCopy().getCopyId(), book.getTitle(), upcoming.getDueDate(), false)),
                rows);

        var equalDueTime = dao.findActiveLoanRows(connection, overdue.getDueDate()).stream()
                .filter(row -> row.borrowId() == overdue.getBorrowId()).findFirst().orElseThrow();
        assertFalse(equalDueTime.overdue());
        assertEquals(BorrowingStatus.ACTIVE, retrieve(overdue).getBorrowingStatus());
    }

    @Test
    void findsStudentHistoryAndOnlyCountsActiveLoans() throws Exception {
        Student student = TestDatabase.createStudent(connection, prefix + "S1");
        Student other = TestDatabase.createStudent(connection, prefix + "S2");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BorrowingRecord returned = borrow(student, createCopy(book, "C1"), PAST);
        returned.processReturn(PAST.plusDays(2), ReturnCondition.GOOD);
        assertTrue(dao.update(connection, returned));
        BorrowingRecord active = borrow(student, createCopy(book, "C2"), PAST.plusDays(3));
        BorrowingRecord otherActive = borrow(other, createCopy(book, "C3"), PAST.plusDays(4));

        assertEquals(List.of(active, returned), dao.findByStudentId(connection, student.getStudentId()));
        assertEquals(List.of(active, otherActive), fixtureRecords(dao.findActive(connection)));
        assertEquals(List.of(active), dao.findActiveByStudentId(connection, student.getStudentId()));
        assertEquals(1, dao.countActiveByStudentId(connection, student.getStudentId()));
        assertEquals(active.getBorrowId(), dao.findActiveByCopyId(connection,
                active.getBookCopy().getCopyId()).orElseThrow().getBorrowId());
        assertTrue(dao.findActiveByCopyId(connection, returned.getBookCopy().getCopyId()).isEmpty());
    }

    @Test
    void overdueQueriesExcludeFutureDueAndCompletedLoans() throws Exception {
        Student overdueStudent = TestDatabase.createStudent(connection, prefix + "S1");
        Student other = TestDatabase.createStudent(connection, prefix + "S2");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        BorrowingRecord overdue = borrow(overdueStudent, createCopy(book, "C1"), PAST);
        borrow(other, createCopy(book, "C2"), FUTURE);
        BorrowingRecord returned = borrow(other, createCopy(book, "C3"), PAST);
        returned.processReturn(PAST.plusDays(2), ReturnCondition.GOOD);
        assertTrue(dao.update(connection, returned));
        BorrowingRecord lost = borrow(other, createCopy(book, "C4"), PAST);
        lost.markAsLost();
        assertTrue(dao.update(connection, lost));

        assertEquals(List.of(overdue), fixtureRecords(dao.findOverdue(connection)));
        assertTrue(dao.hasOverdue(connection, overdueStudent.getStudentId()));
        assertFalse(dao.hasOverdue(connection, other.getStudentId()));
    }

    @Test
    void findsPendingAndResolvedDamageAndLossObligationsOnly() throws Exception {
        Student student = TestDatabase.createStudent(connection, prefix + "S");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        borrow(student, createCopy(book, "C1"), FUTURE);
        borrow(student, createCopy(book, "C2"), PAST);
        BorrowingRecord good = borrow(student, createCopy(book, "C3"), PAST);
        good.processReturn(PAST.plusDays(1), ReturnCondition.GOOD);
        assertTrue(dao.update(connection, good));
        BorrowingRecord damaged = borrow(student, createCopy(book, "C4"), PAST);
        damaged.processReturn(PAST.plusDays(1), ReturnCondition.DAMAGED);
        assertTrue(dao.update(connection, damaged));
        BorrowingRecord lost = borrow(student, createCopy(book, "C5"), PAST);
        lost.markAsLost();
        assertTrue(dao.update(connection, lost));

        assertEquals(List.of(lost, damaged), fixtureRecords(dao.findObligations(connection, ObligationStatus.PENDING)));
        assertTrue(fixtureRecords(dao.findObligations(connection, ObligationStatus.RESOLVED)).isEmpty());

        lost.resolveObligation();
        assertTrue(dao.update(connection, lost));
        assertEquals(List.of(damaged), fixtureRecords(dao.findObligations(connection, ObligationStatus.PENDING)));
        assertEquals(List.of(lost), fixtureRecords(dao.findObligations(connection, ObligationStatus.RESOLVED)));

        damaged.resolveObligation();
        assertTrue(dao.update(connection, damaged));
        assertTrue(fixtureRecords(dao.findObligations(connection, ObligationStatus.PENDING)).isEmpty());
        assertEquals(List.of(lost, damaged), fixtureRecords(dao.findObligations(connection, ObligationStatus.RESOLVED)));
        assertEquals(List.of(lost, damaged), fixtureRecords(dao.findObligations(connection, null)));
    }

    @Test
    void updatesAndClearsOnlyLibrarianNotesOnASavedBorrowing() throws Exception {
        BorrowingRecord original = borrowFixture();
        original.processReturn(PAST.plusDays(2), ReturnCondition.DAMAGED);
        assertTrue(dao.update(connection, original));

        String notes = "Cover needs repair.\nStudent's replacement is pending.";
        assertTrue(dao.updateLibrarianNotes(connection, original.getBorrowId(), notes));
        BorrowingRecord updated = retrieve(original);
        assertAll(
                () -> assertEquals(original.getStudent().getStudentId(), updated.getStudent().getStudentId()),
                () -> assertEquals(original.getBookCopy().getCopyId(), updated.getBookCopy().getCopyId()),
                () -> assertEquals(original.getBorrowDate(), updated.getBorrowDate()),
                () -> assertEquals(original.getDueDate(), updated.getDueDate()),
                () -> assertEquals(original.getReturnDate(), updated.getReturnDate()),
                () -> assertEquals(original.getReturnCondition(), updated.getReturnCondition()),
                () -> assertEquals(original.getBorrowingStatus(), updated.getBorrowingStatus()),
                () -> assertEquals(original.getObligationStatus(), updated.getObligationStatus()),
                () -> assertEquals(notes, updated.getLibrarianNotes())
        );

        assertTrue(dao.updateLibrarianNotes(connection, original.getBorrowId(), null));
        assertNull(retrieve(original).getLibrarianNotes());
        assertFalse(dao.updateLibrarianNotes(connection, -1, "Missing record"));
    }

    @Test
    void persistsDamagedReturnAndResolvedObligation() throws Exception {
        BorrowingRecord record = borrowFixture();
        String studentId = record.getStudent().getStudentId();
        assertTrue(dao.hasPendingObligations(connection, studentId));
        assertTrue(dao.findStudentIdsWithPendingObligations(connection).contains(studentId));

        LocalDateTime returned = PAST.plusDays(2).plusMinutes(5);
        record.processReturn(returned, ReturnCondition.DAMAGED);
        record.setLibrarianNotes("Cover needs repair");
        assertTrue(dao.update(connection, record));
        BorrowingRecord retrieved = retrieve(record);
        assertEquals(BorrowingStatus.RETURNED, retrieved.getBorrowingStatus());
        assertEquals(returned, retrieved.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, retrieved.getReturnCondition());
        assertEquals(ObligationStatus.PENDING, retrieved.getObligationStatus());
        assertEquals("Cover needs repair", retrieved.getLibrarianNotes());
        assertTrue(dao.hasPendingObligations(connection, studentId));
        assertTrue(dao.findStudentIdsWithPendingObligations(connection).contains(studentId));

        retrieved.resolveObligation();
        retrieved.setLibrarianNotes(null);
        assertTrue(dao.update(connection, retrieved));
        BorrowingRecord resolved = retrieve(record);
        assertEquals(ObligationStatus.RESOLVED, resolved.getObligationStatus());
        assertEquals(BorrowingStatus.RETURNED, resolved.getBorrowingStatus());
        assertEquals(returned, resolved.getReturnDate());
        assertEquals(ReturnCondition.DAMAGED, resolved.getReturnCondition());
        assertNull(resolved.getLibrarianNotes());
        assertFalse(dao.hasPendingObligations(connection, studentId));
        assertFalse(dao.findStudentIdsWithPendingObligations(connection).contains(studentId));
    }

    @Test
    void persistsLostStateAndItsObligation() throws Exception {
        BorrowingRecord record = borrowFixture();
        record.markAsLost();
        record.setLibrarianNotes("Reported missing");
        assertTrue(dao.update(connection, record));
        BorrowingRecord lost = retrieve(record);
        assertEquals(BorrowingStatus.LOST, lost.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, lost.getObligationStatus());
        assertNull(lost.getReturnDate());
        assertNull(lost.getReturnCondition());
        assertEquals("Reported missing", lost.getLibrarianNotes());
        assertTrue(dao.hasPendingObligations(connection, record.getStudent().getStudentId()));

        lost.resolveObligation();
        assertTrue(dao.update(connection, lost));
        BorrowingRecord resolved = retrieve(record);
        assertEquals(BorrowingStatus.LOST, resolved.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, resolved.getObligationStatus());
        assertFalse(dao.hasPendingObligations(connection, record.getStudent().getStudentId()));
    }

    @Test
    void rejectsSecondActiveLoanButAllowsNewLoanAfterReturn() throws Exception {
        BorrowingRecord first = borrowFixture();
        Student other = TestDatabase.createStudent(connection, prefix + "S2");
        BookCopy copy = first.getBookCopy();
        TestDatabase.assertIntegrityViolation(() -> borrow(other, copy, PAST.plusDays(1)));
        assertEquals(first.getBorrowId(),
                dao.findActiveByCopyId(connection, copy.getCopyId()).orElseThrow().getBorrowId());
        assertEquals(0, dao.countActiveByStudentId(connection, other.getStudentId()));
        assertTrue(dao.findByStudentId(connection, other.getStudentId()).isEmpty());

        first.processReturn(PAST.plusDays(2), ReturnCondition.GOOD);
        assertTrue(dao.update(connection, first));
        BorrowingRecord next = borrow(other, copy, PAST.plusDays(3));
        assertNotEquals(first.getBorrowId(), next.getBorrowId());
        assertEquals(next.getBorrowId(),
                dao.findActiveByCopyId(connection, copy.getCopyId()).orElseThrow().getBorrowId());
        assertEquals(BorrowingStatus.RETURNED, retrieve(first).getBorrowingStatus());
    }

    @Test
    void rollsBackBorrowingAndCopyUpdatesTogether() throws Exception {
        BorrowingRecord record = borrowFixture();
        BookCopy copy = record.getBookCopy();
        Savepoint beforeUpdates = connection.setSavepoint();

        record.markAsLost();
        record.setLibrarianNotes("Reported missing");
        copy.setPhysicalCondition(PhysicalCondition.LOST);
        assertTrue(dao.update(connection, record));
        assertTrue(copies.update(connection, copy));
        assertEquals(BorrowingStatus.LOST, retrieve(record).getBorrowingStatus());
        assertEquals(PhysicalCondition.LOST, retrieve(record).getBookCopy().getPhysicalCondition());

        connection.rollback(beforeUpdates);
        BorrowingRecord restored = retrieve(record);
        assertEquals(BorrowingStatus.ACTIVE, restored.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, restored.getObligationStatus());
        assertNull(restored.getLibrarianNotes());
        assertEquals(PhysicalCondition.GOOD,
                copies.findById(connection, copy.getCopyId()).orElseThrow().getPhysicalCondition());

        connection.rollback();
        assertTrue(dao.findById(connection, record.getBorrowId()).isEmpty());
        assertTrue(copies.findById(connection, copy.getCopyId()).isEmpty());
    }

    private BorrowingRecord borrowFixture() throws Exception {
        Student student = TestDatabase.createStudent(connection, prefix + "S1");
        Book book = TestDatabase.createBook(connection, prefix + "B");
        return borrow(student, createCopy(book, "C1"), PAST);
    }

    private BookCopy createCopy(Book book, String suffix) throws Exception {
        BookCopy copy = new BookCopy(prefix + suffix, book);
        assertTrue(copies.create(connection, copy));
        return copy;
    }

    private BorrowingRecord borrow(Student student, BookCopy copy, LocalDateTime borrowed) throws Exception {
        return dao.create(connection, new BorrowingRecord(student, copy, borrowed, borrowed.plusDays(7)));
    }

    private BorrowingRecord retrieve(BorrowingRecord record) throws Exception {
        return dao.findById(connection, record.getBorrowId()).orElseThrow();
    }

    private List<BorrowingRecord> fixtureRecords(List<BorrowingRecord> results) {
        return results.stream().filter(record -> record.getStudent().getStudentId().startsWith(prefix)).toList();
    }
}

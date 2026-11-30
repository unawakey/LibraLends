package com.libralends.service;

import com.libralends.dao.AuthorDao;
import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BookDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.dao.TestDatabase;
import com.libralends.model.Author;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.model.enums.ReturnCondition;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class BorrowingServiceIT {

    private static final int WAIT_SECONDS = 10;

    private final String prefix = TestDatabase.fixtureId();
    private final String studentId = prefix + "S1";
    private final String otherStudentId = prefix + "S2";
    private final BorrowingService service = new BorrowingService(TestDatabase::getConnection);
    private final BorrowingRecordDao records = new BorrowingRecordDao();
    private final BookCopyDao copies = new BookCopyDao();
    private Book book;

    @BeforeEach
    void setUp() throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            connection.setAutoCommit(false);
            TestDatabase.createStudent(connection, studentId);
            TestDatabase.createStudent(connection, otherStudentId);
            book = TestDatabase.createBook(connection, prefix + "B");
            for (int number = 1; number <= 4; number++) {
                assertTrue(copies.create(connection, new BookCopy(copyId(number), book)));
            }
            connection.commit();
        }
    }

    @AfterEach
    void tearDown() throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            connection.setAutoCommit(false);
            // Only remove loan history for the students and copies dedicated to this test.
            String sql = "DELETE FROM borrowing_record WHERE student_id IN (?, ?) AND copy_id IN (?, ?, ?, ?)";
            try (PreparedStatement delete = connection.prepareStatement(sql)) {
                delete.setString(1, studentId);
                delete.setString(2, otherStudentId);
                for (int number = 1; number <= 4; number++) {
                    delete.setString(number + 2, copyId(number));
                }
                delete.executeUpdate();
            }
            for (int number = 1; number <= 4; number++) {
                copies.delete(connection, copyId(number));
            }
            if (book != null) {
                new BookDao().delete(connection, book.getBookId());
                AuthorDao authors = new AuthorDao();
                for (Author author : book.getAuthors()) {
                    authors.delete(connection, author.getAuthorId());
                }
            }
            StudentDao students = new StudentDao();
            students.delete(connection, studentId);
            students.delete(connection, otherStudentId);
            connection.commit();
        }
    }

    @Test
    void borrowsPhysicalCopyForSevenCalendarDays() throws Exception {
        LocalDateTime before = now();
        BorrowingRecord created = borrow(1);
        LocalDateTime after = now();

        assertNotNull(created.getBorrowId());
        assertTrue(created.getBorrowId() > 0);
        BorrowingRecord stored = storedRecord(created);
        assertEquals(studentId, stored.getStudent().getStudentId());
        assertEquals(copyId(1), stored.getBookCopy().getCopyId());
        assertEquals(BorrowingStatus.ACTIVE, stored.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, stored.getObligationStatus());
        assertNull(stored.getReturnDate());
        assertNull(stored.getReturnCondition());
        assertTrue(!stored.getBorrowDate().isBefore(before) && !stored.getBorrowDate().isAfter(after));
        assertEquals(stored.getBorrowDate().plusDays(7), stored.getDueDate());
        assertEquals(stored.getBorrowDate(), created.getBorrowDate());
        assertEquals(stored.getDueDate(), created.getDueDate());
    }

    @Test
    void rejectsFourthActiveLoanButAllowsBorrowingAfterReturn() throws Exception {
        BorrowingRecord first = borrow(1);
        borrow(2);
        borrow(3);

        assertRejected("three active loans", () -> borrow(4));
        service.returnBook(first.getBorrowId(), ReturnCondition.GOOD);
        borrow(4);
        assertEquals(3, activeLoans(studentId));
    }

    @Test
    void rejectsOverdueActiveLoanButAllowsBorrowingAfterReturn() throws Exception {
        BorrowingRecord overdue;
        try (Connection connection = TestDatabase.getConnection()) {
            LocalDateTime borrowed = now().minusDays(8);
            overdue = records.create(connection, new BorrowingRecord(
                    new StudentDao().findById(connection, studentId).orElseThrow(),
                    copies.findById(connection, copyId(1)).orElseThrow(), borrowed, borrowed.plusDays(7)));
        }

        assertRejected("overdue", () -> borrow(2));
        service.returnBook(overdue.getBorrowId(), ReturnCondition.GOOD);
        borrow(2);
    }

    @Test
    void rejectsUnknownStudentAndCopy() {
        assertRejected("Student", () -> service.borrowBook(prefix + "S0", copyId(1)));
        assertRejected("Book copy", () -> service.borrowBook(studentId, copyId(0)));
        assertRejected("Student", () -> service.isCleared(prefix + "S0"));
    }

    @Test
    void rejectsReferenceOnlyCopy() throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            BookCopy copy = copies.findById(connection, copyId(1)).orElseThrow();
            copy.setCirculationPolicy(CirculationPolicy.REFERENCE_ONLY);
            assertTrue(copies.update(connection, copy));
        }

        assertRejected("reference only", () -> borrow(1));
    }

    @ParameterizedTest
    @EnumSource(value = PhysicalCondition.class, names = {"DAMAGED", "LOST"})
    void rejectsCopyInPoorCondition(PhysicalCondition condition) throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            BookCopy copy = copies.findById(connection, copyId(1)).orElseThrow();
            copy.setPhysicalCondition(condition);
            assertTrue(copies.update(connection, copy));
        }

        assertRejected(condition.name().toLowerCase(Locale.ROOT), () -> borrow(1));
    }

    @Test
    void rejectsCopyAlreadyOnLoanToAnotherStudent() throws Exception {
        borrow(1);
        assertRejected("already on loan", () -> service.borrowBook(otherStudentId, copyId(1)));
    }

    @ParameterizedTest
    @EnumSource(ReturnCondition.class)
    void processesReturnAndPersistsCopyCondition(ReturnCondition condition) throws Exception {
        BorrowingRecord loan = service.borrowBook(studentId, copyId(1), "Checked out at the desk.");
        assertEquals("Checked out at the desk.", storedRecord(loan).getLibrarianNotes());
        if (condition == ReturnCondition.GOOD) {
            // Start with a different inventory condition to exercise the GOOD copy update.
            try (Connection connection = TestDatabase.getConnection()) {
                BookCopy copy = loan.getBookCopy();
                copy.setPhysicalCondition(PhysicalCondition.DAMAGED);
                assertTrue(copies.update(connection, copy));
            }
        }
        LocalDateTime before = now();
        service.returnBook(loan.getBorrowId(), condition, "Copy inspected on return.");
        LocalDateTime after = now();

        BorrowingRecord returned = storedRecord(loan);
        assertEquals(BorrowingStatus.RETURNED, returned.getBorrowingStatus());
        assertEquals(condition, returned.getReturnCondition());
        assertTrue(!returned.getReturnDate().isBefore(before) && !returned.getReturnDate().isAfter(after));
        assertEquals(PhysicalCondition.valueOf(condition.name()), returned.getBookCopy().getPhysicalCondition());
        assertEquals(condition == ReturnCondition.GOOD ? ObligationStatus.RESOLVED : ObligationStatus.PENDING,
                returned.getObligationStatus());
        assertEquals("Checked out at the desk.\n\nCopy inspected on return.", returned.getLibrarianNotes());
    }

    @Test
    void recordsLostCopyAndKeepsObligationPending() throws Exception {
        BorrowingRecord loan = borrow(1);
        service.markAsLost(loan.getBorrowId(), "Student reported the copy missing.");

        BorrowingRecord lost = storedRecord(loan);
        assertEquals(BorrowingStatus.LOST, lost.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, lost.getObligationStatus());
        assertEquals(PhysicalCondition.LOST, lost.getBookCopy().getPhysicalCondition());
        assertNull(lost.getReturnDate());
        assertNull(lost.getReturnCondition());
        assertEquals("Student reported the copy missing.", lost.getLibrarianNotes());
    }

    @Test
    void resolvesDamagedAndLostObligationsWithoutChangingInventoryCondition() throws Exception {
        BorrowingRecord damagedLoan = service.borrowBook(studentId, copyId(1), "Loan notes");
        BorrowingRecord lostLoan = service.borrowBook(studentId, copyId(2), "Earlier notes");
        service.returnBook(damagedLoan.getBorrowId(), ReturnCondition.DAMAGED, "Torn cover");
        service.markAsLost(lostLoan.getBorrowId(), " \n ");

        service.resolveObligation(damagedLoan.getBorrowId(), "Repair arranged");
        service.resolveObligation(lostLoan.getBorrowId(), "");
        service.resolveObligation(lostLoan.getBorrowId());

        BorrowingRecord damaged = storedRecord(damagedLoan);
        assertEquals(BorrowingStatus.RETURNED, damaged.getBorrowingStatus());
        assertEquals(ReturnCondition.DAMAGED, damaged.getReturnCondition());
        assertEquals(ObligationStatus.RESOLVED, damaged.getObligationStatus());
        assertEquals(PhysicalCondition.DAMAGED, damaged.getBookCopy().getPhysicalCondition());
        assertEquals("Loan notes\n\nTorn cover\n\nRepair arranged", damaged.getLibrarianNotes());
        BorrowingRecord lost = storedRecord(lostLoan);
        assertEquals(BorrowingStatus.LOST, lost.getBorrowingStatus());
        assertEquals(ObligationStatus.RESOLVED, lost.getObligationStatus());
        assertEquals(PhysicalCondition.LOST, lost.getBookCopy().getPhysicalCondition());
        assertEquals("Earlier notes", lost.getLibrarianNotes());
    }

    @Test
    void rejectsInvalidLifecycleTransitions() throws Exception {
        assertRejected("was not found", () -> service.returnBook(0, ReturnCondition.GOOD));
        assertRejected("was not found", () -> service.markAsLost(0));
        assertRejected("was not found", () -> service.resolveObligation(0));

        int returnedId = borrow(1).getBorrowId();
        assertRejected("active loan", () -> service.resolveObligation(returnedId));
        assertRejected("Select a condition", () -> service.returnBook(returnedId, null));
        service.returnBook(returnedId, ReturnCondition.GOOD);
        assertRejected("no longer active", () -> service.returnBook(returnedId, ReturnCondition.DAMAGED));
        assertRejected("no longer active", () -> service.markAsLost(returnedId));

        int lostId = borrow(2).getBorrowId();
        service.markAsLost(lostId);
        assertRejected("no longer active", () -> service.markAsLost(lostId));
        assertRejected("no longer active", () -> service.returnBook(lostId, ReturnCondition.GOOD));
    }

    @Test
    void rejectsIneligibleAndRepeatedTransactionsWithNotes() throws Exception {
        BorrowingRecord loan = service.borrowBook(studentId, copyId(1), "Original notes");
        int id = loan.getBorrowId();
        assertRejected("active loan", () -> service.resolveObligation(id, "Premature resolution"));
        assertRejected("Select a condition", () -> service.returnBook(id, null, "Invalid return"));
        assertEquals("Original notes", storedRecord(loan).getLibrarianNotes());

        service.returnBook(id, ReturnCondition.GOOD, null);
        assertRejected("no longer active", () -> service.returnBook(id, ReturnCondition.DAMAGED, "Repeated return"));
        assertRejected("no longer active", () -> service.markAsLost(id, "Late report"));
        assertRejected("no pending", () -> service.resolveObligation(id, "Good return already cleared"));
        assertEquals("Original notes", storedRecord(loan).getLibrarianNotes());

        BorrowingRecord lost = borrow(2);
        service.markAsLost(lost.getBorrowId());
        service.resolveObligation(lost.getBorrowId(), "Replacement received");
        assertRejected("no pending", () -> service.resolveObligation(lost.getBorrowId(), "Duplicate replacement"));
        assertEquals("Replacement received", storedRecord(lost).getLibrarianNotes());
    }

    @Test
    void derivesClearanceFromAllPendingObligations() throws Exception {
        assertTrue(service.isCleared(studentId));
        int goodId = borrow(1).getBorrowId();
        assertFalse(service.isCleared(studentId));
        service.returnBook(goodId, ReturnCondition.GOOD);
        assertTrue(service.isCleared(studentId));

        int damagedId = borrow(2).getBorrowId();
        int lostId = borrow(3).getBorrowId();
        service.returnBook(damagedId, ReturnCondition.DAMAGED);
        service.markAsLost(lostId);
        assertFalse(service.isCleared(studentId));
        assertTrue(service.isCleared(otherStudentId));
        service.resolveObligation(damagedId);
        assertFalse(service.isCleared(studentId));
        service.resolveObligation(lostId);
        assertTrue(service.isCleared(studentId));
    }

    @Test
    void rollsBackReturnWhenCopyUpdateFails() throws Exception {
        BorrowingRecord loan = service.borrowBook(studentId, copyId(1), "Before return");
        SQLException failure = new SQLException("Simulated copy update failure");
        AtomicBoolean rolledBack = new AtomicBoolean();
        BorrowingService failingService = new BorrowingService(() -> {
            Connection connection = TestDatabase.getConnection();
            return intercept(Connection.class, (method, args) -> {
                if (method.getName().equals("rollback")) {
                    rolledBack.set(true);
                }
                if (method.getName().equals("prepareStatement")
                        && ((String) args[0]).startsWith("UPDATE book_copy SET")) {
                    // The record update already reached MySQL on this transaction's connection.
                    BorrowingRecord updated = records.findById(connection, loan.getBorrowId()).orElseThrow();
                    assertEquals(BorrowingStatus.RETURNED, updated.getBorrowingStatus());
                    assertEquals("Before return\n\nAfter return", updated.getLibrarianNotes());
                    throw failure;
                }
                return invoke(connection, method, args);
            });
        });

        assertSame(failure, assertThrows(SQLException.class,
                () -> failingService.returnBook(loan.getBorrowId(), ReturnCondition.DAMAGED, "After return")));
        assertTrue(rolledBack.get());
        BorrowingRecord restored = storedRecord(loan);
        assertEquals(BorrowingStatus.ACTIVE, restored.getBorrowingStatus());
        assertEquals(ObligationStatus.PENDING, restored.getObligationStatus());
        assertNull(restored.getReturnDate());
        assertNull(restored.getReturnCondition());
        assertEquals(PhysicalCondition.GOOD, restored.getBookCopy().getPhysicalCondition());
        assertEquals("Before return", restored.getLibrarianNotes());
    }

    @Test
    void rollsBackResolutionAndNotesWhenCommitFails() throws Exception {
        BorrowingRecord loan = borrow(1);
        int id = loan.getBorrowId();
        service.markAsLost(id, "Loss reported");
        SQLException failure = new SQLException("Simulated commit failure");
        BorrowingService failingService = new BorrowingService(() -> {
            Connection connection = TestDatabase.getConnection();
            return intercept(Connection.class, (method, args) -> {
                if (method.getName().equals("commit")) {
                    BorrowingRecord updated = records.findById(connection, id).orElseThrow();
                    assertEquals(ObligationStatus.RESOLVED, updated.getObligationStatus());
                    assertEquals("Loss reported\n\nReplacement received", updated.getLibrarianNotes());
                    throw failure;
                }
                return invoke(connection, method, args);
            });
        });

        assertSame(failure, assertThrows(SQLException.class,
                () -> failingService.resolveObligation(id, "Replacement received")));
        BorrowingRecord restored = storedRecord(loan);
        assertEquals(ObligationStatus.PENDING, restored.getObligationStatus());
        assertEquals("Loss reported", restored.getLibrarianNotes());
        assertEquals(PhysicalCondition.LOST, restored.getBookCopy().getPhysicalCondition());
    }

    @Test
    void concurrentStudentsCannotBorrowTheSameCopy() throws Exception {
        BorrowingRecord winner = competeForLoan("book_copy", studentId, copyId(1),
                otherStudentId, copyId(1), "already on loan");

        assertEquals(1, activeLoans(studentId));
        assertEquals(0, activeLoans(otherStudentId));
        try (Connection connection = TestDatabase.getConnection()) {
            assertEquals(winner.getBorrowId(),
                    records.findActiveByCopyId(connection, copyId(1)).orElseThrow().getBorrowId());
        }
    }

    @Test
    void concurrentLoansCannotExceedTheStudentLimit() throws Exception {
        borrow(1);
        borrow(2);

        competeForLoan("student", studentId, copyId(3), studentId, copyId(4), "three active loans");

        assertEquals(3, activeLoans(studentId));
        try (Connection connection = TestDatabase.getConnection()) {
            assertTrue(records.findActiveByCopyId(connection, copyId(4)).isEmpty());
        }
    }

    @Test
    void concurrentResolutionAppendsNotesOnlyOnce() throws Exception {
        BorrowingRecord loan = borrow(1);
        int id = loan.getBorrowId();
        service.markAsLost(id, "Loss reported");

        competeForRecord("borrowing_record", first -> {
            first.resolveObligation(id, "Replacement accepted");
            return null;
        }, second -> {
            second.resolveObligation(id, "Duplicate replacement");
            return null;
        }, "no pending");

        BorrowingRecord resolved = storedRecord(loan);
        assertEquals(ObligationStatus.RESOLVED, resolved.getObligationStatus());
        assertEquals("Loss reported\n\nReplacement accepted", resolved.getLibrarianNotes());
    }

    private BorrowingRecord competeForLoan(String lockedTable, String firstStudent, String firstCopy,
                                           String secondStudent, String secondCopy, String rejection) throws Exception {
        return competeForRecord(lockedTable, first -> first.borrowBook(firstStudent, firstCopy),
                second -> second.borrowBook(secondStudent, secondCopy), rejection);
    }

    private <T> T competeForRecord(String lockedTable, ServiceOperation<T> firstOperation,
                                   ServiceOperation<T> secondOperation, String rejection) throws Exception {
        CountDownLatch firstReadyToCommit = new CountDownLatch(1);
        CountDownLatch secondAtLock = new CountDownLatch(1);
        BorrowingService first = new BorrowingService(() -> {
            Connection connection = openRaceConnection();
            return intercept(Connection.class, (method, args) -> {
                if (method.getName().equals("commit")) {
                    firstReadyToCommit.countDown();
                    await(secondAtLock, "The second transaction did not reach the contested row lock.");
                }
                return invoke(connection, method, args);
            });
        });
        BorrowingService second = new BorrowingService(() -> {
            Connection connection = openRaceConnection();
            return intercept(Connection.class, (method, args) -> {
                Object result = invoke(connection, method, args);
                if (method.getName().equals("prepareStatement")) {
                    String sql = (String) args[0];
                    if (sql.contains("FROM " + lockedTable + " WHERE") && sql.endsWith(" FOR UPDATE")) {
                        PreparedStatement lock = (PreparedStatement) result;
                        return intercept(PreparedStatement.class, (lockMethod, lockArgs) -> {
                            if (lockMethod.getName().equals("executeQuery")) {
                                secondAtLock.countDown();
                            }
                            return invoke(lock, lockMethod, lockArgs);
                        });
                    }
                }
                return result;
            });
        });

        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            var firstResult = workers.submit(() -> firstOperation.run(first));
            await(firstReadyToCommit, "The first transaction did not reach commit.");
            var secondResult = workers.submit(() -> assertThrows(BorrowingException.class,
                    () -> secondOperation.run(second)));

            T winner = firstResult.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertTrue(secondResult.get(WAIT_SECONDS, TimeUnit.SECONDS).getMessage().contains(rejection));
            return winner;
        } finally {
            secondAtLock.countDown();
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS));
        }
    }

    private static Connection openRaceConnection() throws SQLException {
        Connection connection = TestDatabase.getConnection();
        try (var statement = connection.createStatement()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            statement.execute("SET SESSION innodb_lock_wait_timeout = 5");
            return connection;
        } catch (SQLException exception) {
            try (connection) {
                throw exception;
            }
        }
    }

    private static void await(CountDownLatch latch, String onTimeout) throws SQLException {
        try {
            if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new SQLException(onTimeout);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while coordinating concurrent transactions.", exception);
        }
    }

    private static <T> T intercept(Class<T> type, JdbcCall call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method, args)));
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException exception) {
            throw exception.getCause();
        }
    }

    @FunctionalInterface
    private interface JdbcCall {
        Object invoke(Method method, Object[] args) throws Throwable;
    }

    @FunctionalInterface
    private interface ServiceOperation<T> {
        T run(BorrowingService service) throws SQLException, BorrowingException;
    }

    private static void assertRejected(String message, Executable action) {
        BorrowingException failure = assertThrows(BorrowingException.class, action);
        assertTrue(failure.getMessage().contains(message), failure::getMessage);
    }

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private String copyId(int number) {
        return prefix + "C" + number;
    }

    private BorrowingRecord borrow(int number) throws SQLException, BorrowingException {
        return service.borrowBook(studentId, copyId(number));
    }

    private BorrowingRecord storedRecord(BorrowingRecord loan) throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            return records.findById(connection, loan.getBorrowId()).orElseThrow();
        }
    }

    private int activeLoans(String id) throws SQLException {
        try (Connection connection = TestDatabase.getConnection()) {
            return records.countActiveByStudentId(connection, id);
        }
    }
}

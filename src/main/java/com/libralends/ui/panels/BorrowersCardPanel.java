package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BookDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ReturnCondition;
import com.libralends.service.BorrowingException;
import com.libralends.ui.UiStyle;

import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowersCardPanel extends javax.swing.JPanel {

    static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String DIALOG_TITLE = "Borrower's Card";
    private static final String LOAD_FAILURE = "Could not load the Borrower's Card. Try Refresh again.";

    private final StudentDao studentDao = new StudentDao();
    private final BookDao bookDao = new BookDao();
    private final BookCopyDao copyDao = new BookCopyDao();
    private final BorrowingRecordDao recordDao = new BorrowingRecordDao();
    private boolean busy;
    private boolean refreshRequested;
    private boolean dataCurrent;

    public BorrowersCardPanel() {
        initComponents();
        UiStyle.tabs(borrowingTabs);
        borrowingPanel.setCard(this);
        returnsPanel.setCard(this);
        obligationsPanel.setCard(this);
        borrowingTabs.addChangeListener(event -> {
            if (isShowing()) {
                refresh();
            }
        });
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refresh();
            }
        });
    }

    public void selectBorrowBookTab() {
        borrowingTabs.setSelectedComponent(borrowingPanel);
    }

    public void selectReturnsTab() {
        borrowingTabs.setSelectedComponent(returnsPanel);
    }

    private record CardData(List<Student> students, List<Book> books, List<BookCopy> copies,
                            List<BookCopy> availableCopies,
                            List<BorrowingRecord> borrowings, Set<Integer> overdueIds,
                            List<BorrowingRecord> obligations) {
    }

    private CardData loadCardData() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            List<Student> students = studentDao.findAll(connection);
            List<Book> books = bookDao.findAll(connection);
            List<BookCopy> copies = copyDao.findAll(connection);
            List<BookCopy> availableCopies = copyDao.findAvailable(connection);
            List<BorrowingRecord> borrowings = recordDao.findAll(connection);
            Set<Integer> overdueIds = recordDao.findOverdueIds(connection);
            List<BorrowingRecord> obligations = recordDao.findObligations(connection, null);
            connection.commit();
            return new CardData(students, books, copies, availableCopies, borrowings, overdueIds, obligations);
        }
    }

    void refresh() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refresh(null);
    }

    private void refresh(String success) {
        Integer obligationId = obligationsPanel.selectedId();
        refreshRequested = false;
        dataCurrent = false;
        setBusy(true);
        String failure = success == null ? LOAD_FAILURE : success + "\n" + LOAD_FAILURE;
        new SwingWorker<CardData, Void>() {
            @Override
            protected CardData doInBackground() throws SQLException {
                return loadCardData();
            }

            @Override
            protected void done() {
                try {
                    CardData loaded = get();
                    borrowingPanel.showRecords(loaded.students(), loaded.books(), loaded.copies(),
                            loaded.availableCopies(), loaded.borrowings(), loaded.overdueIds());
                    returnsPanel.showRecords(loaded.borrowings(), loaded.overdueIds());
                    obligationsPanel.showRecords(loaded.obligations(), obligationId);
                    dataCurrent = true;
                    if (success != null && isShowing()) {
                        JOptionPane.showMessageDialog(BorrowersCardPanel.this,
                                success, DIALOG_TITLE, JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(failure);
                } catch (ExecutionException exception) {
                    showError(errorMessage(exception.getCause(), failure));
                } finally {
                    finishTask();
                }
            }
        }.execute();
    }

    void runTransaction(Callable<String> operation, Runnable onSuccess, String failure) {
        if (busy || !dataCurrent) {
            return;
        }
        setBusy(true);
        String retryMessage = failure + " Try refreshing the records before retrying.";
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                String success;
                try {
                    success = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(retryMessage);
                    finishTask();
                    return;
                } catch (ExecutionException exception) {
                    showError(errorMessage(exception.getCause(), retryMessage));
                    finishTask();
                    return;
                }
                onSuccess.run();
                refresh(success);
            }
        }.execute();
    }

    private void finishTask() {
        if (refreshRequested && isShowing()) {
            refresh(null);
        } else {
            setBusy(false);
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        borrowingPanel.setAvailability(busy, dataCurrent);
        returnsPanel.setAvailability(busy, dataCurrent);
        obligationsPanel.setAvailability(busy, dataCurrent);
    }

    private static String errorMessage(Throwable cause, String failure) {
        if (cause instanceof BorrowingException) {
            return cause.getMessage();
        }
        if (cause instanceof SQLException exception && exception.getErrorCode() == 1406) {
            return "The librarian notes are too long. Shorten the notes and try again.";
        }
        return failure;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, DIALOG_TITLE, JOptionPane.ERROR_MESSAGE);
    }

    static boolean confirm(Component parent, String title, String message) {
        return JOptionPane.showConfirmDialog(parent, message, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
    }

    enum TransactionOutcome {
        GOOD("Returned in good condition"),
        DAMAGED("Returned damaged"),
        LOST("Reported lost");

        private final String label;

        TransactionOutcome(String label) {
            this.label = label;
        }

        static TransactionOutcome recorded(BorrowingRecord record) {
            return switch (record.getBorrowingStatus()) {
                case ACTIVE -> null;
                case RETURNED -> record.getReturnCondition() == ReturnCondition.GOOD ? GOOD : DAMAGED;
                case LOST -> LOST;
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    static boolean isActive(BorrowingRecord record) {
        return record.getBorrowingStatus() == BorrowingStatus.ACTIVE;
    }

    static String borrowingStatus(BorrowingRecord record, Set<Integer> overdueIds) {
        return isActive(record) && overdueIds.contains(record.getBorrowId())
                ? "Overdue" : statusName(record.getBorrowingStatus());
    }

    static void showDateColumns(JTable table) {
        table.setDefaultRenderer(LocalDateTime.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                LocalDateTime date = (LocalDateTime) value;
                setText(date == null ? "" : date.toLocalDate().toString());
                setToolTipText(date == null ? null : DATE_FORMAT.format(date));
            }
        });
    }

    static String statusName(Enum<?> status) {
        String name = status.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static boolean matchesSearch(BorrowingRecord record, String query) {
        Student student = record.getStudent();
        BookCopy copy = record.getBookCopy();
        return record.getBorrowId().toString().contains(query)
                || student.getStudentId().toLowerCase(Locale.ROOT).contains(query)
                || student.getFullName().toLowerCase(Locale.ROOT).contains(query)
                || copy.getCopyId().toLowerCase(Locale.ROOT).contains(query)
                || copy.getBook().getTitle().toLowerCase(Locale.ROOT).contains(query);
    }

    static void selectModelRow(JTable table, int modelRow) {
        int row = modelRow < 0 ? -1 : table.convertRowIndexToView(modelRow);
        if (row >= 0) {
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    static void configureTable(JTable table, JScrollPane scrollPane, TableRowSorter<DefaultTableModel> sorter,
                               int... preferredWidths) {
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        UiStyle.table(table, scrollPane);
        var columns = table.getColumnModel();
        int baseWidth = 0;
        for (int index = 0; index < preferredWidths.length; index++) {
            var column = columns.getColumn(index);
            int width = Math.max(preferredWidths[index], column.getMinWidth());
            column.setPreferredWidth(width);
            baseWidth += width;
        }

        var studentColumn = table.getColumn("Student Name");
        var titleColumn = table.getColumn("Book Title");
        int studentWidth = studentColumn.getPreferredWidth();
        int titleWidth = titleColumn.getPreferredWidth();
        int preferredWidth = baseWidth;
        scrollPane.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                int difference = scrollPane.getViewport().getWidth() - preferredWidth;
                int studentChange = Math.max(studentColumn.getMinWidth() - studentWidth, difference / 2);
                int titleChange = Math.max(titleColumn.getMinWidth() - titleWidth, difference - studentChange);
                studentColumn.setPreferredWidth(studentWidth + studentChange);
                titleColumn.setPreferredWidth(titleWidth + titleChange);
            }
        });
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        headerPanel = new javax.swing.JPanel();
        titleLabel = new javax.swing.JLabel();
        borrowingTabs = new javax.swing.JTabbedPane();
        borrowingPanel = new com.libralends.ui.panels.BorrowingPanel();
        returnsPanel = new com.libralends.ui.panels.ReturnsPanel();
        obligationsPanel = new com.libralends.ui.panels.ObligationsPanel();

        borrowingTabs.setFont(new java.awt.Font("Serif", 1, 14));
        borrowingTabs.setBackground(new java.awt.Color(245, 241, 232));
        borrowingTabs.setForeground(new java.awt.Color(14, 52, 83));
        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 21, 14, 21));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 36));
        titleLabel.setForeground(new java.awt.Color(255, 255, 255));
        titleLabel.setText("Borrower's Card");

        borrowingTabs.addTab("Borrow Book", borrowingPanel);
        borrowingTabs.addTab("Returns", returnsPanel);
        borrowingTabs.addTab("Obligations", obligationsPanel);

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(titleLabel)
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(titleLabel)
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(borrowingTabs, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(borrowingTabs, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private com.libralends.ui.panels.BorrowingPanel borrowingPanel;
    private javax.swing.JTabbedPane borrowingTabs;
    private javax.swing.JPanel headerPanel;
    private com.libralends.ui.panels.ObligationsPanel obligationsPanel;
    private com.libralends.ui.panels.ReturnsPanel returnsPanel;
    private javax.swing.JLabel titleLabel;
    // End of variables declaration//GEN-END:variables
}

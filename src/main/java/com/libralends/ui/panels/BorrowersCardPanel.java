package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.service.BorrowingException;
import com.libralends.ui.UiStyle;

import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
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
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowersCardPanel extends javax.swing.JPanel {

    private static final String DIALOG_TITLE = "Borrower's Card";
    private static final String LOAD_FAILURE = "Could not load the Borrower's Card. Try Refresh again.";

    private final StudentDao studentDao = new StudentDao();
    private final BookCopyDao copyDao = new BookCopyDao();
    private final BorrowingRecordDao recordDao = new BorrowingRecordDao();
    private boolean busy;
    private boolean refreshRequested;
    private boolean dataCurrent;

    public BorrowersCardPanel() {
        initComponents();
        UiStyle.tabs(borrowingTabs);
        borrowingPanel.setCard(this);
        obligationsPanel.setCard(this);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refresh();
            }
        });
    }

    private record CardData(List<Student> students, List<BookCopy> availableCopies,
                            List<BorrowingRecord> borrowings, Set<Integer> overdueIds,
                            List<BorrowingRecord> obligations) {
    }

    private CardData loadCardData() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            List<Student> students = studentDao.findAll(connection);
            List<BookCopy> availableCopies = copyDao.findAvailable(connection);
            List<BorrowingRecord> borrowings = recordDao.findAll(connection);
            Set<Integer> overdueIds = recordDao.findOverdueIds(connection);
            return new CardData(students, availableCopies, borrowings, overdueIds,
                    recordDao.findObligations(connection, null));
        }
    }

    void refresh() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refresh(borrowingPanel.selectedId(), obligationsPanel.selectedId(), null);
    }

    private void refresh(Integer borrowingId, Integer obligationId, String success) {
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
                    borrowingPanel.showRecords(loaded.students(), loaded.availableCopies(), loaded.borrowings(),
                            loaded.overdueIds(), borrowingId);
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

    void runTransaction(Component source, Callable<Integer> operation, String success, String failure) {
        if (busy || !dataCurrent) {
            return;
        }
        setBusy(true);
        String retryMessage = failure + " Try refreshing the records before retrying.";
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                Integer id;
                try {
                    id = get();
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
                // The transaction committed. Reload both tabs before enabling their controls.
                Integer borrowingId = source == borrowingPanel ? id : borrowingPanel.selectedId();
                Integer obligationId = source == obligationsPanel ? id : obligationsPanel.selectedId();
                refresh(borrowingId, obligationId, success);
            }
        }.execute();
    }

    private void finishTask() {
        if (refreshRequested && isShowing()) {
            refresh(borrowingPanel.selectedId(), obligationsPanel.selectedId(), null);
        } else {
            setBusy(false);
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        borrowingPanel.setAvailability(busy, dataCurrent);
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

        borrowingTabs.addTab("Borrowing & Returns", borrowingPanel);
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
    private javax.swing.JLabel titleLabel;
    // End of variables declaration//GEN-END:variables
}

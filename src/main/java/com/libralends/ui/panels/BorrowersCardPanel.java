package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.service.BorrowingException;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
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
            Set<Integer> overdueIds = recordDao.findOverdue(connection).stream()
                    .map(BorrowingRecord::getBorrowId)
                    .collect(Collectors.toUnmodifiableSet());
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
        runDatabaseTask(this::loadCardData, loaded -> {
            borrowingPanel.showRecords(loaded.students(), loaded.availableCopies(), loaded.borrowings(),
                    loaded.overdueIds(), borrowingId);
            obligationsPanel.showRecords(loaded.obligations(), obligationId);
            dataCurrent = true;
            if (success != null && isShowing()) {
                JOptionPane.showMessageDialog(this, success, DIALOG_TITLE, JOptionPane.INFORMATION_MESSAGE);
            }
            finishTask();
        }, success == null ? LOAD_FAILURE : success + "\n" + LOAD_FAILURE);
    }

    void runTransaction(Component source, Callable<Integer> operation, String success, String failure) {
        if (busy || !dataCurrent) {
            return;
        }
        runDatabaseTask(operation, id -> {
            Integer borrowingId = source == borrowingPanel ? id : borrowingPanel.selectedId();
            Integer obligationId = source == obligationsPanel ? id : obligationsPanel.selectedId();
            refresh(borrowingId, obligationId, success);
        }, failure + " Try refreshing the records before retrying.");
    }

    private <T> void runDatabaseTask(Callable<T> task, Consumer<T> onSuccess, String failure) {
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    onSuccess.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(failure);
                    finishTask();
                } catch (ExecutionException exception) {
                    showError(errorMessage(exception.getCause(), failure));
                    finishTask();
                }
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

    static void styleActionButtons(Component[] buttons) {
        for (Component button : buttons) {
            button.setForeground(button.isEnabled() ? Color.WHITE : new Color(71, 78, 86));
        }
    }

    static void configureTable(JTable table, JScrollPane scrollPane, TableRowSorter<DefaultTableModel> sorter,
                               int... preferredWidths) {
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        Font headerFont = table.getFont().deriveFont(Font.BOLD);
        DefaultTableCellRenderer headerRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focused, row, column);
                setBackground(new Color(14, 52, 83));
                setForeground(Color.WHITE);
                setFont(headerFont);
                setBorder(BorderFactory.createEmptyBorder(4, 5, 4, 5));
                setIcon(null);
                var keys = sorter.getSortKeys();
                if (!keys.isEmpty() && keys.getFirst().getColumn() == table.convertColumnIndexToModel(column)) {
                    String iconKey = switch (keys.getFirst().getSortOrder()) {
                        case ASCENDING -> "Table.ascendingSortIcon";
                        case DESCENDING -> "Table.descendingSortIcon";
                        case UNSORTED -> null;
                    };
                    var icon = iconKey == null ? null : UIManager.getIcon(iconKey);
                    int width = table.getColumnModel().getColumn(column).getWidth();
                    int textWidth = getFontMetrics(headerFont).stringWidth(getText());
                    if (icon != null && textWidth + 10 + getIconTextGap() + icon.getIconWidth() <= width) {
                        setIcon(icon);
                    }
                }
                return this;
            }
        };
        var columns = table.getColumnModel();
        var metrics = table.getFontMetrics(headerFont);
        int baseWidth = 0;
        for (int index = 0; index < preferredWidths.length; index++) {
            var column = columns.getColumn(index);
            int headerWidth = metrics.stringWidth(column.getHeaderValue().toString()) + 12;
            int width = Math.max(preferredWidths[index], headerWidth);
            column.setHeaderRenderer(headerRenderer);
            column.setMinWidth(headerWidth);
            column.setPreferredWidth(width);
            baseWidth += width;
        }

        var studentColumn = table.getColumn("Student Name");
        var titleColumn = table.getColumn("Book Title");
        int studentWidth = studentColumn.getPreferredWidth();
        int titleWidth = titleColumn.getPreferredWidth();
        int minimumWidth = baseWidth;
        scrollPane.getViewport().addChangeListener(event -> {
            int extraWidth = Math.max(0, scrollPane.getViewport().getWidth() - minimumWidth);
            studentColumn.setPreferredWidth(studentWidth + extraWidth / 2);
            titleColumn.setPreferredWidth(titleWidth + extraWidth - extraWidth / 2);
        });
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        headerPanel = new javax.swing.JPanel();
        titleLabel = new javax.swing.JLabel();
        borrowingTabs = new javax.swing.JTabbedPane();
        borrowingPanel = new com.libralends.ui.panels.BorrowingPanel();
        obligationsPanel = new com.libralends.ui.panels.ObligationsPanel();

        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 12, 12, 12));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 14, 7, 14));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 30));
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
            headerPanelLayout.createSequentialGroup()
            .addComponent(titleLabel)
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(borrowingTabs)
        );
        layout.setVerticalGroup(
            layout.createSequentialGroup()
            .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(7, 7, 7)
            .addComponent(borrowingTabs, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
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

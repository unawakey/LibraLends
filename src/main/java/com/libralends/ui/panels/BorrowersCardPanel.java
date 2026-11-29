/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.model.enums.ReturnCondition;
import com.libralends.service.BorrowingException;
import com.libralends.service.BorrowingService;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowersCardPanel extends javax.swing.JPanel {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TABLE_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final String DIALOG_TITLE = "Borrower's Card";

    private final StudentDao studentDao = new StudentDao();
    private final BookCopyDao copyDao = new BookCopyDao();
    private final BorrowingRecordDao recordDao = new BorrowingRecordDao();
    private final BorrowingService borrowingService = new BorrowingService();
    private final DefaultTableModel recordsModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private CardData data = new CardData(List.of(), List.of(), List.of(), Set.of());
    private BorrowingRecord selectedRecord;
    private boolean busy;
    private boolean refreshRequested;
    private boolean dataCurrent;

    public BorrowersCardPanel() {
        initComponents();
        recordsModel = (DefaultTableModel) borrowingTable.getModel();
        rowSorter = new TableRowSorter<>(recordsModel);
        configureTable();

        studentIdComboBox.setRenderer(optionRenderer(Student::getStudentId, "Select student"));
        copyIdComboBox.setRenderer(optionRenderer(BookCopy::getCopyId, "Select available copy"));
        returnConditionComboBox.setModel(new DefaultComboBoxModel<>(ReturnCondition.values()));
        returnConditionComboBox.setRenderer(optionRenderer(BorrowersCardPanel::statusName, "—"));
        filterComboBox.setModel(new DefaultComboBoxModel<>(RecordFilter.values()));

        studentIdComboBox.addActionListener(event -> updateBorrowDetails());
        copyIdComboBox.addActionListener(event -> updateBorrowDetails());
        returnConditionComboBox.addActionListener(event -> updateControls());
        notesArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                updateControls();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                updateControls();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                updateControls();
            }
        });
        saveBorrowButton.addActionListener(event -> saveBorrow());
        saveNotesButton.addActionListener(event -> saveNotes());
        processReturnButton.addActionListener(event -> processReturn());
        markLostButton.addActionListener(event -> markLost());
        resolveObligationButton.addActionListener(event -> resolveObligation());
        clearButton.addActionListener(event -> clearForm());
        searchButton.addActionListener(event -> applyFilters());
        searchField.addActionListener(event -> applyFilters());
        filterComboBox.addActionListener(event -> applyFilters());
        refreshButton.addActionListener(event -> refreshRecords(selectedId(), null, null));

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshRecords(selectedId(), null, null);
            }
        });
        showRecord(null);
    }

    private record CardData(List<Student> students, List<BookCopy> availableCopies,
                            List<BorrowingRecord> records, Set<Integer> overdueIds) {
        boolean isOverdue(BorrowingRecord record) {
            return isActive(record) && overdueIds.contains(record.getBorrowId());
        }

        String borrowingStatus(BorrowingRecord record) {
            return isOverdue(record) ? "Overdue" : statusName(record.getBorrowingStatus());
        }
    }

    private enum RecordFilter {
        ALL("All Records"),
        ACTIVE("Active"),
        OVERDUE("Overdue"),
        RETURNED("Returned"),
        LOST("Lost"),
        PENDING("Pending Obligations");

        private final String label;

        RecordFilter(String label) {
            this.label = label;
        }

        boolean matches(BorrowingRecord record, CardData data) {
            return switch (this) {
                case ALL -> true;
                case ACTIVE -> isActive(record);
                case OVERDUE -> data.isOverdue(record);
                case RETURNED -> record.getBorrowingStatus() == BorrowingStatus.RETURNED;
                case LOST -> record.getBorrowingStatus() == BorrowingStatus.LOST;
                case PENDING -> record.getObligationStatus() == ObligationStatus.PENDING;
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private CardData loadCardData() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            List<Student> students = studentDao.findAll(connection);
            List<BookCopy> availableCopies = copyDao.findAvailable(connection);
            List<BorrowingRecord> records = recordDao.findAll(connection);
            Set<Integer> overdueIds = recordDao.findOverdue(connection).stream()
                    .map(BorrowingRecord::getBorrowId)
                    .collect(Collectors.toUnmodifiableSet());
            return new CardData(students, availableCopies, records, overdueIds);
        }
    }

    private void configureTable() {
        borrowingTable.setRowSorter(rowSorter);
        borrowingTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        borrowingTable.getTableHeader().setReorderingAllowed(false);
        borrowingTable.setDefaultRenderer(LocalDateTime.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                LocalDateTime date = (LocalDateTime) value;
                setText(date == null ? "" : TABLE_DATE_FORMAT.format(date));
                setToolTipText(date == null ? null : formatDate(date));
            }
        });
        Font headerFont = borrowingTable.getFont().deriveFont(Font.BOLD);
        DefaultTableCellRenderer headerRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(javax.swing.JTable table, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focused, row, column);
                setBackground(new Color(14, 52, 83));
                setForeground(Color.WHITE);
                setFont(headerFont);
                setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 5, 4, 5));
                setIcon(null);
                int modelColumn = table.convertColumnIndexToModel(column);
                var keys = rowSorter.getSortKeys();
                if (!keys.isEmpty() && keys.getFirst().getColumn() == modelColumn) {
                    String iconKey = switch (keys.getFirst().getSortOrder()) {
                        case ASCENDING -> "Table.ascendingSortIcon";
                        case DESCENDING -> "Table.descendingSortIcon";
                        case UNSORTED -> null;
                    };
                    var icon = iconKey == null ? null : UIManager.getIcon(iconKey);
                    int columnWidth = table.getColumnModel().getColumn(column).getWidth();
                    int textWidth = getFontMetrics(headerFont).stringWidth(getText());
                    if (icon != null && textWidth + 10 + getIconTextGap() + icon.getIconWidth() <= columnWidth) {
                        setIcon(icon);
                    }
                }
                return this;
            }
        };
        FontMetrics headerMetrics = borrowingTable.getFontMetrics(headerFont);
        int[] preferredWidths = {65, 91, 54, 100, 73, 69, 72, 94, 100};
        int baseWidth = 0;
        for (int index = 0; index < preferredWidths.length; index++) {
            var column = borrowingTable.getColumnModel().getColumn(index);
            int headerWidth = headerMetrics.stringWidth(column.getHeaderValue().toString()) + 12;
            preferredWidths[index] = Math.max(preferredWidths[index], headerWidth);
            column.setHeaderRenderer(headerRenderer);
            column.setMinWidth(headerWidth);
            column.setPreferredWidth(preferredWidths[index]);
            baseWidth += preferredWidths[index];
        }
        int minimumTableWidth = baseWidth;
        recordsScrollPane.getViewport().addChangeListener(event ->
                fitTableToViewport(minimumTableWidth, preferredWidths[1], preferredWidths[3]));
        borrowingTable.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                int row = borrowingTable.getSelectedRow();
                BorrowingRecord record = row < 0 ? null
                        : data.records().get(borrowingTable.convertRowIndexToModel(row));
                if (record != selectedRecord) {
                    showRecord(record);
                }
            }
        });
    }

    private void fitTableToViewport(int minimumWidth, int studentWidth, int titleWidth) {
        int extraWidth = Math.max(0, recordsScrollPane.getViewport().getWidth() - minimumWidth);
        var columns = borrowingTable.getColumnModel();
        columns.getColumn(1).setPreferredWidth(studentWidth + extraWidth / 2);
        columns.getColumn(3).setPreferredWidth(titleWidth + extraWidth - extraWidth / 2);
    }

    private void refreshRecords(Integer borrowId, String successMessage, ReturnCondition draftCondition) {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        String failure = "Could not load borrowing records, students, and available copies. Try Refresh again.";
        runDatabaseTask(this::loadCardData, loaded -> {
            showRecords(loaded, borrowId);
            if (draftCondition != null && isActive(selectedRecord)) {
                returnConditionComboBox.setSelectedItem(draftCondition);
            }
            if (successMessage != null && isShowing()) {
                JOptionPane.showMessageDialog(this, successMessage, DIALOG_TITLE, JOptionPane.INFORMATION_MESSAGE);
            }
        }, successMessage == null ? failure : successMessage + " " + failure);
    }

    private void showRecords(CardData loaded, Integer borrowId) {
        var selection = borrowingTable.getSelectionModel();
        selection.setValueIsAdjusting(true);
        borrowingTable.clearSelection();
        data = loaded;
        recordsModel.setRowCount(0);
        int selectedModelRow = -1;
        for (BorrowingRecord record : data.records()) {
            BookCopy copy = record.getBookCopy();
            if (record.getBorrowId().equals(borrowId)) {
                selectedModelRow = recordsModel.getRowCount();
            }
            recordsModel.addRow(new Object[] {
                record.getBorrowId(), record.getStudent().getFullName(), copy.getCopyId(), copy.getBook().getTitle(),
                record.getBorrowDate(), record.getDueDate(), record.getReturnDate(),
                data.borrowingStatus(record), statusName(record.getObligationStatus())
            });
        }
        dataCurrent = true;
        int viewRow = selectedModelRow < 0 ? -1 : borrowingTable.convertRowIndexToView(selectedModelRow);
        if (viewRow >= 0) {
            borrowingTable.setRowSelectionInterval(viewRow, viewRow);
            borrowingTable.scrollRectToVisible(borrowingTable.getCellRect(viewRow, 0, true));
            showRecord(data.records().get(selectedModelRow));
        } else {
            showRecord(null);
        }
        selection.setValueIsAdjusting(false);
    }

    private void applyFilters() {
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        RecordFilter filter = (RecordFilter) filterComboBox.getSelectedItem();
        rowSorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                BorrowingRecord record = data.records().get(entry.getIdentifier());
                return filter.matches(record, data) && matchesSearch(record, query);
            }
        });
    }

    private static boolean matchesSearch(BorrowingRecord record, String query) {
        Student student = record.getStudent();
        BookCopy copy = record.getBookCopy();
        return record.getBorrowId().toString().contains(query)
                || student.getStudentId().toLowerCase(Locale.ROOT).contains(query)
                || student.getFullName().toLowerCase(Locale.ROOT).contains(query)
                || copy.getCopyId().toLowerCase(Locale.ROOT).contains(query)
                || copy.getBook().getTitle().toLowerCase(Locale.ROOT).contains(query);
    }

    private void clearForm() {
        if (selectedRecord == null) {
            showRecord(null);
        } else {
            borrowingTable.clearSelection();
        }
    }

    private void showRecord(BorrowingRecord record) {
        selectedRecord = record;
        if (record == null) {
            showOptions(studentIdComboBox, data.students().toArray(Student[]::new));
            showOptions(copyIdComboBox, data.availableCopies().toArray(BookCopy[]::new));
            borrowIdField.setText("Auto-generated");
            borrowDateField.setText("Automatic");
            dueDateField.setText("Automatic");
            returnDateField.setText("Automatic");
            returnConditionComboBox.setSelectedItem(null);
            borrowingStatusField.setText("");
            obligationStatusField.setText("");
            notesArea.setText("");
        } else {
            studentIdComboBox.setModel(new DefaultComboBoxModel<>(new Student[] {record.getStudent()}));
            copyIdComboBox.setModel(new DefaultComboBoxModel<>(new BookCopy[] {record.getBookCopy()}));
            borrowIdField.setText(record.getBorrowId().toString());
            borrowDateField.setText(formatDate(record.getBorrowDate()));
            dueDateField.setText(formatDate(record.getDueDate()));
            returnDateField.setText(record.getReturnDate() == null ? "—" : formatDate(record.getReturnDate()));
            returnConditionComboBox.setSelectedItem(isActive(record) ? ReturnCondition.GOOD : record.getReturnCondition());
            borrowingStatusField.setText(data.borrowingStatus(record));
            obligationStatusField.setText(statusName(record.getObligationStatus()));
            notesArea.setText(record.getLibrarianNotes());
            notesArea.setCaretPosition(0);
        }
        updateBorrowDetails();
    }

    private static <T> void showOptions(JComboBox<T> comboBox, T[] options) {
        DefaultComboBoxModel<T> model = new DefaultComboBoxModel<>(options);
        model.setSelectedItem(null);
        comboBox.setModel(model);
    }

    private void updateBorrowDetails() {
        Student student = (Student) studentIdComboBox.getSelectedItem();
        BookCopy copy = (BookCopy) copyIdComboBox.getSelectedItem();
        studentNameField.setText(student == null ? "" : student.getFullName());
        bookTitleField.setText(copy == null ? "" : copy.getBook().getTitle());
        studentNameField.setCaretPosition(0);
        bookTitleField.setCaretPosition(0);
        updateControls();
    }

    private Integer selectedId() {
        return selectedRecord == null ? null : selectedRecord.getBorrowId();
    }

    private void saveBorrow() {
        Student student = (Student) studentIdComboBox.getSelectedItem();
        BookCopy copy = (BookCopy) copyIdComboBox.getSelectedItem();
        if (!saveBorrowButton.isEnabled() || student == null || copy == null) {
            return;
        }
        changeRecord(() -> borrowingService.borrowBook(student.getStudentId(), copy.getCopyId()).getBorrowId(),
                "Borrowing saved.", "Could not save the borrowing.", null);
    }

    private void saveNotes() {
        if (!saveNotesButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        String notes = editedNotes();
        ReturnCondition draftCondition = (ReturnCondition) returnConditionComboBox.getSelectedItem();
        changeRecord(() -> {
            if (!recordDao.updateLibrarianNotes(borrowId, notes)) {
                throw new BorrowingException("The notes could not be saved. Refresh and check the borrowing record.");
            }
            return borrowId;
        }, "Librarian notes saved.", "Could not save the notes.", draftCondition);
    }

    private void processReturn() {
        if (!processReturnButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        ReturnCondition condition = (ReturnCondition) returnConditionComboBox.getSelectedItem();
        String message = "Process the return of copy " + selectedRecord.getBookCopy().getCopyId()
                + " for borrowing " + borrowId + " in " + statusName(condition).toLowerCase(Locale.ROOT) + " condition?";
        if (confirm("Process Return", message)) {
            changeRecord(() -> {
                borrowingService.returnBook(borrowId, condition);
                return borrowId;
            }, "Return processed.", "Could not process the return.", null);
        }
    }

    private void markLost() {
        if (!markLostButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        if (confirm("Mark as Lost", "Mark copy " + selectedRecord.getBookCopy().getCopyId()
                + " as lost for borrowing " + borrowId + "?")) {
            changeRecord(() -> {
                borrowingService.markAsLost(borrowId);
                return borrowId;
            }, "Copy marked as lost.", "Could not mark the copy as lost.", null);
        }
    }

    private void resolveObligation() {
        if (!resolveObligationButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        if (confirm("Resolve Obligation", "Resolve the pending obligation for borrowing " + borrowId + "?")) {
            changeRecord(() -> {
                borrowingService.resolveObligation(borrowId);
                return borrowId;
            }, "Obligation resolved.", "Could not resolve the obligation.", null);
        }
    }

    private boolean confirm(String title, String message) {
        if (notesChanged()) {
            message += "\nUnsaved notes will be discarded. To keep them, cancel and use Save Notes first.";
        }
        return JOptionPane.showConfirmDialog(this, message, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private void changeRecord(Callable<Integer> operation, String success, String failure, ReturnCondition draftCondition) {
        runDatabaseTask(operation, borrowId -> {
            dataCurrent = false;
            refreshRecords(borrowId, success, draftCondition);
        }, failure + " Try refreshing the records before retrying.");
    }

    private <T> void runDatabaseTask(Callable<T> task, Consumer<T> onSuccess, String failureMessage) {
        busy = true;
        updateControls();
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    T result = get();
                    busy = false;
                    onSuccess.accept(result);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    busy = false;
                    showError(failureMessage);
                } catch (ExecutionException exception) {
                    busy = false;
                    showError(errorMessage(exception.getCause(), failureMessage));
                } finally {
                    updateControls();
                    if (!busy && refreshRequested && isShowing()) {
                        refreshRecords(selectedId(), null, null);
                    }
                }
            }
        }.execute();
    }

    private static String errorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof BorrowingException) {
            return cause.getMessage();
        }
        if (cause instanceof SQLException exception && exception.getErrorCode() == 1406) {
            return "The librarian notes are too long. Shorten the notes and try again.";
        }
        return failureMessage;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, DIALOG_TITLE, JOptionPane.ERROR_MESSAGE);
    }

    private void updateControls() {
        boolean ready = !busy && dataCurrent;
        boolean selected = selectedRecord != null;
        boolean active = isActive(selectedRecord);
        studentIdComboBox.setEnabled(ready && !selected && studentIdComboBox.getItemCount() > 0);
        copyIdComboBox.setEnabled(ready && !selected && copyIdComboBox.getItemCount() > 0);
        copyIdComboBox.setToolTipText(!selected && data.availableCopies().isEmpty()
                ? "No copies are currently available to borrow." : null);
        returnConditionComboBox.setEnabled(ready && active);
        notesArea.setEditable(ready && selected);
        saveBorrowButton.setEnabled(ready && !selected
                && studentIdComboBox.getSelectedItem() != null && copyIdComboBox.getSelectedItem() != null);
        saveNotesButton.setEnabled(ready && selected && notesChanged());
        processReturnButton.setEnabled(ready && active && returnConditionComboBox.getSelectedItem() != null);
        markLostButton.setEnabled(ready && active);
        resolveObligationButton.setEnabled(ready && selected && !active
                && selectedRecord.getObligationStatus() == ObligationStatus.PENDING);
        clearButton.setEnabled(!busy);
        searchField.setEnabled(!busy);
        filterComboBox.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        borrowingTable.setEnabled(!busy);
        borrowingTable.getTableHeader().setEnabled(!busy);
        for (Component component : actionsPanel.getComponents()) {
            component.setForeground(component.isEnabled() ? Color.WHITE : new Color(71, 78, 86));
        }
    }

    private boolean notesChanged() {
        return selectedRecord != null
                && !Objects.equals(editedNotes(), normalizedNotes(selectedRecord.getLibrarianNotes()));
    }

    private String editedNotes() {
        return normalizedNotes(notesArea.getText());
    }

    private static String normalizedNotes(String notes) {
        return notes == null || notes.isBlank() ? null : notes;
    }

    private static boolean isActive(BorrowingRecord record) {
        return record != null && record.getBorrowingStatus() == BorrowingStatus.ACTIVE;
    }

    private static String formatDate(LocalDateTime date) {
        return DATE_FORMAT.format(date);
    }

    private static String statusName(Enum<?> status) {
        String name = status.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static <T> DefaultListCellRenderer optionRenderer(Function<T, String> label, String emptyText) {
        return new DefaultListCellRenderer() {
            @Override
            @SuppressWarnings("unchecked")
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                return super.getListCellRendererComponent(list, value == null ? emptyText : label.apply((T) value),
                        index, selected, focused);
            }
        };
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        headerPanel = new javax.swing.JPanel();
        titleLabel = new javax.swing.JLabel();
        subtitleLabel = new javax.swing.JLabel();
        borrowingInformationPanel = new javax.swing.JPanel();
        borrowIdLabel = new javax.swing.JLabel();
        borrowIdField = new javax.swing.JTextField();
        studentIdLabel = new javax.swing.JLabel();
        studentIdComboBox = new javax.swing.JComboBox<>();
        studentNameLabel = new javax.swing.JLabel();
        studentNameField = new javax.swing.JTextField();
        copyIdLabel = new javax.swing.JLabel();
        copyIdComboBox = new javax.swing.JComboBox<>();
        bookTitleLabel = new javax.swing.JLabel();
        bookTitleField = new javax.swing.JTextField();
        borrowDateLabel = new javax.swing.JLabel();
        borrowDateField = new javax.swing.JTextField();
        dueDateLabel = new javax.swing.JLabel();
        dueDateField = new javax.swing.JTextField();
        returnInformationPanel = new javax.swing.JPanel();
        returnDateLabel = new javax.swing.JLabel();
        returnDateField = new javax.swing.JTextField();
        returnConditionLabel = new javax.swing.JLabel();
        returnConditionComboBox = new javax.swing.JComboBox<>();
        borrowingStatusLabel = new javax.swing.JLabel();
        borrowingStatusField = new javax.swing.JTextField();
        obligationStatusLabel = new javax.swing.JLabel();
        obligationStatusField = new javax.swing.JTextField();
        notesLabel = new javax.swing.JLabel();
        notesScrollPane = new javax.swing.JScrollPane();
        notesArea = new javax.swing.JTextArea();
        reminderLabel = new javax.swing.JLabel();
        actionsPanel = new javax.swing.JPanel();
        saveBorrowButton = new javax.swing.JButton();
        saveNotesButton = new javax.swing.JButton();
        processReturnButton = new javax.swing.JButton();
        markLostButton = new javax.swing.JButton();
        resolveObligationButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        searchPanel = new javax.swing.JPanel();
        searchLabel = new javax.swing.JLabel();
        searchField = new javax.swing.JTextField();
        filterComboBox = new javax.swing.JComboBox<>();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        recordsScrollPane = new javax.swing.JScrollPane();
        borrowingTable = new javax.swing.JTable();

        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 12, 12, 12));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 14, 7, 14));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 30));
        titleLabel.setForeground(new java.awt.Color(255, 255, 255));
        titleLabel.setText("Borrower's Card");

        subtitleLabel.setFont(new java.awt.Font("Serif", 0, 14));
        subtitleLabel.setForeground(new java.awt.Color(255, 255, 255));
        subtitleLabel.setText("Borrow and Return Transactions");

        borrowingInformationPanel.setBackground(new java.awt.Color(245, 241, 232));
        borrowingInformationPanel.setBorder(javax.swing.BorderFactory.createTitledBorder(null, "Borrowing Information", 0, 0, new java.awt.Font("Serif", 1, 16), new java.awt.Color(14, 52, 83)));

        borrowIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        borrowIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        borrowIdLabel.setText("Borrow ID");
        borrowIdLabel.setLabelFor(borrowIdField);

        borrowIdField.setEditable(false);
        borrowIdField.setFont(new java.awt.Font("Serif", 0, 14));
        borrowIdField.setBackground(new java.awt.Color(231, 229, 223));
        borrowIdField.setForeground(new java.awt.Color(20, 35, 55));
        borrowIdField.setText("Auto-generated");

        studentIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        studentIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        studentIdLabel.setText("Student ID");
        studentIdLabel.setLabelFor(studentIdComboBox);

        studentIdComboBox.setFont(new java.awt.Font("Serif", 0, 14));

        studentNameLabel.setFont(new java.awt.Font("Serif", 0, 15));
        studentNameLabel.setForeground(new java.awt.Color(20, 35, 55));
        studentNameLabel.setText("Student Name");
        studentNameLabel.setLabelFor(studentNameField);

        studentNameField.setEditable(false);
        studentNameField.setFont(new java.awt.Font("Serif", 0, 14));
        studentNameField.setBackground(new java.awt.Color(231, 229, 223));
        studentNameField.setForeground(new java.awt.Color(20, 35, 55));

        copyIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        copyIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        copyIdLabel.setText("Copy ID");
        copyIdLabel.setLabelFor(copyIdComboBox);

        copyIdComboBox.setFont(new java.awt.Font("Serif", 0, 14));

        bookTitleLabel.setFont(new java.awt.Font("Serif", 0, 15));
        bookTitleLabel.setForeground(new java.awt.Color(20, 35, 55));
        bookTitleLabel.setText("Book Title");
        bookTitleLabel.setLabelFor(bookTitleField);

        bookTitleField.setEditable(false);
        bookTitleField.setFont(new java.awt.Font("Serif", 0, 14));
        bookTitleField.setBackground(new java.awt.Color(231, 229, 223));
        bookTitleField.setForeground(new java.awt.Color(20, 35, 55));

        borrowDateLabel.setFont(new java.awt.Font("Serif", 0, 15));
        borrowDateLabel.setForeground(new java.awt.Color(20, 35, 55));
        borrowDateLabel.setText("Borrow Date");
        borrowDateLabel.setLabelFor(borrowDateField);

        borrowDateField.setEditable(false);
        borrowDateField.setFont(new java.awt.Font("Serif", 0, 14));
        borrowDateField.setBackground(new java.awt.Color(231, 229, 223));
        borrowDateField.setForeground(new java.awt.Color(20, 35, 55));
        borrowDateField.setText("Automatic");

        dueDateLabel.setFont(new java.awt.Font("Serif", 0, 15));
        dueDateLabel.setForeground(new java.awt.Color(20, 35, 55));
        dueDateLabel.setText("Due Date");
        dueDateLabel.setLabelFor(dueDateField);

        dueDateField.setEditable(false);
        dueDateField.setFont(new java.awt.Font("Serif", 0, 14));
        dueDateField.setBackground(new java.awt.Color(231, 229, 223));
        dueDateField.setForeground(new java.awt.Color(20, 35, 55));
        dueDateField.setText("Automatic");

        returnInformationPanel.setBackground(new java.awt.Color(245, 241, 232));
        returnInformationPanel.setBorder(javax.swing.BorderFactory.createTitledBorder(null, "Return Information", 0, 0, new java.awt.Font("Serif", 1, 16), new java.awt.Color(14, 52, 83)));

        returnDateLabel.setFont(new java.awt.Font("Serif", 0, 15));
        returnDateLabel.setForeground(new java.awt.Color(20, 35, 55));
        returnDateLabel.setText("Date Returned");
        returnDateLabel.setLabelFor(returnDateField);

        returnDateField.setEditable(false);
        returnDateField.setFont(new java.awt.Font("Serif", 0, 14));
        returnDateField.setBackground(new java.awt.Color(231, 229, 223));
        returnDateField.setForeground(new java.awt.Color(20, 35, 55));
        returnDateField.setText("Automatic");

        returnConditionLabel.setFont(new java.awt.Font("Serif", 0, 15));
        returnConditionLabel.setForeground(new java.awt.Color(20, 35, 55));
        returnConditionLabel.setText("Return Condition");
        returnConditionLabel.setLabelFor(returnConditionComboBox);

        returnConditionComboBox.setFont(new java.awt.Font("Serif", 0, 14));

        borrowingStatusLabel.setFont(new java.awt.Font("Serif", 0, 15));
        borrowingStatusLabel.setForeground(new java.awt.Color(20, 35, 55));
        borrowingStatusLabel.setText("Borrowing Status");
        borrowingStatusLabel.setLabelFor(borrowingStatusField);

        borrowingStatusField.setEditable(false);
        borrowingStatusField.setFont(new java.awt.Font("Serif", 0, 14));
        borrowingStatusField.setBackground(new java.awt.Color(231, 229, 223));
        borrowingStatusField.setForeground(new java.awt.Color(20, 35, 55));

        obligationStatusLabel.setFont(new java.awt.Font("Serif", 0, 15));
        obligationStatusLabel.setForeground(new java.awt.Color(20, 35, 55));
        obligationStatusLabel.setText("Obligation Status");
        obligationStatusLabel.setLabelFor(obligationStatusField);

        obligationStatusField.setEditable(false);
        obligationStatusField.setFont(new java.awt.Font("Serif", 0, 14));
        obligationStatusField.setBackground(new java.awt.Color(231, 229, 223));
        obligationStatusField.setForeground(new java.awt.Color(20, 35, 55));

        notesLabel.setFont(new java.awt.Font("Serif", 0, 15));
        notesLabel.setForeground(new java.awt.Color(20, 35, 55));
        notesLabel.setText("Librarian Notes");
        notesLabel.setLabelFor(notesArea);


        notesArea.setFont(new java.awt.Font("Serif", 0, 14));
        notesArea.setColumns(12);
        notesArea.setRows(2);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setToolTipText("Select a saved borrowing record to edit librarian notes");

        reminderLabel.setText("<html>Damaged or lost books require<br>obligation resolution.</html>");
        reminderLabel.setOpaque(true);
        reminderLabel.setBackground(new java.awt.Color(225, 240, 235));
        reminderLabel.setForeground(new java.awt.Color(20, 35, 55));
        reminderLabel.setFont(new java.awt.Font("Serif", 0, 14));
        reminderLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 7, 3, 7));

        actionsPanel.setOpaque(false);

        saveBorrowButton.setFont(new java.awt.Font("Serif", 1, 13));
        saveBorrowButton.setForeground(new java.awt.Color(255, 255, 255));
        saveBorrowButton.setBackground(new java.awt.Color(26, 112, 107));
        saveBorrowButton.setText("Save Borrow");

        saveNotesButton.setFont(new java.awt.Font("Serif", 1, 13));
        saveNotesButton.setForeground(new java.awt.Color(255, 255, 255));
        saveNotesButton.setBackground(new java.awt.Color(14, 52, 83));
        saveNotesButton.setText("Save Notes");

        processReturnButton.setFont(new java.awt.Font("Serif", 1, 13));
        processReturnButton.setForeground(new java.awt.Color(255, 255, 255));
        processReturnButton.setBackground(new java.awt.Color(14, 52, 83));
        processReturnButton.setText("Process Return");

        markLostButton.setFont(new java.awt.Font("Serif", 1, 13));
        markLostButton.setForeground(new java.awt.Color(255, 255, 255));
        markLostButton.setBackground(new java.awt.Color(14, 52, 83));
        markLostButton.setText("Mark as Lost");

        resolveObligationButton.setFont(new java.awt.Font("Serif", 1, 13));
        resolveObligationButton.setForeground(new java.awt.Color(255, 255, 255));
        resolveObligationButton.setBackground(new java.awt.Color(14, 52, 83));
        resolveObligationButton.setText("Resolve Obligation");

        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setText("Clear");

        searchPanel.setBackground(new java.awt.Color(14, 52, 83));
        searchPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 8, 4, 8));

        searchLabel.setFont(new java.awt.Font("Serif", 0, 15));
        searchLabel.setForeground(new java.awt.Color(255, 255, 255));
        searchLabel.setText("Search Records");
        searchLabel.setLabelFor(searchField);

        searchField.setFont(new java.awt.Font("Serif", 0, 14));
        searchField.setToolTipText("Search by borrow ID, student ID, student name, copy ID, or book title");

        filterComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        filterComboBox.setToolTipText("Filter borrowing records");

        searchButton.setFont(new java.awt.Font("Serif", 1, 13));
        searchButton.setForeground(new java.awt.Color(255, 255, 255));
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.setText("Search");

        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setText("Refresh");


        borrowingTable.setFont(new java.awt.Font("Serif", 0, 12));
        borrowingTable.setFillsViewportHeight(true);
        borrowingTable.setAutoResizeMode(0);
        borrowingTable.setRowHeight(25);
        borrowingTable.setModel(new javax.swing.table.DefaultTableModel(new Object[][] {}, new String[] {"Borrow ID", "Student Name", "Copy ID", "Book Title", "Borrow Date", "Due Date", "Return Date", "Borrowing Status", "Obligation Status"}) {
            private final Class<?>[] types = new Class<?>[] {java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.time.LocalDateTime.class, java.time.LocalDateTime.class, java.time.LocalDateTime.class, java.lang.String.class, java.lang.String.class};

            @Override
            public Class<?> getColumnClass(int column) {
                return types[column];
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });

        notesScrollPane.setViewportView(notesArea);
        recordsScrollPane.setViewportView(borrowingTable);

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(titleLabel)
            .addComponent(subtitleLabel)
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createSequentialGroup()
            .addComponent(titleLabel)
            .addComponent(subtitleLabel)
        );

        javax.swing.GroupLayout borrowingInformationPanelLayout = new javax.swing.GroupLayout(borrowingInformationPanel);
        borrowingInformationPanel.setLayout(borrowingInformationPanelLayout);
        borrowingInformationPanelLayout.setHorizontalGroup(
            borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(borrowingInformationPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(borrowIdLabel)
                    .addComponent(studentIdLabel)
                    .addComponent(studentNameLabel)
                    .addComponent(copyIdLabel)
                    .addComponent(bookTitleLabel)
                    .addComponent(borrowDateLabel)
                    .addComponent(dueDateLabel))
                .addGap(10, 10, 10)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(borrowIdField, 100, 175, Short.MAX_VALUE)
                    .addComponent(studentIdComboBox, 100, 175, Short.MAX_VALUE)
                    .addComponent(studentNameField, 100, 175, Short.MAX_VALUE)
                    .addComponent(copyIdComboBox, 100, 175, Short.MAX_VALUE)
                    .addComponent(bookTitleField, 100, 175, Short.MAX_VALUE)
                    .addComponent(borrowDateField, 100, 175, Short.MAX_VALUE)
                    .addComponent(dueDateField, 100, 175, Short.MAX_VALUE))
                .addGap(8, 8, 8))
        );
        borrowingInformationPanelLayout.setVerticalGroup(
            borrowingInformationPanelLayout.createSequentialGroup()
            .addGap(3, 3, 3)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(borrowIdLabel)
                .addComponent(borrowIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(studentIdLabel)
                .addComponent(studentIdComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(studentNameLabel)
                .addComponent(studentNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(copyIdLabel)
                .addComponent(copyIdComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(bookTitleLabel)
                .addComponent(bookTitleField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(borrowDateLabel)
                .addComponent(borrowDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(dueDateLabel)
                .addComponent(dueDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(6, 6, 6)
            .addGap(0, 0, Short.MAX_VALUE)
        );

        javax.swing.GroupLayout returnInformationPanelLayout = new javax.swing.GroupLayout(returnInformationPanel);
        returnInformationPanel.setLayout(returnInformationPanelLayout);
        returnInformationPanelLayout.setHorizontalGroup(
            returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(returnInformationPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(returnInformationPanelLayout.createSequentialGroup()
                        .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(returnDateLabel)
                            .addComponent(returnConditionLabel)
                            .addComponent(borrowingStatusLabel)
                            .addComponent(obligationStatusLabel)
                            .addComponent(notesLabel))
                        .addGap(10, 10, 10)
                        .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(returnDateField, 100, 175, Short.MAX_VALUE)
                            .addComponent(returnConditionComboBox, 100, 175, Short.MAX_VALUE)
                            .addComponent(borrowingStatusField, 100, 175, Short.MAX_VALUE)
                            .addComponent(obligationStatusField, 100, 175, Short.MAX_VALUE)
                            .addComponent(notesScrollPane, 100, 175, Short.MAX_VALUE)))
                    .addComponent(reminderLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(8, 8, 8))
        );
        returnInformationPanelLayout.setVerticalGroup(
            returnInformationPanelLayout.createSequentialGroup()
            .addGap(3, 3, 3)
            .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(returnDateLabel)
                .addComponent(returnDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(returnConditionLabel)
                .addComponent(returnConditionComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(borrowingStatusLabel)
                .addComponent(borrowingStatusField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(obligationStatusLabel)
                .addComponent(obligationStatusField, javax.swing.GroupLayout.PREFERRED_SIZE, 26, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(4, 4, 4)
            .addGroup(returnInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addComponent(notesLabel)
                .addComponent(notesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 47, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGap(6, 6, 6)
            .addComponent(reminderLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(6, 6, 6)
            .addGap(0, 0, Short.MAX_VALUE)
        );

        javax.swing.GroupLayout actionsPanelLayout = new javax.swing.GroupLayout(actionsPanel);
        actionsPanel.setLayout(actionsPanelLayout);
        actionsPanelLayout.setHorizontalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(actionsPanelLayout.createSequentialGroup()
                .addComponent(saveBorrowButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(saveNotesButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(processReturnButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(markLostButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(resolveObligationButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        actionsPanelLayout.setVerticalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
            .addComponent(saveBorrowButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(saveNotesButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(processReturnButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(markLostButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(resolveObligationButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        javax.swing.GroupLayout searchPanelLayout = new javax.swing.GroupLayout(searchPanel);
        searchPanel.setLayout(searchPanelLayout);
        searchPanelLayout.setHorizontalGroup(
            searchPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(searchPanelLayout.createSequentialGroup()
                .addComponent(searchLabel)
                .addGap(8, 8, 8)
                .addComponent(searchField, 60, 170, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(filterComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        searchPanelLayout.setVerticalGroup(
            searchPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
            .addComponent(searchLabel)
            .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(filterComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(actionsPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(searchPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(recordsScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(layout.createSequentialGroup()
                .addComponent(borrowingInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(8, 8, 8)
                .addComponent(returnInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createSequentialGroup()
            .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(7, 7, 7)
            .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                .addComponent(borrowingInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(returnInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGap(8, 8, 8)
            .addComponent(actionsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(7, 7, 7)
            .addComponent(searchPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(7, 7, 7)
            .addComponent(recordsScrollPane, 65, 165, Short.MAX_VALUE)
        );

    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel actionsPanel;
    private javax.swing.JTextField bookTitleField;
    private javax.swing.JLabel bookTitleLabel;
    private javax.swing.JTextField borrowDateField;
    private javax.swing.JLabel borrowDateLabel;
    private javax.swing.JTextField borrowIdField;
    private javax.swing.JLabel borrowIdLabel;
    private javax.swing.JPanel borrowingInformationPanel;
    private javax.swing.JTextField borrowingStatusField;
    private javax.swing.JLabel borrowingStatusLabel;
    private javax.swing.JTable borrowingTable;
    private javax.swing.JButton clearButton;
    private javax.swing.JComboBox<BookCopy> copyIdComboBox;
    private javax.swing.JLabel copyIdLabel;
    private javax.swing.JTextField dueDateField;
    private javax.swing.JLabel dueDateLabel;
    private javax.swing.JComboBox<RecordFilter> filterComboBox;
    private javax.swing.JPanel headerPanel;
    private javax.swing.JButton markLostButton;
    private javax.swing.JTextArea notesArea;
    private javax.swing.JLabel notesLabel;
    private javax.swing.JScrollPane notesScrollPane;
    private javax.swing.JTextField obligationStatusField;
    private javax.swing.JLabel obligationStatusLabel;
    private javax.swing.JButton processReturnButton;
    private javax.swing.JScrollPane recordsScrollPane;
    private javax.swing.JButton refreshButton;
    private javax.swing.JLabel reminderLabel;
    private javax.swing.JButton resolveObligationButton;
    private javax.swing.JComboBox<ReturnCondition> returnConditionComboBox;
    private javax.swing.JLabel returnConditionLabel;
    private javax.swing.JTextField returnDateField;
    private javax.swing.JLabel returnDateLabel;
    private javax.swing.JPanel returnInformationPanel;
    private javax.swing.JButton saveBorrowButton;
    private javax.swing.JButton saveNotesButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JLabel searchLabel;
    private javax.swing.JPanel searchPanel;
    private javax.swing.JComboBox<Student> studentIdComboBox;
    private javax.swing.JLabel studentIdLabel;
    private javax.swing.JTextField studentNameField;
    private javax.swing.JLabel studentNameLabel;
    private javax.swing.JLabel subtitleLabel;
    private javax.swing.JLabel titleLabel;
    // End of variables declaration//GEN-END:variables
}

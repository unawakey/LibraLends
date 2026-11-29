package com.libralends.ui.panels;

import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ReturnCondition;
import com.libralends.service.BorrowingService;
import com.libralends.ui.UiStyle;

import java.awt.Component;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.RowFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowingPanel extends javax.swing.JPanel {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TABLE_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

    private final BorrowingService service = new BorrowingService();
    private final DefaultTableModel recordsModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<Student> students = List.of();
    private List<BookCopy> availableCopies = List.of();
    private List<BorrowingRecord> records = List.of();
    private Set<Integer> overdueIds = Set.of();
    private BorrowersCardPanel card;
    private BorrowingRecord selectedRecord;
    private boolean busy;
    private boolean dataCurrent;

    public BorrowingPanel() {
        initComponents();
        UiStyle.buttonContrast(saveBorrowButton, completeBorrowingButton, clearButton, searchButton, refreshButton);
        UiStyle.readOnlyAppearance(notesArea);
        recordsModel = (DefaultTableModel) borrowingTable.getModel();
        rowSorter = new TableRowSorter<>(recordsModel);
        BorrowersCardPanel.configureTable(borrowingTable, recordsScrollPane, rowSorter,
                65, 91, 54, 100, 73, 69, 72, 94, 145);
        borrowingTable.setDefaultRenderer(LocalDateTime.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                LocalDateTime date = (LocalDateTime) value;
                setText(date == null ? "" : TABLE_DATE_FORMAT.format(date));
                setToolTipText(date == null ? null : DATE_FORMAT.format(date));
            }
        });
        borrowingTable.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                showSelectedRecord();
            }
        });

        studentIdComboBox.setRenderer(optionRenderer(Student::getStudentId, "Select student"));
        copyIdComboBox.setRenderer(optionRenderer(BookCopy::getCopyId, "Select available copy"));
        outcomeComboBox.setModel(new DefaultComboBoxModel<>(TransactionOutcome.values()));
        outcomeComboBox.setRenderer(optionRenderer(TransactionOutcome::toString, "Select outcome"));
        filterComboBox.setModel(new DefaultComboBoxModel<>(RecordFilter.values()));

        studentIdComboBox.addActionListener(event -> updateBorrowDetails());
        copyIdComboBox.addActionListener(event -> updateBorrowDetails());
        outcomeComboBox.addActionListener(event -> updateControls());
        saveBorrowButton.addActionListener(event -> saveBorrow());
        completeBorrowingButton.addActionListener(event -> completeBorrowing());
        clearButton.addActionListener(event -> {
            if (selectedRecord == null) {
                showRecord(null);
            } else {
                borrowingTable.clearSelection();
            }
        });
        searchButton.addActionListener(event -> applyFilters());
        searchField.addActionListener(event -> applyFilters());
        filterComboBox.addActionListener(event -> applyFilters());
        refreshButton.addActionListener(event -> card.refresh());
        showRecord(null);
    }

    private enum RecordFilter {
        ALL("All Records"), ACTIVE("Active"), OVERDUE("Overdue"), RETURNED("Returned"), LOST("Lost");

        private final String label;

        RecordFilter(String label) {
            this.label = label;
        }

        boolean matches(BorrowingRecord record, boolean overdue) {
            return switch (this) {
                case ALL -> true;
                case ACTIVE -> isActive(record);
                case OVERDUE -> overdue;
                case RETURNED -> record.getBorrowingStatus() == BorrowingStatus.RETURNED;
                case LOST -> record.getBorrowingStatus() == BorrowingStatus.LOST;
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private enum TransactionOutcome {
        GOOD("Returned in good condition", "Record a good-condition return",
                "The copy will be available if it is borrowable."),
        DAMAGED("Returned damaged", "Record a damaged return",
                "The copy will be unavailable and a damage obligation will be pending."),
        LOST("Reported lost", "Report the copy lost",
                "The copy will be unavailable and a loss obligation will be pending.");

        private final String label;
        private final String confirmation;
        private final String consequence;

        TransactionOutcome(String label, String confirmation, String consequence) {
            this.label = label;
            this.confirmation = confirmation;
            this.consequence = consequence;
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

    void setCard(BorrowersCardPanel card) {
        this.card = card;
        updateControls();
    }

    void setAvailability(boolean busy, boolean dataCurrent) {
        this.busy = busy;
        this.dataCurrent = dataCurrent;
        updateControls();
    }

    Integer selectedId() {
        return selectedRecord == null ? null : selectedRecord.getBorrowId();
    }

    void showRecords(List<Student> students, List<BookCopy> availableCopies,
                     List<BorrowingRecord> records, Set<Integer> overdueIds, Integer borrowId) {
        borrowingTable.clearSelection();
        recordsModel.setRowCount(0);
        this.students = students;
        this.availableCopies = availableCopies;
        this.records = records;
        this.overdueIds = overdueIds;
        int selectedModelRow = -1;
        for (BorrowingRecord record : records) {
            BookCopy copy = record.getBookCopy();
            TransactionOutcome outcome = TransactionOutcome.recorded(record);
            if (record.getBorrowId().equals(borrowId)) {
                selectedModelRow = recordsModel.getRowCount();
            }
            recordsModel.addRow(new Object[] {
                record.getBorrowId(), record.getStudent().getFullName(), copy.getCopyId(), copy.getBook().getTitle(),
                record.getBorrowDate(), record.getDueDate(), record.getReturnDate(),
                borrowingStatus(record), outcome == null ? "" : outcome.toString()
            });
        }
        BorrowersCardPanel.selectModelRow(borrowingTable, selectedModelRow);
        showRecord(recordAtSelection());
    }

    private BorrowingRecord recordAtSelection() {
        int row = borrowingTable.getSelectedRow();
        return row < 0 ? null : records.get(borrowingTable.convertRowIndexToModel(row));
    }

    private void showSelectedRecord() {
        BorrowingRecord record = recordAtSelection();
        if (record != selectedRecord) {
            showRecord(record);
        }
    }

    private void applyFilters() {
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        RecordFilter filter = (RecordFilter) filterComboBox.getSelectedItem();
        Predicate<BorrowingRecord> matches = record ->
                filter.matches(record, isOverdue(record)) && BorrowersCardPanel.matchesSearch(record, query);
        if (selectedRecord != null && !matches.test(selectedRecord)) {
            borrowingTable.clearSelection();
        }
        rowSorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                return matches.test(records.get(entry.getIdentifier()));
            }
        });
    }

    private void showRecord(BorrowingRecord record) {
        selectedRecord = record;
        notesArea.setText("");
        savedNotesArea.setText(record == null ? null : record.getLibrarianNotes());
        savedNotesArea.setCaretPosition(0);
        if (record == null) {
            showOptions(studentIdComboBox, students.toArray(Student[]::new));
            showOptions(copyIdComboBox, availableCopies.toArray(BookCopy[]::new));
            borrowIdField.setText("Auto-generated");
            borrowDateField.setText("Automatic");
            dueDateField.setText("Automatic");
            returnDateField.setText("—");
            outcomeComboBox.setSelectedItem(null);
            borrowingStatusField.setText("");
        } else {
            studentIdComboBox.setModel(new DefaultComboBoxModel<>(new Student[] {record.getStudent()}));
            copyIdComboBox.setModel(new DefaultComboBoxModel<>(new BookCopy[] {record.getBookCopy()}));
            borrowIdField.setText(record.getBorrowId().toString());
            borrowDateField.setText(DATE_FORMAT.format(record.getBorrowDate()));
            dueDateField.setText(DATE_FORMAT.format(record.getDueDate()));
            returnDateField.setText(record.getReturnDate() == null ? "—" : DATE_FORMAT.format(record.getReturnDate()));
            outcomeComboBox.setSelectedItem(TransactionOutcome.recorded(record));
            borrowingStatusField.setText(borrowingStatus(record));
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

    private void saveBorrow() {
        if (!saveBorrowButton.isEnabled()) {
            return;
        }
        Student student = (Student) studentIdComboBox.getSelectedItem();
        BookCopy copy = (BookCopy) copyIdComboBox.getSelectedItem();
        String notes = notesArea.getText();
        card.runTransaction(this, () -> service.borrowBook(student.getStudentId(), copy.getCopyId(), notes).getBorrowId(),
                "Borrowing saved.", "Could not save the borrowing.");
    }

    private void completeBorrowing() {
        if (!completeBorrowingButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        String copyId = selectedRecord.getBookCopy().getCopyId();
        TransactionOutcome outcome = (TransactionOutcome) outcomeComboBox.getSelectedItem();
        String notes = notesArea.getText();
        String message = outcome.confirmation + " for borrowing " + borrowId + " (copy " + copyId + ")?\n"
                + outcome.consequence;
        if (BorrowersCardPanel.confirm(this, "Complete Borrowing", message)) {
            card.runTransaction(this, () -> {
                switch (outcome) {
                    case GOOD -> service.returnBook(borrowId, ReturnCondition.GOOD, notes);
                    case DAMAGED -> service.returnBook(borrowId, ReturnCondition.DAMAGED, notes);
                    case LOST -> service.markAsLost(borrowId, notes);
                }
                return borrowId;
            }, outcome + ".", "Could not complete the borrowing.");
        }
    }

    private void updateControls() {
        boolean ready = !busy && dataCurrent;
        boolean selected = selectedRecord != null;
        boolean active = isActive(selectedRecord);
        boolean canBorrow = ready && !selected;
        var outcome = (TransactionOutcome) outcomeComboBox.getSelectedItem();
        studentIdComboBox.setEnabled(canBorrow && studentIdComboBox.getItemCount() > 0);
        copyIdComboBox.setEnabled(canBorrow && copyIdComboBox.getItemCount() > 0);
        copyIdComboBox.setToolTipText(!selected && dataCurrent && availableCopies.isEmpty()
                ? "No copies are currently available to borrow." : null);
        outcomeComboBox.setEnabled(ready && active);
        saveBorrowButton.setEnabled(canBorrow
                && studentIdComboBox.getSelectedItem() != null && copyIdComboBox.getSelectedItem() != null);
        completeBorrowingButton.setEnabled(ready && active && outcome != null);
        notesArea.setEditable(saveBorrowButton.isEnabled() || completeBorrowingButton.isEnabled());
        String outcomeMessage = outcome == null ? "Select an outcome to complete this borrowing." : outcome.consequence;
        outcomeMessageLabel.setText(active ? "<html>" + outcomeMessage + "</html>" : "");
        outcomeMessageLabel.setOpaque(active);
        clearButton.setEnabled(!busy);
        searchField.setEnabled(!busy);
        filterComboBox.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy && card != null);
        borrowingTable.setEnabled(!busy);
        borrowingTable.getTableHeader().setEnabled(!busy);
    }

    private boolean isOverdue(BorrowingRecord record) {
        return isActive(record) && overdueIds.contains(record.getBorrowId());
    }

    private String borrowingStatus(BorrowingRecord record) {
        return isOverdue(record) ? "Overdue" : BorrowersCardPanel.statusName(record.getBorrowingStatus());
    }

    private static boolean isActive(BorrowingRecord record) {
        return record != null && record.getBorrowingStatus() == BorrowingStatus.ACTIVE;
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

        borrowingInformationPanel = new javax.swing.JPanel();
        borrowingInformationLabel = new javax.swing.JLabel();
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
        completionInformationPanel = new javax.swing.JPanel();
        completionInformationLabel = new javax.swing.JLabel();
        returnDateLabel = new javax.swing.JLabel();
        returnDateField = new javax.swing.JTextField();
        outcomeLabel = new javax.swing.JLabel();
        outcomeComboBox = new javax.swing.JComboBox<>();
        borrowingStatusLabel = new javax.swing.JLabel();
        borrowingStatusField = new javax.swing.JTextField();
        savedNotesLabel = new javax.swing.JLabel();
        notesLabel = new javax.swing.JLabel();
        notesScrollPane = new javax.swing.JScrollPane();
        notesArea = new javax.swing.JTextArea();
        outcomeMessageLabel = new javax.swing.JLabel();
        savedNotesScrollPane = new javax.swing.JScrollPane();
        savedNotesArea = new javax.swing.JTextArea();
        actionsPanel = new javax.swing.JPanel();
        saveBorrowButton = new javax.swing.JButton();
        completeBorrowingButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        searchPanel = new javax.swing.JPanel();
        searchLabel = new javax.swing.JLabel();
        searchField = new javax.swing.JTextField();
        filterComboBox = new javax.swing.JComboBox<>();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        recordsScrollPane = new javax.swing.JScrollPane();
        borrowingTable = new javax.swing.JTable();

        completionInformationLabel.setText("Completion Information");
        completionInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        completionInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        borrowingInformationLabel.setText("Borrowing Information");
        borrowingInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        borrowingInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));

        borrowingInformationPanel.setBackground(new java.awt.Color(245, 241, 232));
        borrowingInformationPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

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

        completionInformationPanel.setBackground(new java.awt.Color(245, 241, 232));
        completionInformationPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        returnDateLabel.setFont(new java.awt.Font("Serif", 0, 15));
        returnDateLabel.setForeground(new java.awt.Color(20, 35, 55));
        returnDateLabel.setText("Date Returned");
        returnDateLabel.setLabelFor(returnDateField);

        returnDateField.setEditable(false);
        returnDateField.setFont(new java.awt.Font("Serif", 0, 14));
        returnDateField.setBackground(new java.awt.Color(231, 229, 223));
        returnDateField.setForeground(new java.awt.Color(20, 35, 55));
        returnDateField.setText("—");

        outcomeLabel.setFont(new java.awt.Font("Serif", 0, 15));
        outcomeLabel.setForeground(new java.awt.Color(20, 35, 55));
        outcomeLabel.setText("Transaction Outcome");
        outcomeLabel.setLabelFor(outcomeComboBox);

        outcomeComboBox.setFont(new java.awt.Font("Serif", 0, 14));

        borrowingStatusLabel.setFont(new java.awt.Font("Serif", 0, 15));
        borrowingStatusLabel.setForeground(new java.awt.Color(20, 35, 55));
        borrowingStatusLabel.setText("Borrowing Status");
        borrowingStatusLabel.setLabelFor(borrowingStatusField);

        borrowingStatusField.setEditable(false);
        borrowingStatusField.setFont(new java.awt.Font("Serif", 0, 14));
        borrowingStatusField.setBackground(new java.awt.Color(231, 229, 223));
        borrowingStatusField.setForeground(new java.awt.Color(20, 35, 55));

        savedNotesLabel.setFont(new java.awt.Font("Serif", 0, 15));
        savedNotesLabel.setForeground(new java.awt.Color(20, 35, 55));
        savedNotesLabel.setText("Saved Notes");
        savedNotesLabel.setLabelFor(savedNotesArea);

        notesLabel.setFont(new java.awt.Font("Serif", 0, 15));
        notesLabel.setForeground(new java.awt.Color(20, 35, 55));
        notesLabel.setText("Librarian Notes");
        notesLabel.setLabelFor(notesArea);

        notesArea.setFont(new java.awt.Font("Serif", 0, 14));
        notesArea.setColumns(12);
        notesArea.setRows(2);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setToolTipText("Add notes to the borrowing or completion");

        outcomeMessageLabel.setText("");
        outcomeMessageLabel.setOpaque(true);
        outcomeMessageLabel.setBackground(new java.awt.Color(225, 240, 235));
        outcomeMessageLabel.setForeground(new java.awt.Color(20, 35, 55));
        outcomeMessageLabel.setFont(new java.awt.Font("Serif", 0, 14));
        outcomeMessageLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 7, 3, 7));

        savedNotesArea.setFont(new java.awt.Font("Serif", 0, 14));
        savedNotesArea.setColumns(12);
        savedNotesArea.setRows(2);
        savedNotesArea.setLineWrap(true);
        savedNotesArea.setWrapStyleWord(true);
        savedNotesArea.setEditable(false);
        savedNotesArea.setBackground(new java.awt.Color(231, 229, 223));

        actionsPanel.setOpaque(false);

        saveBorrowButton.setFont(new java.awt.Font("Serif", 1, 13));
        saveBorrowButton.setForeground(new java.awt.Color(255, 255, 255));
        saveBorrowButton.setBackground(new java.awt.Color(26, 112, 107));
        saveBorrowButton.setText("Save Borrow");

        completeBorrowingButton.setFont(new java.awt.Font("Serif", 1, 13));
        completeBorrowingButton.setForeground(new java.awt.Color(255, 255, 255));
        completeBorrowingButton.setBackground(new java.awt.Color(14, 52, 83));
        completeBorrowingButton.setText("Complete Borrowing");

        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setText("Clear");


        searchLabel.setFont(new java.awt.Font("Serif", 0, 15));
        searchLabel.setForeground(new java.awt.Color(20, 35, 55));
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
        borrowingTable.setModel(new javax.swing.table.DefaultTableModel(new Object[][] {}, new String[] {"Borrow ID", "Student Name", "Copy ID", "Book Title", "Borrow Date", "Due Date", "Return Date", "Borrowing Status", "Transaction Outcome"}) {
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

        recordsScrollPane.setViewportView(borrowingTable);

        searchPanel.setOpaque(false);

        javax.swing.GroupLayout searchPanelLayout = new javax.swing.GroupLayout(searchPanel);
        searchPanel.setLayout(searchPanelLayout);
        searchPanelLayout.setHorizontalGroup(
            searchPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(searchPanelLayout.createSequentialGroup()
                .addComponent(searchLabel)
                .addGap(8, 8, 8)
                .addComponent(searchField, 60, 170, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(filterComboBox)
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
            .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        javax.swing.GroupLayout actionsPanelLayout = new javax.swing.GroupLayout(actionsPanel);
        actionsPanel.setLayout(actionsPanelLayout);
        actionsPanelLayout.setHorizontalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(actionsPanelLayout.createSequentialGroup()
                .addComponent(saveBorrowButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(completeBorrowingButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        actionsPanelLayout.setVerticalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
            .addComponent(saveBorrowButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(completeBorrowingButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        savedNotesScrollPane.setViewportView(savedNotesArea);

        notesScrollPane.setViewportView(notesArea);

        javax.swing.GroupLayout completionInformationPanelLayout = new javax.swing.GroupLayout(completionInformationPanel);
        completionInformationPanel.setLayout(completionInformationPanelLayout);
        completionInformationPanelLayout.setHorizontalGroup(
            completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(completionInformationPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(completionInformationLabel)
                    .addGroup(completionInformationPanelLayout.createSequentialGroup()
                        .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(returnDateLabel)
                            .addComponent(outcomeLabel)
                            .addComponent(borrowingStatusLabel)
                            .addComponent(savedNotesLabel)
                            .addComponent(notesLabel))
                        .addGap(10, 10, 10)
                        .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(returnDateField, 105, 160, Short.MAX_VALUE)
                            .addComponent(outcomeComboBox, 105, 190, Short.MAX_VALUE)
                            .addComponent(borrowingStatusField, 105, 160, Short.MAX_VALUE)
                            .addComponent(savedNotesScrollPane, 105, 160, Short.MAX_VALUE)
                            .addComponent(notesScrollPane, 105, 160, Short.MAX_VALUE)))
                    .addComponent(outcomeMessageLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(8, 8, 8))
        );
        completionInformationPanelLayout.setVerticalGroup(
            completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(completionInformationPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(completionInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(returnDateLabel)
                    .addComponent(returnDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(outcomeLabel)
                    .addComponent(outcomeComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(borrowingStatusLabel)
                    .addComponent(borrowingStatusField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(savedNotesLabel)
                    .addComponent(savedNotesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(completionInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(notesLabel)
                    .addComponent(notesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addComponent(outcomeMessageLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 38, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8))
        );

        javax.swing.GroupLayout borrowingInformationPanelLayout = new javax.swing.GroupLayout(borrowingInformationPanel);
        borrowingInformationPanel.setLayout(borrowingInformationPanelLayout);
        borrowingInformationPanelLayout.setHorizontalGroup(
            borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(borrowingInformationPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(borrowingInformationLabel)
                    .addGroup(borrowingInformationPanelLayout.createSequentialGroup()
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
                            .addComponent(borrowIdField, 105, 160, Short.MAX_VALUE)
                            .addComponent(studentIdComboBox, 105, 160, Short.MAX_VALUE)
                            .addComponent(studentNameField, 105, 160, Short.MAX_VALUE)
                            .addComponent(copyIdComboBox, 105, 160, Short.MAX_VALUE)
                            .addComponent(bookTitleField, 105, 160, Short.MAX_VALUE)
                            .addComponent(borrowDateField, 105, 160, Short.MAX_VALUE)
                            .addComponent(dueDateField, 105, 160, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        borrowingInformationPanelLayout.setVerticalGroup(
            borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(borrowingInformationPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(borrowingInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(borrowIdLabel)
                    .addComponent(borrowIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentIdLabel)
                    .addComponent(studentIdComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentNameLabel)
                    .addComponent(studentNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(copyIdLabel)
                    .addComponent(copyIdComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookTitleLabel)
                    .addComponent(bookTitleField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(borrowDateLabel)
                    .addComponent(borrowDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(borrowingInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(dueDateLabel)
                    .addComponent(dueDateField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(borrowingInformationPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(8, 8, 8)
                .addComponent(completionInformationPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addComponent(actionsPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(searchPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(recordsScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addComponent(borrowingInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(completionInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(8, 8, 8)
                .addComponent(actionsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(searchPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(recordsScrollPane, 65, 165, Short.MAX_VALUE))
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
    private javax.swing.JButton completeBorrowingButton;
    private javax.swing.JPanel completionInformationPanel;
    private javax.swing.JComboBox<BookCopy> copyIdComboBox;
    private javax.swing.JLabel copyIdLabel;
    private javax.swing.JTextField dueDateField;
    private javax.swing.JLabel dueDateLabel;
    private javax.swing.JComboBox<RecordFilter> filterComboBox;
    private javax.swing.JTextArea notesArea;
    private javax.swing.JLabel notesLabel;
    private javax.swing.JScrollPane notesScrollPane;
    private javax.swing.JComboBox<TransactionOutcome> outcomeComboBox;
    private javax.swing.JLabel outcomeLabel;
    private javax.swing.JLabel outcomeMessageLabel;
    private javax.swing.JScrollPane recordsScrollPane;
    private javax.swing.JButton refreshButton;
    private javax.swing.JTextField returnDateField;
    private javax.swing.JLabel returnDateLabel;
    private javax.swing.JButton saveBorrowButton;
    private javax.swing.JTextArea savedNotesArea;
    private javax.swing.JLabel savedNotesLabel;
    private javax.swing.JScrollPane savedNotesScrollPane;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JLabel searchLabel;
    private javax.swing.JPanel searchPanel;
    private javax.swing.JComboBox<Student> studentIdComboBox;
    private javax.swing.JLabel studentIdLabel;
    private javax.swing.JTextField studentNameField;
    private javax.swing.JLabel studentNameLabel;
    private javax.swing.JLabel borrowingInformationLabel;
    private javax.swing.JLabel completionInformationLabel;
    // End of variables declaration//GEN-END:variables
}

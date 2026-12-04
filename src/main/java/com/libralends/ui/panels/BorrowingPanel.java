package com.libralends.ui.panels;

import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.service.BorrowingService;
import com.libralends.ui.panels.BorrowersCardPanel.TransactionOutcome;

import java.awt.Color;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.RowFilter;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowingPanel extends javax.swing.JPanel {

    private final BorrowingService service = new BorrowingService();
    private final DefaultTableModel recordsModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<Student> students = List.of();
    private List<Book> books = List.of();
    private List<BookCopy> copies = List.of();
    private List<BookCopy> availableCopies = List.of();
    private List<BorrowingRecord> records = List.of();
    private Set<Integer> overdueIds = Set.of();
    private BookCopy searchedCopy;
    private BorrowersCardPanel card;
    private boolean busy;
    private boolean dataCurrent;
    private boolean studentEligible;

    public BorrowingPanel() {
        initComponents();
        Color editableBackground = notesArea.getBackground();
        notesArea.addPropertyChangeListener("editable", event ->
                notesArea.setBackground(notesArea.isEditable() ? editableBackground : new Color(231, 229, 223)));
        studentSearchLabel.setLabelFor(studentSearchField);
        bookSearchLabel.setLabelFor(bookSearchField);
        notesLabel.setLabelFor(notesArea);
        JButton[] actionButtons = {saveBorrowButton, clearButton, historySearchButton, refreshButton, viewNotesButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        recordsModel = (DefaultTableModel) borrowingTable.getModel();
        rowSorter = new TableRowSorter<>(recordsModel);
        BorrowersCardPanel.configureTable(borrowingTable, recordsScrollPane, rowSorter,
                67, 81, 108, 66, 126, 77, 77, 77, 104, 151);
        BorrowersCardPanel.showDateColumns(borrowingTable);
        borrowingTable.getSelectionModel().addListSelectionListener(event -> updateControls());

        DefaultListCellRenderer studentRenderer = new DefaultListCellRenderer();
        studentComboBox.setRenderer((list, value, index, selected, focused) ->
                studentRenderer.getListCellRendererComponent(list,
                        value == null ? "Select a student" : value.toString(), index, selected, focused));
        DefaultListCellRenderer bookRenderer = new DefaultListCellRenderer();
        bookRenderer.putClientProperty("html.disable", true);
        bookComboBox.setRenderer((list, value, index, selected, focused) ->
                bookRenderer.getListCellRendererComponent(list,
                        value == null ? "Select a book" : bookChoice(value),
                        index, selected, focused));
        DefaultListCellRenderer copyRenderer = new DefaultListCellRenderer();
        copyComboBox.setRenderer((list, value, index, selected, focused) ->
                copyRenderer.getListCellRendererComponent(list,
                        value == null ? "Select a physical copy" : value.getCopyId(), index, selected, focused));

        DocumentListener searchListener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                search(event);
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                search(event);
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                search(event);
            }

            private void search(DocumentEvent event) {
                if (event.getDocument() == studentSearchField.getDocument()) {
                    showStudents(null);
                } else {
                    showBooks(null, null);
                }
            }
        };
        studentSearchField.getDocument().addDocumentListener(searchListener);
        bookSearchField.getDocument().addDocumentListener(searchListener);
        filterComboBox.setModel(new DefaultComboBoxModel<>(RecordFilter.values()));
        showStudentDetails();
        showCopies(null, false);
        showExpectedDueDate();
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
                case ACTIVE -> BorrowersCardPanel.isActive(record);
                case OVERDUE -> overdue && BorrowersCardPanel.isActive(record);
                case RETURNED -> record.getBorrowingStatus() == BorrowingStatus.RETURNED;
                case LOST -> record.getBorrowingStatus() == BorrowingStatus.LOST;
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

    void showRecords(List<Student> students, List<Book> books, List<BookCopy> copies,
                     List<BookCopy> availableCopies, List<BorrowingRecord> records, Set<Integer> overdueIds) {
        BorrowingRecord historySelection = historyRecordAtSelection();
        Student previousStudent = (Student) studentComboBox.getSelectedItem();
        Book previousBook = (Book) bookComboBox.getSelectedItem();
        BookCopy previousCopy = (BookCopy) copyComboBox.getSelectedItem();
        borrowingTable.clearSelection();
        recordsModel.setRowCount(0);
        this.students = students;
        this.books = books;
        this.copies = copies;
        this.availableCopies = availableCopies;
        this.records = records;
        this.overdueIds = overdueIds;
        showStudents(previousStudent);
        showBooks(previousBook, previousCopy);
        showExpectedDueDate();

        int selectedModelRow = -1;
        for (BorrowingRecord record : records) {
            if (historySelection != null && historySelection.getBorrowId().equals(record.getBorrowId())) {
                selectedModelRow = recordsModel.getRowCount();
            }
            Student student = record.getStudent();
            BookCopy copy = record.getBookCopy();
            TransactionOutcome outcome = TransactionOutcome.recorded(record);
            recordsModel.addRow(new Object[] {
                record.getBorrowId(), student.getStudentId(), student.getFullName(), copy.getCopyId(),
                copy.getBook().getTitle(), record.getBorrowDate(), record.getDueDate(), record.getReturnDate(),
                BorrowersCardPanel.borrowingStatus(record, overdueIds), outcome == null ? "" : outcome.toString()
            });
        }
        BorrowersCardPanel.selectModelRow(borrowingTable, selectedModelRow);
        updateControls();
    }

    private void showStudents(Student previousStudent) {
        String query = studentSearchField.getText().strip().toLowerCase(Locale.ROOT);
        DefaultComboBoxModel<Student> matches = new DefaultComboBoxModel<>();
        Student selection = null;
        for (Student student : students) {
            if (student.getStudentId().toLowerCase(Locale.ROOT).contains(query)
                    || student.getFullName().toLowerCase(Locale.ROOT).contains(query)) {
                matches.addElement(student);
                if (student.equals(previousStudent)) {
                    selection = student;
                }
            }
        }
        matches.setSelectedItem(selection);
        studentComboBox.setModel(matches);
        showStudentDetails();
    }

    private void showStudentDetails() {
        Student student = (Student) studentComboBox.getSelectedItem();
        studentEligible = false;
        if (student == null) {
            studentLabel.setText(studentComboBox.getItemCount() == 0 && !studentSearchField.getText().isBlank()
                    ? "No matching students" : "Select a student to see their details.");
            courseLabel.setText("Course —");
            loanCountsLabel.setText("Active borrowings —    Overdue —");
            eligibilityLabel.setText("Eligibility —");
        } else {
            int active = 0;
            int overdue = 0;
            for (BorrowingRecord record : records) {
                if (BorrowersCardPanel.isActive(record)
                        && record.getStudent().getStudentId().equals(student.getStudentId())) {
                    active++;
                    if (overdueIds.contains(record.getBorrowId())) {
                        overdue++;
                    }
                }
            }
            studentLabel.setText(student.getFullName() + "  (" + student.getStudentId() + ")");
            String course = student.getCourse();
            courseLabel.setText("Course  " + (course == null || course.isBlank() ? "—" : course));
            loanCountsLabel.setText("Active borrowings " + active + " / " + BorrowingService.MAX_ACTIVE_LOANS
                    + "    Overdue " + overdue);
            boolean atLimit = active >= BorrowingService.MAX_ACTIVE_LOANS;
            studentEligible = !atLimit && overdue == 0;
            if (studentEligible) {
                eligibilityLabel.setText("Eligible to borrow");
            } else if (atLimit && overdue > 0) {
                eligibilityLabel.setText("Ineligible · Loan limit reached and overdue loans");
            } else if (atLimit) {
                eligibilityLabel.setText("Ineligible · Active loan limit reached");
            } else {
                eligibilityLabel.setText("Ineligible · Overdue loans");
            }
        }
        studentLabel.setToolTipText(studentLabel.getText());
        courseLabel.setToolTipText(courseLabel.getText());
        eligibilityLabel.setToolTipText(eligibilityLabel.getText());
        updateControls();
    }

    private static String bookChoice(Book book) {
        String isbn = book.getIsbn();
        return isbn == null || isbn.isBlank() ? book.toString() : book.getTitle() + " (" + isbn + ")";
    }

    private void showBooks(Book previousBook, BookCopy previousCopy) {
        String query = bookSearchField.getText().strip().toLowerCase(Locale.ROOT);
        Set<Integer> booksWithMatchingCopies = new HashSet<>();
        searchedCopy = null;
        if (!query.isEmpty()) {
            for (BookCopy copy : copies) {
                String copyId = copy.getCopyId().toLowerCase(Locale.ROOT);
                if (copyId.contains(query)) {
                    booksWithMatchingCopies.add(copy.getBook().getBookId());
                    if (copyId.equals(query)) {
                        searchedCopy = copy;
                    }
                }
            }
        }

        Book wantedBook = previousBook;
        if (wantedBook == null && searchedCopy != null) {
            wantedBook = searchedCopy.getBook();
        }
        DefaultComboBoxModel<Book> matches = new DefaultComboBoxModel<>();
        Book selection = null;
        for (Book book : books) {
            if (book.getTitle().toLowerCase(Locale.ROOT).contains(query)
                    || (book.getIsbn() != null && book.getIsbn().toLowerCase(Locale.ROOT).contains(query))
                    || booksWithMatchingCopies.contains(book.getBookId())) {
                matches.addElement(book);
                if (book.equals(wantedBook)) {
                    selection = book;
                }
            }
        }
        matches.setSelectedItem(selection);
        bookComboBox.setModel(matches);
        showCopies(previousCopy, false);
    }

    private void showCopies(BookCopy previousCopy, boolean selectSingleCopy) {
        Book book = (Book) bookComboBox.getSelectedItem();
        DefaultComboBoxModel<BookCopy> matches = new DefaultComboBoxModel<>();
        BookCopy selection = null;
        BookCopy wantedCopy = previousCopy;
        if (wantedCopy == null && searchedCopy != null && searchedCopy.getBook().equals(book)) {
            wantedCopy = searchedCopy;
        }
        if (book != null) {
            for (BookCopy copy : availableCopies) {
                if (book.equals(copy.getBook())) {
                    matches.addElement(copy);
                    if (copy.equals(wantedCopy)) {
                        selection = copy;
                    }
                }
            }
        }
        // A direct Copy ID search or refresh must never substitute a different physical copy.
        if (selectSingleCopy && wantedCopy == null && matches.getSize() == 1) {
            selection = matches.getElementAt(0);
        }
        matches.setSelectedItem(selection);
        copyComboBox.setModel(matches);
        if (book == null) {
            availabilityLabel.setText(bookComboBox.getItemCount() == 0 && !bookSearchField.getText().isBlank()
                    ? "No matching books or copies" : "Available copies —");
        } else {
            String message = "Available copies  " + matches.getSize();
            if (wantedCopy != null && selection == null) {
                message += " · " + wantedCopy.getCopyId() + " unavailable";
            }
            availabilityLabel.setText(message);
        }
        availabilityLabel.setToolTipText(availabilityLabel.getText());
        updateControls();
    }

    private void showExpectedDueDate() {
        int days = BorrowingService.LOAN_DAYS;
        periodLabel.setText(days + " calendar days · Expected due " + LocalDate.now().plusDays(days));
    }

    private void saveBorrow() {
        if (!saveBorrowButton.isEnabled()) {
            return;
        }
        Student student = (Student) studentComboBox.getSelectedItem();
        BookCopy copy = (BookCopy) copyComboBox.getSelectedItem();
        String notes = notesArea.getText();
        card.runTransaction(() -> {
            BorrowingRecord saved = service.borrowBook(student.getStudentId(), copy.getCopyId(), notes);
            return "Borrowing saved.\nBorrow ID " + saved.getBorrowId()
                    + "\nDue " + BorrowersCardPanel.DATE_FORMAT.format(saved.getDueDate());
        }, this::clearBorrowForm, "Could not save the borrowing.");
    }

    private void clearBorrowForm() {
        studentSearchField.setText("");
        bookSearchField.setText("");
        studentComboBox.setSelectedItem(null);
        bookComboBox.setSelectedItem(null);
        notesArea.setText("");
        showExpectedDueDate();
    }

    private BorrowingRecord historyRecordAtSelection() {
        int row = borrowingTable.getSelectedRow();
        return row < 0 ? null : records.get(borrowingTable.convertRowIndexToModel(row));
    }

    private void applyHistoryFilters() {
        String query = historySearchField.getText().strip().toLowerCase(Locale.ROOT);
        RecordFilter filter = (RecordFilter) filterComboBox.getSelectedItem();
        rowSorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                BorrowingRecord record = records.get(entry.getIdentifier());
                return filter.matches(record, overdueIds.contains(record.getBorrowId()))
                        && BorrowersCardPanel.matchesSearch(record, query);
            }
        });
        updateControls();
    }

    private void viewHistoryNotes() {
        BorrowingRecord record = historyRecordAtSelection();
        if (record == null) {
            return;
        }
        String notes = record.getLibrarianNotes();
        JTextArea text = new JTextArea(
                notes == null || notes.isBlank() ? "No notes recorded." : notes, 7, 40);
        text.setFont(notesArea.getFont());
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setEditable(false);
        text.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(text),
                "Notes for borrowing " + record.getBorrowId(), JOptionPane.INFORMATION_MESSAGE);
    }

    private void updateControls() {
        boolean ready = !busy && dataCurrent;
        studentSearchField.setEnabled(ready);
        studentComboBox.setEnabled(ready && studentComboBox.getItemCount() > 0);
        bookSearchField.setEnabled(ready);
        bookComboBox.setEnabled(ready && bookComboBox.getItemCount() > 0);
        copyComboBox.setEnabled(ready && copyComboBox.getItemCount() > 0);
        saveBorrowButton.setEnabled(ready && studentEligible && copyComboBox.getSelectedItem() != null);
        notesArea.setEditable(ready);
        clearButton.setEnabled(!busy);
        historySearchField.setEnabled(!busy);
        filterComboBox.setEnabled(!busy);
        historySearchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy && card != null);
        borrowingTable.setEnabled(!busy);
        borrowingTable.getTableHeader().setEnabled(!busy);
        viewNotesButton.setEnabled(!busy && borrowingTable.getSelectedRow() >= 0);
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        studentPanel = new javax.swing.JPanel();
        studentHeading = new javax.swing.JLabel();
        studentSearchLabel = new javax.swing.JLabel();
        studentSearchField = new javax.swing.JTextField();
        studentComboBox = new javax.swing.JComboBox<>();
        studentLabel = new javax.swing.JLabel();
        courseLabel = new javax.swing.JLabel();
        loanCountsLabel = new javax.swing.JLabel();
        eligibilityLabel = new javax.swing.JLabel();
        bookPanel = new javax.swing.JPanel();
        bookHeading = new javax.swing.JLabel();
        bookSearchLabel = new javax.swing.JLabel();
        bookSearchField = new javax.swing.JTextField();
        bookComboBox = new javax.swing.JComboBox<>();
        copyComboBox = new javax.swing.JComboBox<>();
        availabilityLabel = new javax.swing.JLabel();
        periodLabel = new javax.swing.JLabel();
        borrowActions = new javax.swing.JPanel();
        notesLabel = new javax.swing.JLabel();
        notesScrollPane = new javax.swing.JScrollPane();
        notesArea = new javax.swing.JTextArea();
        saveBorrowButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        historyToolbar = new javax.swing.JPanel();
        historyLabel = new javax.swing.JLabel();
        historySearchField = new javax.swing.JTextField();
        filterComboBox = new javax.swing.JComboBox<>();
        historySearchButton = new javax.swing.JButton();
        viewNotesButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        recordsScrollPane = new javax.swing.JScrollPane();
        borrowingTable = new javax.swing.JTable();

        this.setBackground(new java.awt.Color(244, 239, 226));
        this.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));

        studentPanel.setBackground(new java.awt.Color(245, 241, 232));
        studentPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));
        studentPanel.setPreferredSize(new java.awt.Dimension(340, 195));

        studentHeading.setText("Student Information");
        studentHeading.setFont(new java.awt.Font("Serif", 1, 16));
        studentHeading.setForeground(new java.awt.Color(14, 52, 83));

        studentSearchLabel.setText("Search by name or Student ID");
        studentSearchLabel.setFont(new java.awt.Font("Serif", 0, 13));
        studentSearchLabel.setForeground(new java.awt.Color(14, 52, 83));

        studentSearchField.setColumns(14);
        studentSearchField.setFont(new java.awt.Font("Serif", 0, 13));
        studentSearchField.setToolTipText("Student name or Student ID");

        studentComboBox.setFont(new java.awt.Font("Serif", 0, 13));
        studentComboBox.setToolTipText("Matching students");
        studentComboBox.addActionListener(this::studentComboBoxActionPerformed);

        studentLabel.setText("Select a student to see their details.");
        studentLabel.setFont(new java.awt.Font("Serif", 0, 13));
        studentLabel.setForeground(new java.awt.Color(14, 52, 83));

        courseLabel.setText("Course —");
        courseLabel.setFont(new java.awt.Font("Serif", 0, 13));
        courseLabel.setForeground(new java.awt.Color(14, 52, 83));

        loanCountsLabel.setText("Active borrowings —    Overdue —");
        loanCountsLabel.setFont(new java.awt.Font("Serif", 0, 13));
        loanCountsLabel.setForeground(new java.awt.Color(14, 52, 83));

        eligibilityLabel.setText("Eligibility —");
        eligibilityLabel.setFont(new java.awt.Font("Serif", 1, 13));
        eligibilityLabel.setForeground(new java.awt.Color(14, 52, 83));

        bookPanel.setBackground(new java.awt.Color(245, 241, 232));
        bookPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));
        bookPanel.setPreferredSize(new java.awt.Dimension(340, 195));

        bookHeading.setText("Book Information");
        bookHeading.setFont(new java.awt.Font("Serif", 1, 16));
        bookHeading.setForeground(new java.awt.Color(14, 52, 83));

        bookSearchLabel.setText("Search by title, ISBN, or Copy ID");
        bookSearchLabel.setFont(new java.awt.Font("Serif", 0, 13));
        bookSearchLabel.setForeground(new java.awt.Color(14, 52, 83));

        bookSearchField.setColumns(14);
        bookSearchField.setFont(new java.awt.Font("Serif", 0, 13));
        bookSearchField.setToolTipText("Book title, ISBN, or Copy ID");

        bookComboBox.setFont(new java.awt.Font("Serif", 0, 13));
        bookComboBox.setToolTipText("Matching books");
        bookComboBox.addActionListener(this::bookComboBoxActionPerformed);

        copyComboBox.setFont(new java.awt.Font("Serif", 0, 13));
        copyComboBox.setToolTipText("Available physical copies");
        copyComboBox.addActionListener(this::copyComboBoxActionPerformed);

        availabilityLabel.setText("Available copies —");
        availabilityLabel.setFont(new java.awt.Font("Serif", 1, 13));
        availabilityLabel.setForeground(new java.awt.Color(14, 52, 83));

        periodLabel.setText("7 calendar days");
        periodLabel.setFont(new java.awt.Font("Serif", 0, 13));
        periodLabel.setForeground(new java.awt.Color(14, 52, 83));

        borrowActions.setBackground(new java.awt.Color(244, 239, 226));

        notesLabel.setText("Notes (optional)");
        notesLabel.setFont(new java.awt.Font("Serif", 0, 13));
        notesLabel.setForeground(new java.awt.Color(14, 52, 83));

        notesScrollPane.setViewportView(notesArea);
        notesArea.setRows(2);
        notesArea.setColumns(18);
        notesArea.setFont(new java.awt.Font("Serif", 0, 13));
        notesArea.setEditable(true);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setToolTipText("Optional borrowing notes");

        saveBorrowButton.setText("Save Borrow");
        saveBorrowButton.setFont(new java.awt.Font("Serif", 1, 13));
        saveBorrowButton.setForeground(new java.awt.Color(255, 255, 255));
        saveBorrowButton.setBackground(new java.awt.Color(26, 112, 107));
        saveBorrowButton.addActionListener(this::saveBorrowButtonActionPerformed);

        clearButton.setText("Clear");
        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.addActionListener(this::clearButtonActionPerformed);

        historyToolbar.setBackground(new java.awt.Color(244, 239, 226));

        historyLabel.setText("Borrowing History");
        historyLabel.setFont(new java.awt.Font("Serif", 1, 16));
        historyLabel.setForeground(new java.awt.Color(14, 52, 83));

        historySearchField.setColumns(12);
        historySearchField.setFont(new java.awt.Font("Serif", 0, 13));
        historySearchField.setToolTipText("Borrow ID, student, book title, or Copy ID");
        historySearchField.addActionListener(this::historySearchFieldActionPerformed);

        filterComboBox.setFont(new java.awt.Font("Serif", 0, 13));
        filterComboBox.setToolTipText("Filter borrowing history by status");
        filterComboBox.addActionListener(this::filterComboBoxActionPerformed);

        historySearchButton.setText("Search");
        historySearchButton.setFont(new java.awt.Font("Serif", 1, 13));
        historySearchButton.setForeground(new java.awt.Color(255, 255, 255));
        historySearchButton.setBackground(new java.awt.Color(26, 112, 107));
        historySearchButton.addActionListener(this::historySearchButtonActionPerformed);

        viewNotesButton.setText("View Notes");
        viewNotesButton.setFont(new java.awt.Font("Serif", 1, 13));
        viewNotesButton.setForeground(new java.awt.Color(255, 255, 255));
        viewNotesButton.setBackground(new java.awt.Color(26, 112, 107));
        viewNotesButton.addActionListener(this::viewNotesButtonActionPerformed);

        refreshButton.setText("Refresh");
        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.addActionListener(this::refreshButtonActionPerformed);

        borrowingTable.setBackground(java.awt.Color.WHITE);
        borrowingTable.setForeground(new java.awt.Color(20, 35, 55));
        borrowingTable.setGridColor(new java.awt.Color(231, 229, 223));
        borrowingTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        borrowingTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        borrowingTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        borrowingTable.setShowHorizontalLines(true);
        borrowingTable.setShowVerticalLines(false);
        recordsScrollPane.setViewportView(borrowingTable);
        recordsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        borrowingTable.setFont(new java.awt.Font("Serif", 0, 12));
        borrowingTable.setFillsViewportHeight(true);
        borrowingTable.setAutoResizeMode(0);
        borrowingTable.setRowHeight(25);
        borrowingTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object[0][], new String[] { "Borrow ID", "Student ID", "Student Name", "Copy ID", "Book Title", "Borrow Date", "Due Date", "Return Date", "Borrowing Status", "Transaction Outcome" }
        ) {
            private final Class<?>[] types = { java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.time.LocalDateTime.class, java.time.LocalDateTime.class, java.time.LocalDateTime.class, java.lang.String.class, java.lang.String.class };

            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return types[columnIndex];
            }

            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return false;
            }
        });

        javax.swing.GroupLayout historyToolbarLayout = new javax.swing.GroupLayout(historyToolbar);
        historyToolbar.setLayout(historyToolbarLayout);
        historyToolbarLayout.setHorizontalGroup(
            historyToolbarLayout.createSequentialGroup()
                .addComponent(historyLabel)
                .addGap(6, 6, 6)
                .addComponent(historySearchField, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(filterComboBox)
                .addGap(6, 6, 6)
                .addComponent(historySearchButton)
                .addGap(6, 6, 6)
                .addComponent(viewNotesButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton));
        historyToolbarLayout.setVerticalGroup(
            historyToolbarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(historyLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(historySearchField, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(filterComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(historySearchButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(viewNotesButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE));

        javax.swing.GroupLayout borrowActionsLayout = new javax.swing.GroupLayout(borrowActions);
        borrowActions.setLayout(borrowActionsLayout);
        borrowActionsLayout.setHorizontalGroup(
            borrowActionsLayout.createSequentialGroup()
                .addComponent(notesLabel)
                .addGap(8, 8, 8)
                .addComponent(notesScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(8, 8, 8)
                .addComponent(saveBorrowButton)
                .addGap(6, 6, 6)
                .addComponent(clearButton));
        borrowActionsLayout.setVerticalGroup(
            borrowActionsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addComponent(notesLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(notesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 42, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(saveBorrowButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE));

        javax.swing.GroupLayout bookPanelLayout = new javax.swing.GroupLayout(bookPanel);
        bookPanel.setLayout(bookPanelLayout);
        bookPanelLayout.setHorizontalGroup(
            bookPanelLayout.createSequentialGroup()
                .addGap(9, 9, 9)
                .addGroup(bookPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(bookHeading, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(bookSearchLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(bookSearchField, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(bookComboBox, 0, 210, Short.MAX_VALUE)
                    .addComponent(copyComboBox, 0, 210, Short.MAX_VALUE)
                    .addComponent(availabilityLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(periodLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(9, 9, 9));
        bookPanelLayout.setVerticalGroup(
            bookPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addComponent(bookHeading, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(bookSearchLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(bookSearchField, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(bookComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(copyComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(availabilityLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(periodLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8));

        javax.swing.GroupLayout studentPanelLayout = new javax.swing.GroupLayout(studentPanel);
        studentPanel.setLayout(studentPanelLayout);
        studentPanelLayout.setHorizontalGroup(
            studentPanelLayout.createSequentialGroup()
                .addGap(9, 9, 9)
                .addGroup(studentPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentHeading, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(studentSearchLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(studentSearchField, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(studentComboBox, 0, 210, Short.MAX_VALUE)
                    .addComponent(studentLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(courseLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(loanCountsLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(eligibilityLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(9, 9, 9));
        studentPanelLayout.setVerticalGroup(
            studentPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addComponent(studentHeading, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(studentSearchLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(studentSearchField, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(studentComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(studentLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(courseLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(loanCountsLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(eligibilityLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8));

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(layout.createSequentialGroup()
                    .addComponent(studentPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGap(8, 8, 8)
                    .addComponent(bookPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addComponent(borrowActions, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(historyToolbar, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(recordsScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE));
        layout.setVerticalGroup(
            layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(bookPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(borrowActions, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(historyToolbar, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(6, 6, 6)
                .addComponent(recordsScrollPane, 85, 180, Short.MAX_VALUE));
    }// </editor-fold>//GEN-END:initComponents

    private void studentComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_studentComboBoxActionPerformed
        showStudentDetails();
    }//GEN-LAST:event_studentComboBoxActionPerformed

    private void bookComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_bookComboBoxActionPerformed
        showCopies(null, true);
    }//GEN-LAST:event_bookComboBoxActionPerformed

    private void copyComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_copyComboBoxActionPerformed
        updateControls();
    }//GEN-LAST:event_copyComboBoxActionPerformed

    private void saveBorrowButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_saveBorrowButtonActionPerformed
        saveBorrow();
    }//GEN-LAST:event_saveBorrowButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearBorrowForm();
    }//GEN-LAST:event_clearButtonActionPerformed

    private void filterComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_filterComboBoxActionPerformed
        applyHistoryFilters();
    }//GEN-LAST:event_filterComboBoxActionPerformed

    private void historySearchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_historySearchFieldActionPerformed
        applyHistoryFilters();
    }//GEN-LAST:event_historySearchFieldActionPerformed

    private void historySearchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_historySearchButtonActionPerformed
        applyHistoryFilters();
    }//GEN-LAST:event_historySearchButtonActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        card.refresh();
    }//GEN-LAST:event_refreshButtonActionPerformed

    private void viewNotesButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_viewNotesButtonActionPerformed
        viewHistoryNotes();
    }//GEN-LAST:event_viewNotesButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JLabel availabilityLabel;
    private javax.swing.JComboBox<Book> bookComboBox;
    private javax.swing.JLabel bookHeading;
    private javax.swing.JPanel bookPanel;
    private javax.swing.JTextField bookSearchField;
    private javax.swing.JLabel bookSearchLabel;
    private javax.swing.JPanel borrowActions;
    private javax.swing.JTable borrowingTable;
    private javax.swing.JButton clearButton;
    private javax.swing.JComboBox<BookCopy> copyComboBox;
    private javax.swing.JLabel courseLabel;
    private javax.swing.JLabel eligibilityLabel;
    private javax.swing.JComboBox<RecordFilter> filterComboBox;
    private javax.swing.JLabel historyLabel;
    private javax.swing.JButton historySearchButton;
    private javax.swing.JTextField historySearchField;
    private javax.swing.JPanel historyToolbar;
    private javax.swing.JLabel loanCountsLabel;
    private javax.swing.JTextArea notesArea;
    private javax.swing.JLabel notesLabel;
    private javax.swing.JScrollPane notesScrollPane;
    private javax.swing.JLabel periodLabel;
    private javax.swing.JScrollPane recordsScrollPane;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton saveBorrowButton;
    private javax.swing.JComboBox<Student> studentComboBox;
    private javax.swing.JLabel studentHeading;
    private javax.swing.JLabel studentLabel;
    private javax.swing.JPanel studentPanel;
    private javax.swing.JTextField studentSearchField;
    private javax.swing.JLabel studentSearchLabel;
    private javax.swing.JButton viewNotesButton;
    // End of variables declaration//GEN-END:variables
}

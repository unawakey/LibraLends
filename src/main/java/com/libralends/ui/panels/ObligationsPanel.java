package com.libralends.ui.panels;

import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.BorrowingStatus;
import com.libralends.model.enums.ObligationStatus;
import com.libralends.service.BorrowingService;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.RowFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class ObligationsPanel extends javax.swing.JPanel {

    private final BorrowingService service = new BorrowingService();
    private final DefaultTableModel recordsModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<BorrowingRecord> records = List.of();
    private BorrowersCardPanel card;
    private BorrowingRecord selectedRecord;
    private boolean busy;
    private boolean dataCurrent;

    public ObligationsPanel() {
        initComponents();
        JButton[] actionButtons = {resolveObligationButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        Color editableBackground = notesArea.getBackground();
        notesArea.addPropertyChangeListener("editable", event ->
                notesArea.setBackground(notesArea.isEditable() ? editableBackground : new Color(231, 229, 223)));
        recordsModel = (DefaultTableModel) obligationsTable.getModel();
        rowSorter = new TableRowSorter<>(recordsModel);
        BorrowersCardPanel.configureTable(obligationsTable, recordsScrollPane, rowSorter,
                65, 90, 105, 70, 120, 110, 110);
        obligationsTable.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                BorrowingRecord record = recordAtSelection();
                if (record != selectedRecord) {
                    showRecord(record);
                }
            }
        });

        filterComboBox.setModel(new DefaultComboBoxModel<>(StatusFilter.values()));
        applyFilters();
        showRecord(null);
    }

    private enum StatusFilter {
        PENDING(ObligationStatus.PENDING), RESOLVED(ObligationStatus.RESOLVED), ALL(null);

        private final ObligationStatus status;

        StatusFilter(ObligationStatus status) {
            this.status = status;
        }

        boolean matches(BorrowingRecord record) {
            return status == null || status == record.getObligationStatus();
        }

        @Override
        public String toString() {
            return status == null ? "All" : BorrowersCardPanel.statusName(status);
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

    void showRecords(List<BorrowingRecord> records, Integer borrowId) {
        String draftNotes = notesArea.getText();
        obligationsTable.clearSelection();
        recordsModel.setRowCount(0);
        this.records = records;
        int selectedModelRow = -1;
        for (BorrowingRecord record : records) {
            Student student = record.getStudent();
            BookCopy copy = record.getBookCopy();
            if (record.getBorrowId().equals(borrowId)) {
                selectedModelRow = recordsModel.getRowCount();
            }
            recordsModel.addRow(new Object[] {
                record.getBorrowId(), student.getStudentId(), student.getFullName(), copy.getCopyId(),
                copy.getBook().getTitle(), obligationReason(record), BorrowersCardPanel.statusName(record.getObligationStatus())
            });
        }
        BorrowersCardPanel.selectModelRow(obligationsTable, selectedModelRow);
        showRecord(recordAtSelection());
        if (selectedRecord != null && selectedRecord.getBorrowId().equals(borrowId)
                && selectedRecord.getObligationStatus() == ObligationStatus.PENDING) {
            notesArea.setText(draftNotes);
        }
    }

    private BorrowingRecord recordAtSelection() {
        int row = obligationsTable.getSelectedRow();
        return row < 0 ? null : records.get(obligationsTable.convertRowIndexToModel(row));
    }

    private void applyFilters() {
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        StatusFilter filter = (StatusFilter) filterComboBox.getSelectedItem();
        if (selectedRecord != null && !matchesFilters(selectedRecord, filter, query)) {
            obligationsTable.clearSelection();
        }
        rowSorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                BorrowingRecord record = records.get(entry.getIdentifier());
                return matchesFilters(record, filter, query);
            }
        });
    }

    private static boolean matchesFilters(BorrowingRecord record, StatusFilter filter, String query) {
        return filter.matches(record) && BorrowersCardPanel.matchesSearch(record, query);
    }

    private void showRecord(BorrowingRecord record) {
        selectedRecord = record;
        Student student = record == null ? null : record.getStudent();
        BookCopy copy = record == null ? null : record.getBookCopy();
        borrowIdField.setText(record == null ? "" : record.getBorrowId().toString());
        studentIdField.setText(student == null ? "" : student.getStudentId());
        studentNameField.setText(student == null ? "" : student.getFullName());
        copyIdField.setText(copy == null ? "" : copy.getCopyId());
        bookTitleField.setText(copy == null ? "" : copy.getBook().getTitle());
        bookTitleField.setCaretPosition(0);
        reasonField.setText(record == null ? "" : obligationReason(record));
        statusField.setText(record == null ? "" : BorrowersCardPanel.statusName(record.getObligationStatus()));
        savedNotesArea.setText(record == null ? null : record.getLibrarianNotes());
        savedNotesArea.setCaretPosition(0);
        notesArea.setText("");
        updateControls();
    }

    private static String obligationReason(BorrowingRecord record) {
        // These rows are limited to lost copies and damaged returns by the DAO.
        return record.getBorrowingStatus() == BorrowingStatus.LOST ? "Lost book" : "Damaged return";
    }

    private void resolveObligation() {
        if (!resolveObligationButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        String copyId = selectedRecord.getBookCopy().getCopyId();
        String notes = notesArea.getText();
        String message = "Resolve the pending obligation for borrowing " + borrowId + " (copy " + copyId + ")?\n"
                + "The copy will keep its current inventory condition.";
        if (BorrowersCardPanel.confirm(this, "Resolve Obligation", message)) {
            card.runTransaction(() -> {
                service.resolveObligation(borrowId, notes);
                return "Obligation resolved.";
            }, () -> notesArea.setText(""), "Could not resolve the obligation.");
        }
    }

    private void updateControls() {
        boolean canResolve = !busy && dataCurrent && selectedRecord != null
                && selectedRecord.getObligationStatus() == ObligationStatus.PENDING;
        resolveObligationButton.setEnabled(canResolve);
        notesArea.setEditable(canResolve);
        clearButton.setEnabled(!busy);
        searchField.setEnabled(!busy);
        filterComboBox.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy && card != null);
        obligationsTable.setEnabled(!busy);
        obligationsTable.getTableHeader().setEnabled(!busy);
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        obligationInformationPanel = new javax.swing.JPanel();
        obligationInformationLabel = new javax.swing.JLabel();
        borrowIdLabel = new javax.swing.JLabel();
        borrowIdField = new javax.swing.JTextField();
        studentIdLabel = new javax.swing.JLabel();
        studentNameLabel = new javax.swing.JLabel();
        studentNameField = new javax.swing.JTextField();
        copyIdLabel = new javax.swing.JLabel();
        bookTitleLabel = new javax.swing.JLabel();
        bookTitleField = new javax.swing.JTextField();
        studentIdField = new javax.swing.JTextField();
        copyIdField = new javax.swing.JTextField();
        reasonField = new javax.swing.JTextField();
        reasonLabel = new javax.swing.JLabel();
        statusField = new javax.swing.JTextField();
        statusLabel = new javax.swing.JLabel();
        notesPanel = new javax.swing.JPanel();
        notesTitleLabel = new javax.swing.JLabel();
        savedNotesLabel = new javax.swing.JLabel();
        notesLabel = new javax.swing.JLabel();
        notesScrollPane = new javax.swing.JScrollPane();
        notesArea = new javax.swing.JTextArea();
        savedNotesScrollPane = new javax.swing.JScrollPane();
        savedNotesArea = new javax.swing.JTextArea();
        actionsPanel = new javax.swing.JPanel();
        resolveObligationButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        searchPanel = new javax.swing.JPanel();
        searchLabel = new javax.swing.JLabel();
        searchField = new javax.swing.JTextField();
        filterComboBox = new javax.swing.JComboBox<>();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        recordsScrollPane = new javax.swing.JScrollPane();
        obligationsTable = new javax.swing.JTable();

        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));

        obligationInformationPanel.setBackground(new java.awt.Color(245, 241, 232));
        obligationInformationPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        obligationInformationLabel.setText("Obligation Information");
        obligationInformationLabel.setFont(new java.awt.Font("Serif", 1, 16)); // NOI18N
        obligationInformationLabel.setForeground(new java.awt.Color(14, 52, 83));

        borrowIdLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        borrowIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        borrowIdLabel.setText("Borrow ID");
        borrowIdLabel.setLabelFor(borrowIdField);

        borrowIdField.setEditable(false);
        borrowIdField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        borrowIdField.setBackground(new java.awt.Color(231, 229, 223));
        borrowIdField.setForeground(new java.awt.Color(20, 35, 55));

        studentIdLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        studentIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        studentIdLabel.setText("Student ID");
        studentIdLabel.setLabelFor(studentIdField);

        studentNameLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        studentNameLabel.setForeground(new java.awt.Color(20, 35, 55));
        studentNameLabel.setText("Student Name");
        studentNameLabel.setLabelFor(studentNameField);

        studentNameField.setEditable(false);
        studentNameField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        studentNameField.setBackground(new java.awt.Color(231, 229, 223));
        studentNameField.setForeground(new java.awt.Color(20, 35, 55));

        copyIdLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        copyIdLabel.setForeground(new java.awt.Color(20, 35, 55));
        copyIdLabel.setText("Copy ID");
        copyIdLabel.setLabelFor(copyIdField);

        bookTitleLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        bookTitleLabel.setForeground(new java.awt.Color(20, 35, 55));
        bookTitleLabel.setText("Book Title");
        bookTitleLabel.setLabelFor(bookTitleField);

        bookTitleField.setEditable(false);
        bookTitleField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        bookTitleField.setBackground(new java.awt.Color(231, 229, 223));
        bookTitleField.setForeground(new java.awt.Color(20, 35, 55));

        studentIdField.setEditable(false);
        studentIdField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        studentIdField.setBackground(new java.awt.Color(231, 229, 223));
        studentIdField.setForeground(new java.awt.Color(20, 35, 55));

        copyIdField.setEditable(false);
        copyIdField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        copyIdField.setBackground(new java.awt.Color(231, 229, 223));
        copyIdField.setForeground(new java.awt.Color(20, 35, 55));

        reasonField.setEditable(false);
        reasonField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        reasonField.setBackground(new java.awt.Color(231, 229, 223));
        reasonField.setForeground(new java.awt.Color(20, 35, 55));

        reasonLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        reasonLabel.setForeground(new java.awt.Color(20, 35, 55));
        reasonLabel.setText("Obligation Reason");
        reasonLabel.setLabelFor(reasonField);

        statusField.setEditable(false);
        statusField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        statusField.setBackground(new java.awt.Color(231, 229, 223));
        statusField.setForeground(new java.awt.Color(20, 35, 55));

        statusLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        statusLabel.setForeground(new java.awt.Color(20, 35, 55));
        statusLabel.setText("Obligation Status");
        statusLabel.setLabelFor(statusField);

        javax.swing.GroupLayout obligationInformationPanelLayout = new javax.swing.GroupLayout(obligationInformationPanel);
        obligationInformationPanel.setLayout(obligationInformationPanelLayout);
        obligationInformationPanelLayout.setHorizontalGroup(
            obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(obligationInformationPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(obligationInformationLabel)
                    .addGroup(obligationInformationPanelLayout.createSequentialGroup()
                        .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(borrowIdLabel)
                            .addComponent(studentIdLabel)
                            .addComponent(studentNameLabel)
                            .addComponent(copyIdLabel)
                            .addComponent(bookTitleLabel)
                            .addComponent(reasonLabel)
                            .addComponent(statusLabel))
                        .addGap(10, 10, 10)
                        .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(borrowIdField, 105, 156, Short.MAX_VALUE)
                            .addComponent(studentIdField, 105, 156, Short.MAX_VALUE)
                            .addComponent(studentNameField, 105, 156, Short.MAX_VALUE)
                            .addComponent(copyIdField, 105, 156, Short.MAX_VALUE)
                            .addComponent(bookTitleField, 105, 156, Short.MAX_VALUE)
                            .addComponent(reasonField, 105, 156, Short.MAX_VALUE)
                            .addComponent(statusField, 105, 156, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        obligationInformationPanelLayout.setVerticalGroup(
            obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(obligationInformationPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(obligationInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(borrowIdLabel)
                    .addComponent(borrowIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentIdLabel)
                    .addComponent(studentIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentNameLabel)
                    .addComponent(studentNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(copyIdLabel)
                    .addComponent(copyIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookTitleLabel)
                    .addComponent(bookTitleField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(reasonLabel)
                    .addComponent(reasonField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(obligationInformationPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(statusLabel)
                    .addComponent(statusField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        notesPanel.setBackground(new java.awt.Color(245, 241, 232));
        notesPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        notesTitleLabel.setText("Notes");
        notesTitleLabel.setFont(new java.awt.Font("Serif", 1, 16)); // NOI18N
        notesTitleLabel.setForeground(new java.awt.Color(14, 52, 83));

        savedNotesLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        savedNotesLabel.setForeground(new java.awt.Color(20, 35, 55));
        savedNotesLabel.setLabelFor(savedNotesArea);
        savedNotesLabel.setText("Previous Notes");

        notesLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        notesLabel.setForeground(new java.awt.Color(20, 35, 55));
        notesLabel.setLabelFor(notesArea);
        notesLabel.setText("Additional Notes");

        notesArea.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        notesArea.setColumns(12);
        notesArea.setRows(2);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setToolTipText("Add notes to the obligation resolution");
        notesScrollPane.setViewportView(notesArea);

        savedNotesArea.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        savedNotesArea.setColumns(12);
        savedNotesArea.setRows(2);
        savedNotesArea.setLineWrap(true);
        savedNotesArea.setWrapStyleWord(true);
        savedNotesArea.setEditable(false);
        savedNotesArea.setBackground(new java.awt.Color(231, 229, 223));
        savedNotesScrollPane.setViewportView(savedNotesArea);

        javax.swing.GroupLayout notesPanelLayout = new javax.swing.GroupLayout(notesPanel);
        notesPanel.setLayout(notesPanelLayout);
        notesPanelLayout.setHorizontalGroup(
            notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(notesPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(notesTitleLabel)
                    .addGroup(notesPanelLayout.createSequentialGroup()
                        .addGroup(notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(savedNotesLabel)
                            .addComponent(notesLabel))
                        .addGap(10, 10, 10)
                        .addGroup(notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(savedNotesScrollPane, 105, 155, Short.MAX_VALUE)
                            .addComponent(notesScrollPane, 105, 155, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        notesPanelLayout.setVerticalGroup(
            notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(notesPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(notesTitleLabel)
                .addGap(6, 6, 6)
                .addGroup(notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(savedNotesLabel)
                    .addComponent(savedNotesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 82, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(notesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(notesLabel)
                    .addComponent(notesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 82, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        actionsPanel.setOpaque(false);

        resolveObligationButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        resolveObligationButton.setForeground(new java.awt.Color(255, 255, 255));
        resolveObligationButton.setBackground(new java.awt.Color(26, 112, 107));
        resolveObligationButton.setText("Resolve Obligation");
        resolveObligationButton.addActionListener(this::resolveObligationButtonActionPerformed);

        clearButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setText("Clear");
        clearButton.addActionListener(this::clearButtonActionPerformed);

        javax.swing.GroupLayout actionsPanelLayout = new javax.swing.GroupLayout(actionsPanel);
        actionsPanel.setLayout(actionsPanelLayout);
        actionsPanelLayout.setHorizontalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(actionsPanelLayout.createSequentialGroup()
                .addComponent(resolveObligationButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        actionsPanelLayout.setVerticalGroup(
            actionsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
            .addComponent(resolveObligationButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        searchPanel.setOpaque(false);

        searchLabel.setFont(new java.awt.Font("Serif", 0, 15)); // NOI18N
        searchLabel.setForeground(new java.awt.Color(20, 35, 55));
        searchLabel.setText("Search Obligations");
        searchLabel.setLabelFor(searchField);

        searchField.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        searchField.setToolTipText("Search by borrow ID, student ID, student name, copy ID, or book title");
        searchField.addActionListener(this::searchFieldActionPerformed);

        filterComboBox.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        filterComboBox.setToolTipText("Filter obligations by status");
        filterComboBox.addActionListener(this::filterComboBoxActionPerformed);

        searchButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        searchButton.setForeground(new java.awt.Color(255, 255, 255));
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.setText("Search");
        searchButton.addActionListener(this::searchButtonActionPerformed);

        refreshButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setText("Refresh");
        refreshButton.addActionListener(this::refreshButtonActionPerformed);

        javax.swing.GroupLayout searchPanelLayout = new javax.swing.GroupLayout(searchPanel);
        searchPanel.setLayout(searchPanelLayout);
        searchPanelLayout.setHorizontalGroup(
            searchPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(searchPanelLayout.createSequentialGroup()
                .addComponent(searchLabel)
                .addGap(8, 8, 8)
                .addComponent(searchField, 60, 170, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(filterComboBox, 0, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE)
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

        recordsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        obligationsTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        obligationsTable.setFillsViewportHeight(true);
        obligationsTable.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_OFF);
        obligationsTable.setRowHeight(25);
        obligationsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Borrow ID", "Student ID", "Student Name", "Copy ID", "Book Title", "Obligation Reason", "Obligation Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        obligationsTable.setBackground(java.awt.Color.WHITE);
        obligationsTable.setForeground(new java.awt.Color(20, 35, 55));
        obligationsTable.setGridColor(new java.awt.Color(231, 229, 223));
        obligationsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        obligationsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        obligationsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        obligationsTable.setShowHorizontalLines(true);
        obligationsTable.setShowVerticalLines(false);
        recordsScrollPane.setViewportView(obligationsTable);

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(obligationInformationPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(8, 8, 8)
                .addComponent(notesPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addComponent(actionsPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(searchPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(recordsScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(obligationInformationPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(notesPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(8, 8, 8)
                .addComponent(actionsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(searchPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(recordsScrollPane, 65, 165, Short.MAX_VALUE))
        );
    }// </editor-fold>//GEN-END:initComponents

    private void filterComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_filterComboBoxActionPerformed
        applyFilters();
    }//GEN-LAST:event_filterComboBoxActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        applyFilters();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        applyFilters();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        card.refresh();
    }//GEN-LAST:event_refreshButtonActionPerformed

    private void resolveObligationButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_resolveObligationButtonActionPerformed
        resolveObligation();
    }//GEN-LAST:event_resolveObligationButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        obligationsTable.clearSelection();
    }//GEN-LAST:event_clearButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel actionsPanel;
    private javax.swing.JTextField bookTitleField;
    private javax.swing.JLabel bookTitleLabel;
    private javax.swing.JTextField borrowIdField;
    private javax.swing.JLabel borrowIdLabel;
    private javax.swing.JButton clearButton;
    private javax.swing.JTextField copyIdField;
    private javax.swing.JLabel copyIdLabel;
    private javax.swing.JComboBox<StatusFilter> filterComboBox;
    private javax.swing.JTextArea notesArea;
    private javax.swing.JLabel notesLabel;
    private javax.swing.JPanel notesPanel;
    private javax.swing.JScrollPane notesScrollPane;
    private javax.swing.JLabel notesTitleLabel;
    private javax.swing.JLabel obligationInformationLabel;
    private javax.swing.JPanel obligationInformationPanel;
    private javax.swing.JTable obligationsTable;
    private javax.swing.JTextField reasonField;
    private javax.swing.JLabel reasonLabel;
    private javax.swing.JScrollPane recordsScrollPane;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton resolveObligationButton;
    private javax.swing.JTextArea savedNotesArea;
    private javax.swing.JLabel savedNotesLabel;
    private javax.swing.JScrollPane savedNotesScrollPane;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JLabel searchLabel;
    private javax.swing.JPanel searchPanel;
    private javax.swing.JTextField statusField;
    private javax.swing.JLabel statusLabel;
    private javax.swing.JTextField studentIdField;
    private javax.swing.JLabel studentIdLabel;
    private javax.swing.JTextField studentNameField;
    private javax.swing.JLabel studentNameLabel;
    // End of variables declaration//GEN-END:variables
}

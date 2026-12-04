package com.libralends.ui.panels;

import com.libralends.model.BookCopy;
import com.libralends.model.BorrowingRecord;
import com.libralends.model.Student;
import com.libralends.model.enums.ReturnCondition;
import com.libralends.service.BorrowingService;
import com.libralends.ui.panels.BorrowersCardPanel.TransactionOutcome;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.RowFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class ReturnsPanel extends javax.swing.JPanel {

    private final BorrowingService service = new BorrowingService();
    private final DefaultTableModel recordsModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private final List<BorrowingRecord> activeRecords = new ArrayList<>();
    private Set<Integer> overdueIds = Set.of();
    private BorrowersCardPanel card;
    private BorrowingRecord selectedRecord;
    private boolean busy;
    private boolean dataCurrent;

    public ReturnsPanel() {
        initComponents();
        JButton[] actionButtons = {completeButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        Color editableBackground = additionalNotesArea.getBackground();
        additionalNotesArea.addPropertyChangeListener("editable", event ->
                additionalNotesArea.setBackground(additionalNotesArea.isEditable() ? editableBackground : new Color(231, 229, 223)));
        outcomeLabel.setLabelFor(outcomeComboBox);
        previousNotesLabel.setLabelFor(previousNotesArea);
        additionalNotesLabel.setLabelFor(additionalNotesArea);
        bookLabel.putClientProperty("html.disable", true);
        recordsModel = (DefaultTableModel) returnsTable.getModel();
        rowSorter = new TableRowSorter<>(recordsModel);
        BorrowersCardPanel.configureTable(returnsTable, recordsScrollPane, rowSorter,
                67, 81, 115, 66, 135, 78, 78, 75);
        BorrowersCardPanel.showDateColumns(returnsTable);
        returnsTable.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                showRecord(recordAtSelection());
            }
        });
        outcomeComboBox.setModel(new DefaultComboBoxModel<>(TransactionOutcome.values()));
        DefaultListCellRenderer outcomeRenderer = new DefaultListCellRenderer();
        outcomeComboBox.setRenderer((list, value, index, selected, focused) ->
                outcomeRenderer.getListCellRendererComponent(list,
                        value == null ? "Select an outcome" : value.toString(), index, selected, focused));
        clearSelection();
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

    void showRecords(List<BorrowingRecord> records, Set<Integer> overdueIds) {
        Integer borrowId = selectedRecord == null ? null : selectedRecord.getBorrowId();
        returnsTable.clearSelection();
        recordsModel.setRowCount(0);
        activeRecords.clear();
        this.overdueIds = overdueIds;
        int selectedModelRow = -1;
        for (BorrowingRecord record : records) {
            if (!BorrowersCardPanel.isActive(record)) {
                continue;
            }
            if (record.getBorrowId().equals(borrowId)) {
                selectedModelRow = recordsModel.getRowCount();
            }
            activeRecords.add(record);
            Student student = record.getStudent();
            BookCopy copy = record.getBookCopy();
            recordsModel.addRow(new Object[] {
                record.getBorrowId(), student.getStudentId(), student.getFullName(), copy.getCopyId(),
                copy.getBook().getTitle(), record.getBorrowDate(), record.getDueDate(),
                BorrowersCardPanel.borrowingStatus(record, overdueIds)
            });
        }
        BorrowersCardPanel.selectModelRow(returnsTable, selectedModelRow);
        showRecord(recordAtSelection());
    }

    private BorrowingRecord recordAtSelection() {
        int row = returnsTable.getSelectedRow();
        return row < 0 ? null : activeRecords.get(returnsTable.convertRowIndexToModel(row));
    }

    private void applySearch() {
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        if (selectedRecord != null && !BorrowersCardPanel.matchesSearch(selectedRecord, query)) {
            clearSelection();
        }
        rowSorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                return BorrowersCardPanel.matchesSearch(activeRecords.get(entry.getIdentifier()), query);
            }
        });
    }

    private void clearSelection() {
        returnsTable.clearSelection();
        showRecord(null);
    }

    private void showRecord(BorrowingRecord record) {
        boolean sameBorrowing = record != null && selectedRecord != null
                && record.getBorrowId().equals(selectedRecord.getBorrowId());
        selectedRecord = record;
        if (!sameBorrowing) {
            outcomeComboBox.setSelectedItem(null);
            additionalNotesArea.setText("");
        }
        if (record == null) {
            borrowIdLabel.setText("Select an active borrowing below.");
            studentLabel.setText("Student —");
            bookLabel.setText("Book —");
            borrowDateLabel.setText("Borrowed —");
            dueDateLabel.setText("Due —");
        } else {
            Student student = record.getStudent();
            BookCopy copy = record.getBookCopy();
            borrowIdLabel.setText("Borrow ID " + record.getBorrowId() + " · "
                    + BorrowersCardPanel.borrowingStatus(record, overdueIds));
            studentLabel.setText(student.getFullName() + "  (" + student.getStudentId() + ")");
            bookLabel.setText(copy.getBook().getTitle() + "  (" + copy.getCopyId() + ")");
            borrowDateLabel.setText("Borrowed  " + BorrowersCardPanel.DATE_FORMAT.format(record.getBorrowDate()));
            dueDateLabel.setText("Due  " + BorrowersCardPanel.DATE_FORMAT.format(record.getDueDate()));
        }
        studentLabel.setToolTipText(studentLabel.getText());
        bookLabel.setToolTipText(bookLabel.getText());
        String notes = record == null ? null : record.getLibrarianNotes();
        previousNotesArea.setText(notes == null || notes.isBlank() ? "—" : notes);
        previousNotesArea.setCaretPosition(0);
        updateControls();
    }

    private void completeBorrowing() {
        if (!completeButton.isEnabled()) {
            return;
        }
        int borrowId = selectedRecord.getBorrowId();
        String copyId = selectedRecord.getBookCopy().getCopyId();
        TransactionOutcome outcome = (TransactionOutcome) outcomeComboBox.getSelectedItem();
        String notes = additionalNotesArea.getText();
        String consequence = switch (outcome) {
            case GOOD -> "The copy will be available if it is borrowable.";
            case DAMAGED -> "The copy will be unavailable and a damage obligation will be pending.";
            case LOST -> "The copy will be unavailable and a loss obligation will be pending.";
        };
        String message = "Complete borrowing " + borrowId + " (copy " + copyId + ") with this outcome?\n"
                + outcome + "\n" + consequence;
        if (BorrowersCardPanel.confirm(this, "Complete Borrowing", message)) {
            card.runTransaction(() -> {
                switch (outcome) {
                    case GOOD -> service.returnBook(borrowId, ReturnCondition.GOOD, notes);
                    case DAMAGED -> service.returnBook(borrowId, ReturnCondition.DAMAGED, notes);
                    case LOST -> service.markAsLost(borrowId, notes);
                }
                return "Borrowing " + borrowId + " completed.\n" + outcome + ".";
            }, this::clearSelection, "Could not complete the borrowing.");
        }
    }

    private void updateControls() {
        boolean ready = !busy && dataCurrent && selectedRecord != null;
        outcomeComboBox.setEnabled(ready);
        additionalNotesArea.setEditable(ready);
        completeButton.setEnabled(ready && outcomeComboBox.getSelectedItem() != null);
        clearButton.setEnabled(!busy);
        searchField.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy && card != null);
        returnsTable.setEnabled(!busy);
        returnsTable.getTableHeader().setEnabled(!busy);
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        detailsPanel = new javax.swing.JPanel();
        detailsHeading = new javax.swing.JLabel();
        borrowIdLabel = new javax.swing.JLabel();
        studentLabel = new javax.swing.JLabel();
        bookLabel = new javax.swing.JLabel();
        borrowDateLabel = new javax.swing.JLabel();
        dueDateLabel = new javax.swing.JLabel();
        outcomeLabel = new javax.swing.JLabel();
        outcomeComboBox = new javax.swing.JComboBox<>();
        transactionNotesPanel = new javax.swing.JPanel();
        previousNotesLabel = new javax.swing.JLabel();
        previousNotesScrollPane = new javax.swing.JScrollPane();
        previousNotesArea = new javax.swing.JTextArea();
        additionalNotesLabel = new javax.swing.JLabel();
        additionalNotesScrollPane = new javax.swing.JScrollPane();
        additionalNotesArea = new javax.swing.JTextArea();
        completeButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        searchPanel = new javax.swing.JPanel();
        searchLabel = new javax.swing.JLabel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        recordsScrollPane = new javax.swing.JScrollPane();
        returnsTable = new javax.swing.JTable();

        this.setBackground(new java.awt.Color(244, 239, 226));
        this.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));

        detailsPanel.setBackground(new java.awt.Color(245, 241, 232));
        detailsPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));
        detailsPanel.setPreferredSize(new java.awt.Dimension(340, 195));

        detailsHeading.setText("Borrowing Details");
        detailsHeading.setFont(new java.awt.Font("Serif", 1, 16));
        detailsHeading.setForeground(new java.awt.Color(14, 52, 83));

        borrowIdLabel.setText("Select an active borrowing below.");
        borrowIdLabel.setFont(new java.awt.Font("Serif", 1, 13));
        borrowIdLabel.setForeground(new java.awt.Color(14, 52, 83));

        studentLabel.setText("Student —");
        studentLabel.setFont(new java.awt.Font("Serif", 0, 13));
        studentLabel.setForeground(new java.awt.Color(14, 52, 83));

        bookLabel.setText("Book —");
        bookLabel.setFont(new java.awt.Font("Serif", 0, 13));
        bookLabel.setForeground(new java.awt.Color(14, 52, 83));

        borrowDateLabel.setText("Borrowed —");
        borrowDateLabel.setFont(new java.awt.Font("Serif", 0, 13));
        borrowDateLabel.setForeground(new java.awt.Color(14, 52, 83));

        dueDateLabel.setText("Due —");
        dueDateLabel.setFont(new java.awt.Font("Serif", 0, 13));
        dueDateLabel.setForeground(new java.awt.Color(14, 52, 83));

        outcomeLabel.setText("Transaction Outcome");
        outcomeLabel.setFont(new java.awt.Font("Serif", 1, 13));
        outcomeLabel.setForeground(new java.awt.Color(14, 52, 83));

        outcomeComboBox.setFont(new java.awt.Font("Serif", 0, 13));
        outcomeComboBox.setToolTipText("Transaction outcome");
        outcomeComboBox.addActionListener(this::outcomeComboBoxActionPerformed);

        transactionNotesPanel.setBackground(new java.awt.Color(245, 241, 232));
        transactionNotesPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));
        transactionNotesPanel.setPreferredSize(new java.awt.Dimension(340, 195));

        previousNotesLabel.setText("Previous Notes");
        previousNotesLabel.setFont(new java.awt.Font("Serif", 1, 13));
        previousNotesLabel.setForeground(new java.awt.Color(14, 52, 83));

        previousNotesScrollPane.setViewportView(previousNotesArea);
        previousNotesArea.setRows(2);
        previousNotesArea.setColumns(18);
        previousNotesArea.setFont(new java.awt.Font("Serif", 0, 13));
        previousNotesArea.setEditable(false);
        previousNotesArea.setLineWrap(true);
        previousNotesArea.setWrapStyleWord(true);
        previousNotesArea.setToolTipText("Previously saved notes");
        previousNotesArea.setBackground(new java.awt.Color(231, 229, 223));

        additionalNotesLabel.setText("Additional Notes (optional)");
        additionalNotesLabel.setFont(new java.awt.Font("Serif", 1, 13));
        additionalNotesLabel.setForeground(new java.awt.Color(14, 52, 83));

        additionalNotesScrollPane.setViewportView(additionalNotesArea);
        additionalNotesArea.setRows(2);
        additionalNotesArea.setColumns(18);
        additionalNotesArea.setFont(new java.awt.Font("Serif", 0, 13));
        additionalNotesArea.setEditable(true);
        additionalNotesArea.setLineWrap(true);
        additionalNotesArea.setWrapStyleWord(true);
        additionalNotesArea.setToolTipText("Optional completion notes");

        completeButton.setText("Complete Borrowing");
        completeButton.setFont(new java.awt.Font("Serif", 1, 13));
        completeButton.setForeground(new java.awt.Color(255, 255, 255));
        completeButton.setBackground(new java.awt.Color(14, 52, 83));
        completeButton.addActionListener(this::completeButtonActionPerformed);

        clearButton.setText("Clear");
        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.addActionListener(this::clearButtonActionPerformed);

        searchPanel.setBackground(new java.awt.Color(244, 239, 226));

        searchLabel.setText("Active Borrowings");
        searchLabel.setFont(new java.awt.Font("Serif", 1, 16));
        searchLabel.setForeground(new java.awt.Color(14, 52, 83));

        searchField.setColumns(15);
        searchField.setFont(new java.awt.Font("Serif", 0, 13));
        searchField.setToolTipText("Borrow ID, student, book title, or Copy ID");
        searchField.addActionListener(this::searchFieldActionPerformed);

        searchButton.setText("Search");
        searchButton.setFont(new java.awt.Font("Serif", 1, 13));
        searchButton.setForeground(new java.awt.Color(255, 255, 255));
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.addActionListener(this::searchButtonActionPerformed);

        refreshButton.setText("Refresh");
        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.addActionListener(this::refreshButtonActionPerformed);

        returnsTable.setBackground(java.awt.Color.WHITE);
        returnsTable.setForeground(new java.awt.Color(20, 35, 55));
        returnsTable.setGridColor(new java.awt.Color(231, 229, 223));
        returnsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        returnsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        returnsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        returnsTable.setShowHorizontalLines(true);
        returnsTable.setShowVerticalLines(false);
        recordsScrollPane.setViewportView(returnsTable);
        recordsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        returnsTable.setFont(new java.awt.Font("Serif", 0, 12));
        returnsTable.setFillsViewportHeight(true);
        returnsTable.setAutoResizeMode(0);
        returnsTable.setRowHeight(25);
        returnsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object[0][], new String[] { "Borrow ID", "Student ID", "Student Name", "Copy ID", "Book Title", "Borrow Date", "Due Date", "Status" }
        ) {
            private final Class<?>[] types = { java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.time.LocalDateTime.class, java.time.LocalDateTime.class, java.lang.String.class };

            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return types[columnIndex];
            }

            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return false;
            }
        });

        javax.swing.GroupLayout searchPanelLayout = new javax.swing.GroupLayout(searchPanel);
        searchPanel.setLayout(searchPanelLayout);
        searchPanelLayout.setHorizontalGroup(
            searchPanelLayout.createSequentialGroup()
                .addComponent(searchLabel)
                .addGap(6, 6, 6)
                .addComponent(searchField, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton));
        searchPanelLayout.setVerticalGroup(
            searchPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(searchLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE));

        javax.swing.GroupLayout transactionNotesPanelLayout = new javax.swing.GroupLayout(transactionNotesPanel);
        transactionNotesPanel.setLayout(transactionNotesPanelLayout);
        transactionNotesPanelLayout.setHorizontalGroup(
            transactionNotesPanelLayout.createSequentialGroup()
                .addGap(9, 9, 9)
                .addGroup(transactionNotesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(previousNotesLabel)
                    .addComponent(previousNotesScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(additionalNotesLabel)
                    .addComponent(additionalNotesScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, transactionNotesPanelLayout.createSequentialGroup()
                        .addComponent(completeButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(9, 9, 9));
        transactionNotesPanelLayout.setVerticalGroup(
            transactionNotesPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addComponent(previousNotesLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(previousNotesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 42, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addComponent(additionalNotesLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(additionalNotesScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 42, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addGroup(transactionNotesPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(completeButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8));

        javax.swing.GroupLayout detailsPanelLayout = new javax.swing.GroupLayout(detailsPanel);
        detailsPanel.setLayout(detailsPanelLayout);
        detailsPanelLayout.setHorizontalGroup(
            detailsPanelLayout.createSequentialGroup()
                .addGap(9, 9, 9)
                .addGroup(detailsPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(detailsHeading, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(borrowIdLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(studentLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(bookLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(borrowDateLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(dueDateLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(outcomeLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(outcomeComboBox, 0, 210, Short.MAX_VALUE))
                .addGap(9, 9, 9));
        detailsPanelLayout.setVerticalGroup(
            detailsPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addComponent(detailsHeading, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(borrowIdLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(studentLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(bookLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(borrowDateLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(dueDateLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(outcomeLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(3, 3, 3)
                .addComponent(outcomeComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8));

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(layout.createSequentialGroup()
                    .addComponent(detailsPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGap(8, 8, 8)
                    .addComponent(transactionNotesPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addComponent(searchPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(recordsScrollPane, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE));
        layout.setVerticalGroup(
            layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(detailsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(transactionNotesPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(searchPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(6, 6, 6)
                .addComponent(recordsScrollPane, 85, 180, Short.MAX_VALUE));
    }// </editor-fold>//GEN-END:initComponents

    private void outcomeComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_outcomeComboBoxActionPerformed
        updateControls();
    }//GEN-LAST:event_outcomeComboBoxActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        applySearch();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        applySearch();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        card.refresh();
    }//GEN-LAST:event_refreshButtonActionPerformed

    private void completeButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_completeButtonActionPerformed
        completeBorrowing();
    }//GEN-LAST:event_completeButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearSelection();
    }//GEN-LAST:event_clearButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JTextArea additionalNotesArea;
    private javax.swing.JLabel additionalNotesLabel;
    private javax.swing.JScrollPane additionalNotesScrollPane;
    private javax.swing.JLabel bookLabel;
    private javax.swing.JLabel borrowDateLabel;
    private javax.swing.JLabel borrowIdLabel;
    private javax.swing.JButton clearButton;
    private javax.swing.JButton completeButton;
    private javax.swing.JLabel detailsHeading;
    private javax.swing.JPanel detailsPanel;
    private javax.swing.JLabel dueDateLabel;
    private javax.swing.JComboBox<TransactionOutcome> outcomeComboBox;
    private javax.swing.JLabel outcomeLabel;
    private javax.swing.JTextArea previousNotesArea;
    private javax.swing.JLabel previousNotesLabel;
    private javax.swing.JScrollPane previousNotesScrollPane;
    private javax.swing.JScrollPane recordsScrollPane;
    private javax.swing.JButton refreshButton;
    private javax.swing.JTable returnsTable;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JLabel searchLabel;
    private javax.swing.JPanel searchPanel;
    private javax.swing.JLabel studentLabel;
    private javax.swing.JPanel transactionNotesPanel;
    // End of variables declaration//GEN-END:variables
}

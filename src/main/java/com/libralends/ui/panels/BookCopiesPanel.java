/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BookCopyDao.InventoryEntry;
import com.libralends.dao.BookCopyDao.InventoryUpdateResult;
import com.libralends.dao.BookDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.Book;
import com.libralends.model.BookCopy;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;
import java.awt.event.HierarchyEvent;
import java.beans.Beans;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BookCopiesPanel extends javax.swing.JPanel {

    private final BookCopyDao copyDao = new BookCopyDao();
    private final BookDao bookDao = new BookDao();
    private final DefaultTableModel copyTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<InventoryEntry> copies = List.of();
    private boolean busy;
    private boolean refreshRequested;

    public BookCopiesPanel() {
        initComponents();
        copyTableModel = (DefaultTableModel) copiesTable.getModel();
        rowSorter = new TableRowSorter<>(copyTableModel);
        copiesTable.setRowSorter(rowSorter);
        int[] columnWidths = {85, 150, 107, 112, 85};
        for (int column = 0; column < columnWidths.length; column++) {
            copiesTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        copiesTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        copiesTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedCopy();
            }
        });

        copyIdLabel.setLabelFor(copyIdField);
        bookLabel.setLabelFor(bookComboBox);
        policyLabel.setLabelFor(policyComboBox);
        conditionLabel.setLabelFor(conditionComboBox);
        availabilityLabel.setLabelFor(availabilityField);
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        policyComboBox.setModel(new DefaultComboBoxModel<>(CirculationPolicy.values()));
        setLabelRenderer(policyComboBox, BookCopiesPanel::label);
        setLabelRenderer(conditionComboBox, BookCopiesPanel::label);
        bookComboBox.addActionListener(event -> updateControls());
        policyComboBox.addActionListener(event -> showAvailability());
        conditionComboBox.addActionListener(event -> showAvailability());

        saveButton.addActionListener(event -> saveCopy(false));
        updateButton.addActionListener(event -> saveCopy(true));
        deleteButton.addActionListener(event -> deleteCopy());
        clearButton.addActionListener(event -> clearForm());
        searchButton.addActionListener(event -> searchCopies());
        searchField.addActionListener(event -> searchCopies());
        refreshButton.addActionListener(event -> {
            searchField.setText("");
            searchCopies();
            refreshCopies(null);
        });
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshCopies(null);
            }
        });
        clearForm();
    }

    private static <T> void setLabelRenderer(JComboBox<T> comboBox, Function<T, String> label) {
        DefaultListCellRenderer renderer = new DefaultListCellRenderer();
        comboBox.setRenderer((list, value, index, selected, focused) -> renderer.getListCellRendererComponent(
                list, value == null ? "" : label.apply(value), index, selected, focused));
    }

    private static String label(CirculationPolicy policy) {
        return switch (policy) {
            case BORROWABLE -> "Borrowable";
            case REFERENCE_ONLY -> "Reference Only";
        };
    }

    private static String label(PhysicalCondition condition) {
        return switch (condition) {
            case GOOD -> "Good";
            case DAMAGED -> "Damaged";
            case LOST -> "Lost";
        };
    }

    private record CopyData(List<InventoryEntry> copies, List<Book> books) {
    }

    private CopyData loadCopies() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            CopyData data = new CopyData(copyDao.findInventory(connection), bookDao.findAll(connection));
            connection.commit();
            return data;
        }
    }

    private void refreshCopies(String successMessage) {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        String failureMessage = "Could not load copies and book options. Try Refresh again.";
        if (successMessage != null) {
            failureMessage = successMessage + " " + failureMessage;
        }
        runDatabaseTask(this::loadCopies, data -> {
            clearForm();
            copyTableModel.setRowCount(0);
            copies = data.copies();
            for (InventoryEntry entry : copies) {
                BookCopy copy = entry.copy();
                copyTableModel.addRow(new Object[] {
                    copy.getCopyId(), copy.getBook().getTitle(), label(copy.getCirculationPolicy()),
                    label(copy.getPhysicalCondition()), availability(copy.getCirculationPolicy(),
                            copy.getPhysicalCondition(), entry.activelyBorrowed())
                });
            }
            bookComboBox.setModel(new DefaultComboBoxModel<>(data.books().toArray(Book[]::new)));
            clearForm();
            if (successMessage != null) {
                JOptionPane.showMessageDialog(this, successMessage, "Book Copies", JOptionPane.INFORMATION_MESSAGE);
            }
        }, failureMessage);
    }

    private void searchCopies() {
        if (busy) {
            return;
        }
        String query = searchField.getText().strip();
        Pattern pattern = Pattern.compile(Pattern.quote(query), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        rowSorter.setRowFilter(query.isEmpty() ? null : new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                BookCopy copy = copies.get(entry.getIdentifier()).copy();
                return pattern.matcher(copy.getCopyId()).find()
                        || pattern.matcher(copy.getBook().getBookId()).find()
                        || pattern.matcher(copy.getBook().getTitle()).find();
            }
        });
    }

    private InventoryEntry selectedCopy() {
        int viewRow = copiesTable.getSelectedRow();
        return viewRow < 0 ? null : copies.get(copiesTable.convertRowIndexToModel(viewRow));
    }

    private void showSelectedCopy() {
        InventoryEntry entry = selectedCopy();
        BookCopy copy = entry == null ? null : entry.copy();
        copyIdField.setText(copy == null ? "" : copy.getCopyId());
        bookComboBox.setSelectedItem(copy == null ? null : copy.getBook());
        policyComboBox.setSelectedItem(copy == null ? CirculationPolicy.BORROWABLE : copy.getCirculationPolicy());
        PhysicalCondition condition = copy == null ? PhysicalCondition.GOOD : copy.getPhysicalCondition();
        // Existing lost copies can display their condition. Loss and recovery are circulation actions.
        conditionComboBox.setModel(new DefaultComboBoxModel<>(condition == PhysicalCondition.LOST
                ? new PhysicalCondition[] {PhysicalCondition.LOST}
                : new PhysicalCondition[] {PhysicalCondition.GOOD, PhysicalCondition.DAMAGED}));
        conditionComboBox.setSelectedItem(condition);
        updateControls();
    }

    private void clearForm() {
        copiesTable.clearSelection();
        showSelectedCopy();
    }

    private static String availability(CirculationPolicy policy, PhysicalCondition condition, boolean borrowed) {
        if (borrowed) {
            return "Borrowed";
        }
        return policy == CirculationPolicy.BORROWABLE && condition == PhysicalCondition.GOOD
                ? "Available" : "Unavailable";
    }

    private void showAvailability() {
        InventoryEntry entry = selectedCopy();
        if (entry != null) {
            BookCopy copy = entry.copy();
            availabilityField.setText(availability(copy.getCirculationPolicy(), copy.getPhysicalCondition(),
                    entry.activelyBorrowed()));
        } else {
            availabilityField.setText(bookComboBox.getSelectedItem() == null ? ""
                    : availability((CirculationPolicy) policyComboBox.getSelectedItem(),
                            (PhysicalCondition) conditionComboBox.getSelectedItem(), false));
        }
    }

    private void saveCopy(boolean updating) {
        InventoryEntry entry = selectedCopy();
        if (busy || updating != (entry != null) || (entry != null && entry.activelyBorrowed())) {
            return;
        }
        CirculationPolicy policy = (CirculationPolicy) policyComboBox.getSelectedItem();
        PhysicalCondition condition = (PhysicalCondition) conditionComboBox.getSelectedItem();
        if (updating) {
            runDatabaseTask(() -> copyDao.updateInventory(entry.copy(), policy, condition),
                    this::finishUpdate, "Could not update the book copy.");
            return;
        }

        String copyId = copyIdField.getText().strip();
        Book book = (Book) bookComboBox.getSelectedItem();
        if (copyId.isEmpty() || book == null) {
            showError("Enter a copy ID and select a book.");
            return;
        }
        if (copyId.codePointCount(0, copyId.length()) > 20) {
            showError("Copy ID must be 20 characters or fewer.");
            return;
        }
        BookCopy copy = new BookCopy(copyId, book, policy, condition);
        changeCopy(() -> copyDao.create(copy), "Book copy saved.", "Could not save the book copy.");
    }

    private void finishUpdate(InventoryUpdateResult result) {
        if (result == InventoryUpdateResult.UPDATED) {
            reloadAfterChange("Book copy updated.");
            return;
        }
        showError(switch (result) {
            case MISSING -> "This copy no longer exists.";
            case BORROWED -> "This copy is currently borrowed. Use the circulation workflow to process its loan.";
            case CHANGED -> "This copy changed after the list was loaded. Select it again to see the latest details.";
            case LOSS_WORKFLOW_REQUIRED -> "Use the loss or recovery workflow to change the condition of a lost copy.";
            case PENDING_OBLIGATION -> "Resolve the pending borrowing obligation before changing this copy's condition.";
            case UPDATED -> throw new IllegalStateException("The update already succeeded.");
        });
        refreshCopies(null);
    }

    private void deleteCopy() {
        InventoryEntry entry = selectedCopy();
        if (busy || entry == null) {
            return;
        }
        BookCopy copy = entry.copy();
        busy = true;
        updateControls();
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete copy " + copy.getCopyId() + " of " + copy.getBook().getTitle() + "?",
                "Delete Book Copy", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        busy = false;
        if (choice == JOptionPane.YES_OPTION) {
            changeCopy(() -> copyDao.delete(copy.getCopyId()),
                    "Book copy deleted.", "Could not delete the book copy.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    private void changeCopy(Callable<Boolean> change, String successMessage, String failureMessage) {
        runDatabaseTask(change, changed -> {
            if (changed) {
                reloadAfterChange(successMessage);
            } else {
                showError(failureMessage + " Refresh the list and check whether the copy still exists.");
            }
        }, failureMessage);
    }

    private void reloadAfterChange(String successMessage) {
        clearForm();
        copyTableModel.setRowCount(0);
        copies = List.of();
        refreshCopies(successMessage);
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
                    showError(failureMessage);
                    busy = false;
                } catch (ExecutionException exception) {
                    showError(databaseErrorMessage(exception.getCause(), failureMessage));
                    busy = false;
                } finally {
                    updateControls();
                    refreshIfRequested();
                }
            }
        }.execute();
    }

    private void refreshIfRequested() {
        if (!busy && refreshRequested && isShowing()) {
            refreshCopies(null);
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException exception) {
            return switch (exception.getErrorCode()) {
                case 1062 -> "A book copy with that ID already exists.";
                case 1451 -> "This copy has borrowing history and cannot be deleted.";
                case 1452 -> "The selected book no longer exists. Refresh and select a book again.";
                case 1406 -> "Copy ID must be 20 characters or fewer.";
                default -> failureMessage;
            };
        }
        return failureMessage;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Book Copies", JOptionPane.ERROR_MESSAGE);
    }

    private void updateControls() {
        InventoryEntry entry = selectedCopy();
        boolean selected = entry != null;
        boolean borrowed = selected && entry.activelyBorrowed();
        boolean lost = selected && entry.copy().getPhysicalCondition() == PhysicalCondition.LOST;
        boolean pending = selected && entry.pendingObligation();
        copyIdField.setEditable(!selected);
        copyIdField.setEnabled(!busy);
        bookComboBox.setEnabled(!busy && !selected && bookComboBox.getItemCount() > 0);
        policyComboBox.setEnabled(!busy && !borrowed);
        conditionComboBox.setEnabled(!busy && !borrowed && !lost && !pending);
        policyComboBox.setToolTipText(borrowed ? "This copy is currently borrowed." : null);
        conditionComboBox.setToolTipText(borrowed ? "This copy is currently borrowed."
                : lost ? "Lost copies require the loss or recovery workflow."
                : pending ? "This copy has a pending borrowing obligation." : null);
        copiesTable.setEnabled(!busy);
        searchField.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        clearButton.setEnabled(!busy);
        saveButton.setEnabled(!busy && !selected && bookComboBox.getSelectedItem() != null);
        updateButton.setEnabled(!busy && selected && !borrowed);
        deleteButton.setEnabled(!busy && selected);
        showAvailability();
    }

    /**
     * Initializes the form. This code is regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        copyFormPanel = new javax.swing.JPanel();
        copyIdLabel = new javax.swing.JLabel();
        copyIdField = new javax.swing.JTextField();
        bookLabel = new javax.swing.JLabel();
        bookComboBox = new javax.swing.JComboBox<>();
        policyLabel = new javax.swing.JLabel();
        policyComboBox = new javax.swing.JComboBox<>();
        conditionLabel = new javax.swing.JLabel();
        conditionComboBox = new javax.swing.JComboBox<>();
        availabilityLabel = new javax.swing.JLabel();
        availabilityField = new javax.swing.JTextField();
        saveButton = new javax.swing.JButton();
        updateButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        copyListPanel = new javax.swing.JPanel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        copiesScrollPane = new javax.swing.JScrollPane();
        copiesTable = new javax.swing.JTable();

        copyFormPanel.setName("copyFormPanel");
        copyListPanel.setName("copyListPanel");
        copiesTable.setName("copiesTable");
        copiesScrollPane.setName("copiesScrollPane");
        copyIdLabel.setName("copyIdLabel");
        copyIdField.setName("copyIdField");
        bookLabel.setName("bookLabel");
        bookComboBox.setName("bookComboBox");
        policyLabel.setName("policyLabel");
        policyComboBox.setName("policyComboBox");
        conditionLabel.setName("conditionLabel");
        conditionComboBox.setName("conditionComboBox");
        availabilityLabel.setName("availabilityLabel");
        availabilityField.setName("availabilityField");
        saveButton.setName("saveButton");
        updateButton.setName("updateButton");
        deleteButton.setName("deleteButton");
        clearButton.setName("clearButton");
        searchField.setName("searchField");
        searchButton.setName("searchButton");
        refreshButton.setName("refreshButton");

        setBackground(new java.awt.Color(244, 239, 226));

        copyFormPanel.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));

        copyIdLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        copyIdLabel.setText("Copy ID");

        bookLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        bookLabel.setText("Book");

        policyLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        policyLabel.setText("Circulation Policy");

        conditionLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        conditionLabel.setText("Physical Condition");

        availabilityLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        availabilityLabel.setText("Availability");

        availabilityField.setEditable(false);

        saveButton.setBackground(new java.awt.Color(14, 52, 83));
        saveButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        saveButton.setForeground(new java.awt.Color(255, 255, 255));
        saveButton.setText("Save");

        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");

        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");

        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");

        javax.swing.GroupLayout copyFormPanelLayout = new javax.swing.GroupLayout(copyFormPanel);
        copyFormPanel.setLayout(copyFormPanelLayout);
        copyFormPanelLayout.setHorizontalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyIdLabel)
                    .addComponent(copyIdField, 0, 300, Short.MAX_VALUE)
                    .addComponent(bookLabel)
                    .addComponent(bookComboBox, 0, 300, Short.MAX_VALUE)
                    .addComponent(policyLabel)
                    .addComponent(policyComboBox, 0, 300, Short.MAX_VALUE)
                    .addComponent(conditionLabel)
                    .addComponent(conditionComboBox, 0, 300, Short.MAX_VALUE)
                    .addComponent(availabilityLabel)
                    .addComponent(availabilityField, 0, 300, Short.MAX_VALUE)
                    .addGroup(copyFormPanelLayout.createSequentialGroup()
                        .addComponent(saveButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addContainerGap())
        );
        copyFormPanelLayout.setVerticalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addComponent(copyIdLabel)
                .addGap(0, 0, 0)
                .addComponent(copyIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addComponent(bookLabel)
                .addGap(0, 0, 0)
                .addComponent(bookComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addComponent(policyLabel)
                .addGap(0, 0, 0)
                .addComponent(policyComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addComponent(conditionLabel)
                .addGap(0, 0, 0)
                .addComponent(conditionComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(4, 4, 4)
                .addComponent(availabilityLabel)
                .addGap(0, 0, 0)
                .addComponent(availabilityField, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap())
        );

        searchField.setToolTipText("Search by copy ID, book ID, or book title");

        searchButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        searchButton.setText("Search");

        refreshButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        refreshButton.setText("Refresh");

        copiesTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        copiesTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Copy ID", "Book Title", "Circulation Policy", "Physical Condition", "Availability"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        copiesScrollPane.setViewportView(copiesTable);

        javax.swing.GroupLayout copyListPanelLayout = new javax.swing.GroupLayout(copyListPanel);
        copyListPanel.setLayout(copyListPanelLayout);
        copyListPanelLayout.setHorizontalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copiesScrollPane, 0, 534, Short.MAX_VALUE)
                    .addGroup(copyListPanelLayout.createSequentialGroup()
                        .addComponent(searchField, 0, 378, Short.MAX_VALUE)
                        .addGap(6, 6, 6)
                        .addComponent(searchButton)
                        .addGap(6, 6, 6)
                        .addComponent(refreshButton)))
                .addContainerGap())
        );
        copyListPanelLayout.setVerticalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addGroup(copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(6, 6, 6)
                .addComponent(copiesScrollPane, 0, 469, Short.MAX_VALUE)
                .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(6, 6, 6)
                .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addContainerGap())
        );
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JTextField availabilityField;
    private javax.swing.JLabel availabilityLabel;
    private javax.swing.JComboBox<Book> bookComboBox;
    private javax.swing.JLabel bookLabel;
    private javax.swing.JButton clearButton;
    private javax.swing.JComboBox<PhysicalCondition> conditionComboBox;
    private javax.swing.JLabel conditionLabel;
    private javax.swing.JScrollPane copiesScrollPane;
    private javax.swing.JTable copiesTable;
    private javax.swing.JPanel copyFormPanel;
    private javax.swing.JTextField copyIdField;
    private javax.swing.JLabel copyIdLabel;
    private javax.swing.JPanel copyListPanel;
    private javax.swing.JButton deleteButton;
    private javax.swing.JComboBox<CirculationPolicy> policyComboBox;
    private javax.swing.JLabel policyLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton saveButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JButton updateButton;
    // End of variables declaration//GEN-END:variables
}

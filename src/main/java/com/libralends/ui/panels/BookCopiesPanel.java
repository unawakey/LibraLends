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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.beans.Beans;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.RowSorter;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableRowSorter;

public class BookCopiesPanel extends javax.swing.JPanel {

    private static final String LOAD_FAILURE = "Could not load copies and book options. Try Refresh again.";

    private final BookCopyDao copyDao = new BookCopyDao();
    private final BookDao bookDao = new BookDao();
    private final DefaultTableModel copyTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<InventoryEntry> copies = List.of();
    private boolean busy;
    private boolean refreshRequested;

    public BookCopiesPanel() {
        initComponents();
        JButton[] actionButtons = {saveButton, updateButton, deleteButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        Color editableBackground = copyIdField.getBackground();
        copyIdField.addPropertyChangeListener("editable", event ->
                copyIdField.setBackground(copyIdField.isEditable() ? editableBackground : new Color(231, 229, 223)));
        copyTableModel = (DefaultTableModel) copiesTable.getModel();
        rowSorter = new TableRowSorter<>(copyTableModel);
        copiesTable.setRowSorter(rowSorter);
        int[] columnWidths = {85, 150, 107, 112, 85};
        for (int column = 0; column < columnWidths.length; column++) {
            copiesTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        configureTableHeader();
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
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshCopies();
            }
        });
        clearForm();
    }

    private void configureTableHeader() {
        JTable table = copiesTable;
        JScrollPane scrollPane = copiesScrollPane;
        scrollPane.setColumnHeaderView(table.getTableHeader());
        scrollPane.getViewport().setBackground(Color.WHITE);

        Color headerBackground = new Color(14, 52, 83);
        Border headerPadding = BorderFactory.createEmptyBorder(4, 5, 4, 5);
        Font headerFont = table.getFont().deriveFont(Font.BOLD);
        int headerHeight = table.getFontMetrics(headerFont).getHeight() + 8;
        table.getTableHeader().setPreferredSize(new Dimension(0, headerHeight));
        table.getTableHeader().setBackground(headerBackground);
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focused, row, column);
                setBackground(headerBackground);
                setForeground(Color.WHITE);
                setFont(headerFont);
                setBorder(headerPadding);
                setIcon(null);
                setHorizontalTextPosition(LEADING);

                List<? extends RowSorter.SortKey> keys =
                        table.getRowSorter() == null ? List.of() : table.getRowSorter().getSortKeys();
                if (!keys.isEmpty() && keys.getFirst().getColumn() == table.convertColumnIndexToModel(column)) {
                    String iconKey = switch (keys.getFirst().getSortOrder()) {
                        case ASCENDING -> "Table.ascendingSortIcon";
                        case DESCENDING -> "Table.descendingSortIcon";
                        case UNSORTED -> null;
                    };
                    Icon icon = iconKey == null ? null : UIManager.getIcon(iconKey);
                    int width = table.getColumnModel().getColumn(column).getWidth();
                    if (icon != null && getFontMetrics(headerFont).stringWidth(getText())
                            + 10 + getIconTextGap() + icon.getIconWidth() <= width) {
                        setIcon(icon);
                    }
                }
                return this;
            }
        });

        // Keep each column wide enough for its heading at the current font size.
        TableColumnModel columns = table.getColumnModel();
        FontMetrics metrics = table.getFontMetrics(headerFont);
        int minimumWidth = 0;
        for (int index = 0; index < columns.getColumnCount(); index++) {
            TableColumn column = columns.getColumn(index);
            int headerWidth = metrics.stringWidth(column.getHeaderValue().toString()) + 12;
            column.setMinWidth(headerWidth);
            minimumWidth += column.getMinWidth();
        }

        // Allow horizontal scrolling when the headings cannot fit.
        if (table.getAutoResizeMode() != JTable.AUTO_RESIZE_OFF) {
            int widthForHeaders = minimumWidth;
            scrollPane.getViewport().addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent event) {
                    int mode = scrollPane.getViewport().getWidth() < widthForHeaders
                            ? JTable.AUTO_RESIZE_OFF : JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS;
                    if (table.getAutoResizeMode() != mode) {
                        table.setAutoResizeMode(mode);
                    }
                }
            });
        }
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

    private static final class CopyData {
        private final List<InventoryEntry> copies;
        private final List<Book> books;

        CopyData(List<InventoryEntry> copies, List<Book> books) {
            this.copies = copies;
            this.books = books;
        }

        List<InventoryEntry> getCopies() {
            return copies;
        }

        List<Book> getBooks() {
            return books;
        }
    }

    private CopyData loadCopies() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            // Read the inventory and book choices from the same database snapshot.
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            CopyData data = new CopyData(copyDao.findInventory(connection), bookDao.findAll(connection));
            connection.commit();
            return data;
        }
    }

    private void refreshCopies() {
        refreshCopies(null);
    }

    private void refreshCopies(String successMessage) {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        busy = true;
        updateControls();
        String failureMessage = successMessage == null ? LOAD_FAILURE : successMessage + " " + LOAD_FAILURE;
        new SwingWorker<CopyData, Void>() {
            @Override
            protected CopyData doInBackground() throws SQLException {
                return loadCopies();
            }

            @Override
            protected void done() {
                try {
                    showCopies(get());
                    if (successMessage != null) {
                        JOptionPane.showMessageDialog(BookCopiesPanel.this, successMessage,
                                "Book Copies", JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(failureMessage);
                } catch (ExecutionException exception) {
                    showError(failureMessage);
                } finally {
                    finishTask();
                }
            }
        }.execute();
    }

    private void showCopies(CopyData data) {
        clearForm();
        copyTableModel.setRowCount(0);
        copies = data.getCopies();
        for (InventoryEntry entry : copies) {
            BookCopy copy = entry.copy();
            copyTableModel.addRow(new Object[] {
                copy.getCopyId(), copy.getBook().getTitle(), label(copy.getCirculationPolicy()),
                label(copy.getPhysicalCondition()), availability(copy.getCirculationPolicy(),
                        copy.getPhysicalCondition(), entry.activelyBorrowed())
            });
        }
        bookComboBox.setModel(new DefaultComboBoxModel<>(data.getBooks().toArray(new Book[0])));
        clearForm();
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
                        || pattern.matcher(copy.getBook().getBookId().toString()).find()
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

    private void addCopy() {
        if (busy || selectedCopy() != null) {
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
        CirculationPolicy policy = (CirculationPolicy) policyComboBox.getSelectedItem();
        PhysicalCondition condition = (PhysicalCondition) conditionComboBox.getSelectedItem();
        BookCopy copy = new BookCopy(copyId, book, policy, condition);
        saveCopyChange(() -> copyDao.create(copy), "Book copy saved.", "Could not save the book copy.");
    }

    private void updateCopy() {
        InventoryEntry entry = selectedCopy();
        if (busy || entry == null || entry.activelyBorrowed()) {
            return;
        }
        CirculationPolicy policy = (CirculationPolicy) policyComboBox.getSelectedItem();
        PhysicalCondition condition = (PhysicalCondition) conditionComboBox.getSelectedItem();
        updateInventory(entry.copy(), policy, condition);
    }

    private void updateInventory(BookCopy copy, CirculationPolicy policy, PhysicalCondition condition) {
        busy = true;
        updateControls();
        String failure = "Could not update the book copy.";
        new SwingWorker<InventoryUpdateResult, Void>() {
            @Override
            protected InventoryUpdateResult doInBackground() throws SQLException {
                return copyDao.updateInventory(copy, policy, condition);
            }

            @Override
            protected void done() {
                InventoryUpdateResult result;
                try {
                    result = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(failure);
                    finishTask();
                    return;
                } catch (ExecutionException exception) {
                    showError(databaseErrorMessage(exception.getCause(), failure));
                    finishTask();
                    return;
                }

                if (result == InventoryUpdateResult.UPDATED) {
                    reloadAfterChange("Book copy updated.");
                } else {
                    showError(inventoryRejection(result));
                    busy = false;
                    refreshCopies();
                }
            }
        }.execute();
    }

    private static String inventoryRejection(InventoryUpdateResult result) {
        return switch (result) {
            case UPDATED -> throw new IllegalArgumentException("The inventory update succeeded.");
            case MISSING -> "This copy no longer exists.";
            case BORROWED -> "This copy is currently borrowed. Use the circulation workflow to process its loan.";
            case CHANGED -> "This copy changed after the list was loaded. Select it again to see the latest details.";
            case LOSS_WORKFLOW_REQUIRED -> "Use the loss or recovery workflow to change the condition of a lost copy.";
            case PENDING_OBLIGATION -> "Resolve the pending borrowing obligation before changing this copy's condition.";
        };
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
            saveCopyChange(() -> copyDao.delete(copy.getCopyId()),
                    "Book copy deleted.", "Could not delete the book copy.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    private void saveCopyChange(Callable<Boolean> change, String successMessage, String failureMessage) {
        busy = true;
        updateControls();
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                return change.call();
            }

            @Override
            protected void done() {
                try {
                    if (get()) {
                        reloadAfterChange(successMessage);
                        return;
                    }
                    showError(failureMessage + " Refresh the list and check whether the copy still exists.");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(failureMessage);
                } catch (ExecutionException exception) {
                    showError(databaseErrorMessage(exception.getCause(), failureMessage));
                }
                finishTask();
            }
        }.execute();
    }

    private void reloadAfterChange(String successMessage) {
        // A successful write makes the old table rows stale, even if the reload fails.
        clearForm();
        copyTableModel.setRowCount(0);
        copies = List.of();
        busy = false;
        refreshCopies(successMessage);
    }

    private void finishTask() {
        busy = false;
        updateControls();
        refreshIfRequested();
    }

    private void refreshIfRequested() {
        if (!busy && refreshRequested && isShowing()) {
            refreshCopies();
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException) {
            SQLException exception = (SQLException) cause;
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
        String conditionHelp = null;
        if (borrowed) {
            conditionHelp = "This copy is currently borrowed.";
        } else if (lost) {
            conditionHelp = "Lost copies require the loss or recovery workflow.";
        } else if (pending) {
            conditionHelp = "This copy has a pending borrowing obligation.";
        }
        conditionComboBox.setToolTipText(conditionHelp);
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
        copyInformationLabel = new javax.swing.JLabel();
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

        copyInformationLabel.setText("Copy Information");
        copyInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        copyInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        copyFormPanel.setName("copyFormPanel");
        copyListPanel.setName("copyListPanel");
        copiesTable.setName("copiesTable");
        copiesScrollPane.setName("copiesScrollPane");
        copyIdLabel.setName("copyIdLabel");
        copyIdField.setName("copyIdField");
        copyIdField.setFont(new java.awt.Font("Serif", 0, 14));
        copyIdField.setForeground(new java.awt.Color(20, 35, 55));
        bookLabel.setName("bookLabel");
        bookComboBox.setName("bookComboBox");
        bookComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        bookComboBox.setForeground(new java.awt.Color(20, 35, 55));
        bookComboBox.addActionListener(this::bookComboBoxActionPerformed);
        policyLabel.setName("policyLabel");
        policyComboBox.setName("policyComboBox");
        policyComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        policyComboBox.setForeground(new java.awt.Color(20, 35, 55));
        policyComboBox.addActionListener(this::policyComboBoxActionPerformed);
        conditionLabel.setName("conditionLabel");
        conditionComboBox.setName("conditionComboBox");
        conditionComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        conditionComboBox.setForeground(new java.awt.Color(20, 35, 55));
        conditionComboBox.addActionListener(this::conditionComboBoxActionPerformed);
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

        copyFormPanel.setBackground(new java.awt.Color(245, 241, 232));
        copyFormPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        copyIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        copyIdLabel.setText("Copy ID");
        copyIdLabel.setForeground(new java.awt.Color(20, 35, 55));

        bookLabel.setFont(new java.awt.Font("Serif", 0, 15));
        bookLabel.setText("Book");
        bookLabel.setForeground(new java.awt.Color(20, 35, 55));

        policyLabel.setFont(new java.awt.Font("Serif", 0, 15));
        policyLabel.setText("Circulation Policy");
        policyLabel.setForeground(new java.awt.Color(20, 35, 55));

        conditionLabel.setFont(new java.awt.Font("Serif", 0, 15));
        conditionLabel.setText("Physical Condition");
        conditionLabel.setForeground(new java.awt.Color(20, 35, 55));

        availabilityLabel.setFont(new java.awt.Font("Serif", 0, 15));
        availabilityLabel.setText("Availability");
        availabilityLabel.setForeground(new java.awt.Color(20, 35, 55));

        availabilityField.setEditable(false);
        availabilityField.setFont(new java.awt.Font("Serif", 0, 14));
        availabilityField.setForeground(new java.awt.Color(20, 35, 55));
        availabilityField.setBackground(new java.awt.Color(231, 229, 223));

        saveButton.setBackground(new java.awt.Color(26, 112, 107));
        saveButton.setFont(new java.awt.Font("Serif", 1, 13));
        saveButton.setForeground(new java.awt.Color(255, 255, 255));
        saveButton.setText("Save");
        saveButton.addActionListener(this::saveButtonActionPerformed);

        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 1, 13));
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");
        updateButton.addActionListener(this::updateButtonActionPerformed);

        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 1, 13));
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");
        deleteButton.addActionListener(this::deleteButtonActionPerformed);

        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");
        clearButton.addActionListener(this::clearButtonActionPerformed);

        javax.swing.GroupLayout copyFormPanelLayout = new javax.swing.GroupLayout(copyFormPanel);
        copyFormPanel.setLayout(copyFormPanelLayout);
        copyFormPanelLayout.setHorizontalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyInformationLabel)
                    .addGroup(copyFormPanelLayout.createSequentialGroup()
                        .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(copyIdLabel)
                            .addComponent(bookLabel)
                            .addComponent(policyLabel)
                            .addComponent(conditionLabel)
                            .addComponent(availabilityLabel))
                        .addGap(10, 10, 10)
                        .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(copyIdField, 135, 176, Short.MAX_VALUE)
                            .addComponent(bookComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(policyComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(conditionComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(availabilityField, 135, 176, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        copyFormPanelLayout.setVerticalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(copyInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(copyIdLabel)
                    .addComponent(copyIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookLabel)
                    .addComponent(bookComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(policyLabel)
                    .addComponent(policyComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(conditionLabel)
                    .addComponent(conditionComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(availabilityLabel)
                    .addComponent(availabilityField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        searchField.setToolTipText("Search by copy ID, book ID, or book title");
        searchField.setFont(new java.awt.Font("Serif", 0, 14));
        searchField.addActionListener(this::searchFieldActionPerformed);

        searchButton.setFont(new java.awt.Font("Serif", 1, 13));
        searchButton.setText("Search");
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.setForeground(new java.awt.Color(255, 255, 255));
        searchButton.addActionListener(this::searchButtonActionPerformed);

        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setText("Refresh");
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.addActionListener(this::refreshButtonActionPerformed);

        copiesScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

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
        copiesTable.setBackground(java.awt.Color.WHITE);
        copiesTable.setForeground(new java.awt.Color(20, 35, 55));
        copiesTable.setFillsViewportHeight(true);
        copiesTable.setGridColor(new java.awt.Color(231, 229, 223));
        copiesTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        copiesTable.setRowHeight(25);
        copiesTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        copiesTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        copiesTable.setShowHorizontalLines(true);
        copiesTable.setShowVerticalLines(false);
        copiesScrollPane.setViewportView(copiesTable);

        copyListPanel.setOpaque(false);

        javax.swing.GroupLayout copyListPanelLayout = new javax.swing.GroupLayout(copyListPanel);
        copyListPanel.setLayout(copyListPanelLayout);
        copyListPanelLayout.setHorizontalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(copiesScrollPane, 0, 460, Short.MAX_VALUE)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addComponent(searchField, 65, 190, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        copyListPanelLayout.setVerticalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addGroup(copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(copiesScrollPane, 64, 270, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(saveButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(10, 10, 10)
                .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(10, 10, 10))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(8, 8, 8)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(10, 10, 10))
        );
    }// </editor-fold>//GEN-END:initComponents

    private void bookComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_bookComboBoxActionPerformed
        updateControls();
    }//GEN-LAST:event_bookComboBoxActionPerformed

    private void policyComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_policyComboBoxActionPerformed
        showAvailability();
    }//GEN-LAST:event_policyComboBoxActionPerformed

    private void conditionComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_conditionComboBoxActionPerformed
        showAvailability();
    }//GEN-LAST:event_conditionComboBoxActionPerformed

    private void saveButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_saveButtonActionPerformed
        addCopy();
    }//GEN-LAST:event_saveButtonActionPerformed

    private void updateButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_updateButtonActionPerformed
        updateCopy();
    }//GEN-LAST:event_updateButtonActionPerformed

    private void deleteButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_deleteButtonActionPerformed
        deleteCopy();
    }//GEN-LAST:event_deleteButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearForm();
    }//GEN-LAST:event_clearButtonActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        searchCopies();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        searchCopies();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        searchField.setText("");
        searchCopies();
        refreshCopies();
    }//GEN-LAST:event_refreshButtonActionPerformed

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
    private javax.swing.JLabel copyInformationLabel;
    // End of variables declaration//GEN-END:variables
}

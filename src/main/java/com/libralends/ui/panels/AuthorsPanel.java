/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.AuthorDao;
import com.libralends.model.Author;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.beans.Beans;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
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

public class AuthorsPanel extends javax.swing.JPanel {

    private static final String LOAD_FAILURE = "Could not load authors. Try Refresh again.";

    private final AuthorDao authorDao = new AuthorDao();
    private final DefaultTableModel authorTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<Author> authors = List.of();
    private boolean busy;
    private boolean refreshRequested;

    public AuthorsPanel() {
        initComponents();
        JButton[] actionButtons = {saveButton, updateButton, deleteButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        authorTableModel = (DefaultTableModel) authorsTable.getModel();
        rowSorter = new TableRowSorter<>(authorTableModel);
        authorsTable.setRowSorter(rowSorter);
        authorsTable.getColumnModel().getColumn(0).setPreferredWidth(86);
        authorsTable.getColumnModel().getColumn(1).setPreferredWidth(132);
        configureTableHeader();
        authorsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        authorsTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedAuthor();
            }
        });

        authorIdLabel.setLabelFor(authorIdField);
        firstNameLabel.setLabelFor(firstNameField);
        lastNameLabel.setLabelFor(lastNameField);
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshAuthors();
            }
        });
        updateControls();
    }

    private void configureTableHeader() {
        JTable table = authorsTable;
        JScrollPane scrollPane = authorsScrollPane;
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

    private void refreshAuthors() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        runAuthorTask(null, null, null);
    }

    private void showAuthors(List<Author> loadedAuthors) {
        clearForm();
        authorTableModel.setRowCount(0);
        authors = loadedAuthors;
        for (Author author : authors) {
            authorTableModel.addRow(new Object[] {author.getAuthorId(), author.getFullName()});
        }
    }

    private void searchAuthors() {
        String query = searchField.getText().strip();
        rowSorter.setRowFilter(query.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + Pattern.quote(query), 0, 1));
    }

    private Author selectedAuthor() {
        int viewRow = authorsTable.getSelectedRow();
        return viewRow < 0 ? null : authors.get(authorsTable.convertRowIndexToModel(viewRow));
    }

    private void showSelectedAuthor() {
        Author author = selectedAuthor();
        authorIdField.setText(author == null ? "Auto-generated" : author.getAuthorId().toString());
        firstNameField.setText(author == null ? "" : author.getFirstName());
        lastNameField.setText(author == null ? "" : author.getLastName());
        updateControls();
    }

    private void clearForm() {
        authorsTable.clearSelection();
        showSelectedAuthor();
    }

    private void addAuthor() {
        if (busy || selectedAuthor() != null) {
            return;
        }
        Author author = readAuthorForm(null);
        if (author != null) {
            runAuthorTask(() -> {
                authorDao.create(author);
                return true;
            }, "Author saved.", "Could not save the author.");
        }
    }

    private void updateAuthor() {
        Author selected = selectedAuthor();
        if (busy || selected == null) {
            return;
        }
        Author author = readAuthorForm(selected.getAuthorId());
        if (author != null) {
            runAuthorTask(() -> authorDao.update(author), "Author updated.", "Could not update the author.");
        }
    }

    private Author readAuthorForm(Integer authorId) {
        String firstName = firstNameField.getText().strip();
        String lastName = lastNameField.getText().strip();
        if (firstName.isBlank() || lastName.isBlank()) {
            showError("Enter a first name and last name.");
            return null;
        }
        if (firstName.codePointCount(0, firstName.length()) > 50
                || lastName.codePointCount(0, lastName.length()) > 50) {
            showError("First and last names must each be 50 characters or fewer.");
            return null;
        }

        return new Author(authorId, firstName, lastName);
    }

    private void deleteAuthor() {
        Author author = selectedAuthor();
        if (busy || author == null) {
            return;
        }

        busy = true;
        updateControls();
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete " + author.getFullName() + " (" + author.getAuthorId() + ")?",
                "Delete Author", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        busy = false;
        if (choice == JOptionPane.YES_OPTION) {
            runAuthorTask(() -> authorDao.delete(author.getAuthorId()),
                    "Author deleted.", "Could not delete the author.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    // A refresh only reads the list. Save, Update and Delete write before reading it.
    private void runAuthorTask(Callable<Boolean> change, String successMessage, String failureMessage) {
        busy = true;
        updateControls();
        new SwingWorker<List<Author>, Void>() {
            private boolean changed;

            @Override
            protected List<Author> doInBackground() throws Exception {
                if (change != null) {
                    changed = change.call();
                    if (!changed) {
                        return null;
                    }
                }
                return authorDao.findAll();
            }

            @Override
            protected void done() {
                try {
                    List<Author> loadedAuthors = get();
                    if (change != null && !changed) {
                        showError(failureMessage + " Refresh the list and check whether the author still exists.");
                        return;
                    }
                    showAuthors(loadedAuthors);
                    if (changed) {
                        JOptionPane.showMessageDialog(AuthorsPanel.this, successMessage,
                                "Authors", JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showTaskError(exception);
                } catch (ExecutionException exception) {
                    showTaskError(exception.getCause());
                } finally {
                    busy = false;
                    updateControls();
                    refreshIfRequested();
                }
            }

            private void showTaskError(Throwable cause) {
                if (changed) {
                    showAuthors(List.of());
                    showError(successMessage + " " + LOAD_FAILURE);
                } else if (change == null) {
                    showError(LOAD_FAILURE);
                } else {
                    showError(databaseErrorMessage(cause, failureMessage));
                }
            }
        }.execute();
    }

    private void refreshIfRequested() {
        if (!busy && refreshRequested && isShowing()) {
            refreshAuthors();
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException) {
            SQLException exception = (SQLException) cause;
            return switch (exception.getErrorCode()) {
                case 1451 -> "This author is associated with existing books and cannot be deleted.";
                case 1406 -> "One or more fields are too long. Shorten the values and try again.";
                default -> failureMessage;
            };
        }
        return failureMessage;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Authors", JOptionPane.ERROR_MESSAGE);
    }

    private void updateControls() {
        boolean selected = authorsTable.getSelectedRow() >= 0;
        authorIdField.setEnabled(!busy);
        firstNameField.setEnabled(!busy);
        lastNameField.setEnabled(!busy);
        authorsTable.setEnabled(!busy);
        searchField.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        clearButton.setEnabled(!busy);
        saveButton.setEnabled(!busy && !selected);
        updateButton.setEnabled(!busy && selected);
        deleteButton.setEnabled(!busy && selected);
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        authorFormPanel = new javax.swing.JPanel();
        authorInformationLabel = new javax.swing.JLabel();
        authorIdField = new javax.swing.JTextField();
        firstNameField = new javax.swing.JTextField();
        lastNameField = new javax.swing.JTextField();
        authorIdLabel = new javax.swing.JLabel();
        firstNameLabel = new javax.swing.JLabel();
        lastNameLabel = new javax.swing.JLabel();
        saveButton = new javax.swing.JButton();
        updateButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        authorListPanel = new javax.swing.JPanel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        authorsScrollPane = new javax.swing.JScrollPane();
        authorsTable = new javax.swing.JTable();

        lastNameField.setFont(new java.awt.Font("Serif", 0, 14));
        lastNameField.setForeground(new java.awt.Color(20, 35, 55));
        firstNameField.setFont(new java.awt.Font("Serif", 0, 14));
        firstNameField.setForeground(new java.awt.Color(20, 35, 55));
        authorIdField.setEditable(false);
        authorIdField.setText("Auto-generated");
        authorIdField.setFont(new java.awt.Font("Serif", 0, 14));
        authorIdField.setForeground(new java.awt.Color(20, 35, 55));
        authorIdField.setBackground(new java.awt.Color(231, 229, 223));
        authorInformationLabel.setText("Author Information");
        authorInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        authorInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        setBackground(new java.awt.Color(244, 239, 226));

        authorFormPanel.setBackground(new java.awt.Color(245, 241, 232));
        authorFormPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        authorIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        authorIdLabel.setText("Author ID");
        authorIdLabel.setForeground(new java.awt.Color(20, 35, 55));

        firstNameLabel.setFont(new java.awt.Font("Serif", 0, 15));
        firstNameLabel.setText("First Name");
        firstNameLabel.setForeground(new java.awt.Color(20, 35, 55));

        lastNameLabel.setFont(new java.awt.Font("Serif", 0, 15));
        lastNameLabel.setText("Last Name");
        lastNameLabel.setForeground(new java.awt.Color(20, 35, 55));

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

        javax.swing.GroupLayout authorFormPanelLayout = new javax.swing.GroupLayout(authorFormPanel);
        authorFormPanel.setLayout(authorFormPanelLayout);
        authorFormPanelLayout.setHorizontalGroup(
            authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(authorFormPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(authorInformationLabel)
                    .addGroup(authorFormPanelLayout.createSequentialGroup()
                        .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(authorIdLabel)
                            .addComponent(firstNameLabel)
                            .addComponent(lastNameLabel))
                        .addGap(10, 10, 10)
                        .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(authorIdField, 135, 176, Short.MAX_VALUE)
                            .addComponent(firstNameField, 135, 176, Short.MAX_VALUE)
                            .addComponent(lastNameField, 135, 176, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        authorFormPanelLayout.setVerticalGroup(
            authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(authorFormPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(authorInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(authorIdLabel)
                    .addComponent(authorIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(firstNameLabel)
                    .addComponent(firstNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(authorFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lastNameLabel)
                    .addComponent(lastNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        searchField.setToolTipText("Search by author ID or name");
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

        authorsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        authorsTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        authorsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Author ID", "Full Name"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit[columnIndex];
            }
        });
        authorsTable.setBackground(java.awt.Color.WHITE);
        authorsTable.setForeground(new java.awt.Color(20, 35, 55));
        authorsTable.setFillsViewportHeight(true);
        authorsTable.setGridColor(new java.awt.Color(231, 229, 223));
        authorsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        authorsTable.setRowHeight(25);
        authorsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        authorsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        authorsTable.setShowHorizontalLines(true);
        authorsTable.setShowVerticalLines(false);
        authorsScrollPane.setViewportView(authorsTable);

        authorListPanel.setOpaque(false);

        javax.swing.GroupLayout authorListPanelLayout = new javax.swing.GroupLayout(authorListPanel);
        authorListPanel.setLayout(authorListPanelLayout);
        authorListPanelLayout.setHorizontalGroup(
            authorListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(authorsScrollPane, 0, 460, Short.MAX_VALUE)
            .addGroup(authorListPanelLayout.createSequentialGroup()
                .addComponent(searchField, 65, 190, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        authorListPanelLayout.setVerticalGroup(
            authorListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(authorListPanelLayout.createSequentialGroup()
                .addGroup(authorListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(authorsScrollPane, 64, 270, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(authorFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(saveButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(10, 10, 10)
                .addComponent(authorListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(10, 10, 10))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(authorFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(8, 8, 8)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addComponent(authorListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(10, 10, 10))
        );
    }// </editor-fold>//GEN-END:initComponents

    private void saveButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_saveButtonActionPerformed
        addAuthor();
    }//GEN-LAST:event_saveButtonActionPerformed

    private void updateButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_updateButtonActionPerformed
        updateAuthor();
    }//GEN-LAST:event_updateButtonActionPerformed

    private void deleteButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_deleteButtonActionPerformed
        deleteAuthor();
    }//GEN-LAST:event_deleteButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearForm();
    }//GEN-LAST:event_clearButtonActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        searchAuthors();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        searchAuthors();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        searchField.setText("");
        searchAuthors();
        refreshAuthors();
    }//GEN-LAST:event_refreshButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton saveButton;
    private javax.swing.JButton clearButton;
    private javax.swing.JButton deleteButton;
    private javax.swing.JTextField firstNameField;
    private javax.swing.JLabel firstNameLabel;
    private javax.swing.JTextField lastNameField;
    private javax.swing.JLabel lastNameLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JPanel authorFormPanel;
    private javax.swing.JTextField authorIdField;
    private javax.swing.JLabel authorIdLabel;
    private javax.swing.JPanel authorListPanel;
    private javax.swing.JScrollPane authorsScrollPane;
    private javax.swing.JTable authorsTable;
    private javax.swing.JButton updateButton;
    private javax.swing.JLabel authorInformationLabel;
    // End of variables declaration//GEN-END:variables
}

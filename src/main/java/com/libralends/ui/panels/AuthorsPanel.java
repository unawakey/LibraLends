/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.AuthorDao;
import com.libralends.model.Author;
import com.libralends.ui.UiStyle;
import java.awt.event.HierarchyEvent;
import java.beans.Beans;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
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
        UiStyle.buttonContrast(saveButton, updateButton, deleteButton, clearButton, searchButton, refreshButton);
        UiStyle.readOnlyAppearance(authorIdField);
        authorTableModel = (DefaultTableModel) authorsTable.getModel();
        rowSorter = new TableRowSorter<>(authorTableModel);
        authorsTable.setRowSorter(rowSorter);
        authorsTable.getColumnModel().getColumn(0).setPreferredWidth(86);
        authorsTable.getColumnModel().getColumn(1).setPreferredWidth(132);
        UiStyle.table(authorsTable, authorsScrollPane);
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

        saveButton.addActionListener(event -> saveAuthor(false));
        updateButton.addActionListener(event -> saveAuthor(true));
        deleteButton.addActionListener(event -> deleteAuthor());
        clearButton.addActionListener(event -> clearForm());
        searchButton.addActionListener(event -> searchAuthors());
        searchField.addActionListener(event -> searchAuthors());
        refreshButton.addActionListener(event -> {
            searchField.setText("");
            searchAuthors();
            refreshAuthors();
        });
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshAuthors();
            }
        });
        updateControls();
    }

    private void refreshAuthors() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        loadAuthors(null, null, null);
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
        authorIdField.setText(author == null ? "" : author.getAuthorId());
        firstNameField.setText(author == null ? "" : author.getFirstName());
        lastNameField.setText(author == null ? "" : author.getLastName());
        updateControls();
    }

    private void clearForm() {
        authorsTable.clearSelection();
        showSelectedAuthor();
    }

    private void saveAuthor(boolean updating) {
        Author selected = selectedAuthor();
        if (busy || updating != (selected != null)) {
            return;
        }

        String authorId = updating ? selected.getAuthorId() : authorIdField.getText().strip();
        String firstName = firstNameField.getText().strip();
        String lastName = lastNameField.getText().strip();
        if (authorId.isBlank() || firstName.isBlank() || lastName.isBlank()) {
            showError("Enter an author ID, first name, and last name.");
            return;
        }
        if (authorId.codePointCount(0, authorId.length()) > 20) {
            showError("Author ID must be 20 characters or fewer.");
            return;
        }
        if (firstName.codePointCount(0, firstName.length()) > 50
                || lastName.codePointCount(0, lastName.length()) > 50) {
            showError("First and last names must each be 50 characters or fewer.");
            return;
        }

        Author author = new Author(authorId, firstName, lastName);
        if (updating) {
            loadAuthors(() -> authorDao.update(author), "Author updated.", "Could not update the author.");
        } else {
            loadAuthors(() -> authorDao.create(author), "Author saved.", "Could not save the author.");
        }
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
            loadAuthors(() -> authorDao.delete(author.getAuthorId()),
                    "Author deleted.", "Could not delete the author.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    // A refresh only reads the list. Save, Update and Delete write before reading it.
    private void loadAuthors(Callable<Boolean> change, String successMessage, String failureMessage) {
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
        if (cause instanceof SQLException exception) {
            return switch (exception.getErrorCode()) {
                // MySQL duplicate key, restricted parent deletion, and value too long.
                case 1062 -> "An author with that ID already exists.";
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
        authorIdField.setEditable(!selected);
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
        authorIdField.setFont(new java.awt.Font("Serif", 0, 14));
        authorIdField.setForeground(new java.awt.Color(20, 35, 55));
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

        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 1, 13));
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");

        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 1, 13));
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");

        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");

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

        searchButton.setFont(new java.awt.Font("Serif", 1, 13));
        searchButton.setText("Search");
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.setForeground(new java.awt.Color(255, 255, 255));

        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setText("Refresh");
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));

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

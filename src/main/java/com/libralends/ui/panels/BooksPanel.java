/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.AuthorDao;
import com.libralends.dao.BookDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.Author;
import com.libralends.model.Book;
import java.awt.event.HierarchyEvent;
import java.beans.Beans;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BooksPanel extends javax.swing.JPanel {

    private final BookDao bookDao = new BookDao();
    private final AuthorDao authorDao = new AuthorDao();
    private final DefaultListModel<Author> selectedAuthors = new DefaultListModel<>();
    private final DefaultTableModel bookTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private List<Book> books = List.of();
    private boolean busy;
    private boolean refreshRequested;

    public BooksPanel() {
        initComponents();
        bookTableModel = (DefaultTableModel) booksTable.getModel();
        rowSorter = new TableRowSorter<>(bookTableModel);
        booksTable.setRowSorter(rowSorter);
        int[] columnWidths = {65, 135, 175, 95, 80};
        for (int column = 0; column < columnWidths.length; column++) {
            booksTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        booksTable.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                super.setValue(value);
                setToolTipText(getText());
            }
        });
        booksTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        booksTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedBook();
            }
        });

        selectedAuthorsList.setModel(selectedAuthors);
        selectedAuthorsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        selectedAuthorsList.addListSelectionListener(event -> updateControls());
        authorComboBox.addActionListener(event -> updateControls());
        addAuthorButton.addActionListener(event -> addSelectedAuthor());
        removeAuthorButton.addActionListener(event -> removeSelectedAuthor());

        bookIdLabel.setLabelFor(bookIdField);
        bookTitleLabel.setLabelFor(bookTitleField);
        isbnLabel.setLabelFor(isbnField);
        genreLabel.setLabelFor(genreComboBox);
        authorsLabel.setLabelFor(authorComboBox);
        selectedAuthorsList.getAccessibleContext().setAccessibleName("Selected authors");
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        saveButton.addActionListener(event -> saveBook(false));
        updateButton.addActionListener(event -> saveBook(true));
        deleteButton.addActionListener(event -> deleteBook());
        clearButton.addActionListener(event -> clearForm());
        searchButton.addActionListener(event -> searchBooks());
        searchField.addActionListener(event -> searchBooks());
        refreshButton.addActionListener(event -> refreshBooks(null));
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshBooks(null);
            }
        });
        updateControls();
    }

    private record BookData(List<Book> books, List<Author> authors) {
    }

    private BookData loadBooks() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new BookData(bookDao.findAll(connection), authorDao.findAll(connection));
        }
    }

    private void refreshBooks(String successMessage) {
        if (busy) {
            refreshRequested = true;
            return;
        }

        refreshRequested = false;
        String failureMessage = "Could not load books and author options. Try Refresh again.";
        if (successMessage != null) {
            failureMessage = successMessage + " " + failureMessage;
        }
        runDatabaseTask(this::loadBooks, data -> {
            showBooks(data.books());
            String[] genres = books.stream().map(Book::getGenre).distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER).toArray(String[]::new);
            genreComboBox.setModel(new DefaultComboBoxModel<>(genres));
            genreComboBox.setSelectedItem(null);
            authorComboBox.setModel(new DefaultComboBoxModel<>(data.authors().toArray(Author[]::new)));
            authorComboBox.setSelectedItem(null);
            if (successMessage != null) {
                JOptionPane.showMessageDialog(this, successMessage, "Books", JOptionPane.INFORMATION_MESSAGE);
            }
        }, failureMessage);
    }

    private void showBooks(List<Book> loadedBooks) {
        clearForm();
        bookTableModel.setRowCount(0);
        books = loadedBooks;
        for (Book book : books) {
            String authorNames = book.getAuthors().stream().map(Author::getFullName)
                    .collect(Collectors.joining(", "));
            bookTableModel.addRow(new Object[] {
                book.getBookId(), book.getTitle(), authorNames, book.getIsbn(), book.getGenre()
            });
        }
    }

    private void searchBooks() {
        if (busy) {
            return;
        }
        String query = searchField.getText().strip();
        rowSorter.setRowFilter(query.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + Pattern.quote(query), 0, 1, 2, 3));
    }

    private Book selectedBook() {
        int viewRow = booksTable.getSelectedRow();
        return viewRow < 0 ? null : books.get(booksTable.convertRowIndexToModel(viewRow));
    }

    private void showSelectedBook() {
        Book book = selectedBook();
        bookIdField.setText(book == null ? "" : book.getBookId());
        bookTitleField.setText(book == null ? "" : book.getTitle());
        isbnField.setText(book == null ? "" : book.getIsbn());
        genreComboBox.setSelectedItem(book == null ? null : book.getGenre());
        genreComboBox.getEditor().setItem(book == null ? "" : book.getGenre());
        selectedAuthors.clear();
        if (book != null) {
            selectedAuthors.addAll(book.getAuthors());
        }
        authorComboBox.setSelectedItem(null);
        updateControls();
    }

    private void clearForm() {
        booksTable.clearSelection();
        showSelectedBook();
    }

    private Author availableAuthor() {
        return (Author) authorComboBox.getSelectedItem();
    }

    private void addSelectedAuthor() {
        Author author = availableAuthor();
        if (!busy && author != null && !selectedAuthors.contains(author)) {
            selectedAuthors.addElement(author);
            selectedAuthorsList.setSelectedIndex(selectedAuthors.size() - 1);
            selectedAuthorsList.ensureIndexIsVisible(selectedAuthors.size() - 1);
            updateControls();
        }
    }

    private void removeSelectedAuthor() {
        int index = selectedAuthorsList.getSelectedIndex();
        if (!busy && index >= 0) {
            selectedAuthors.remove(index);
            updateControls();
        }
    }

    private void saveBook(boolean updating) {
        Book selected = selectedBook();
        if (busy || updating != (selected != null)) {
            return;
        }

        String bookId = updating ? selected.getBookId() : bookIdField.getText().strip();
        String title = bookTitleField.getText().strip();
        String isbn = isbnField.getText().strip();
        String genre = ((String) genreComboBox.getEditor().getItem()).strip();
        if (bookId.isEmpty() || title.isEmpty() || genre.isEmpty()) {
            showError("Enter a book ID, title, and genre.");
            return;
        }
        if (selectedAuthors.isEmpty()) {
            showError("Add at least one author to the book.");
            return;
        }
        if (exceedsLength(bookId, 20) || exceedsLength(title, 150)
                || exceedsLength(isbn, 17) || exceedsLength(genre, 50)) {
            showError("Maximum lengths are 20 characters for Book ID, 150 for Title, "
                    + "17 for ISBN, and 50 for Genre.");
            return;
        }

        Book book = new Book(bookId, title, isbn.isEmpty() ? null : isbn, genre,
                Collections.list(selectedAuthors.elements()));
        changeBook(() -> updating ? bookDao.update(book) : bookDao.create(book),
                updating ? "Book updated." : "Book saved.",
                updating ? "Could not update the book." : "Could not save the book.");
    }

    private static boolean exceedsLength(String value, int maximum) {
        return value.codePointCount(0, value.length()) > maximum;
    }

    private void deleteBook() {
        Book book = selectedBook();
        if (busy || book == null) {
            return;
        }

        busy = true;
        updateControls();
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete " + book.getTitle() + " (" + book.getBookId() + ")?",
                "Delete Book", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        busy = false;
        if (choice == JOptionPane.YES_OPTION) {
            changeBook(() -> bookDao.delete(book.getBookId()),
                    "Book deleted.", "Could not delete the book.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    private void changeBook(Callable<Boolean> change, String successMessage, String failureMessage) {
        runDatabaseTask(change, changed -> {
            if (changed) {
                showBooks(List.of());
                refreshBooks(successMessage);
            } else {
                showError(failureMessage + " Refresh the list and check whether the book still exists.");
            }
        }, failureMessage);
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
            refreshBooks(null);
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException exception) {
            return switch (exception.getErrorCode()) {
                case 1062 -> "A book with that ID already exists.";
                case 1451 -> "This book has physical copies and cannot be deleted.";
                case 1452 -> "A selected author is no longer available. Refresh and select the authors again.";
                case 1406 -> "One or more fields are too long. Shorten the values and try again.";
                default -> failureMessage;
            };
        }
        return failureMessage;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Books", JOptionPane.ERROR_MESSAGE);
    }

    private void updateControls() {
        boolean selected = booksTable.getSelectedRow() >= 0;
        Author author = availableAuthor();
        bookIdField.setEditable(!selected);
        bookIdField.setEnabled(!busy);
        bookTitleField.setEnabled(!busy);
        isbnField.setEnabled(!busy);
        genreComboBox.setEnabled(!busy);
        authorComboBox.setEnabled(!busy && authorComboBox.getItemCount() > 0);
        addAuthorButton.setEnabled(!busy && author != null && !selectedAuthors.contains(author));
        selectedAuthorsList.setEnabled(!busy);
        removeAuthorButton.setEnabled(!busy && selectedAuthorsList.getSelectedIndex() >= 0);
        booksTable.setEnabled(!busy);
        searchField.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        clearButton.setEnabled(!busy);
        saveButton.setEnabled(!busy && !selected);
        updateButton.setEnabled(!busy && selected);
        deleteButton.setEnabled(!busy && selected);
    }

    /**
     * Initializes the form. This code is regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        bookFormPanel = new javax.swing.JPanel();
        bookInformationLabel = new javax.swing.JLabel();
        bookIdLabel = new javax.swing.JLabel();
        bookIdField = new javax.swing.JTextField();
        bookTitleLabel = new javax.swing.JLabel();
        bookTitleField = new javax.swing.JTextField();
        isbnLabel = new javax.swing.JLabel();
        isbnField = new javax.swing.JTextField();
        genreLabel = new javax.swing.JLabel();
        genreComboBox = new javax.swing.JComboBox<>();
        authorsLabel = new javax.swing.JLabel();
        authorComboBox = new javax.swing.JComboBox<>();
        addAuthorButton = new javax.swing.JButton();
        selectedAuthorsScrollPane = new javax.swing.JScrollPane();
        selectedAuthorsList = new javax.swing.JList<>();
        removeAuthorButton = new javax.swing.JButton();
        saveButton = new javax.swing.JButton();
        updateButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        bookListPanel = new javax.swing.JPanel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        booksScrollPane = new javax.swing.JScrollPane();
        booksTable = new javax.swing.JTable();

        setBackground(new java.awt.Color(255, 255, 255));
        bookFormPanel.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));
        bookInformationLabel.setFont(new java.awt.Font("Serif", 1, 18));
        bookInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        bookInformationLabel.setText("Book Information");
        bookIdLabel.setFont(new java.awt.Font("Serif", 0, 17));
        bookIdLabel.setText("Book ID");
        bookTitleLabel.setFont(new java.awt.Font("Serif", 0, 17));
        bookTitleLabel.setText("Title");
        isbnLabel.setFont(new java.awt.Font("Serif", 0, 17));
        isbnLabel.setText("ISBN (Optional)");
        genreLabel.setFont(new java.awt.Font("Serif", 0, 17));
        genreLabel.setText("Genre");
        genreComboBox.setEditable(true);
        authorsLabel.setFont(new java.awt.Font("Serif", 0, 17));
        authorsLabel.setText("Authors");
        authorComboBox.setToolTipText("Select an author to add");
        addAuthorButton.setBackground(new java.awt.Color(14, 52, 83));
        addAuthorButton.setFont(new java.awt.Font("Serif", 0, 12));
        addAuthorButton.setForeground(new java.awt.Color(255, 255, 255));
        addAuthorButton.setText("Add Author");
        selectedAuthorsScrollPane.setViewportView(selectedAuthorsList);
        removeAuthorButton.setFont(new java.awt.Font("Serif", 0, 12));
        removeAuthorButton.setText("Remove Author");
        saveButton.setBackground(new java.awt.Color(14, 52, 83));
        saveButton.setFont(new java.awt.Font("Serif", 0, 12));
        saveButton.setForeground(new java.awt.Color(255, 255, 255));
        saveButton.setText("Save");
        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 0, 12));
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");
        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 0, 12));
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");
        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 0, 12));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");
        searchField.setToolTipText("Search by book ID, title, ISBN, or author name");
        searchButton.setFont(new java.awt.Font("Serif", 0, 12));
        searchButton.setText("Search");
        refreshButton.setFont(new java.awt.Font("Serif", 0, 12));
        refreshButton.setText("Refresh");
        booksTable.setFont(new java.awt.Font("Serif", 0, 12));
        booksTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {},
            new String [] {"Book ID", "Title", "Authors", "ISBN", "Genre"}
        ) {
            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return false;
            }
        });
        booksScrollPane.setViewportView(booksTable);

        javax.swing.GroupLayout bookFormPanelLayout = new javax.swing.GroupLayout(bookFormPanel);
        bookFormPanel.setLayout(bookFormPanelLayout);
        bookFormPanelLayout.setHorizontalGroup(
            bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(bookFormPanelLayout.createSequentialGroup()
                    .addContainerGap()
                    .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(bookInformationLabel)
                        .addComponent(bookIdLabel)
                        .addComponent(bookIdField, 0, 300, Short.MAX_VALUE)
                        .addComponent(bookTitleLabel)
                        .addComponent(bookTitleField, 0, 300, Short.MAX_VALUE)
                        .addComponent(isbnLabel)
                        .addComponent(isbnField, 0, 300, Short.MAX_VALUE)
                        .addComponent(genreLabel)
                        .addComponent(genreComboBox, 0, 300, Short.MAX_VALUE)
                        .addComponent(authorsLabel)
                        .addGroup(bookFormPanelLayout.createSequentialGroup()
                            .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                .addComponent(authorComboBox, 0, 195, Short.MAX_VALUE)
                                .addComponent(selectedAuthorsScrollPane, 0, 195, Short.MAX_VALUE))
                            .addGap(6)
                            .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                .addComponent(addAuthorButton)
                                .addComponent(removeAuthorButton)))
                        .addGroup(bookFormPanelLayout.createSequentialGroup()
                            .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGap(6)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGap(6)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGap(6)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addContainerGap())
        );
        bookFormPanelLayout.setVerticalGroup(
            bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(bookFormPanelLayout.createSequentialGroup()
                    .addGap(10)
                    .addComponent(bookInformationLabel)
                    .addGap(6)
                    .addComponent(bookIdLabel)
                    .addComponent(bookIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(4)
                    .addComponent(bookTitleLabel)
                    .addComponent(bookTitleField, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(4)
                    .addComponent(isbnLabel)
                    .addComponent(isbnField, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(4)
                    .addComponent(genreLabel)
                    .addComponent(genreComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 27, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(4)
                    .addComponent(authorsLabel)
                    .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(authorComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(addAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGap(4)
                    .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(selectedAuthorsScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 64, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(removeAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGap(8)
                    .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addContainerGap())
        );

        javax.swing.GroupLayout bookListPanelLayout = new javax.swing.GroupLayout(bookListPanel);
        bookListPanel.setLayout(bookListPanelLayout);
        bookListPanelLayout.setHorizontalGroup(
            bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(bookListPanelLayout.createSequentialGroup()
                    .addContainerGap()
                    .addGroup(bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(booksScrollPane, 0, 470, Short.MAX_VALUE)
                        .addGroup(bookListPanelLayout.createSequentialGroup()
                            .addComponent(searchField, 0, 180, Short.MAX_VALUE)
                            .addGap(6)
                            .addComponent(searchButton)
                            .addGap(6)
                            .addComponent(refreshButton)))
                    .addContainerGap())
        );
        bookListPanelLayout.setVerticalGroup(
            bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(bookListPanelLayout.createSequentialGroup()
                    .addGap(12)
                    .addGroup(bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGap(6)
                    .addComponent(booksScrollPane, 0, 338, Short.MAX_VALUE)
                    .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(layout.createSequentialGroup()
                    .addContainerGap()
                    .addComponent(bookFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(6)
                    .addComponent(bookListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(layout.createSequentialGroup()
                    .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(bookFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(bookListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                    .addContainerGap())
        );
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton addAuthorButton;
    private javax.swing.JComboBox<Author> authorComboBox;
    private javax.swing.JLabel authorsLabel;
    private javax.swing.JPanel bookFormPanel;
    private javax.swing.JTextField bookIdField;
    private javax.swing.JLabel bookIdLabel;
    private javax.swing.JLabel bookInformationLabel;
    private javax.swing.JPanel bookListPanel;
    private javax.swing.JTextField bookTitleField;
    private javax.swing.JLabel bookTitleLabel;
    private javax.swing.JScrollPane booksScrollPane;
    private javax.swing.JTable booksTable;
    private javax.swing.JButton clearButton;
    private javax.swing.JButton deleteButton;
    private javax.swing.JComboBox<String> genreComboBox;
    private javax.swing.JLabel genreLabel;
    private javax.swing.JTextField isbnField;
    private javax.swing.JLabel isbnLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton removeAuthorButton;
    private javax.swing.JButton saveButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JList<Author> selectedAuthorsList;
    private javax.swing.JScrollPane selectedAuthorsScrollPane;
    private javax.swing.JButton updateButton;
    // End of variables declaration//GEN-END:variables
}

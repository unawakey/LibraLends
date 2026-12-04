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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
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

public class BooksPanel extends javax.swing.JPanel {

    private static final String LOAD_FAILURE = "Could not load books and author options. Try Refresh again.";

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
        JButton[] actionButtons = {saveButton, updateButton, deleteButton, addAuthorButton,
            removeAuthorButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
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
        configureTableHeader();
        booksTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        booksTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedBook();
            }
        });

        selectedAuthorsList.setModel(selectedAuthors);
        selectedAuthorsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        selectedAuthorsList.addListSelectionListener(event -> updateControls());

        bookIdLabel.setLabelFor(bookIdField);
        bookTitleLabel.setLabelFor(bookTitleField);
        isbnLabel.setLabelFor(isbnField);
        genreLabel.setLabelFor(genreComboBox);
        authorsLabel.setLabelFor(authorComboBox);
        selectedAuthorsList.getAccessibleContext().setAccessibleName("Selected authors");
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing() && !Beans.isDesignTime()) {
                refreshBooks();
            }
        });
        updateControls();
    }

    private void configureTableHeader() {
        JTable table = booksTable;
        JScrollPane scrollPane = booksScrollPane;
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

    private static final class BookData {
        private final List<Book> books;
        private final List<Author> authors;

        BookData(List<Book> books, List<Author> authors) {
            this.books = books;
            this.authors = authors;
        }

        List<Book> getBooks() {
            return books;
        }

        List<Author> getAuthors() {
            return authors;
        }
    }

    private BookData readBooksAndAuthors() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new BookData(bookDao.findAll(connection), authorDao.findAll(connection));
        }
    }

    private void refreshBooks() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        runBookTask(null, null, null);
    }

    private void showBookData(BookData data) {
        showBooks(data.getBooks());
        Set<String> genres = new LinkedHashSet<>();
        for (Book book : books) {
            genres.add(book.getGenre());
        }
        List<String> sortedGenres = new ArrayList<>(genres);
        sortedGenres.sort(String.CASE_INSENSITIVE_ORDER);
        genreComboBox.setModel(new DefaultComboBoxModel<>(sortedGenres.toArray(new String[0])));
        genreComboBox.setSelectedItem(null);
        authorComboBox.setModel(new DefaultComboBoxModel<>(data.getAuthors().toArray(new Author[0])));
        authorComboBox.setSelectedItem(null);
    }

    private void showBooks(List<Book> loadedBooks) {
        clearForm();
        bookTableModel.setRowCount(0);
        books = loadedBooks;
        for (Book book : books) {
            StringJoiner authorNames = new StringJoiner(", ");
            for (Author author : book.getAuthors()) {
                authorNames.add(author.getFullName());
            }
            bookTableModel.addRow(new Object[] {
                book.getBookId(), book.getTitle(), authorNames.toString(), book.getIsbn(), book.getGenre()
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
        bookIdField.setText(book == null ? "Auto-generated" : book.getBookId().toString());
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

    private void addBook() {
        if (busy || selectedBook() != null) {
            return;
        }
        Book book = readBookForm(null);
        if (book != null) {
            runBookTask(() -> {
                bookDao.create(book);
                return true;
            }, "Book saved.", "Could not save the book.");
        }
    }

    private void updateBook() {
        Book selected = selectedBook();
        if (busy || selected == null) {
            return;
        }
        Book book = readBookForm(selected.getBookId());
        if (book != null) {
            runBookTask(() -> bookDao.update(book), "Book updated.", "Could not update the book.");
        }
    }

    private Book readBookForm(Integer bookId) {
        String title = bookTitleField.getText().strip();
        String isbn = isbnField.getText().strip();
        String genre = ((String) genreComboBox.getEditor().getItem()).strip();
        if (title.isEmpty() || genre.isEmpty()) {
            showError("Enter a title and genre.");
            return null;
        }
        if (selectedAuthors.isEmpty()) {
            showError("Add at least one author to the book.");
            return null;
        }
        if (exceedsLength(title, 150) || exceedsLength(isbn, 17) || exceedsLength(genre, 50)) {
            showError("Maximum lengths are 150 characters for Title, 17 for ISBN, and 50 for Genre.");
            return null;
        }

        List<Author> bookAuthors = Collections.list(selectedAuthors.elements());
        String optionalIsbn = isbn.isEmpty() ? null : isbn;
        return new Book(bookId, title, optionalIsbn, genre, bookAuthors);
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
            runBookTask(() -> bookDao.delete(book.getBookId()),
                    "Book deleted.", "Could not delete the book.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    // A refresh only reads the list. Save, Update and Delete write before reading it.
    private void runBookTask(Callable<Boolean> change, String successMessage, String failureMessage) {
        busy = true;
        updateControls();
        new SwingWorker<BookData, Void>() {
            private boolean changed;

            @Override
            protected BookData doInBackground() throws Exception {
                if (change != null) {
                    changed = change.call();
                    if (!changed) {
                        return null;
                    }
                }
                return readBooksAndAuthors();
            }

            @Override
            protected void done() {
                try {
                    BookData loadedBooks = get();
                    if (change != null && !changed) {
                        showError(failureMessage + " Refresh the list and check whether the book still exists.");
                        return;
                    }
                    showBookData(loadedBooks);
                    if (changed) {
                        JOptionPane.showMessageDialog(BooksPanel.this, successMessage,
                                "Books", JOptionPane.INFORMATION_MESSAGE);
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
                    showBooks(List.of());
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
            refreshBooks();
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException) {
            SQLException exception = (SQLException) cause;
            return switch (exception.getErrorCode()) {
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

        isbnField.setFont(new java.awt.Font("Serif", 0, 14));
        isbnField.setForeground(new java.awt.Color(20, 35, 55));
        bookTitleField.setFont(new java.awt.Font("Serif", 0, 14));
        bookTitleField.setForeground(new java.awt.Color(20, 35, 55));
        bookIdField.setEditable(false);
        bookIdField.setText("Auto-generated");
        bookIdField.setFont(new java.awt.Font("Serif", 0, 14));
        bookIdField.setForeground(new java.awt.Color(20, 35, 55));
        bookIdField.setBackground(new java.awt.Color(231, 229, 223));
        selectedAuthorsList.setFont(new java.awt.Font("Serif", 0, 14));
        selectedAuthorsList.setSelectionBackground(new java.awt.Color(14, 52, 83));
        selectedAuthorsList.setSelectionForeground(new java.awt.Color(255, 255, 255));
        setBackground(new java.awt.Color(244, 239, 226));

        bookFormPanel.setBackground(new java.awt.Color(245, 241, 232));
        bookFormPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        bookInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        bookInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        bookInformationLabel.setText("Book Information");

        bookIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        bookIdLabel.setText("Book ID");
        bookIdLabel.setForeground(new java.awt.Color(20, 35, 55));

        bookTitleLabel.setFont(new java.awt.Font("Serif", 0, 15));
        bookTitleLabel.setText("Title");
        bookTitleLabel.setForeground(new java.awt.Color(20, 35, 55));

        isbnLabel.setFont(new java.awt.Font("Serif", 0, 15));
        isbnLabel.setText("ISBN (Optional)");
        isbnLabel.setForeground(new java.awt.Color(20, 35, 55));

        genreLabel.setFont(new java.awt.Font("Serif", 0, 15));
        genreLabel.setText("Genre");
        genreLabel.setForeground(new java.awt.Color(20, 35, 55));

        genreComboBox.setEditable(true);
        genreComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        genreComboBox.setForeground(new java.awt.Color(20, 35, 55));

        authorsLabel.setFont(new java.awt.Font("Serif", 0, 15));
        authorsLabel.setText("Authors");
        authorsLabel.setForeground(new java.awt.Color(20, 35, 55));

        authorComboBox.setToolTipText("Select an author to add");
        authorComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        authorComboBox.setForeground(new java.awt.Color(20, 35, 55));
        authorComboBox.addActionListener(this::authorComboBoxActionPerformed);

        addAuthorButton.setBackground(new java.awt.Color(14, 52, 83));
        addAuthorButton.setFont(new java.awt.Font("Serif", 1, 13));
        addAuthorButton.setForeground(new java.awt.Color(255, 255, 255));
        addAuthorButton.setText("Add Author");
        addAuthorButton.addActionListener(this::addAuthorButtonActionPerformed);

        selectedAuthorsScrollPane.setViewportView(selectedAuthorsList);

        removeAuthorButton.setFont(new java.awt.Font("Serif", 1, 13));
        removeAuthorButton.setText("Remove Author");
        removeAuthorButton.setBackground(new java.awt.Color(14, 52, 83));
        removeAuthorButton.setForeground(new java.awt.Color(255, 255, 255));
        removeAuthorButton.addActionListener(this::removeAuthorButtonActionPerformed);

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

        javax.swing.GroupLayout bookFormPanelLayout = new javax.swing.GroupLayout(bookFormPanel);
        bookFormPanel.setLayout(bookFormPanelLayout);
        bookFormPanelLayout.setHorizontalGroup(
            bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(bookFormPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(bookInformationLabel)
                    .addGroup(bookFormPanelLayout.createSequentialGroup()
                        .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(bookIdLabel)
                            .addComponent(bookTitleLabel)
                            .addComponent(isbnLabel)
                            .addComponent(genreLabel)
                            .addComponent(authorsLabel))
                        .addGap(10, 10, 10)
                        .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(bookIdField, 120, 176, Short.MAX_VALUE)
                            .addComponent(bookTitleField, 120, 176, Short.MAX_VALUE)
                            .addComponent(isbnField, 120, 176, Short.MAX_VALUE)
                            .addComponent(genreComboBox, 120, 176, Short.MAX_VALUE)
                            .addGroup(bookFormPanelLayout.createSequentialGroup()
                                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(authorComboBox, 95, 120, Short.MAX_VALUE)
                                    .addComponent(selectedAuthorsScrollPane, 95, 120, Short.MAX_VALUE))
                                .addGap(6, 6, 6)
                                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(addAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(removeAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))))))
                .addGap(8, 8, 8))
        );
        bookFormPanelLayout.setVerticalGroup(
            bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(bookFormPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(bookInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookIdLabel)
                    .addComponent(bookIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookTitleLabel)
                    .addComponent(bookTitleField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(isbnLabel)
                    .addComponent(isbnField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(genreLabel)
                    .addComponent(genreComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(authorsLabel)
                    .addComponent(authorComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(addAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(bookFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(selectedAuthorsScrollPane, javax.swing.GroupLayout.PREFERRED_SIZE, 62, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(removeAuthorButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        searchField.setToolTipText("Search by book ID, title, ISBN, or author name");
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

        booksScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        booksTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        booksTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Book ID", "Title", "Authors", "ISBN", "Genre"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        booksTable.setBackground(java.awt.Color.WHITE);
        booksTable.setForeground(new java.awt.Color(20, 35, 55));
        booksTable.setFillsViewportHeight(true);
        booksTable.setGridColor(new java.awt.Color(231, 229, 223));
        booksTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        booksTable.setRowHeight(25);
        booksTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        booksTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        booksTable.setShowHorizontalLines(true);
        booksTable.setShowVerticalLines(false);
        booksScrollPane.setViewportView(booksTable);

        bookListPanel.setOpaque(false);

        javax.swing.GroupLayout bookListPanelLayout = new javax.swing.GroupLayout(bookListPanel);
        bookListPanel.setLayout(bookListPanelLayout);
        bookListPanelLayout.setHorizontalGroup(
            bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(booksScrollPane, 0, 460, Short.MAX_VALUE)
            .addGroup(bookListPanelLayout.createSequentialGroup()
                .addComponent(searchField, 65, 190, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        bookListPanelLayout.setVerticalGroup(
            bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(bookListPanelLayout.createSequentialGroup()
                .addGroup(bookListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(booksScrollPane, 64, 270, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(bookFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(saveButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(10, 10, 10)
                .addComponent(bookListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(10, 10, 10))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(bookFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(8, 8, 8)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addComponent(bookListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(10, 10, 10))
        );
    }// </editor-fold>//GEN-END:initComponents

    private void authorComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_authorComboBoxActionPerformed
        updateControls();
    }//GEN-LAST:event_authorComboBoxActionPerformed

    private void addAuthorButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_addAuthorButtonActionPerformed
        addSelectedAuthor();
    }//GEN-LAST:event_addAuthorButtonActionPerformed

    private void removeAuthorButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_removeAuthorButtonActionPerformed
        removeSelectedAuthor();
    }//GEN-LAST:event_removeAuthorButtonActionPerformed

    private void saveButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_saveButtonActionPerformed
        addBook();
    }//GEN-LAST:event_saveButtonActionPerformed

    private void updateButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_updateButtonActionPerformed
        updateBook();
    }//GEN-LAST:event_updateButtonActionPerformed

    private void deleteButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_deleteButtonActionPerformed
        deleteBook();
    }//GEN-LAST:event_deleteButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearForm();
    }//GEN-LAST:event_clearButtonActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        searchBooks();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        searchBooks();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        refreshBooks();
    }//GEN-LAST:event_refreshButtonActionPerformed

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

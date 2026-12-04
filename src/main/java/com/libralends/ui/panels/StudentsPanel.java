/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.Student;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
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

/**
 *
 * @author marcp
 */
public class StudentsPanel extends javax.swing.JPanel {

    private static final String LOAD_FAILURE = "Could not load students and clearance statuses. Try Refresh again.";

    private final StudentDao studentDao = new StudentDao();
    private final BorrowingRecordDao borrowingRecordDao = new BorrowingRecordDao();
    private final DefaultTableModel studentTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private StudentData studentData = new StudentData(List.of(), Set.of());
    private boolean busy;
    private boolean refreshRequested;

    public StudentsPanel() {
        initComponents();
        JButton[] actionButtons = {addButton, updateButton, deleteButton, clearButton, searchButton, refreshButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        Color editableBackground = studentIdField.getBackground();
        studentIdField.addPropertyChangeListener("editable", event ->
                studentIdField.setBackground(studentIdField.isEditable() ? editableBackground : new Color(231, 229, 223)));
        studentTableModel = (DefaultTableModel) studentsTable.getModel();
        rowSorter = new TableRowSorter<>(studentTableModel);
        studentsTable.setRowSorter(rowSorter);
        int[] columnWidths = {86, 132, 64, 126, 126};
        for (int column = 0; column < columnWidths.length; column++) {
            studentsTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        configureTableHeader();
        studentsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        studentsTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedStudent();
            }
        });

        studentIdLabel.setLabelFor(studentIdField);
        firstNameLabel.setLabelFor(firstNameField);
        lastNameLabel.setLabelFor(lastNameField);
        courseLabel.setLabelFor(courseComboBox);
        contactNumberLabel.setLabelFor(contactNumberField);
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshStudents();
            }
        });
        updateControls();
    }

    private void configureTableHeader() {
        JTable table = studentsTable;
        JScrollPane scrollPane = studentsScrollPane;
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

    private static final class StudentData {
        private final List<Student> students;
        private final Set<String> pendingStudentIds;

        StudentData(List<Student> students, Set<String> pendingStudentIds) {
            this.students = students;
            this.pendingStudentIds = pendingStudentIds;
        }

        List<Student> getStudents() {
            return students;
        }

        String clearanceFor(Student student) {
            return pendingStudentIds.contains(student.getStudentId()) ? "On Hold" : "Cleared";
        }
    }

    private StudentData readStudentsAndClearance() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new StudentData(studentDao.findAll(connection),
                    borrowingRecordDao.findStudentIdsWithPendingObligations(connection));
        }
    }

    private void refreshStudents() {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        runStudentTask(null, null, null);
    }

    private void showStudents(StudentData data) {
        clearForm();
        studentData = data;
        studentTableModel.setRowCount(0);
        Set<String> courses = new LinkedHashSet<>();
        for (Student student : data.getStudents()) {
            courses.add(student.getCourse());
            studentTableModel.addRow(new Object[] {
                student.getStudentId(), student.getFullName(), student.getCourse(),
                student.getContactNo(), data.clearanceFor(student)
            });
        }
        List<String> sortedCourses = new ArrayList<>(courses);
        sortedCourses.sort(String.CASE_INSENSITIVE_ORDER);
        courseComboBox.setModel(new DefaultComboBoxModel<>(sortedCourses.toArray(new String[0])));
        courseComboBox.setSelectedItem(null);
    }

    private void searchStudents() {
        String query = searchField.getText().strip();
        rowSorter.setRowFilter(query.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + Pattern.quote(query), 0, 1));
    }

    private Student selectedStudent() {
        int viewRow = studentsTable.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        // Sorting and filtering can move a visible row away from its position in the data.
        int modelRow = studentsTable.convertRowIndexToModel(viewRow);
        return studentData.getStudents().get(modelRow);
    }

    private void showSelectedStudent() {
        Student student = selectedStudent();
        studentIdField.setText(student == null ? "" : student.getStudentId());
        firstNameField.setText(student == null ? "" : student.getFirstName());
        lastNameField.setText(student == null ? "" : student.getLastName());
        courseComboBox.setSelectedItem(student == null ? null : student.getCourse());
        courseComboBox.getEditor().setItem(student == null ? "" : student.getCourse());
        contactNumberField.setText(student == null ? "" : student.getContactNo());
        clearanceValueLabel.setText(student == null ? "—" : studentData.clearanceFor(student));
        updateControls();
    }

    private void clearForm() {
        studentsTable.clearSelection();
        showSelectedStudent();
    }

    private void addStudent() {
        if (busy || selectedStudent() != null) {
            return;
        }
        Student student = readStudentForm(studentIdField.getText().strip());
        if (student != null) {
            runStudentTask(() -> studentDao.create(student), "Student added.", "Could not add the student.");
        }
    }

    private void updateStudent() {
        Student selected = selectedStudent();
        if (busy || selected == null) {
            return;
        }
        Student student = readStudentForm(selected.getStudentId());
        if (student != null) {
            runStudentTask(() -> studentDao.update(student), "Student updated.", "Could not update the student.");
        }
    }

    private Student readStudentForm(String studentId) {
        try {
            Object course = courseComboBox.getEditor().getItem();
            return new Student(studentId, firstNameField.getText().strip(), lastNameField.getText().strip(),
                    course == null ? "" : course.toString().strip(), contactNumberField.getText().strip());
        } catch (IllegalArgumentException exception) {
            showError("Enter a student ID, first name, last name, course, and contact number.");
            return null;
        }
    }

    private void deleteStudent() {
        Student student = selectedStudent();
        if (busy || student == null) {
            return;
        }
        busy = true;
        updateControls();
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete " + student.getFullName() + " (" + student.getStudentId() + ")?",
                "Delete Student", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        busy = false;
        if (choice == JOptionPane.YES_OPTION) {
            runStudentTask(() -> studentDao.delete(student.getStudentId()),
                    "Student deleted.", "Could not delete the student.");
        } else {
            updateControls();
            refreshIfRequested();
        }
    }

    // The worker writes (if needed) and reloads the data off the Swing event thread.
    private void runStudentTask(Callable<Boolean> change, String successMessage, String failureMessage) {
        busy = true;
        updateControls();
        new SwingWorker<StudentData, Void>() {
            private boolean changed;

            @Override
            protected StudentData doInBackground() throws Exception {
                if (change != null) {
                    changed = change.call();
                    if (!changed) {
                        return null;
                    }
                }
                return readStudentsAndClearance();
            }

            @Override
            protected void done() {
                try {
                    StudentData loadedStudents = get();
                    if (change != null && !changed) {
                        showError(failureMessage + " Refresh the list and check whether the student record still exists.");
                        return;
                    }
                    showStudents(loadedStudents);
                    if (changed) {
                        JOptionPane.showMessageDialog(StudentsPanel.this, successMessage,
                                "Students", JOptionPane.INFORMATION_MESSAGE);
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
                    clearForm();
                    studentTableModel.setRowCount(0);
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
            refreshStudents();
        }
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException) {
            SQLException exception = (SQLException) cause;
            return switch (exception.getErrorCode()) {
                // MySQL duplicate key, restricted parent deletion, and value too long.
                case 1062 -> "A student with that ID already exists.";
                case 1451 -> "This student has borrowing history and cannot be deleted.";
                case 1406 -> "One or more fields are too long. Shorten the values and try again.";
                default -> failureMessage;
            };
        }
        return failureMessage;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Students", JOptionPane.ERROR_MESSAGE);
    }

    private void updateControls() {
        boolean selected = studentsTable.getSelectedRow() >= 0;
        studentIdField.setEditable(!selected);
        studentIdField.setEnabled(!busy);
        firstNameField.setEnabled(!busy);
        lastNameField.setEnabled(!busy);
        courseComboBox.setEnabled(!busy);
        contactNumberField.setEnabled(!busy);
        studentsTable.setEnabled(!busy);
        searchField.setEnabled(!busy);
        searchButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        clearButton.setEnabled(!busy);
        addButton.setEnabled(!busy && !selected);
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

        headerPanel = new javax.swing.JPanel();
        titleLabel = new javax.swing.JLabel();
        studentFormPanel = new javax.swing.JPanel();
        studentInformationLabel = new javax.swing.JLabel();
        studentIdField = new javax.swing.JTextField();
        firstNameField = new javax.swing.JTextField();
        lastNameField = new javax.swing.JTextField();
        courseComboBox = new javax.swing.JComboBox<>();
        contactNumberField = new javax.swing.JTextField();
        clearanceValueLabel = new javax.swing.JLabel();
        studentIdLabel = new javax.swing.JLabel();
        firstNameLabel = new javax.swing.JLabel();
        lastNameLabel = new javax.swing.JLabel();
        courseLabel = new javax.swing.JLabel();
        contactNumberLabel = new javax.swing.JLabel();
        clearanceLabel = new javax.swing.JLabel();
        addButton = new javax.swing.JButton();
        updateButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        studentListPanel = new javax.swing.JPanel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        studentsScrollPane = new javax.swing.JScrollPane();
        studentsTable = new javax.swing.JTable();

        contactNumberField.setFont(new java.awt.Font("Serif", 0, 14));
        contactNumberField.setForeground(new java.awt.Color(20, 35, 55));
        lastNameField.setFont(new java.awt.Font("Serif", 0, 14));
        lastNameField.setForeground(new java.awt.Color(20, 35, 55));
        firstNameField.setFont(new java.awt.Font("Serif", 0, 14));
        firstNameField.setForeground(new java.awt.Color(20, 35, 55));
        studentIdField.setFont(new java.awt.Font("Serif", 0, 14));
        studentIdField.setForeground(new java.awt.Color(20, 35, 55));
        studentInformationLabel.setText("Student Information");
        studentInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        studentInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 21, 14, 21));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 36)); // NOI18N
        titleLabel.setForeground(new java.awt.Color(255, 255, 255));
        titleLabel.setText("Student Form");

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(titleLabel)
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(titleLabel)
        );

        studentFormPanel.setBackground(new java.awt.Color(245, 241, 232));
        studentFormPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        courseComboBox.setEditable(true);
        courseComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        courseComboBox.setForeground(new java.awt.Color(20, 35, 55));

        clearanceValueLabel.setText("—");
        clearanceValueLabel.setFont(new java.awt.Font("Serif", 0, 14));
        clearanceValueLabel.setForeground(new java.awt.Color(20, 35, 55));
        clearanceValueLabel.setBackground(new java.awt.Color(231, 229, 223));
        clearanceValueLabel.setOpaque(true);
        clearanceValueLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 8, 0, 8));

        studentIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        studentIdLabel.setText("Student ID");
        studentIdLabel.setForeground(new java.awt.Color(20, 35, 55));

        firstNameLabel.setFont(new java.awt.Font("Serif", 0, 15));
        firstNameLabel.setText("First Name");
        firstNameLabel.setToolTipText("");
        firstNameLabel.setForeground(new java.awt.Color(20, 35, 55));

        lastNameLabel.setFont(new java.awt.Font("Serif", 0, 15));
        lastNameLabel.setText("Last Name");
        lastNameLabel.setForeground(new java.awt.Color(20, 35, 55));

        courseLabel.setFont(new java.awt.Font("Serif", 0, 15));
        courseLabel.setText("Course");
        courseLabel.setForeground(new java.awt.Color(20, 35, 55));

        contactNumberLabel.setFont(new java.awt.Font("Serif", 0, 15));
        contactNumberLabel.setText("Contact Number");
        contactNumberLabel.setForeground(new java.awt.Color(20, 35, 55));

        clearanceLabel.setFont(new java.awt.Font("Serif", 0, 15));
        clearanceLabel.setText("Clearance Status");
        clearanceLabel.setForeground(new java.awt.Color(20, 35, 55));

        addButton.setBackground(new java.awt.Color(26, 112, 107));
        addButton.setFont(new java.awt.Font("Serif", 1, 13));
        addButton.setForeground(new java.awt.Color(255, 255, 255));
        addButton.setText("Add");
        addButton.addActionListener(this::addButtonActionPerformed);

        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 1, 13));
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");
        updateButton.addActionListener(this::updateButtonActionPerformed);

        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 1, 13));
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");
        deleteButton.setToolTipText("");
        deleteButton.addActionListener(this::deleteButtonActionPerformed);

        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 1, 13));
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");
        clearButton.addActionListener(this::clearButtonActionPerformed);

        javax.swing.GroupLayout studentFormPanelLayout = new javax.swing.GroupLayout(studentFormPanel);
        studentFormPanel.setLayout(studentFormPanelLayout);
        studentFormPanelLayout.setHorizontalGroup(
            studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentFormPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentInformationLabel)
                    .addGroup(studentFormPanelLayout.createSequentialGroup()
                        .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(studentIdLabel)
                            .addComponent(firstNameLabel)
                            .addComponent(lastNameLabel)
                            .addComponent(courseLabel)
                            .addComponent(contactNumberLabel)
                            .addComponent(clearanceLabel))
                        .addGap(10, 10, 10)
                        .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(studentIdField, 135, 176, Short.MAX_VALUE)
                            .addComponent(firstNameField, 135, 176, Short.MAX_VALUE)
                            .addComponent(lastNameField, 135, 176, Short.MAX_VALUE)
                            .addComponent(courseComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(contactNumberField, 135, 176, Short.MAX_VALUE)
                            .addComponent(clearanceValueLabel, 135, 176, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        studentFormPanelLayout.setVerticalGroup(
            studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentFormPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(studentInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentIdLabel)
                    .addComponent(studentIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(firstNameLabel)
                    .addComponent(firstNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lastNameLabel)
                    .addComponent(lastNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(courseLabel)
                    .addComponent(courseComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(contactNumberLabel)
                    .addComponent(contactNumberField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(clearanceLabel)
                    .addComponent(clearanceValueLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        searchField.setToolTipText("Search by student ID or name");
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

        studentsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        studentsTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        studentsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Student ID", "Full Name", "Course", "Contact Number", "Clearance Status"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        studentsTable.setBackground(java.awt.Color.WHITE);
        studentsTable.setForeground(new java.awt.Color(20, 35, 55));
        studentsTable.setFillsViewportHeight(true);
        studentsTable.setGridColor(new java.awt.Color(231, 229, 223));
        studentsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        studentsTable.setRowHeight(25);
        studentsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        studentsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        studentsTable.setShowHorizontalLines(true);
        studentsTable.setShowVerticalLines(false);
        studentsScrollPane.setViewportView(studentsTable);

        studentListPanel.setOpaque(false);

        javax.swing.GroupLayout studentListPanelLayout = new javax.swing.GroupLayout(studentListPanel);
        studentListPanel.setLayout(studentListPanelLayout);
        studentListPanelLayout.setHorizontalGroup(
            studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(studentsScrollPane, 0, 460, Short.MAX_VALUE)
            .addGroup(studentListPanelLayout.createSequentialGroup()
                .addComponent(searchField, 65, 190, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        studentListPanelLayout.setVerticalGroup(
            studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentListPanelLayout.createSequentialGroup()
                .addGroup(studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(studentsScrollPane, 64, 270, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(addButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(10, 10, 10)
                .addComponent(studentListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(studentFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(8, 8, 8)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(addButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addComponent(studentListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
        );
    }// </editor-fold>//GEN-END:initComponents

    private void addButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_addButtonActionPerformed
        addStudent();
    }//GEN-LAST:event_addButtonActionPerformed

    private void updateButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_updateButtonActionPerformed
        updateStudent();
    }//GEN-LAST:event_updateButtonActionPerformed

    private void deleteButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_deleteButtonActionPerformed
        deleteStudent();
    }//GEN-LAST:event_deleteButtonActionPerformed

    private void clearButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_clearButtonActionPerformed
        clearForm();
    }//GEN-LAST:event_clearButtonActionPerformed

    private void searchButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchButtonActionPerformed
        searchStudents();
    }//GEN-LAST:event_searchButtonActionPerformed

    private void searchFieldActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_searchFieldActionPerformed
        searchStudents();
    }//GEN-LAST:event_searchFieldActionPerformed

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        refreshStudents();
    }//GEN-LAST:event_refreshButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton addButton;
    private javax.swing.JButton clearButton;
    private javax.swing.JLabel clearanceLabel;
    private javax.swing.JLabel clearanceValueLabel;
    private javax.swing.JTextField contactNumberField;
    private javax.swing.JLabel contactNumberLabel;
    private javax.swing.JComboBox<String> courseComboBox;
    private javax.swing.JLabel courseLabel;
    private javax.swing.JButton deleteButton;
    private javax.swing.JTextField firstNameField;
    private javax.swing.JLabel firstNameLabel;
    private javax.swing.JPanel headerPanel;
    private javax.swing.JTextField lastNameField;
    private javax.swing.JLabel lastNameLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JPanel studentFormPanel;
    private javax.swing.JTextField studentIdField;
    private javax.swing.JLabel studentIdLabel;
    private javax.swing.JPanel studentListPanel;
    private javax.swing.JScrollPane studentsScrollPane;
    private javax.swing.JTable studentsTable;
    private javax.swing.JLabel titleLabel;
    private javax.swing.JButton updateButton;
    private javax.swing.JLabel studentInformationLabel;
    // End of variables declaration//GEN-END:variables
}

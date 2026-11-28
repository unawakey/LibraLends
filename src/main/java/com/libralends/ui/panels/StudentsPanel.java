/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.StudentDao;
import com.libralends.database.DatabaseConnection;
import com.libralends.model.Student;
import java.awt.event.HierarchyEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/**
 *
 * @author marcp
 */
public class StudentsPanel extends javax.swing.JPanel {

    private final StudentDao studentDao = new StudentDao();
    private final BorrowingRecordDao borrowingRecordDao = new BorrowingRecordDao();
    private final DefaultTableModel studentTableModel;
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private StudentData studentData = new StudentData(List.of(), Set.of());
    private boolean busy;
    private boolean refreshRequested;

    public StudentsPanel() {
        initComponents();
        studentTableModel = (DefaultTableModel) studentsTable.getModel();
        rowSorter = new TableRowSorter<>(studentTableModel);
        studentsTable.setRowSorter(rowSorter);
        int[] columnWidths = {86, 132, 64, 126, 126};
        for (int column = 0; column < columnWidths.length; column++) {
            studentsTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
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

        addButton.addActionListener(event -> saveStudent(false));
        updateButton.addActionListener(event -> saveStudent(true));
        deleteButton.addActionListener(event -> deleteStudent());
        clearButton.addActionListener(event -> clearForm());
        searchButton.addActionListener(event -> searchStudents());
        searchField.addActionListener(event -> searchStudents());
        refreshButton.addActionListener(event -> refreshStudents(null));
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshStudents(null);
            }
        });
        updateControls();
    }

    private record StudentData(List<Student> students, Set<String> pendingStudentIds) {
        String clearanceFor(Student student) {
            return pendingStudentIds.contains(student.getStudentId()) ? "On Hold" : "Cleared";
        }
    }

    private StudentData loadStudents() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            return new StudentData(studentDao.findAll(connection),
                    borrowingRecordDao.findStudentIdsWithPendingObligations(connection));
        }
    }

    private void refreshStudents(String successMessage) {
        if (busy) {
            refreshRequested = true;
            return;
        }
        refreshRequested = false;
        String failureMessage = "Could not load students and clearance statuses. Try Refresh again.";
        if (successMessage != null) {
            failureMessage = successMessage + " " + failureMessage;
        }
        runDatabaseTask(this::loadStudents, data -> {
            showStudents(data);
            if (successMessage != null) {
                JOptionPane.showMessageDialog(this, successMessage, "Students", JOptionPane.INFORMATION_MESSAGE);
            }
        }, failureMessage);
    }

    private void showStudents(StudentData data) {
        clearForm();
        studentData = data;
        studentTableModel.setRowCount(0);
        for (Student student : data.students()) {
            studentTableModel.addRow(new Object[] {
                student.getStudentId(), student.getFullName(), student.getCourse(),
                student.getContactNo(), data.clearanceFor(student)
            });
        }
        String[] courses = data.students().stream().map(Student::getCourse)
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toArray(String[]::new);
        courseComboBox.setModel(new DefaultComboBoxModel<>(courses));
        courseComboBox.setSelectedItem(null);
    }

    private void searchStudents() {
        String query = searchField.getText().strip();
        rowSorter.setRowFilter(query.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + Pattern.quote(query), 0, 1));
    }

    private Student selectedStudent() {
        int viewRow = studentsTable.getSelectedRow();
        return viewRow < 0 ? null : studentData.students().get(studentsTable.convertRowIndexToModel(viewRow));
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

    private void saveStudent(boolean updating) {
        Student selected = selectedStudent();
        if (busy || updating != (selected != null)) {
            return;
        }
        String studentId = updating ? selected.getStudentId() : studentIdField.getText().strip();
        Student student;
        try {
            Object course = courseComboBox.getEditor().getItem();
            student = new Student(studentId, firstNameField.getText().strip(), lastNameField.getText().strip(),
                    course == null ? "" : course.toString().strip(), contactNumberField.getText().strip());
        } catch (IllegalArgumentException exception) {
            showError("Enter a student ID, first name, last name, course, and contact number.");
            return;
        }

        changeStudent(() -> updating ? studentDao.update(student) : studentDao.create(student),
                updating ? "Student updated." : "Student added.",
                updating ? "Could not update the student." : "Could not add the student.");
    }

    private void deleteStudent() {
        Student student = selectedStudent();
        if (busy || student == null) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete " + student.getFullName() + " (" + student.getStudentId() + ")?",
                "Delete Student", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            changeStudent(() -> studentDao.delete(student.getStudentId()),
                    "Student deleted.", "Could not delete the student.");
        }
    }

    private void changeStudent(Callable<Boolean> change, String successMessage, String failureMessage) {
        runDatabaseTask(change, changed -> {
            if (changed) {
                clearForm();
                studentTableModel.setRowCount(0);
                refreshStudents(successMessage);
            } else {
                showError(failureMessage + " Refresh the list and check whether the student record still exists.");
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
                    busy = false;
                    showError(failureMessage);
                } catch (ExecutionException exception) {
                    busy = false;
                    showError(databaseErrorMessage(exception.getCause(), failureMessage));
                } finally {
                    updateControls();
                    if (!busy && refreshRequested && isShowing()) {
                        refreshStudents(null);
                    }
                }
            }
        }.execute();
    }

    private static String databaseErrorMessage(Throwable cause, String failureMessage) {
        if (cause instanceof SQLException exception) {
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

        setBackground(new java.awt.Color(244, 239, 226));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 36)); // NOI18N
        titleLabel.setForeground(new java.awt.Color(255, 255, 255));
        titleLabel.setText("Student Form");

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(headerPanelLayout.createSequentialGroup()
                .addGap(21, 21, 21)
                .addComponent(titleLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 269, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(headerPanelLayout.createSequentialGroup()
                .addGap(15, 15, 15)
                .addComponent(titleLabel)
                .addContainerGap(14, Short.MAX_VALUE))
        );

        studentFormPanel.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));

        courseComboBox.setEditable(true);

        clearanceValueLabel.setText("—");

        studentIdLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        studentIdLabel.setText("Student ID");

        firstNameLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        firstNameLabel.setText("First Name");
        firstNameLabel.setToolTipText("");

        lastNameLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        lastNameLabel.setText("Last Name");

        courseLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        courseLabel.setText("Course");

        contactNumberLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        contactNumberLabel.setText("Contact Number");

        clearanceLabel.setFont(new java.awt.Font("Serif", 0, 17)); // NOI18N
        clearanceLabel.setText("Clearance Status");

        addButton.setBackground(new java.awt.Color(14, 52, 83));
        addButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        addButton.setForeground(new java.awt.Color(255, 255, 255));
        addButton.setText("Add");

        updateButton.setBackground(new java.awt.Color(14, 52, 83));
        updateButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        updateButton.setForeground(new java.awt.Color(255, 255, 255));
        updateButton.setText("Update");

        deleteButton.setBackground(new java.awt.Color(14, 52, 83));
        deleteButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        deleteButton.setForeground(new java.awt.Color(255, 255, 255));
        deleteButton.setText("Delete");
        deleteButton.setToolTipText("");

        clearButton.setBackground(new java.awt.Color(14, 52, 83));
        clearButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        clearButton.setForeground(new java.awt.Color(255, 255, 255));
        clearButton.setText("Clear");

        javax.swing.GroupLayout studentFormPanelLayout = new javax.swing.GroupLayout(studentFormPanel);
        studentFormPanel.setLayout(studentFormPanelLayout);
        studentFormPanelLayout.setHorizontalGroup(
            studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
            .addGroup(studentFormPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(studentFormPanelLayout.createSequentialGroup()
                        .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(studentFormPanelLayout.createSequentialGroup()
                                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(clearanceLabel)
                                    .addComponent(contactNumberLabel)
                                    .addComponent(courseLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 90, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(lastNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 90, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(firstNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 90, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addGap(0, 0, Short.MAX_VALUE))
                            .addComponent(studentIdLabel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(studentIdField, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(firstNameField, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(lastNameField, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(courseComboBox, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addComponent(contactNumberField, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addComponent(clearanceValueLabel, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addGroup(studentFormPanelLayout.createSequentialGroup()
                        .addComponent(addButton)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(updateButton)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(deleteButton)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(clearButton)
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
        );
        studentFormPanelLayout.setVerticalGroup(
            studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentFormPanelLayout.createSequentialGroup()
                .addGap(16, 16, 16)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(studentIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(studentIdLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(firstNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(firstNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lastNameField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lastNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(courseComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(courseLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(contactNumberField, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(contactNumberLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(clearanceValueLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(clearanceLabel, javax.swing.GroupLayout.PREFERRED_SIZE, 34, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(studentFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(addButton, javax.swing.GroupLayout.PREFERRED_SIZE, 52, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 52, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 52, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 52, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(0, 18, Short.MAX_VALUE))
        );

        searchField.setToolTipText("Search by student ID or name");

        searchButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        searchButton.setText("Search");

        refreshButton.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        refreshButton.setText("Refresh");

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
        studentsScrollPane.setViewportView(studentsTable);

        javax.swing.GroupLayout studentListPanelLayout = new javax.swing.GroupLayout(studentListPanel);
        studentListPanel.setLayout(studentListPanelLayout);
        studentListPanelLayout.setHorizontalGroup(
            studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentListPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentsScrollPane, 0, 470, Short.MAX_VALUE)
                    .addGroup(studentListPanelLayout.createSequentialGroup()
                        .addComponent(searchField)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(searchButton)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(refreshButton)))
                .addContainerGap())
        );
        studentListPanelLayout.setVerticalGroup(
            studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(studentListPanelLayout.createSequentialGroup()
                .addGap(18, 18, 18)
                .addGroup(studentListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 47, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 47, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 47, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(studentsScrollPane, javax.swing.GroupLayout.DEFAULT_SIZE, 338, Short.MAX_VALUE)
                .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(studentFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(studentListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(studentFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(studentListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addContainerGap())
        );
    }// </editor-fold>//GEN-END:initComponents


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
    // End of variables declaration//GEN-END:variables
}

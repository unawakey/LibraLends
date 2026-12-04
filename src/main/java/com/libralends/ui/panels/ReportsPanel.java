/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.ReportDao;
import com.libralends.dao.ReportDao.ActiveBorrowingRow;
import com.libralends.dao.ReportDao.BookAvailabilityRow;
import com.libralends.dao.ReportDao.ClearanceRow;
import com.libralends.dao.ReportDao.SummaryReports;
import com.libralends.ui.UiStyle;
import java.awt.event.HierarchyEvent;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

/**
 *
 * @author k
 */
public class ReportsPanel extends javax.swing.JPanel {

    private static final Logger LOGGER = Logger.getLogger(ReportsPanel.class.getName());
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private boolean loading;
    private boolean refreshPending;
    private boolean reportsLoaded;

    /**
     * Creates new form ReportsPanel
     */
    public ReportsPanel() {
        initComponents();
        UiStyle.buttonContrast(refreshButton);
        UiStyle.buttonHeight(refreshButton);
        UiStyle.tabs(reportsTabbedPane);
        setColumnWidths(activeBorrowingsTable, 62, 74, 104, 55, 74, 124, 108, 108, 58);
        setColumnWidths(bookAvailabilityTable, 82, 196, 104, 126, 126, 132);
        setColumnWidths(clearanceTable, 81, 115, 62, 123, 136, 132, 117);
        UiStyle.table(activeBorrowingsTable, activeBorrowingsScrollPane);
        UiStyle.table(bookAvailabilityTable, bookAvailabilityScrollPane);
        UiStyle.table(clearanceTable, clearanceScrollPane);
        refreshButton.addActionListener(event -> refreshReports());
        reportsTabbedPane.addChangeListener(event -> updateEmptyStatus());
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshReports();
            }
        });
    }

    private static void setColumnWidths(JTable table, int... widths) {
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
    }

    private void refreshReports() {
        if (loading) {
            refreshPending = true;
            return;
        }
        loading = true;
        refreshButton.setEnabled(false);
        loadingStatusLabel.setText("Loading reports…");

        new SwingWorker<SummaryReports, Void>() {
            @Override
            protected SummaryReports doInBackground() throws SQLException {
                return new ReportDao().loadSummaryReports();
            }

            @Override
            protected void done() {
                loading = false;
                if (refreshPending) {
                    refreshPending = false;
                    refreshReports();
                    return;
                }
                refreshButton.setEnabled(true);
                try {
                    displayReports(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showLoadFailure(exception);
                } catch (ExecutionException exception) {
                    showLoadFailure(exception.getCause());
                }
            }
        }.execute();
    }

    private void displayReports(SummaryReports reports) {
        activeBorrowingsValueLabel.setText(Long.toString(reports.activeCount()));
        overdueBorrowingsValueLabel.setText(Long.toString(reports.overdueCount()));
        studentsOnHoldValueLabel.setText(Long.toString(reports.studentsOnHold()));

        DefaultTableModel activeModel = clearTable(activeBorrowingsTable);
        for (ActiveBorrowingRow row : reports.activeBorrowings()) {
            activeModel.addRow(new Object[] {row.borrowId(), row.studentId(), row.studentName(), row.course(),
                row.copyId(), row.bookTitle(), row.borrowDate().format(DATE_FORMAT),
                row.dueDate().format(DATE_FORMAT), row.overdue() ? "Overdue" : "Active"});
        }
        DefaultTableModel availabilityModel = clearTable(bookAvailabilityTable);
        for (BookAvailabilityRow row : reports.bookAvailability()) {
            availabilityModel.addRow(new Object[] {row.bookId(), row.bookTitle(), row.totalCopies(),
                row.availableCopies(), row.borrowedCopies(), row.unavailableCopies()});
        }
        DefaultTableModel clearanceModel = clearTable(clearanceTable);
        for (ClearanceRow row : reports.clearance()) {
            clearanceModel.addRow(new Object[] {row.studentId(), row.studentName(), row.course(),
                row.activeBorrowings(), row.overdueBorrowings(), row.pendingObligations(),
                row.onHold() ? "On Hold" : "Cleared"});
        }
        reportsLoaded = true;
        updateEmptyStatus();
    }

    private void updateEmptyStatus() {
        if (loading || !reportsLoaded) {
            return;
        }
        String status = switch (reportsTabbedPane.getSelectedIndex()) {
            case 0 -> activeBorrowingsTable.getRowCount() == 0 ? "No active borrowing records." : " ";
            case 1 -> bookAvailabilityTable.getRowCount() == 0 ? "No book titles." : " ";
            case 2 -> clearanceTable.getRowCount() == 0
                    ? "No students with pending obligations or overdue borrowings." : " ";
            default -> " ";
        };
        loadingStatusLabel.setText(status);
    }

    private void showLoadFailure(Throwable failure) {
        LOGGER.log(Level.WARNING, "Could not load summary reports", failure);
        reportsLoaded = false;
        activeBorrowingsValueLabel.setText("—");
        overdueBorrowingsValueLabel.setText("—");
        studentsOnHoldValueLabel.setText("—");
        clearTable(activeBorrowingsTable);
        clearTable(bookAvailabilityTable);
        clearTable(clearanceTable);
        loadingStatusLabel.setText("Could not load summary reports. Try Refresh again.");
    }

    private static DefaultTableModel clearTable(JTable table) {
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        return model;
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        summaryPanel = new javax.swing.JPanel();
        headerPanel = new javax.swing.JPanel();
        reportsTitleLabel = new javax.swing.JLabel();
        refreshButton = new javax.swing.JButton();
        statisticsPanel = new javax.swing.JPanel();
        activeBorrowingsCard = new javax.swing.JPanel();
        activeBorrowingsTitleLabel = new javax.swing.JLabel();
        activeBorrowingsValueLabel = new javax.swing.JLabel();
        overdueBorrowingsCard = new javax.swing.JPanel();
        overdueBorrowingsTitleLabel = new javax.swing.JLabel();
        overdueBorrowingsValueLabel = new javax.swing.JLabel();
        studentsOnHoldCard = new javax.swing.JPanel();
        studentsOnHoldTitleLabel = new javax.swing.JLabel();
        studentsOnHoldValueLabel = new javax.swing.JLabel();
        reportsTabbedPane = new javax.swing.JTabbedPane();
        activeBorrowingsScrollPane = new javax.swing.JScrollPane();
        activeBorrowingsTable = new javax.swing.JTable();
        bookAvailabilityScrollPane = new javax.swing.JScrollPane();
        bookAvailabilityTable = new javax.swing.JTable();
        clearanceScrollPane = new javax.swing.JScrollPane();
        clearanceTable = new javax.swing.JTable();
        loadingStatusLabel = new javax.swing.JLabel();

        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
        setLayout(new java.awt.BorderLayout(0, 12));

        summaryPanel.setOpaque(false);
        summaryPanel.setLayout(new java.awt.BorderLayout(0, 12));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 21, 14, 21));

        reportsTitleLabel.setFont(new java.awt.Font("Serif", 0, 36)); // NOI18N
        reportsTitleLabel.setForeground(new java.awt.Color(255, 255, 255));
        reportsTitleLabel.setText("Summary Reports");

        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setText("Refresh");

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(headerPanelLayout.createSequentialGroup()
                .addComponent(reportsTitleLabel)
                .addGap(10, 10, Short.MAX_VALUE)
                .addComponent(refreshButton))
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.CENTER)
            .addComponent(reportsTitleLabel)
            .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
        );

        summaryPanel.add(headerPanel, java.awt.BorderLayout.NORTH);

        statisticsPanel.setOpaque(false);
        statisticsPanel.setLayout(new java.awt.GridLayout(1, 3, 8, 0));

        activeBorrowingsCard.setBackground(new java.awt.Color(224, 225, 246));
        activeBorrowingsCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        activeBorrowingsCard.setLayout(new java.awt.BorderLayout(0, 4));

        activeBorrowingsTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        activeBorrowingsTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        activeBorrowingsTitleLabel.setText("Active Borrowings");
        activeBorrowingsCard.add(activeBorrowingsTitleLabel, java.awt.BorderLayout.NORTH);

        activeBorrowingsValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        activeBorrowingsValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        activeBorrowingsValueLabel.setText("—");
        activeBorrowingsCard.add(activeBorrowingsValueLabel, java.awt.BorderLayout.CENTER);

        statisticsPanel.add(activeBorrowingsCard);

        overdueBorrowingsCard.setBackground(new java.awt.Color(253, 227, 204));
        overdueBorrowingsCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        overdueBorrowingsCard.setLayout(new java.awt.BorderLayout(0, 4));

        overdueBorrowingsTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        overdueBorrowingsTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        overdueBorrowingsTitleLabel.setText("Overdue Borrowings");
        overdueBorrowingsCard.add(overdueBorrowingsTitleLabel, java.awt.BorderLayout.NORTH);

        overdueBorrowingsValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        overdueBorrowingsValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        overdueBorrowingsValueLabel.setText("—");
        overdueBorrowingsCard.add(overdueBorrowingsValueLabel, java.awt.BorderLayout.CENTER);

        statisticsPanel.add(overdueBorrowingsCard);

        studentsOnHoldCard.setBackground(new java.awt.Color(253, 228, 152));
        studentsOnHoldCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        studentsOnHoldCard.setLayout(new java.awt.BorderLayout(0, 4));

        studentsOnHoldTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        studentsOnHoldTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        studentsOnHoldTitleLabel.setText("Students on Hold");
        studentsOnHoldCard.add(studentsOnHoldTitleLabel, java.awt.BorderLayout.NORTH);

        studentsOnHoldValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        studentsOnHoldValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        studentsOnHoldValueLabel.setText("—");
        studentsOnHoldCard.add(studentsOnHoldValueLabel, java.awt.BorderLayout.CENTER);

        statisticsPanel.add(studentsOnHoldCard);

        summaryPanel.add(statisticsPanel, java.awt.BorderLayout.CENTER);

        add(summaryPanel, java.awt.BorderLayout.NORTH);

        reportsTabbedPane.setFont(new java.awt.Font("Serif", 1, 14)); // NOI18N
        reportsTabbedPane.setBackground(new java.awt.Color(245, 241, 232));
        reportsTabbedPane.setForeground(new java.awt.Color(14, 52, 83));

        activeBorrowingsTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        activeBorrowingsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Borrow ID", "Student ID", "Student Name", "Course", "Copy ID", "Book Title", "Borrow Date", "Due Date", "Status"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        activeBorrowingsTable.setFillsViewportHeight(true);
        activeBorrowingsScrollPane.setViewportView(activeBorrowingsTable);

        reportsTabbedPane.addTab("Active Borrowings", activeBorrowingsScrollPane);

        bookAvailabilityTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        bookAvailabilityTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Book ID", "Book Title", "Total Copies", "Available Copies", "Borrowed Copies", "Unavailable Copies"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        bookAvailabilityTable.setFillsViewportHeight(true);
        bookAvailabilityScrollPane.setViewportView(bookAvailabilityTable);

        reportsTabbedPane.addTab("Book Availability", bookAvailabilityScrollPane);

        clearanceTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        clearanceTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Student ID", "Student Name", "Course", "Active Borrowings", "Overdue Borrowings", "Pending Obligations", "Clearance Status"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        clearanceTable.setFillsViewportHeight(true);
        clearanceScrollPane.setViewportView(clearanceTable);

        reportsTabbedPane.addTab("Clearance & Overdue", clearanceScrollPane);

        add(reportsTabbedPane, java.awt.BorderLayout.CENTER);

        loadingStatusLabel.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        loadingStatusLabel.setText(" ");
        add(loadingStatusLabel, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel activeBorrowingsCard;
    private javax.swing.JScrollPane activeBorrowingsScrollPane;
    private javax.swing.JTable activeBorrowingsTable;
    private javax.swing.JLabel activeBorrowingsTitleLabel;
    private javax.swing.JLabel activeBorrowingsValueLabel;
    private javax.swing.JScrollPane bookAvailabilityScrollPane;
    private javax.swing.JTable bookAvailabilityTable;
    private javax.swing.JScrollPane clearanceScrollPane;
    private javax.swing.JTable clearanceTable;
    private javax.swing.JPanel headerPanel;
    private javax.swing.JLabel loadingStatusLabel;
    private javax.swing.JPanel overdueBorrowingsCard;
    private javax.swing.JLabel overdueBorrowingsTitleLabel;
    private javax.swing.JLabel overdueBorrowingsValueLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JTabbedPane reportsTabbedPane;
    private javax.swing.JLabel reportsTitleLabel;
    private javax.swing.JPanel statisticsPanel;
    private javax.swing.JPanel studentsOnHoldCard;
    private javax.swing.JLabel studentsOnHoldTitleLabel;
    private javax.swing.JLabel studentsOnHoldValueLabel;
    private javax.swing.JPanel summaryPanel;
    // End of variables declaration//GEN-END:variables
}

/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.dao.BookCopyDao;
import com.libralends.dao.BookCopyDao.CopyCounts;
import com.libralends.dao.BorrowingRecordDao;
import com.libralends.dao.BorrowingRecordDao.ActiveLoanCounts;
import com.libralends.dao.BorrowingRecordDao.ActiveLoanRow;
import com.libralends.database.DatabaseConnection;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.RowSorter;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;

/**
 *
 * @author Aila Operio Moscoso
 */
public class DashboardPanel extends javax.swing.JPanel {

    private static final Logger LOGGER = Logger.getLogger(DashboardPanel.class.getName());
    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DUE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private Runnable showBorrowBook;
    private Runnable showReturns;
    private boolean loading;
    private boolean refreshPending;

    /**
     * Creates new form DashboardPanel
     */
    public DashboardPanel() {
        initComponents();
        JButton[] actionButtons = {refreshButton, newBorrowButton, processReturnsButton};
        for (JButton button : actionButtons) {
            Color enabledText = button.getForeground();
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? enabledText : new Color(71, 78, 86)));
        }
        configureTableHeader();
        for (JButton button : new JButton[] {newBorrowButton, processReturnsButton, refreshButton}) {
            button.setPreferredSize(new Dimension(button.getPreferredSize().width, 32));
        }
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshDashboard();
            }
        });
    }

    private void configureTableHeader() {
        JTable table = borrowingRecordsTable;
        JScrollPane scrollPane = borrowingRecordsScrollPane;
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

    public void setCirculationShortcuts(Runnable showBorrowBook, Runnable showReturns) {
        this.showBorrowBook = showBorrowBook;
        this.showReturns = showReturns;
    }

    private void refreshDashboard() {
        if (loading) {
            refreshPending = true;
            return;
        }
        loading = true;
        refreshButton.setEnabled(false);
        timeLabel.setText(LocalTime.now().format(CLOCK_FORMAT));
        loadingStatusLabel.setText("Loading dashboard…");
        loadingStatusLabel.setToolTipText(null);

        new SwingWorker<DashboardData, Void>() {
            @Override
            protected DashboardData doInBackground() throws SQLException {
                return loadDashboard();
            }

            @Override
            protected void done() {
                loading = false;
                if (refreshPending) {
                    refreshPending = false;
                    refreshDashboard();
                    return;
                }
                refreshButton.setEnabled(true);
                try {
                    displayDashboard(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showLoadFailure(exception);
                } catch (ExecutionException exception) {
                    showLoadFailure(exception.getCause());
                }
            }
        }.execute();
    }

    private static DashboardData loadDashboard() throws SQLException {
        BookCopyDao copies = new BookCopyDao();
        BorrowingRecordDao borrowing = new BorrowingRecordDao();
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            CopyCounts copyCounts = copies.countInventory(connection);
            ActiveLoanCounts loanCounts = borrowing.countActiveLoans(connection);
            List<ActiveLoanRow> rows = borrowing.findActiveLoanRows(connection, loanCounts.asOf());
            connection.commit();
            return new DashboardData(copyCounts, loanCounts, rows);
        }
    }

    private void displayDashboard(DashboardData data) {
        totalCopiesValueLabel.setText(Long.toString(data.copies().total()));
        availableCopiesValueLabel.setText(Long.toString(data.copies().available()));
        borrowedCopiesValueLabel.setText(Long.toString(data.loans().active()));
        overdueValueLabel.setText(Long.toString(data.loans().overdue()));

        DefaultTableModel model = (DefaultTableModel) borrowingRecordsTable.getModel();
        model.setRowCount(0);
        for (ActiveLoanRow row : data.rows()) {
            model.addRow(new Object[] {row.borrowId(), row.studentName(), row.copyId(), row.bookTitle(),
                row.dueDate().format(DUE_DATE_FORMAT), row.overdue() ? "Overdue" : "Active"});
        }
        loadingStatusLabel.setText(data.rows().isEmpty() ? "No active borrowing records." : " ");
    }

    private void showLoadFailure(Throwable failure) {
        LOGGER.log(Level.WARNING, "Could not load dashboard data", failure);
        totalCopiesValueLabel.setText("—");
        availableCopiesValueLabel.setText("—");
        borrowedCopiesValueLabel.setText("—");
        overdueValueLabel.setText("—");
        ((DefaultTableModel) borrowingRecordsTable.getModel()).setRowCount(0);
        if (failure instanceof SQLException && failure.getCause() instanceof IOException) {
            loadingStatusLabel.setText(failure.getMessage());
            loadingStatusLabel.setToolTipText(failure.getMessage());
        } else {
            loadingStatusLabel.setText("Could not load dashboard data. Try Refresh again.");
        }
    }

    private record DashboardData(CopyCounts copies, ActiveLoanCounts loans, List<ActiveLoanRow> rows) {
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        dashboardContentPanel = new javax.swing.JPanel();
        headerPanel = new javax.swing.JPanel();
        greetingLabel = new javax.swing.JLabel();
        timeLabel = new javax.swing.JLabel();
        closingTimeLabel = new javax.swing.JLabel();
        statisticsPanel = new javax.swing.JPanel();
        totalCopiesCard = new javax.swing.JPanel();
        totalCopiesTitleLabel = new javax.swing.JLabel();
        totalCopiesValueLabel = new javax.swing.JLabel();
        availableCopiesCard = new javax.swing.JPanel();
        availableCopiesTitleLabel = new javax.swing.JLabel();
        availableCopiesValueLabel = new javax.swing.JLabel();
        borrowedCopiesCard = new javax.swing.JPanel();
        borrowedCopiesTitleLabel = new javax.swing.JLabel();
        borrowedCopiesValueLabel = new javax.swing.JLabel();
        overdueCard = new javax.swing.JPanel();
        overdueTitleLabel = new javax.swing.JLabel();
        overdueValueLabel = new javax.swing.JLabel();
        shortcutsPanel = new javax.swing.JPanel();
        newBorrowButton = new javax.swing.JButton();
        processReturnsButton = new javax.swing.JButton();
        borrowingRecordsPanel = new javax.swing.JPanel();
        recordsHeaderPanel = new javax.swing.JPanel();
        borrowingRecordsTitleLabel = new javax.swing.JLabel();
        refreshButton = new javax.swing.JButton();
        borrowingRecordsScrollPane = new javax.swing.JScrollPane();
        borrowingRecordsTable = new javax.swing.JTable();
        loadingStatusLabel = new javax.swing.JLabel();

        setBackground(new java.awt.Color(244, 239, 226));
        setLayout(new java.awt.BorderLayout());

        dashboardContentPanel.setBackground(new java.awt.Color(244, 239, 226));
        dashboardContentPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 21, 14, 21));

        greetingLabel.setFont(new java.awt.Font("Serif", 0, 36)); // NOI18N
        greetingLabel.setForeground(new java.awt.Color(255, 255, 255));
        greetingLabel.setText("Welcome, Librarian! | Circulation Desk");

        timeLabel.setFont(new java.awt.Font("Serif", 1, 16)); // NOI18N
        timeLabel.setForeground(new java.awt.Color(255, 255, 255));
        timeLabel.setText("—");

        closingTimeLabel.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        closingTimeLabel.setForeground(new java.awt.Color(255, 255, 255));
        closingTimeLabel.setText("Library Closes: 5:00 PM");

        javax.swing.GroupLayout headerPanelLayout = new javax.swing.GroupLayout(headerPanel);
        headerPanel.setLayout(headerPanelLayout);
        headerPanelLayout.setHorizontalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(headerPanelLayout.createSequentialGroup()
                .addComponent(greetingLabel)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGroup(headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(timeLabel)
                    .addComponent(closingTimeLabel)))
        );
        headerPanelLayout.setVerticalGroup(
            headerPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.CENTER)
            .addComponent(greetingLabel)
            .addGroup(headerPanelLayout.createSequentialGroup()
                .addComponent(timeLabel)
                .addGap(3, 3, 3)
                .addComponent(closingTimeLabel))
        );

        statisticsPanel.setOpaque(false);
        statisticsPanel.setLayout(new java.awt.GridLayout(1, 4, 8, 0));

        totalCopiesCard.setBackground(new java.awt.Color(215, 233, 247));
        totalCopiesCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));

        totalCopiesTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        totalCopiesTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        totalCopiesTitleLabel.setText("Total Book Copies");

        totalCopiesValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        totalCopiesValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        totalCopiesValueLabel.setText("—");

        javax.swing.GroupLayout totalCopiesCardLayout = new javax.swing.GroupLayout(totalCopiesCard);
        totalCopiesCard.setLayout(totalCopiesCardLayout);
        totalCopiesCardLayout.setHorizontalGroup(
            totalCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(totalCopiesTitleLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(totalCopiesValueLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        totalCopiesCardLayout.setVerticalGroup(
            totalCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(totalCopiesCardLayout.createSequentialGroup()
                .addComponent(totalCopiesTitleLabel)
                .addGap(4, 4, 4)
                .addComponent(totalCopiesValueLabel))
        );

        statisticsPanel.add(totalCopiesCard);

        availableCopiesCard.setBackground(new java.awt.Color(208, 241, 220));
        availableCopiesCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));

        availableCopiesTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        availableCopiesTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        availableCopiesTitleLabel.setText("Available Copies");

        availableCopiesValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        availableCopiesValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        availableCopiesValueLabel.setText("—");

        javax.swing.GroupLayout availableCopiesCardLayout = new javax.swing.GroupLayout(availableCopiesCard);
        availableCopiesCard.setLayout(availableCopiesCardLayout);
        availableCopiesCardLayout.setHorizontalGroup(
            availableCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(availableCopiesTitleLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(availableCopiesValueLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        availableCopiesCardLayout.setVerticalGroup(
            availableCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(availableCopiesCardLayout.createSequentialGroup()
                .addComponent(availableCopiesTitleLabel)
                .addGap(4, 4, 4)
                .addComponent(availableCopiesValueLabel))
        );

        statisticsPanel.add(availableCopiesCard);

        borrowedCopiesCard.setBackground(new java.awt.Color(224, 225, 246));
        borrowedCopiesCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));

        borrowedCopiesTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        borrowedCopiesTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        borrowedCopiesTitleLabel.setText("Currently Borrowed");

        borrowedCopiesValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        borrowedCopiesValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        borrowedCopiesValueLabel.setText("—");

        javax.swing.GroupLayout borrowedCopiesCardLayout = new javax.swing.GroupLayout(borrowedCopiesCard);
        borrowedCopiesCard.setLayout(borrowedCopiesCardLayout);
        borrowedCopiesCardLayout.setHorizontalGroup(
            borrowedCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(borrowedCopiesTitleLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(borrowedCopiesValueLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        borrowedCopiesCardLayout.setVerticalGroup(
            borrowedCopiesCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(borrowedCopiesCardLayout.createSequentialGroup()
                .addComponent(borrowedCopiesTitleLabel)
                .addGap(4, 4, 4)
                .addComponent(borrowedCopiesValueLabel))
        );

        statisticsPanel.add(borrowedCopiesCard);

        overdueCard.setBackground(new java.awt.Color(253, 227, 204));
        overdueCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));

        overdueTitleLabel.setFont(new java.awt.Font("Serif", 0, 14)); // NOI18N
        overdueTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        overdueTitleLabel.setText("Overdue");

        overdueValueLabel.setFont(new java.awt.Font("Serif", 1, 24)); // NOI18N
        overdueValueLabel.setForeground(new java.awt.Color(14, 52, 83));
        overdueValueLabel.setText("—");

        javax.swing.GroupLayout overdueCardLayout = new javax.swing.GroupLayout(overdueCard);
        overdueCard.setLayout(overdueCardLayout);
        overdueCardLayout.setHorizontalGroup(
            overdueCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(overdueTitleLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(overdueValueLabel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        overdueCardLayout.setVerticalGroup(
            overdueCardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(overdueCardLayout.createSequentialGroup()
                .addComponent(overdueTitleLabel)
                .addGap(4, 4, 4)
                .addComponent(overdueValueLabel))
        );

        statisticsPanel.add(overdueCard);

        shortcutsPanel.setOpaque(false);
        shortcutsPanel.setLayout(new java.awt.GridLayout(1, 2, 8, 0));

        newBorrowButton.setBackground(new java.awt.Color(26, 112, 107));
        newBorrowButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        newBorrowButton.setForeground(new java.awt.Color(255, 255, 255));
        newBorrowButton.setText("New Borrow Transaction");
        newBorrowButton.addActionListener(this::newBorrowButtonActionPerformed);
        shortcutsPanel.add(newBorrowButton);

        processReturnsButton.setBackground(new java.awt.Color(14, 52, 83));
        processReturnsButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        processReturnsButton.setForeground(new java.awt.Color(255, 255, 255));
        processReturnsButton.setText("Process Book Returns");
        processReturnsButton.addActionListener(this::processReturnsButtonActionPerformed);
        shortcutsPanel.add(processReturnsButton);

        borrowingRecordsPanel.setOpaque(false);
        borrowingRecordsPanel.setLayout(new java.awt.BorderLayout(0, 6));

        recordsHeaderPanel.setOpaque(false);
        recordsHeaderPanel.setLayout(new java.awt.BorderLayout());

        borrowingRecordsTitleLabel.setFont(new java.awt.Font("Serif", 1, 16)); // NOI18N
        borrowingRecordsTitleLabel.setForeground(new java.awt.Color(14, 52, 83));
        borrowingRecordsTitleLabel.setText("Active Borrowing Records");
        recordsHeaderPanel.add(borrowingRecordsTitleLabel, java.awt.BorderLayout.CENTER);

        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setFont(new java.awt.Font("Serif", 1, 13)); // NOI18N
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setText("Refresh");
        refreshButton.addActionListener(this::refreshButtonActionPerformed);
        recordsHeaderPanel.add(refreshButton, java.awt.BorderLayout.EAST);

        borrowingRecordsPanel.add(recordsHeaderPanel, java.awt.BorderLayout.NORTH);

        borrowingRecordsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        borrowingRecordsTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        borrowingRecordsTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Borrow ID", "Student Name", "Copy ID", "Book Title", "Due Date", "Status"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        borrowingRecordsTable.setBackground(java.awt.Color.WHITE);
        borrowingRecordsTable.setForeground(new java.awt.Color(20, 35, 55));
        borrowingRecordsTable.setFillsViewportHeight(true);
        borrowingRecordsTable.setGridColor(new java.awt.Color(231, 229, 223));
        borrowingRecordsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        borrowingRecordsTable.setRowHeight(25);
        borrowingRecordsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        borrowingRecordsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        borrowingRecordsTable.setShowHorizontalLines(true);
        borrowingRecordsTable.setShowVerticalLines(false);
        borrowingRecordsScrollPane.setViewportView(borrowingRecordsTable);

        borrowingRecordsPanel.add(borrowingRecordsScrollPane, java.awt.BorderLayout.CENTER);

        loadingStatusLabel.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        loadingStatusLabel.setText(" ");
        borrowingRecordsPanel.add(loadingStatusLabel, java.awt.BorderLayout.SOUTH);

        javax.swing.GroupLayout dashboardContentPanelLayout = new javax.swing.GroupLayout(dashboardContentPanel);
        dashboardContentPanel.setLayout(dashboardContentPanelLayout);
        dashboardContentPanelLayout.setHorizontalGroup(
            dashboardContentPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(statisticsPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(shortcutsPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(borrowingRecordsPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        dashboardContentPanelLayout.setVerticalGroup(
            dashboardContentPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(dashboardContentPanelLayout.createSequentialGroup()
                .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(12, 12, 12)
                .addComponent(statisticsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(12, 12, 12)
                .addComponent(shortcutsPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(12, 12, 12)
                .addComponent(borrowingRecordsPanel, javax.swing.GroupLayout.DEFAULT_SIZE, 180, Short.MAX_VALUE))
        );

        add(dashboardContentPanel, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        refreshDashboard();
    }//GEN-LAST:event_refreshButtonActionPerformed

    private void newBorrowButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_newBorrowButtonActionPerformed
        if (showBorrowBook != null) {
            showBorrowBook.run();
        }
    }//GEN-LAST:event_newBorrowButtonActionPerformed

    private void processReturnsButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_processReturnsButtonActionPerformed
        if (showReturns != null) {
            showReturns.run();
        }
    }//GEN-LAST:event_processReturnsButtonActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel availableCopiesCard;
    private javax.swing.JLabel availableCopiesTitleLabel;
    private javax.swing.JLabel availableCopiesValueLabel;
    private javax.swing.JPanel borrowedCopiesCard;
    private javax.swing.JLabel borrowedCopiesTitleLabel;
    private javax.swing.JLabel borrowedCopiesValueLabel;
    private javax.swing.JPanel borrowingRecordsPanel;
    private javax.swing.JScrollPane borrowingRecordsScrollPane;
    private javax.swing.JTable borrowingRecordsTable;
    private javax.swing.JLabel borrowingRecordsTitleLabel;
    private javax.swing.JLabel closingTimeLabel;
    private javax.swing.JPanel dashboardContentPanel;
    private javax.swing.JLabel greetingLabel;
    private javax.swing.JPanel headerPanel;
    private javax.swing.JLabel loadingStatusLabel;
    private javax.swing.JButton newBorrowButton;
    private javax.swing.JPanel overdueCard;
    private javax.swing.JLabel overdueTitleLabel;
    private javax.swing.JLabel overdueValueLabel;
    private javax.swing.JButton processReturnsButton;
    private javax.swing.JPanel recordsHeaderPanel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JPanel shortcutsPanel;
    private javax.swing.JPanel statisticsPanel;
    private javax.swing.JLabel timeLabel;
    private javax.swing.JPanel totalCopiesCard;
    private javax.swing.JLabel totalCopiesTitleLabel;
    private javax.swing.JLabel totalCopiesValueLabel;
    // End of variables declaration//GEN-END:variables
}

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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.Painter;
import javax.swing.RowSorter;
import javax.swing.SwingWorker;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.nimbus.NimbusLookAndFeel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;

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
        Color enabledText = refreshButton.getForeground();
        refreshButton.addPropertyChangeListener("enabled", event ->
                refreshButton.setForeground(refreshButton.isEnabled() ? enabledText : new Color(71, 78, 86)));
        refreshButton.setPreferredSize(new Dimension(refreshButton.getPreferredSize().width, 32));
        configureTabColors();
        setColumnWidths(activeBorrowingsTable, 62, 74, 104, 55, 74, 124, 108, 108, 58);
        setColumnWidths(bookAvailabilityTable, 82, 196, 104, 126, 126, 132);
        setColumnWidths(clearanceTable, 81, 115, 62, 123, 136, 132, 117);
        configureTableHeader(activeBorrowingsTable, activeBorrowingsScrollPane);
        configureTableHeader(bookAvailabilityTable, bookAvailabilityScrollPane);
        configureTableHeader(clearanceTable, clearanceScrollPane);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshReports();
            }
        });
    }

    private static void configureTableHeader(JTable table, JScrollPane scrollPane) {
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

    private void configureTabColors() {
        if (!(UIManager.getLookAndFeel() instanceof NimbusLookAndFeel)) {
            return;
        }

        // Scope the colors to this tab strip and keep Nimbus layout and keyboard behavior.
        Color muted = new Color(231, 229, 223);
        Color section = new Color(245, 241, 232);
        Color navy = new Color(14, 52, 83);
        UIDefaults colors = new UIDefaults();
        String tab = "TabbedPane:TabbedPaneTab";
        colors.put(tab + "[Enabled].backgroundPainter", tabBackground(muted, section));
        colors.put(tab + "[Enabled+MouseOver].backgroundPainter", tabBackground(section, section));
        colors.put(tab + "[Enabled+Pressed].backgroundPainter", tabBackground(section, section));
        Color focusBorder = new Color(244, 239, 226);
        for (String state : List.of("Selected", "MouseOver+Selected", "Pressed+Selected",
                "Focused+Selected", "Focused+MouseOver+Selected", "Focused+Pressed+Selected")) {
            Color border = state.startsWith("Focused") ? focusBorder : section;
            colors.put(tab + "[" + state + "].backgroundPainter", tabBackground(navy, border));
            colors.put(tab + "[" + state + "].textForeground", Color.WHITE);
        }
        Painter<JTabbedPane> tabRule = (graphics, component, width, height) -> {
            graphics.setColor(muted);
            graphics.drawLine(0, height - 1, width - 1, height - 1);
        };
        colors.put("TabbedPane:TabbedPaneTabArea[Enabled].backgroundPainter", tabRule);
        reportsTabbedPane.putClientProperty("Nimbus.Overrides", colors);
    }

    private static Painter<JTabbedPane> tabBackground(Color background, Color border) {
        return (graphics, component, width, height) -> {
            graphics.setColor(background);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(border);
            graphics.drawRect(0, 0, width - 1, height - 1);
        };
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
        refreshButton.addActionListener(this::refreshButtonActionPerformed);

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
        reportsTabbedPane.addChangeListener(this::reportsTabbedPaneStateChanged);

        activeBorrowingsScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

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
        activeBorrowingsTable.setBackground(java.awt.Color.WHITE);
        activeBorrowingsTable.setForeground(new java.awt.Color(20, 35, 55));
        activeBorrowingsTable.setGridColor(new java.awt.Color(231, 229, 223));
        activeBorrowingsTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        activeBorrowingsTable.setRowHeight(25);
        activeBorrowingsTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        activeBorrowingsTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        activeBorrowingsTable.setShowHorizontalLines(true);
        activeBorrowingsTable.setShowVerticalLines(false);
        activeBorrowingsScrollPane.setViewportView(activeBorrowingsTable);

        reportsTabbedPane.addTab("Active Borrowings", activeBorrowingsScrollPane);

        bookAvailabilityScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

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
        bookAvailabilityTable.setBackground(java.awt.Color.WHITE);
        bookAvailabilityTable.setForeground(new java.awt.Color(20, 35, 55));
        bookAvailabilityTable.setGridColor(new java.awt.Color(231, 229, 223));
        bookAvailabilityTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        bookAvailabilityTable.setRowHeight(25);
        bookAvailabilityTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        bookAvailabilityTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        bookAvailabilityTable.setShowHorizontalLines(true);
        bookAvailabilityTable.setShowVerticalLines(false);
        bookAvailabilityScrollPane.setViewportView(bookAvailabilityTable);

        reportsTabbedPane.addTab("Book Availability", bookAvailabilityScrollPane);

        clearanceScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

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
        clearanceTable.setBackground(java.awt.Color.WHITE);
        clearanceTable.setForeground(new java.awt.Color(20, 35, 55));
        clearanceTable.setGridColor(new java.awt.Color(231, 229, 223));
        clearanceTable.setIntercellSpacing(new java.awt.Dimension(0, 1));
        clearanceTable.setRowHeight(25);
        clearanceTable.setSelectionBackground(new java.awt.Color(14, 52, 83));
        clearanceTable.setSelectionForeground(new java.awt.Color(255, 255, 255));
        clearanceTable.setShowHorizontalLines(true);
        clearanceTable.setShowVerticalLines(false);
        clearanceScrollPane.setViewportView(clearanceTable);

        reportsTabbedPane.addTab("Clearance & Overdue", clearanceScrollPane);

        add(reportsTabbedPane, java.awt.BorderLayout.CENTER);

        loadingStatusLabel.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        loadingStatusLabel.setText(" ");
        add(loadingStatusLabel, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    private void refreshButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_refreshButtonActionPerformed
        refreshReports();
    }//GEN-LAST:event_refreshButtonActionPerformed

    private void reportsTabbedPaneStateChanged(javax.swing.event.ChangeEvent evt) {//GEN-FIRST:event_reportsTabbedPaneStateChanged
        updateEmptyStatus();
    }//GEN-LAST:event_reportsTabbedPaneStateChanged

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

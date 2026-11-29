package com.libralends.ui.panels;

import com.libralends.model.Student;
import com.libralends.ui.UiStyle;

import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BorrowersCardPanel extends javax.swing.JPanel {

    public BorrowersCardPanel() {
        initComponents();
        UiStyle.tabs(borrowingTabs);
    }

    static void configureTable(JTable table, JScrollPane scrollPane, TableRowSorter<DefaultTableModel> sorter,
                               int... preferredWidths) {
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        UiStyle.table(table, scrollPane);
        var columns = table.getColumnModel();
        int baseWidth = 0;
        for (int index = 0; index < preferredWidths.length; index++) {
            var column = columns.getColumn(index);
            int width = Math.max(preferredWidths[index], column.getMinWidth());
            column.setPreferredWidth(width);
            baseWidth += width;
        }

        var studentColumn = table.getColumn("Student Name");
        var titleColumn = table.getColumn("Book Title");
        int studentWidth = studentColumn.getPreferredWidth();
        int titleWidth = titleColumn.getPreferredWidth();
        int preferredWidth = baseWidth;
        scrollPane.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                int difference = scrollPane.getViewport().getWidth() - preferredWidth;
                int studentChange = Math.max(studentColumn.getMinWidth() - studentWidth, difference / 2);
                int titleChange = Math.max(titleColumn.getMinWidth() - titleWidth, difference - studentChange);
                studentColumn.setPreferredWidth(studentWidth + studentChange);
                titleColumn.setPreferredWidth(titleWidth + titleChange);
            }
        });
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        headerPanel = new javax.swing.JPanel();
        titleLabel = new javax.swing.JLabel();
        borrowingTabs = new javax.swing.JTabbedPane();
        borrowingPanel = new com.libralends.ui.panels.BorrowingPanel();
        obligationsPanel = new com.libralends.ui.panels.ObligationsPanel();

        borrowingTabs.setFont(new java.awt.Font("Serif", 1, 14));
        borrowingTabs.setBackground(new java.awt.Color(245, 241, 232));
        borrowingTabs.setForeground(new java.awt.Color(14, 52, 83));
        setBackground(new java.awt.Color(244, 239, 226));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));

        headerPanel.setBackground(new java.awt.Color(14, 52, 83));
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 21, 14, 21));

        titleLabel.setFont(new java.awt.Font("Serif", 0, 36));
        titleLabel.setForeground(new java.awt.Color(255, 255, 255));
        titleLabel.setText("Borrower's Card");

        borrowingTabs.addTab("Borrowing & Returns", borrowingPanel);
        borrowingTabs.addTab("Obligations", obligationsPanel);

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

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(headerPanel, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(borrowingTabs, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(headerPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(8, 8, 8)
                .addComponent(borrowingTabs, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private com.libralends.ui.panels.BorrowingPanel borrowingPanel;
    private javax.swing.JTabbedPane borrowingTabs;
    private javax.swing.JPanel headerPanel;
    private com.libralends.ui.panels.ObligationsPanel obligationsPanel;
    private javax.swing.JLabel titleLabel;
    // End of variables declaration//GEN-END:variables
}

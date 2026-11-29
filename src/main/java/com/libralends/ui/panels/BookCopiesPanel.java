/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.libralends.ui.panels;

import com.libralends.model.Book;
import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;
import com.libralends.ui.UiStyle;
import java.util.function.Function;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class BookCopiesPanel extends javax.swing.JPanel {

    public BookCopiesPanel() {
        initComponents();
        UiStyle.buttonContrast(saveButton, updateButton, deleteButton, clearButton, searchButton, refreshButton);
        UiStyle.readOnlyAppearance(copyIdField);
        copiesTable.setRowSorter(new TableRowSorter<>((DefaultTableModel) copiesTable.getModel()));
        int[] columnWidths = {85, 150, 107, 112, 85};
        for (int column = 0; column < columnWidths.length; column++) {
            copiesTable.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        UiStyle.table(copiesTable, copiesScrollPane);
        copiesTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        copyIdLabel.setLabelFor(copyIdField);
        bookLabel.setLabelFor(bookComboBox);
        policyLabel.setLabelFor(policyComboBox);
        conditionLabel.setLabelFor(conditionComboBox);
        availabilityLabel.setLabelFor(availabilityField);
        searchField.getAccessibleContext().setAccessibleName(searchField.getToolTipText());

        policyComboBox.setModel(new DefaultComboBoxModel<>(CirculationPolicy.values()));
        setLabelRenderer(policyComboBox, BookCopiesPanel::label);
        setLabelRenderer(conditionComboBox, BookCopiesPanel::label);

        conditionComboBox.setModel(new DefaultComboBoxModel<>(
                new PhysicalCondition[] {PhysicalCondition.GOOD, PhysicalCondition.DAMAGED}));
        availabilityField.setText("—");
        saveButton.setEnabled(false);
        updateButton.setEnabled(false);
        deleteButton.setEnabled(false);
        searchButton.setEnabled(false);
        refreshButton.setEnabled(false);
        bookComboBox.setEnabled(false);
        clearButton.addActionListener(event -> {
            copyIdField.setText("");
            policyComboBox.setSelectedItem(CirculationPolicy.BORROWABLE);
            conditionComboBox.setSelectedItem(PhysicalCondition.GOOD);
        });
    }

    private static <T> void setLabelRenderer(JComboBox<T> comboBox, Function<T, String> label) {
        DefaultListCellRenderer renderer = new DefaultListCellRenderer();
        comboBox.setRenderer((list, value, index, selected, focused) -> renderer.getListCellRendererComponent(
                list, value == null ? "" : label.apply(value), index, selected, focused));
    }

    private static String label(CirculationPolicy policy) {
        return switch (policy) {
            case BORROWABLE -> "Borrowable";
            case REFERENCE_ONLY -> "Reference Only";
        };
    }

    private static String label(PhysicalCondition condition) {
        return switch (condition) {
            case GOOD -> "Good";
            case DAMAGED -> "Damaged";
            case LOST -> "Lost";
        };
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        copyFormPanel = new javax.swing.JPanel();
        copyInformationLabel = new javax.swing.JLabel();
        copyIdLabel = new javax.swing.JLabel();
        copyIdField = new javax.swing.JTextField();
        bookLabel = new javax.swing.JLabel();
        bookComboBox = new javax.swing.JComboBox<>();
        policyLabel = new javax.swing.JLabel();
        policyComboBox = new javax.swing.JComboBox<>();
        conditionLabel = new javax.swing.JLabel();
        conditionComboBox = new javax.swing.JComboBox<>();
        availabilityLabel = new javax.swing.JLabel();
        availabilityField = new javax.swing.JTextField();
        saveButton = new javax.swing.JButton();
        updateButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        clearButton = new javax.swing.JButton();
        copyListPanel = new javax.swing.JPanel();
        searchField = new javax.swing.JTextField();
        searchButton = new javax.swing.JButton();
        refreshButton = new javax.swing.JButton();
        copiesScrollPane = new javax.swing.JScrollPane();
        copiesTable = new javax.swing.JTable();

        copyInformationLabel.setText("Copy Information");
        copyInformationLabel.setFont(new java.awt.Font("Serif", 1, 16));
        copyInformationLabel.setForeground(new java.awt.Color(14, 52, 83));
        copyFormPanel.setName("copyFormPanel");
        copyListPanel.setName("copyListPanel");
        copiesTable.setName("copiesTable");
        copiesScrollPane.setName("copiesScrollPane");
        copyIdLabel.setName("copyIdLabel");
        copyIdField.setName("copyIdField");
        copyIdField.setFont(new java.awt.Font("Serif", 0, 14));
        copyIdField.setForeground(new java.awt.Color(20, 35, 55));
        bookLabel.setName("bookLabel");
        bookComboBox.setName("bookComboBox");
        bookComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        bookComboBox.setForeground(new java.awt.Color(20, 35, 55));
        policyLabel.setName("policyLabel");
        policyComboBox.setName("policyComboBox");
        policyComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        policyComboBox.setForeground(new java.awt.Color(20, 35, 55));
        conditionLabel.setName("conditionLabel");
        conditionComboBox.setName("conditionComboBox");
        conditionComboBox.setFont(new java.awt.Font("Serif", 0, 14));
        conditionComboBox.setForeground(new java.awt.Color(20, 35, 55));
        availabilityLabel.setName("availabilityLabel");
        availabilityField.setName("availabilityField");
        saveButton.setName("saveButton");
        updateButton.setName("updateButton");
        deleteButton.setName("deleteButton");
        clearButton.setName("clearButton");
        searchField.setName("searchField");
        searchButton.setName("searchButton");
        refreshButton.setName("refreshButton");

        setBackground(new java.awt.Color(244, 239, 226));

        copyFormPanel.setBackground(new java.awt.Color(245, 241, 232));
        copyFormPanel.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(231, 229, 223)));

        copyIdLabel.setFont(new java.awt.Font("Serif", 0, 15));
        copyIdLabel.setText("Copy ID");
        copyIdLabel.setForeground(new java.awt.Color(20, 35, 55));

        bookLabel.setFont(new java.awt.Font("Serif", 0, 15));
        bookLabel.setText("Book");
        bookLabel.setForeground(new java.awt.Color(20, 35, 55));

        policyLabel.setFont(new java.awt.Font("Serif", 0, 15));
        policyLabel.setText("Circulation Policy");
        policyLabel.setForeground(new java.awt.Color(20, 35, 55));

        conditionLabel.setFont(new java.awt.Font("Serif", 0, 15));
        conditionLabel.setText("Physical Condition");
        conditionLabel.setForeground(new java.awt.Color(20, 35, 55));

        availabilityLabel.setFont(new java.awt.Font("Serif", 0, 15));
        availabilityLabel.setText("Availability");
        availabilityLabel.setForeground(new java.awt.Color(20, 35, 55));

        availabilityField.setEditable(false);
        availabilityField.setFont(new java.awt.Font("Serif", 0, 14));
        availabilityField.setForeground(new java.awt.Color(20, 35, 55));
        availabilityField.setBackground(new java.awt.Color(231, 229, 223));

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

        javax.swing.GroupLayout copyFormPanelLayout = new javax.swing.GroupLayout(copyFormPanel);
        copyFormPanel.setLayout(copyFormPanelLayout);
        copyFormPanelLayout.setHorizontalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyInformationLabel)
                    .addGroup(copyFormPanelLayout.createSequentialGroup()
                        .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(copyIdLabel)
                            .addComponent(bookLabel)
                            .addComponent(policyLabel)
                            .addComponent(conditionLabel)
                            .addComponent(availabilityLabel))
                        .addGap(10, 10, 10)
                        .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(copyIdField, 135, 176, Short.MAX_VALUE)
                            .addComponent(bookComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(policyComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(conditionComboBox, 135, 176, Short.MAX_VALUE)
                            .addComponent(availabilityField, 135, 176, Short.MAX_VALUE))))
                .addGap(8, 8, 8))
        );
        copyFormPanelLayout.setVerticalGroup(
            copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyFormPanelLayout.createSequentialGroup()
                .addGap(7, 7, 7)
                .addComponent(copyInformationLabel)
                .addGap(6, 6, 6)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(copyIdLabel)
                    .addComponent(copyIdField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(bookLabel)
                    .addComponent(bookComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(policyLabel)
                    .addComponent(policyComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(conditionLabel)
                    .addComponent(conditionComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(4, 4, 4)
                .addGroup(copyFormPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(availabilityLabel)
                    .addComponent(availabilityField, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8))
        );

        searchField.setToolTipText("Search by copy ID, book ID, or book title");
        searchField.setFont(new java.awt.Font("Serif", 0, 14));

        searchButton.setFont(new java.awt.Font("Serif", 1, 13));
        searchButton.setText("Search");
        searchButton.setBackground(new java.awt.Color(26, 112, 107));
        searchButton.setForeground(new java.awt.Color(255, 255, 255));

        refreshButton.setFont(new java.awt.Font("Serif", 1, 13));
        refreshButton.setText("Refresh");
        refreshButton.setBackground(new java.awt.Color(26, 112, 107));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));

        copiesTable.setFont(new java.awt.Font("Serif", 0, 12)); // NOI18N
        copiesTable.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Copy ID", "Book Title", "Circulation Policy", "Physical Condition", "Availability"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        copiesScrollPane.setViewportView(copiesTable);

        copyListPanel.setOpaque(false);

        javax.swing.GroupLayout copyListPanelLayout = new javax.swing.GroupLayout(copyListPanel);
        copyListPanel.setLayout(copyListPanelLayout);
        copyListPanelLayout.setHorizontalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(copiesScrollPane, 0, 460, Short.MAX_VALUE)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addComponent(searchField, 65, 190, Short.MAX_VALUE)
                .addGap(6, 6, 6)
                .addComponent(searchButton)
                .addGap(6, 6, 6)
                .addComponent(refreshButton))
        );
        copyListPanelLayout.setVerticalGroup(
            copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(copyListPanelLayout.createSequentialGroup()
                .addGroup(copyListPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(searchField, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(searchButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(refreshButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(8, 8, 8)
                .addComponent(copiesScrollPane, 64, 270, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
        this.setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(saveButton)
                        .addGap(6, 6, 6)
                        .addComponent(updateButton)
                        .addGap(6, 6, 6)
                        .addComponent(deleteButton)
                        .addGap(6, 6, 6)
                        .addComponent(clearButton)))
                .addGap(10, 10, 10)
                .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGap(10, 10, 10))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGap(8, 8, 8)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(copyFormPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(8, 8, 8)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(saveButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(updateButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(deleteButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(clearButton, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addComponent(copyListPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(10, 10, 10))
        );
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JTextField availabilityField;
    private javax.swing.JLabel availabilityLabel;
    private javax.swing.JComboBox<Book> bookComboBox;
    private javax.swing.JLabel bookLabel;
    private javax.swing.JButton clearButton;
    private javax.swing.JComboBox<PhysicalCondition> conditionComboBox;
    private javax.swing.JLabel conditionLabel;
    private javax.swing.JScrollPane copiesScrollPane;
    private javax.swing.JTable copiesTable;
    private javax.swing.JPanel copyFormPanel;
    private javax.swing.JTextField copyIdField;
    private javax.swing.JLabel copyIdLabel;
    private javax.swing.JPanel copyListPanel;
    private javax.swing.JButton deleteButton;
    private javax.swing.JComboBox<CirculationPolicy> policyComboBox;
    private javax.swing.JLabel policyLabel;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton saveButton;
    private javax.swing.JButton searchButton;
    private javax.swing.JTextField searchField;
    private javax.swing.JButton updateButton;
    private javax.swing.JLabel copyInformationLabel;
    // End of variables declaration//GEN-END:variables
}

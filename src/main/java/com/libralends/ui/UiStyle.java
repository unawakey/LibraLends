package com.libralends.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import javax.swing.text.JTextComponent;

/** Presentation shared by the GUI Builder forms. */
public final class UiStyle {

    static final Color NAVY = new Color(14, 52, 79);
    static final Color TEAL = new Color(0, 118, 135);
    private static final Color INK = new Color(21, 52, 78);
    private static final Color LIGHT_BLUE = new Color(215, 231, 243);
    private static final Color GREEN = new Color(209, 237, 222);
    private static final Color YELLOW = new Color(249, 228, 174);
    private static final Color RED = new Color(248, 209, 208);
    private static final Color RULE = new Color(186, 197, 204);

    private UiStyle() {
    }

    public static void styleTable(JTable table, int... columnWidths) {
        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable owner, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(owner, value, selected, focused, row, column);
                setBackground(NAVY);
                setForeground(Color.WHITE);
                setFont(new Font("Serif", Font.BOLD, 13));
                setBorder(BorderFactory.createEmptyBorder(10, 7, 10, 7));
                setToolTipText(getText());
                return this;
            }
        });
        Font statusFont = table.getFont().deriveFont(Font.BOLD);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable owner, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(owner, value, selected, focused, row, column);
                boolean status = owner.getColumnName(column).endsWith("Status");
                setHorizontalAlignment(status ? SwingConstants.CENTER : SwingConstants.LEADING);
                setFont(status ? statusFont : owner.getFont());
                setToolTipText(value == null ? null : value.toString());
                if (!focused) {
                    setBorder(BorderFactory.createEmptyBorder(0, 7, 0, 7));
                }
                if (!selected) {
                    setBackground(status && value != null
                            ? statusColor(value.toString()) : owner.getBackground());
                }
                return this;
            }
        });
        for (int column = 0; column < columnWidths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(columnWidths[column]);
        }
        int preferredWidth = table.getPreferredSize().width;
        table.setPreferredScrollableViewportSize(new Dimension(preferredWidth, table.getRowHeight() * 10));
        if (table.getParent() instanceof JViewport viewport
                && viewport.getParent() instanceof JScrollPane scrollPane) {
            scrollPane.setColumnHeaderView(header);
            viewport.addChangeListener(event -> {
                int width = viewport.getExtentSize().width;
                if (width > 0) {
                    resizeColumns(table, width < preferredWidth);
                }
            });
        }
    }

    private static void resizeColumns(JTable table, boolean needsHorizontalScroll) {
        int mode = needsHorizontalScroll ? JTable.AUTO_RESIZE_OFF : JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS;
        if (table.getAutoResizeMode() != mode) {
            table.setAutoResizeMode(mode);
            if (needsHorizontalScroll) {
                for (int index = 0; index < table.getColumnCount(); index++) {
                    TableColumn column = table.getColumnModel().getColumn(index);
                    column.setWidth(column.getPreferredWidth());
                }
            }
        }
    }

    private static Color statusColor(String status) {
        return switch (status) {
            case "Available", "Cleared", "Returned" -> GREEN;
            case "Borrowed" -> LIGHT_BLUE;
            case "On Hold", "Not Available", "Cannot be borrowed" -> YELLOW;
            case "Overdue" -> RED;
            default -> Color.WHITE;
        };
    }

    public static void showTextHint(JTextComponent input) {
        String hint = input.getToolTipText();
        if (input.getAccessibleContext().getAccessibleName() == null) {
            input.getAccessibleContext().setAccessibleName(hint);
        }
        // Paint instructions in the field without adding them to its document.
        input.setBorder(BorderFactory.createCompoundBorder(input.getBorder(),
                new EmptyBorder(0, 8, 0, 8) {
            @Override
            public void paintBorder(Component component, Graphics graphics, int x, int y,
                    int width, int height) {
                if (input.getDocument().getLength() == 0 && !input.isFocusOwner()) {
                    Graphics copy = graphics.create(x + left, y, Math.max(0, width - left - right), height);
                    try {
                        copy.setFont(input.getFont());
                        copy.setColor(new Color(89, 106, 119));
                        FontMetrics metrics = copy.getFontMetrics();
                        int baseline = (height - metrics.getHeight()) / 2 + metrics.getAscent();
                        copy.drawString(hint, 0, baseline);
                    } finally {
                        copy.dispose();
                    }
                }
            }
        }));
    }

    public static void styleReportTabs(JTabbedPane tabs) {
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected void installDefaults() {
                super.installDefaults();
                tabInsets = new java.awt.Insets(7, 12, 7, 12);
            }

            @Override
            protected void paintTabBackground(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) {
                graphics.setColor(selected ? TEAL : Color.WHITE);
                graphics.fillRect(x, y, width, height);
            }

            @Override
            protected void paintTabBorder(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) {
                graphics.setColor(selected ? TEAL : RULE);
                graphics.drawRect(x, y, width - 1, height - 1);
            }
        });
        tabs.addChangeListener(event -> updateTabText(tabs));
        updateTabText(tabs);
    }

    private static void updateTabText(JTabbedPane tabs) {
        for (int index = 0; index < tabs.getTabCount(); index++) {
            tabs.setForegroundAt(index, index == tabs.getSelectedIndex() ? Color.WHITE : INK);
        }
    }
}

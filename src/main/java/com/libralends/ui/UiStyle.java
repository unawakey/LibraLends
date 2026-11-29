package com.libralends.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.Painter;
import javax.swing.JTable;
import javax.swing.RowSorter;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.nimbus.NimbusLookAndFeel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.text.JTextComponent;

/** Styling shared by the Swing views. Form layouts are kept in NetBeans. */
public final class UiStyle {

    public static final Color NAVY = new Color(14, 52, 83);
    public static final Color CREAM = new Color(244, 239, 226);
    private static final Color INK = new Color(20, 35, 55);
    private static final Color TEAL = new Color(26, 112, 107);
    private static final Color DISABLED_TEXT = new Color(71, 78, 86);
    private static final Color SECTION = new Color(245, 241, 232);
    private static final Color MUTED = new Color(231, 229, 223);
    private static final Border TABLE_OUTLINE = BorderFactory.createLineBorder(MUTED);
    private static final Border HEADER_PADDING = BorderFactory.createEmptyBorder(4, 5, 4, 5);

    private UiStyle() {
    }

    public static void readOnlyAppearance(JTextComponent field) {
        Color editableBackground = field.getBackground();
        field.addPropertyChangeListener("editable", event ->
                field.setBackground(field.isEditable() ? editableBackground : MUTED));
        if (!field.isEditable()) {
            field.setBackground(MUTED);
        }
    }

    public static void buttonHeight(JButton... buttons) {
        for (JButton button : buttons) {
            button.setPreferredSize(new Dimension(button.getPreferredSize().width, 32));
        }
    }

    public static void buttonContrast(JButton... buttons) {
        for (JButton button : buttons) {
            button.addPropertyChangeListener("enabled", event ->
                    button.setForeground(button.isEnabled() ? Color.WHITE : DISABLED_TEXT));
            button.setForeground(button.isEnabled() ? Color.WHITE : DISABLED_TEXT);
        }
    }

    public static void navigationButtons(Collection<JButton> buttons) {
        if (!(UIManager.getLookAndFeel() instanceof NimbusLookAndFeel)) {
            return;
        }

        UIDefaults colors = new UIDefaults();
        Painter<JButton> background = (graphics, button, width, height) -> {
            graphics.setColor(button.getBackground());
            graphics.fillRect(0, 0, width, height);
            if (button.hasFocus() || button.getModel().isRollover()) {
                graphics.setColor(button.hasFocus() && !button.isSelected() ? CREAM : TEAL);
                graphics.drawRect(0, 0, width - 1, height - 1);
            }
        };
        for (String state : List.of("Enabled", "Focused", "MouseOver", "Focused+MouseOver",
                "Pressed", "Focused+Pressed")) {
            colors.put("Button[" + state + "].backgroundPainter", background);
        }
        for (JButton button : buttons) {
            button.putClientProperty("Nimbus.Overrides", colors);
        }
    }

    public static void tabs(JTabbedPane tabs) {
        if (!(UIManager.getLookAndFeel() instanceof NimbusLookAndFeel)) {
            return;
        }

        // Scope the colors to this tab strip and keep Nimbus layout and keyboard behavior.
        UIDefaults colors = new UIDefaults();
        String tab = "TabbedPane:TabbedPaneTab";
        colors.put(tab + "[Enabled].backgroundPainter", tabBackground(MUTED, false));
        colors.put(tab + "[Enabled+MouseOver].backgroundPainter", tabBackground(SECTION, false));
        colors.put(tab + "[Enabled+Pressed].backgroundPainter", tabBackground(SECTION, false));
        for (String state : List.of("Selected", "MouseOver+Selected", "Pressed+Selected",
                "Focused+Selected", "Focused+MouseOver+Selected", "Focused+Pressed+Selected")) {
            colors.put(tab + "[" + state + "].backgroundPainter", tabBackground(NAVY, state.startsWith("Focused")));
            colors.put(tab + "[" + state + "].textForeground", Color.WHITE);
        }
        Painter<JTabbedPane> tabRule = (graphics, component, width, height) -> {
            graphics.setColor(MUTED);
            graphics.drawLine(0, height - 1, width - 1, height - 1);
        };
        colors.put("TabbedPane:TabbedPaneTabArea[Enabled].backgroundPainter", tabRule);
        tabs.putClientProperty("Nimbus.Overrides", colors);
    }

    private static Painter<JTabbedPane> tabBackground(Color color, boolean focused) {
        return (graphics, component, width, height) -> {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(focused ? CREAM : SECTION);
            graphics.drawRect(0, 0, width - 1, height - 1);
        };
    }

    public static void table(JTable table, JScrollPane scrollPane) {
        table.setRowHeight(25);
        table.setShowGrid(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setGridColor(MUTED);
        table.setForeground(INK);
        table.setBackground(Color.WHITE);
        table.setSelectionBackground(NAVY);
        table.setSelectionForeground(Color.WHITE);
        table.setFillsViewportHeight(true);
        scrollPane.setColumnHeaderView(table.getTableHeader());
        scrollPane.setBorder(TABLE_OUTLINE);
        scrollPane.getViewport().setBackground(Color.WHITE);

        Font headerFont = table.getFont().deriveFont(Font.BOLD);
        int headerHeight = table.getFontMetrics(headerFont).getHeight() + 8;
        table.getTableHeader().setPreferredSize(new Dimension(0, headerHeight));
        table.getTableHeader().setBackground(NAVY);
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focused, row, column);
                setBackground(NAVY);
                setForeground(Color.WHITE);
                setFont(headerFont);
                setBorder(HEADER_PADDING);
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
                    var icon = iconKey == null ? null : UIManager.getIcon(iconKey);
                    int width = table.getColumnModel().getColumn(column).getWidth();
                    if (icon != null && getFontMetrics(headerFont).stringWidth(getText())
                            + 10 + getIconTextGap() + icon.getIconWidth() <= width) {
                        setIcon(icon);
                    }
                }
                return this;
            }
        });

        var columns = table.getColumnModel();
        var metrics = table.getFontMetrics(headerFont);
        int minimumWidth = 0;
        for (var column : Collections.list(columns.getColumns())) {
            int headerWidth = metrics.stringWidth(column.getHeaderValue().toString()) + 12;
            column.setMinWidth(headerWidth);
            minimumWidth += column.getMinWidth();
        }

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
}

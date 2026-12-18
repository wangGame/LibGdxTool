package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.ACTIVE;
import static com.kw.gdx.inspector.Theme.BAR;
import static com.kw.gdx.inspector.Theme.BLUE;
import static com.kw.gdx.inspector.Theme.BODY;
import static com.kw.gdx.inspector.Theme.FIELD;
import static com.kw.gdx.inspector.Theme.GOLD;
import static com.kw.gdx.inspector.Theme.MINT;
import static com.kw.gdx.inspector.Theme.MUTED;
import static com.kw.gdx.inspector.Theme.PANEL;
import static com.kw.gdx.inspector.Theme.SMALL;
import static com.kw.gdx.inspector.Theme.TEXT;

import com.kw.gdx.inspector.protocol.Profile;

import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

final class DiagnosticTable extends JTable {
    private final List<String[]> rows = new ArrayList<>();
    private final TableRowSorter<TableModel> sorter;
    private final boolean assets;

    DiagnosticTable(boolean assets) {
        this.assets = assets;
        String[] headers = assets
                ? new String[]{"变化", "来源", "资源", "类型", "引用", "尺寸", "估算 KiB", "依赖"}
                : new String[]{"状态", "类型", "对象", "所在场景", "离开秒数", "离开后 GC"};
        int[] widths = assets ? new int[]{76, 62, 290, 128, 60, 110, 92, 137} : new int[]{116, 105, 305, 200, 100, 112};
        setModel(new AbstractTableModel() {
            public int getRowCount() {
                return rows.size();
            }

            public int getColumnCount() {
                return headers.length;
            }

            public String getColumnName(int i) {
                return headers[i];
            }

            public Object getValueAt(int i, int j) {
                return rows.get(i)[j];
            }
        });
        sorter = new TableRowSorter<>(getModel());
        for (int i : assets ? new int[]{4, 6} : new int[]{4, 5})
            sorter.setComparator(i, Comparator.comparingLong(v -> v.toString().matches("[0-9]+") ? Long.parseLong(v.toString()) : -1));
        setRowSorter(sorter);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setBackground(PANEL);
        setForeground(TEXT);
        setSelectionBackground(ACTIVE);
        setSelectionForeground(MINT);
        setFont(BODY);
        setRowHeight(30);
        setShowGrid(false);
        setFillsViewportHeight(true);
        getTableHeader().setReorderingAllowed(false);
        getTableHeader().setPreferredSize(new Dimension(0, 32));
        getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                List<? extends RowSorter.SortKey> keys = sorter.getSortKeys();
                String mark = keys.isEmpty() || keys.get(0).getColumn() != c ? "" :
                        keys.get(0).getSortOrder() == SortOrder.ASCENDING ? " ↑" : " ↓";
                setText("  " + v + mark);
                setFont(SMALL);
                setBackground(FIELD);
                setForeground(MUTED);
                return this;
            }
        });
        for (int i = 0; i < widths.length; i++)
            getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                putClientProperty("html.disable", Boolean.TRUE);
                super.getTableCellRendererComponent(t, v, s, false, r, c);
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 5));
                setToolTipText(v.toString().isEmpty() ? null : " " + v);
                if (!s) {
                    setBackground(r % 2 == 0 ? PANEL : BAR);
                    setForeground(c != 0 ? TEXT : "新增".equals(v) || "已回收".equals(v) ? MINT :
                                                  "待排查".equals(v) || "未见 dispose".equals(v) || "移除".equals(v) ? GOLD : BLUE);
                }
                return this;
            }
        });
    }

    // Keep the immutable agent token in an extra, hidden column.
    static List<String[]> compare(Profile p, Profile baseline) {
        Map<String, String[]> old = new LinkedHashMap<>();
        if (baseline != null) for (String[] a : baseline.assets) old.put(a[0], a);
        List<String[]> result = new ArrayList<>();
        boolean capped = p.assets.size() >= Profile.MAX_ASSETS ||
                baseline != null && baseline.assets.size() >= Profile.MAX_ASSETS;
        for (String[] a : p.assets) {
            String[] before = old.remove(a[0]);
            String[] row = Arrays.copyOf(a, 9);
            row[8] = a[0];
            row[0] = baseline == null ? "" : before == null ? (capped ? "新见" : "新增") :
                                             !a[4].equals(before[4]) ? before[4] + " → " + a[4] : "";
            result.add(row);
        }
        for (String[] a : old.values()) {
            String[] row = Arrays.copyOf(a, 9);
            row[0] = capped ? "未见" : "移除";
            row[8] = "";
            result.add(row);
        }
        return result;
    }

    void search(String text) {
        sorter.setRowFilter(text.isEmpty() ? null : RowFilter.regexFilter("(?iu)" + Pattern.quote(text)));
    }

    String[] selected() {
        int i = getSelectedRow();
        return i < 0 || i >= getRowCount() ? null : rows.get(convertRowIndexToModel(i));
    }

    void update(Profile p, Profile baseline) {
        String[] selected = selected();
        rows.clear();
        rows.addAll(assets ? compare(p, baseline) : p.watches);
        ((AbstractTableModel) getModel()).fireTableDataChanged();
        if (selected == null) return;
        int key = assets ? 8 : 2;
        if (selected[key].isEmpty()) return;
        for (int i = 0; i < rows.size(); i++) {
            if (selected[key].equals(rows.get(i)[key])) {
                int view = convertRowIndexToView(i);
                if (view >= 0) setRowSelectionInterval(view, view);
                break;
            }
        }
    }
}

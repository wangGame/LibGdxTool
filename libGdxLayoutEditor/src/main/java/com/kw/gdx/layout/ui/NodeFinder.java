package com.kw.gdx.layout.ui;

import com.kw.gdx.layout.asset.NodeSearch;
import com.kw.gdx.layout.asset.NodeSearch.Result;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** 当前页立即可查，项目文件在后台解析。关闭时取消剩余扫描。 */
public final class NodeFinder {
    private final Dialogs.Sheet sheet;
    private final JTextField input = Style.field();
    private final JList<Result> list = new JList<>();
    private final JCheckBox project = Style.check("整个项目", false);
    private final JLabel count = Style.label("", Style.SMALL, Style.DIM);
    private final JButton issues;
    private final NodeSearch index;
    private final int active;
    private final Path root;
    private final List<Path> files;
    private boolean scanning;
    private SwingWorker<NodeSearch, Void> worker;
    private Result choice;

    public NodeFinder(Component parent, Path root, NodeSearch index, int active, List<Path> files) {
        this.index = index;
        this.root = root;
        this.active = active;
        this.files = files;
        sheet = new Dialogs.Sheet(parent, "查找节点", "名称、类型、文本、资源路径、布局文件或 #ActionTag    ·    空格分隔多个关键词");
        JPanel bar = Style.panel(Style.PANEL, 8);
        bar.add(input);
        bar.add(project, BorderLayout.EAST);
        Style.list(list);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(49);
        // 避免每次按键都为整页结果构造渲染器来测量宽度。
        list.setFixedCellWidth(640);
        list.setCellRenderer((l, item, i, selected, focus) -> {
            JPanel cell = Style.panel(selected ? Style.ACTIVE : Style.PANEL, 2);
            cell.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
            cell.add(Style.label(item.title, Style.BODY, selected ? Style.MINT : Style.TEXT), BorderLayout.NORTH);
            cell.add(Style.label(item.detail, Style.SMALL, Style.DIM));
            cell.setToolTipText(item.title + "    ·    " + item.label);
            return cell;
        });
        list.setToolTipText("");
        JScrollPane results = Style.scroll(list);
        results.setPreferredSize(new Dimension(685, 343));
        issues = Style.button("读取失败详情", () -> Dialogs.showContent(sheet.dialog(), "无法读取的布局",
                null, AuditReport.page(index.issues), "关闭"));
        issues.setVisible(false);
        sheet.content(Dialogs.column(bar, results, Style.row(count, issues)));
        JButton go = Style.primary("定位节点", this::choose);
        sheet.buttons(go, Style.button("取消", sheet::close));
        sheet.defaultButton(go);
        input.addActionListener(e -> choose());
        for (int delta : new int[]{-1, 1}) input.registerKeyboardAction(e -> {
            int size = list.getModel().getSize();
            if (size == 0) return;
            list.setSelectedIndex(Math.floorMod(list.getSelectedIndex() + delta, size));
            list.ensureIndexIsVisible(list.getSelectedIndex());
        }, KeyStroke.getKeyStroke(delta < 0 ? "UP" : "DOWN"), JComponent.WHEN_FOCUSED);
        list.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && i >= 0
                        && list.getCellBounds(i, i).contains(e.getPoint())) choose();
            }
        });
        input.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter(); }
            public void removeUpdate(DocumentEvent e) { filter(); }
            public void changedUpdate(DocumentEvent e) { filter(); }
        });
        project.addActionListener(e -> refresh());
    }

    private void choose() {
        choice = list.getSelectedValue();
        if (choice != null) sheet.close();
    }

    private void refresh() {
        if (project.isSelected() && worker == null && !files.isEmpty()) {
            scanning = true;
            worker = new SwingWorker<NodeSearch, Void>() {
                protected NodeSearch doInBackground() {
                    NodeSearch disk = new NodeSearch(root);
                    disk.scan(files, this::isCancelled);
                    return disk;
                }
                protected void done() {
                    if (isCancelled()) return;
                    scanning = false;
                    try {
                        NodeSearch disk = get();
                        index.rows.addAll(disk.rows);
                        index.issues.addAll(disk.issues);
                    } catch (Exception ex) { index.issues.add(ex.toString()); }
                    filter();
                }
            };
            worker.execute();
        }
        filter();
    }

    private void filter() {
        String[] terms = NodeSearch.terms(input.getText());
        boolean all = project.isSelected();
        List<Result> shown = new ArrayList<>();
        int total = 0;
        for (Result hit : index.rows) {
            if ((!all && hit.tab != active) || !hit.accepts(terms)) continue;
            if (++total <= 500) shown.add(hit);
        }
        Result previous = list.getSelectedValue();
        list.setListData(shown.toArray(new Result[0]));
        if (!shown.isEmpty()) {
            list.setSelectedIndex(Math.max(0, shown.indexOf(previous)));
            list.ensureIndexIsVisible(list.getSelectedIndex());
        }
        count.setText(total + " 个匹配" + (total > 500 ? "    ·    仅显示前 500 条，请细化搜索" : "")
                + (all && scanning ? "    ·    正在扫描项目…" : "    ·    ↑ ↓ 选择，Enter 定位"));
        issues.setVisible(all && !index.issues.isEmpty());
    }

    public String query() { return input.getText(); }

    public Result show(boolean global, String previousQuery) {
        input.setText(previousQuery);
        project.setSelected(global);
        refresh();
        EventQueue.invokeLater(() -> {
            input.requestFocusInWindow();
            input.selectAll();
        });
        try { sheet.show(); }
        finally { if (worker != null) worker.cancel(true); }
        return choice;
    }
}

package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.ACTIVE;
import static com.kw.gdx.inspector.Theme.BLUE;
import static com.kw.gdx.inspector.Theme.BODY;
import static com.kw.gdx.inspector.Theme.DIM;
import static com.kw.gdx.inspector.Theme.Glyph;
import static com.kw.gdx.inspector.Theme.MINT;
import static com.kw.gdx.inspector.Theme.PANEL;
import static com.kw.gdx.inspector.Theme.SMALL;
import static com.kw.gdx.inspector.Theme.TEXT;
import static com.kw.gdx.inspector.Theme.smooth;

import com.kw.gdx.inspector.protocol.Snapshot;
import com.kw.gdx.inspector.protocol.Snapshot.Row;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTree;
import javax.swing.ToolTipManager;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * The Swing side only sees value snapshots. Keep the user's expansion, selection and scroll position.
 */
final class ActorTree extends JTree {
    private final Map<Integer, DefaultMutableTreeNode> nodes = new HashMap<>();
    private final IntConsumer select;
    private List<Row> rows;
    private String previousQuery = "";
    private boolean updating;

    ActorTree(IntConsumer select) {
        super(new DefaultMutableTreeNode());
        this.select = select;
        setRootVisible(false);
        setShowsRootHandles(true);
        setRowHeight(28);
        setFont(BODY);
        setBackground(PANEL);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(5, 9, 5, 0));
        setUI(new BasicTreeUI() {
            @Override
            protected void installDefaults() {
                super.installDefaults();
                setLeftChildIndent(6);
                setRightChildIndent(9);
                setExpandedIcon(Glyph.DOWN);
                setCollapsedIcon(Glyph.RIGHT);
            }

            @Override
            protected int getRowX(int row, int depth) {
                return Math.min(130, super.getRowX(row, depth));
            }

            @Override
            protected void paintHorizontalLine(Graphics g, JComponent c, int y, int x1, int x2) {
            }

            @Override
            protected void paintVerticalLine(Graphics g, JComponent c, int x, int y1, int y2) {
            }
        });
        getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        setCellRenderer(new Cell());
        ToolTipManager.sharedInstance().registerComponent(this);
        addTreeSelectionListener(event -> {
            if (updating || getSelectionPath() == null) return;
            Row row = (Row) ((DefaultMutableTreeNode) getLastSelectedPathComponent()).getUserObject();
            select.accept(row.id);
        });
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public String getToolTipText(java.awt.event.MouseEvent event) {
        TreePath path = getPathForLocation(event.getX(), event.getY());
        if (path == null) return null;
        Row row = (Row) ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return row + "    动作 " + row.actions + "    监听 " + row.listeners + (row.hidden ? "    已隐藏" : "");
    }

    @Override
    protected void paintComponent(Graphics g) {
        Rectangle r = getPathBounds(getSelectionPath());
        if (r != null) {
            g.setColor(ACTIVE);
            g.fillRect(0, r.y, getWidth(), r.height);
            g.setColor(MINT);
            g.fillRect(0, r.y, 3, r.height);
        }
        super.paintComponent(g);
    }

    void refresh(Snapshot data) {
        updating = true;
        try {
            Object current = getLastSelectedPathComponent();
            boolean changed = current == null || ((Row) ((DefaultMutableTreeNode) current).getUserObject()).id != data.selected;
            boolean rebuild = rows == null || rows.size() != data.rows.size();
            for (int i = 0; !rebuild && i < rows.size(); i++) {
                Row before = rows.get(i), after = data.rows.get(i);
                rebuild = before.id != after.id || before.parent != after.parent;
            }
            // Keep our own list for the next structural comparison. Rows themselves are immutable.
            rows = new ArrayList<>(data.rows);
            if (rebuild) {
                rebuild();
            } else {
                for (Row row : rows) {
                    DefaultMutableTreeNode node = nodes.get(row.id);
                    Row old = (Row) node.getUserObject();
                    if (!old.name.equals(row.name) || !old.type.equals(row.type) || old.actions != row.actions
                            || old.listeners != row.listeners || old.hidden != row.hidden) {
                        node.setUserObject(row);
                        Rectangle bounds = getPathBounds(new TreePath(node.getPath()));
                        if (bounds != null) repaint(bounds);
                    }
                }
            }
            DefaultMutableTreeNode target = nodes.get(data.selected);
            if (target != null && target != getLastSelectedPathComponent()) {
                TreePath path = new TreePath(target.getPath());
                setSelectionPath(path);
                if (changed) scrollPathToVisible(path);
            }
        } finally {
            updating = false;
        }
    }

    private void rebuild() {
        Set<Integer> open = new HashSet<>();
        for (Map.Entry<Integer, DefaultMutableTreeNode> entry : nodes.entrySet()) {
            if (isExpanded(new TreePath(entry.getValue().getPath()))) open.add(entry.getKey());
        }
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        Map<Integer, DefaultMutableTreeNode> old = new HashMap<>(nodes);
        nodes.clear();
        for (Row row : rows) {
            DefaultMutableTreeNode node = new DefaultMutableTreeNode(row);
            nodes.put(row.id, node);
            (row.parent == 0 ? root : nodes.get(row.parent)).add(node);
        }
        ((DefaultTreeModel) getModel()).setRoot(root);
        for (Row row : rows) {
            DefaultMutableTreeNode node = nodes.get(row.id);
            if (open.contains(row.id) || (!old.containsKey(row.id) && node.getLevel() <= 2)) {
                expandPath(new TreePath(node.getPath()));
            }
        }
    }

    boolean findNext(String search) {
        if (rows == null || rows.isEmpty()) return false;
        String query = search.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return false;
        if (!query.equals(previousQuery)) {
            previousQuery = query;
            // Searching for homeBtn should find it before its parent homeBtnPanel.
            if (!query.startsWith("#")) {
                for (Row row : rows) if (query.equalsIgnoreCase(row.name)) return reveal(row.id);
            }
        }
        int start = 0;
        if (getLastSelectedPathComponent() != null) {
            Row current = (Row) ((DefaultMutableTreeNode) getLastSelectedPathComponent()).getUserObject();
            for (int i = 0; i < rows.size(); i++) if (current.id == rows.get(i).id) start = i + 1;
        }
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get((start + i) % rows.size());
            if (query.startsWith("#") ? query.equals("#" + row.id) : row.toString().toLowerCase(Locale.ROOT).contains(query)) {
                return reveal(row.id);
            }
        }
        return false;
    }

    boolean reveal(int id) {
        DefaultMutableTreeNode node = nodes.get(id);
        if (node == null) return false;
        TreePath path = new TreePath(node.getPath());
        setSelectionPath(path);
        scrollPathToVisible(path);
        return true;
    }

    private final class Cell extends JComponent implements TreeCellRenderer {
        private Row item;
        private boolean active;

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object node, boolean selected,
                                                      boolean expanded, boolean leaf, int row, boolean focused) {
            item = (Row) ((DefaultMutableTreeNode) node).getUserObject();
            active = selected;
            return this;
        }

        // Use the available width even when actions and listeners change while the game runs.
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(480, 28);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (item == null) return;
            Graphics2D g = smooth(graphics);
            int end = ActorTree.this.getWidth() - getX() - 10;
            if (item.listeners > 0) end = count(g, end, item.listeners, Glyph.EVENT, BLUE);
            if (item.actions > 0) end = count(g, end, item.actions, Glyph.PLAY, MINT);
            g.setColor(item.hidden ? DIM : active ? MINT : TEXT);
            g.setFont(BODY);
            String name = item.name.isEmpty() ? item.type : item.name;
            FontMetrics fm = g.getFontMetrics();
            int width = end - 5;
            if (fm.stringWidth(name) > width) {
                int cut = 0, remaining = width - fm.stringWidth("…");
                while (cut < name.length()) {
                    int codePoint = name.codePointAt(cut);
                    remaining -= fm.charWidth(codePoint);
                    if (remaining < 0) break;
                    cut += Character.charCount(codePoint);
                }
                name = name.substring(0, cut) + "…";
            }
            g.drawString(name, 4, 19);
            int x = 12 + fm.stringWidth(name);
            g.setFont(SMALL);
            g.setColor(active ? new Color(0x9ACEC5) : DIM);
            String tag = "#" + item.id;
            String typeAndId = item.name.isEmpty() ? tag : item.type + "  " + tag;
            if (x + g.getFontMetrics().stringWidth(typeAndId) > end) typeAndId = tag;
            if (x + g.getFontMetrics().stringWidth(typeAndId) <= end)
                g.drawString(typeAndId, x, 19);
            g.dispose();
        }

        private int count(Graphics2D g, int end, int count, Glyph glyph, Color color) {
            g.setFont(SMALL);
            String value = String.valueOf(count);
            int start = end - g.getFontMetrics().stringWidth(value);
            setForeground(item.hidden ? DIM : color);
            g.setColor(getForeground());
            g.drawString(value, start, 19);
            glyph.paintIcon(this, g, start - 18, 6);
            return start - 24;
        }
    }
}

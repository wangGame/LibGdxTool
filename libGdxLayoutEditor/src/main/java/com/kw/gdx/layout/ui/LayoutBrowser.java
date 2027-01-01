package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.treeIcon;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.canvas.SceneTree;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;



import java.awt.Color;
import java.awt.Point;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.DropMode;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.ToolTipManager;
import javax.swing.TransferHandler;
import javax.swing.border.EmptyBorder;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * Layout paths are absolute here. AssetIndex.layouts stays relative to the asset root.
 */
public final class LayoutBrowser {
    public final JTree tree = new SceneTree(true);
    private final Map<Path, DefaultMutableTreeNode> entries = new LinkedHashMap<>();
    private final Set<Path> expanded = new HashSet<>();
    /** 刚创建、还没放布局的目录：本次会话保留显示，方便继续往里新建场景。 */
    private final Set<Path> keep = new HashSet<>();
    private boolean updating, searching;
    private AssetIndex project;
    private Path selection;

    /** 鼠标释放后合并连续选择，键盘选择走同一队列。 */
    private final java.util.function.BooleanSupplier busy;
    private TreePath pressed;
    private final javax.swing.Timer openTimer;
    private Path pendingOpen;
    private final Consumer<Path> opener;

    public LayoutBrowser(Consumer<Path> open) {
        this(open, () -> false);
    }

    public LayoutBrowser(Consumer<Path> open, java.util.function.BooleanSupplier busy) {
        this.busy = busy;
        opener = open;
        openTimer = new javax.swing.Timer(90, e -> flushOpen());
        openTimer.setRepeats(false);
        tree.setModel(null);
        tree.setRowHeight(26);
        tree.setShowsRootHandles(true);
        tree.setFont(BODY);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer((t, value, selected, isExpanded, leaf, row, focus) -> {
            DefaultMutableTreeNode n = (DefaultMutableTreeNode) value;
            Path path = (Path) n.getUserObject();
            boolean dir = n.getAllowsChildren();
            Color ink = selected ? MINT : dir ? BLUE : TEXT;
            JLabel cell = label(path.getFileName() == null ? path.toString() : path.getFileName().toString(),
                    dir ? BOLD : BODY, ink);
            cell.setIcon(treeIcon(dir ? "folder" : "layout", ink));
            cell.setBorder(new EmptyBorder(0, 2, 0, 6));
            cell.setToolTipText(path.toString());
            return cell;
        });
        ToolTipManager.sharedInstance().registerComponent(tree);
        tree.addTreeSelectionListener(e -> {
            if (updating) return;
            DefaultMutableTreeNode n = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (n == null) {
                cancelOpen();
                return;
            }
            selection = (Path) n.getUserObject();
            if (!n.getAllowsChildren() && pressed == null) {
                pendingOpen = selection;
                openTimer.restart();
            } else cancelOpen();
        });
        tree.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                cancelOpen();
                pressed = javax.swing.SwingUtilities.isLeftMouseButton(e)
                        ? tree.getPathForLocation(e.getX(), e.getY()) : null;
            }

            @Override
            public void mouseReleased(java.awt.event.MouseEvent e) {
                TreePath start = pressed;
                pressed = null;
                if (start == null || !javax.swing.SwingUtilities.isLeftMouseButton(e)
                        || !start.equals(tree.getPathForLocation(e.getX(), e.getY()))
                        || !start.equals(tree.getSelectionPath())) return;
                pendingOpen = selectedFile();
                if (pendingOpen != null) openTimer.restart();
            }
        });
    }

    /** 取消延迟打开；selectAt / reveal / refresh 等程序化选中不应触发打开。 */
    public void cancelOpen() {
        pendingOpen = null;
        openTimer.stop();
    }

    /** 立即提交待打开的布局（Timer 回调与测试共用）。 */
    public void flushOpen() {
        if (pendingOpen != null && busy.getAsBoolean()) {
            openTimer.restart();
            return;
        }
        Path target = pendingOpen;
        pendingOpen = null;
        openTimer.stop();
        if (target != null && opener != null) opener.accept(target);
    }

    // 根据所选目录和用户输入推导新布局文件名。
    public static Path destination(Path folder, String input, boolean scene) {
        String name = input.trim();
        if (scene && name.toLowerCase(Locale.ROOT).endsWith(".json"))
            name = name.substring(0, name.length() - 5).trim();
        if (name.isEmpty() || name.endsWith(".") || name.matches(".*[\\\\/:*?\"<>|].*"))
            throw new IllegalArgumentException("请输入有效名称，不要包含路径或特殊字符");
        Path target = folder.resolve(scene ? name + ".json" : name).normalize();
        if (!folder.equals(target.getParent()))
            throw new IllegalArgumentException("请选择当前目录下的名称");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("已有同名文件或目录");
        return target;
    }

    public static void createScene(Path target, int width, int height) throws IOException {
        new LayoutFile(LayoutDocument.blank(width, height), target.getParent()).save(target, false);
    }

    /** 右键定位条目：只把单击目标设为选中项，不触发打开或切换布局。 */
    public Path selectAt(Point point) {
        TreePath path = tree.getPathForLocation(point.x, point.y);
        if (path == null) {
            cancelOpen();
            selection = null;
            tree.clearSelection();
            return null;
        }
        if (!(path.getLastPathComponent() instanceof DefaultMutableTreeNode)) return null;
        Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        if (!(value instanceof Path)) return null;
        Path target = (Path) value;
        cancelOpen();
        boolean previous = updating;
        updating = true;
        try {
            tree.setSelectionPath(path);
        } finally {
            updating = previous;
        }
        selection = target;
        return target;
    }

    public Path directory() {
        DefaultMutableTreeNode selected = entries.get(selection);
        if (selected == null) return project.layoutRoot;
        return selected.getAllowsChildren() ? selection : selection.getParent();
    }

    public Path selectedFile() {
        DefaultMutableTreeNode n = entries.get(selection);
        return n != null && !n.getAllowsChildren() ? selection : null;
    }

    /** 当前选中的路径，可能是文件或目录。 */
    public Path selected() {
        return entries.containsKey(selection) ? selection : null;
    }

    /** 重定向内部选中项，供重命名后重新定位。 */
    public void select(Path path) {
        selection = path;
    }

    /** 新建的空目录在本次会话中保留在布局树里（即使还没有布局文件）。 */
    public void keep(Path directory) {
        if (directory != null) keep.add(directory);
    }

    /** 目录重命名后同步保留项。 */
    public void rename(Path from, Path to) {
        if (from == null || to == null || keep.isEmpty()) return;
        Set<Path> next = new HashSet<>();
        for (Path path : keep)
            next.add(path.equals(from) ? to : path.startsWith(from) ? to.resolve(from.relativize(path)) : path);
        keep.clear();
        keep.addAll(next);
    }

    /** 拖拽落点解析为目录：目录节点→自身，文件节点→其所在目录，落空→布局根。可独立测试。 */
    public static Path dropFolder(AssetIndex index, TreePath path) {
        if (index == null) return null;
        if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode))
            return index.layoutRoot;
        DefaultMutableTreeNode n = (DefaultMutableTreeNode) path.getLastPathComponent();
        Object value = n.getUserObject();
        if (!(value instanceof Path)) return index.layoutRoot;
        Path node = (Path) value;
        return n.getAllowsChildren() ? node : node.getParent();
    }

    public void enableMove(java.util.function.BiPredicate<Path, Path> move) {
        tree.setDragEnabled(true);
        tree.setDropMode(DropMode.ON);
        tree.setTransferHandler(new TransferHandler() {
            private Path source;

            @Override
            public int getSourceActions(JComponent c) {
                return MOVE;
            }

            @Override
            protected java.awt.datatransfer.Transferable createTransferable(JComponent c) {
                pressed = null;
                cancelOpen();
                source = selectedFile();
                return source == null ? null : new java.awt.datatransfer.StringSelection(source.getFileName().toString());
            }

            private Path folder(TransferSupport support) {
                if (!(support.getDropLocation() instanceof JTree.DropLocation)) return null;
                TreePath path = ((JTree.DropLocation) support.getDropLocation()).getPath();
                return dropFolder(project, path);
            }

            @Override
            public boolean canImport(TransferSupport support) {
                if (!support.isDrop() || source == null) return false;
                Path to = folder(support);
                return to != null && !source.getParent().equals(to);
            }

            @Override
            public boolean importData(TransferSupport support) {
                return canImport(support) && move.test(source, folder(support));
            }

            @Override
            protected void exportDone(JComponent c, java.awt.datatransfer.Transferable data, int action) {
                source = null;
            }
        });
    }

    private DefaultMutableTreeNode add(Path path, boolean directory) {
        DefaultMutableTreeNode found = entries.get(path);
        if (found != null) return found;
        DefaultMutableTreeNode parent = add(path.getParent(), true);
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(path, directory);
        entries.put(path, n);
        parent.add(n);
        return n;
    }

    // 用 AssetIndex 重建布局树，同时应用搜索过滤。
    public void refresh(AssetIndex index, String search) {
        pressed = null;
        cancelOpen();
        updating = true;
        try {
            if (project != index) {
                expanded.clear();
                keep.clear();
                selection = null;
                project = index;
            } else if (!searching) {
                expanded.clear();
                entries.forEach((p, n) -> {
                    if (n.getAllowsChildren() && tree.isExpanded(new TreePath(n.getPath())))
                        expanded.add(p);
                });
            }
            entries.clear();
            String key = search.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
            searching = !key.isEmpty();
            Path base = index.layoutRoot;
            for (Path dir : index.layoutFolders)
                if (!dir.startsWith(base)) {
                    base = index.root;
                    break;
                }
            for (Path file : index.layouts)
                if (!index.root.resolve(file).startsWith(base)) {
                    base = index.root;
                    break;
                }
            DefaultMutableTreeNode root = new DefaultMutableTreeNode(base, true);
            entries.put(base, root);
            // 只展示有布局（或包含布局子目录）的目录；新建的目录在本次会话中额外保留
            Set<Path> shown = new HashSet<>();
            shown.add(base);
            for (Path file : index.layouts) {
                Path dir = index.root.resolve(file).getParent();
                for (Path p = dir; p != null && p.startsWith(base); p = p.getParent()) shown.add(p);
            }
            for (Path dir : keep) {
                if (dir == null || !dir.startsWith(base) || !Files.isDirectory(dir)) continue;
                for (Path p = dir; p != null; p = p.getParent()) {
                    shown.add(p);
                    if (p.equals(base) || p.getParent() == null) break;
                }
            }
            for (Path dir : new java.util.TreeSet<>(shown)) {
                if (dir.equals(base)) continue;
                String name = index.root.relativize(dir).toString().toLowerCase(Locale.ROOT).replace('\\', '/');
                if (name.contains(key)) add(dir, true);
            }
            for (Path file : index.layouts) {
                if (file.toString().toLowerCase(Locale.ROOT).replace('\\', '/').contains(key))
                    add(index.root.resolve(file), false);
            }
            tree.setModel(new DefaultTreeModel(root));
            tree.expandRow(0);
            entries.forEach((p, n) -> {
                if (n.getAllowsChildren() && (searching || expanded.contains(p)))
                    tree.expandPath(new TreePath(n.getPath()));
            });
            if (entries.containsKey(selection)) reveal(selection);
        } finally {
            updating = false;
        }
    }

    // 在树里展开并选中指定布局文件。
    /** 上一次加载结束时不能覆盖用户刚选择的下一个文件。 */
    public void revealLoaded(Path path) {
        if (pressed == null && pendingOpen == null) reveal(path);
    }

    public void reveal(Path path) {
        cancelOpen();
        boolean previous = updating;
        updating = true;
        try {
            selection = path;
            DefaultMutableTreeNode n = entries.get(path);
            if (n == null) {
                tree.clearSelection();
                return;
            }
            TreePath visible = new TreePath(n.getPath());
            tree.setSelectionPath(visible);
            tree.scrollPathToVisible(visible);
        } finally {
            updating = previous;
        }
    }
}

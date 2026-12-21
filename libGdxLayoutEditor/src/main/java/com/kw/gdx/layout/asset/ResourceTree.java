package com.kw.gdx.layout.asset;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.treeIcon;

import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.canvas.SceneTree;



import java.awt.Color;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.border.EmptyBorder;
import javax.swing.ToolTipManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * Folder and atlas navigation stays visible while the list shows the current selection.
 */
public final class ResourceTree {
    public final JTree tree = new SceneTree(true);
    private final Map<Path, DefaultMutableTreeNode> nodes = new HashMap<>();
    private Path hoverAtlas;

    public ResourceTree(Consumer<Object> select) {
        tree.setModel(null);
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setScrollsOnExpand(false);
        tree.setFont(SMALL);
        tree.setRowHeight(25);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer((t, value, selected, expanded, leaf, row, focus) -> {
            Object key = ((DefaultMutableTreeNode) value).getUserObject();
            String name;
            String kind = "folder";
            Color color = TEXT;
            if (key instanceof Category) {
                kind = "all";
                switch ((Category) key) {
                    case IMAGES:
                        name = "单图";
                        kind = "image";
                        break;
                    case PACKS:
                        name = "合图";
                        kind = "atlas";
                        break;
                    case FONTS:
                        name = "字体";
                        kind = "font";
                        break;
                    default:
                        name = "全部资源";
                }
                color = BLUE;
            } else if (key instanceof Path) {
                Path p = (Path) key;
                name = p.getFileName().toString();
                if (pack(p)) {
                    color = GOLD;
                    kind = "atlas";
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".fnt")) {
                    color = MINT;
                    kind = "font";
                } else {
                    color = BLUE;
                    kind = "folder";
                }
            } else {
                name = "";
            }
            boolean dropHover = key instanceof Path && key.equals(hoverAtlas);
            JLabel cell = label(name, SMALL, selected || dropHover ? MINT : color);
            cell.setIcon(treeIcon(kind, selected || dropHover ? MINT : color));
            cell.setBorder(new EmptyBorder(0, 2, 0, 6));
            if (dropHover) {
                cell.setOpaque(true);
                cell.setBackground(ACTIVE);
            }
            cell.setToolTipText(key instanceof Path
                    ? key + (AtlasManifest.isManifest((Path) key) ? "    ·    把「单图」拖到这里合成合图" : "")
                    : name);
            return cell;
        });
        ToolTipManager.sharedInstance().registerComponent(tree);
        tree.addTreeSelectionListener(e -> {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (node != null) select.accept(node.getUserObject());
        });
    }

    public static boolean pack(Path path) {
        String s = path.toString().toLowerCase(Locale.ROOT);
        return s.endsWith(".atlas") || s.endsWith(".plist") || AtlasManifest.isManifest(path);
    }

    public static boolean includes(Object key, Path file) {
        if (key instanceof Path) return file.startsWith((Path) key);
        boolean font = file.toString().toLowerCase(Locale.ROOT).endsWith(".fnt");
        if (key == Category.FONTS) return font;
        if (key == Category.PACKS) return pack(file);
        if (key == Category.IMAGES) return !font && !pack(file);
        return true;
    }

    public void open(List<Path> files) {
        open(files, java.util.Collections.emptyList());
    }

    /** 打开项目资源树：files 为资源文件相对路径，folders 为包含空文件夹在内的目录相对路径。 */
    public void open(List<Path> files, java.util.Collection<Path> folders) {
        rebuild(files, folders);
        tree.setSelectionRow(0);
    }

    /** 项目内新增资源后刷新树：保留当前选中的目录 / 分类与展开状态。 */
    public void reload(List<Path> files) {
        reload(files, java.util.Collections.emptyList());
    }

    /** 刷新资源树（含空文件夹）：保留当前选中的目录 / 分类与展开状态。 */
    public void reload(List<Path> files, java.util.Collection<Path> folders) {
        Object selected = selectedKey();
        Set<Object> expanded = new HashSet<>();
        for (int i = 0; i < tree.getRowCount(); i++) {
            if (!tree.isExpanded(i)) continue;
            TreePath path = tree.getPathForRow(i);
            Object node = path == null ? null : path.getLastPathComponent();
            if (node instanceof DefaultMutableTreeNode) {
                Object key = ((DefaultMutableTreeNode) node).getUserObject();
                if (key instanceof Path || key instanceof Category) expanded.add(key);
            }
        }
        DefaultMutableTreeNode model = rebuild(files, folders);
        for (Object key : expanded) {
            DefaultMutableTreeNode node = key instanceof Path ? nodes.get((Path) key) : find(model, key);
            if (node != null) tree.expandPath(new TreePath(node.getPath()));
        }
        DefaultMutableTreeNode target = find(model, selected);
        if (target == null) {
            tree.setSelectionRow(0);
            return;
        }
        TreePath path = new TreePath(target.getPath());
        for (TreePath parent = path.getParentPath(); parent != null; parent = parent.getParentPath())
            tree.expandPath(parent);
        tree.setSelectionPath(path);
    }

    private Object selectedKey() {
        Object node = tree.getLastSelectedPathComponent();
        return node instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) node).getUserObject() : null;
    }

    private DefaultMutableTreeNode find(DefaultMutableTreeNode node, Object key) {
        if (key != null && key.equals(node.getUserObject())) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            DefaultMutableTreeNode found = find((DefaultMutableTreeNode) node.getChildAt(i), key);
            if (found != null) return found;
        }
        return null;
    }

    private DefaultMutableTreeNode rebuild(List<Path> files, java.util.Collection<Path> folders) {
        nodes.clear();
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("资源");
        DefaultMutableTreeNode atlases = new DefaultMutableTreeNode(Category.PACKS);
        for (Category type : Category.values())
            root.add(type == Category.PACKS ? atlases : new DefaultMutableTreeNode(type, false));
        Set<Path> dirs = new TreeSet<>();
        for (Path file : files)
            for (Path dir = file.getParent(); dir != null; dir = dir.getParent()) dirs.add(dir);
        if (folders != null)
            for (Path folder : folders) {
                if (folder == null || folder.toString().isEmpty()) continue;
                for (Path dir = folder; dir != null && !dir.toString().isEmpty(); dir = dir.getParent()) dirs.add(dir);
            }
        for (Path dir : dirs) add(root, dir, true);
        for (Path file : files)
            if (pack(file)) {
                add(root, file, false);
                atlases.add(new DefaultMutableTreeNode(file, false));
            }
        tree.setModel(new DefaultTreeModel(root));
        return root;
    }

    private void add(DefaultMutableTreeNode root, Path path, boolean folder) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(path, folder);
        nodes.put(path, node);
        nodes.getOrDefault(path.getParent(), root).add(node);
    }

    /** 拖动单图经过可编辑合图文件时高亮目标行；传 null 清除。 */
    public void hoverAtlas(Path relative) {
        if (java.util.Objects.equals(hoverAtlas, relative)) return;
        hoverAtlas = relative;
        tree.repaint();
    }

    public void reveal(Path path) {
        DefaultMutableTreeNode node = nodes.get(path);
        if (node == null) return;
        TreePath target = new TreePath(node.getPath());
        tree.setSelectionPath(target);
        tree.scrollPathToVisible(target);
    }

    public enum Category {ALL, IMAGES, PACKS, FONTS}
}

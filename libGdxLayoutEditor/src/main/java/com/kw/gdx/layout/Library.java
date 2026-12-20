package com.kw.gdx.layout;

import static com.kw.gdx.layout.ResourceTree.pack;
import static com.kw.gdx.layout.Style.ACTIVE;
import static com.kw.gdx.layout.Style.BLUE;
import static com.kw.gdx.layout.Style.BODY;
import static com.kw.gdx.layout.Style.BOLD;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.FIELD;
import static com.kw.gdx.layout.Style.GOLD;
import static com.kw.gdx.layout.Style.LINE;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.MINT_DARK;
import static com.kw.gdx.layout.Style.PANEL;
import static com.kw.gdx.layout.Style.SMALL;
import static com.kw.gdx.layout.Style.SURFACE;
import static com.kw.gdx.layout.Style.TEXT;
import static com.kw.gdx.layout.Style.button;
import static com.kw.gdx.layout.Style.field;
import static com.kw.gdx.layout.Style.label;
import static com.kw.gdx.layout.Style.panel;
import static com.kw.gdx.layout.Style.row;
import static com.kw.gdx.layout.Style.scroll;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.TransferHandler;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

final class Library extends JPanel {
    /**
     * 编辑器内部拖放使用的本地对象 flavor。只在同一个 JVM 内传递资源引用，
     * 不要求 Art 可序列化，也不会把绝对路径暴露给外部程序。
     */
    static final DataFlavor ART_FLAVOR = new DataFlavor(AssetIndex.Art.class, "Layout asset");

    /** 从系统资源管理器拖入图片时的回调（由编辑器负责导入并刷新资源库）。 */
    interface ImageDrop {
        void canvas(List<Path> files, Point drop, Path folder);

        void folder(List<Path> files, Path folder);

        void atlas(List<Path> files, Path manifest);
    }

    private final JTextField query = field();
    private final JLabel count = label("", SMALL, DIM);
    private final JList<Object> list = new JList<>();
    private final Consumer<String> status;
    private final BiConsumer<AssetIndex.Art, Point> place;
    private final Map<Object, Icon> icons = new LinkedHashMap<Object, Icon>(256, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<Object, Icon> entry) {
            return size() > 256;
        }
    };
    private final Set<Object> pending = new HashSet<>();
    private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Layout thumbnails");
        t.setDaemon(true);
        return t;
    });
    private AssetIndex index;
    private List<AssetIndex.Art> parts;
    private Object scope = ResourceTree.Category.ALL;
    private volatile int request;
    private Pixmap page;
    private Path pagePath;
    private AssetIndex.Art drag;
    private volatile int generation;
    private int hoverRow = -1;
    private int dropRow = -1;
    private final ResourceTree navigation = new ResourceTree(this::browse);
    private final Consumer<Path> newAtlas;
    private final BiConsumer<Path, AssetIndex.Art> addToAtlas;
    private final BiConsumer<Path, String> removeFromAtlas;
    private final Consumer<Path> newFolder;
    private final Consumer<Path> removeFolder;
    private final ImageDrop imageDrop;

    Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status,
            Consumer<Path> newAtlas, BiConsumer<Path, AssetIndex.Art> addToAtlas,
            BiConsumer<Path, String> removeFromAtlas, Consumer<Path> newFolder, Consumer<Path> removeFolder,
            ImageDrop imageDrop) {
        super(new BorderLayout(0, 8));
        this.place = place;
        this.status = status;
        this.newAtlas = newAtlas;
        this.addToAtlas = addToAtlas;
        this.removeFromAtlas = removeFromAtlas;
        this.newFolder = newFolder;
        this.removeFolder = removeFolder;
        this.imageDrop = imageDrop;
        setBackground(PANEL);
        JPanel top = panel(PANEL, 7);
        top.setBorder(new EmptyBorder(7, 9, 0, 9));
        top.add(label("资源", BOLD, TEXT), BorderLayout.WEST);
        query.setToolTipText("在所选分类、目录或合图内筛选");
        top.add(query);
        JButton clear = button("清空", () -> query.setText(""));
        clear.setBorder(new EmptyBorder(4, 6, 4, 6));
        top.add(row(count, clear), BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void changedUpdate(DocumentEvent e) {
                filter();
            }

            public void insertUpdate(DocumentEvent e) {
                filter();
            }

            public void removeUpdate(DocumentEvent e) {
                filter();
            }
        });
        Style.list(list);
        list.setToolTipText("可从系统资源管理器拖入图片到当前目录；拖到合图卡片上可直接合入；拖到画布可放置图片；右键合图可移除图片");
        list.setFixedCellHeight(58);
        list.setFixedCellWidth(142);
        list.setSelectionBackground(PANEL);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, value, i, selected, focus) -> {
            JPanel item = card(selected, i == hoverRow || i == dropRow);
            JLabel icon = tile();
            String name, path;
            if (value instanceof Path) {
                Path p = (Path) value;
                name = p.getFileName().toString();
                path = p.getParent() == null ? "." : p.getParent().toString();
                if (index.invalidFonts.containsKey(p)) {
                    icon.setText("缺失");
                    icon.setForeground(GOLD);
                    path = index.invalidFonts.get(p);
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".fnt")) {
                    icon.setText("FNT");
                    icon.setForeground(MINT);
                } else if (pack(p)) {
                    String lower = name.toLowerCase(Locale.ROOT);
                    icon.setText(AtlasManifest.isManifest(p) ? "合图" : lower.endsWith(".plist") ? "PLIST" : "ATLAS");
                    icon.setForeground(GOLD);
                }
            } else {
                AssetIndex.Art a = (AssetIndex.Art) value;
                String title = a.title();
                name = title.substring(Math.max(title.lastIndexOf('/'), title.lastIndexOf('\\')) + 1);
                path = a.w + " × " + a.h;
            }
            if (icon.getText().isEmpty()) icon.setIcon(thumbnail(value));
            item.add(icon, BorderLayout.WEST);
            JPanel labels = new JPanel(new GridLayout(2, 1, 0, 3));
            labels.setOpaque(false);
            labels.add(label(name, BODY.deriveFont(Font.BOLD), selected ? MINT : TEXT));
            labels.add(label(path, SMALL, DIM));
            labels.setBorder(new EmptyBorder(2, 0, 2, 0));
            item.add(labels);
            item.setToolTipText(" " + (value instanceof Path
                    ? value + (value instanceof Path && AtlasManifest.isManifest((Path) value)
                    ? "    ·    把「单图」拖到这里合成合图；右键可移除合图图片" : "")
                    : ((AssetIndex.Art) value).title()));
            return item;
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) activate();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) selectUnder(e.getPoint());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) selectUnder(e.getPoint());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (hoverRow != -1) {
                    hoverRow = -1;
                    list.repaint();
                }
            }
        });
        bindListPopup();
        list.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int row = list.locationToIndex(e.getPoint());
                if (row != hoverRow) {
                    hoverRow = row;
                    list.repaint();
                }
            }
        });
        list.setDragEnabled(true);
        list.setTransferHandler(new TransferHandler() {
            @Override
            protected Transferable createTransferable(JComponent c) {
                drag = selectedArt();
                return drag == null ? null : new ArtTransfer(drag);
            }

            @Override
            public int getSourceActions(JComponent c) {
                return COPY;
            }

            @Override
            protected void exportDone(JComponent c, Transferable t, int action) {
                drag = null;
            }
        });
        new DropTarget(list, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void dragEnter(java.awt.dnd.DropTargetDragEvent e) {
                dragOver(e);
            }

            @Override
            public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
                if (e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    if (index == null) {
                        clearDropRow();
                        e.rejectDrag();
                        return;
                    }
                    int row = atlasRowAt(e.getLocation());
                    if (dropRow != row) {
                        dropRow = row;
                        list.repaint();
                    }
                    e.acceptDrag(DnDConstants.ACTION_COPY);
                    return;
                }
                int row = atlasRowAt(e.getLocation());
                AssetIndex.Art art = singleArt(e.getTransferable());
                if (row >= 0 && art != null) {
                    if (dropRow != row) {
                        dropRow = row;
                        list.repaint();
                    }
                    e.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    clearDropRow();
                    e.rejectDrag();
                }
            }

            @Override
            public void drop(DropTargetDropEvent e) {
                int row = atlasRowAt(e.getLocation());
                Path target = row < 0 ? null : atlasTarget(index, list.getModel().getElementAt(row));
                Transferable transfer = e.getTransferable();
                boolean fileDrop = transfer != null && transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
                clearDropRow();
                if (fileDrop) {
                    if (index == null) {
                        e.rejectDrop();
                        return;
                    }
                    e.acceptDrop(DnDConstants.ACTION_COPY);
                    List<Path> files = droppedFiles(transfer);
                    if (files == null) {
                        e.dropComplete(false);
                        return;
                    }
                    try {
                        if (target != null) imageDrop.atlas(files, target);
                        else imageDrop.folder(files, currentFolder());
                        e.dropComplete(true);
                    } catch (RuntimeException ex) {
                        status.accept("拖入图片失败  " + ex.getMessage());
                        e.dropComplete(false);
                    }
                    return;
                }
                AssetIndex.Art art = singleArt(transfer);
                if (target == null || art == null) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                try {
                    addToAtlas.accept(target, art);
                    e.dropComplete(true);
                } catch (RuntimeException ex) {
                    status.accept("合入合图失败  " + ex.getMessage());
                    e.dropComplete(false);
                }
            }

            @Override
            public void dragExit(java.awt.dnd.DropTargetEvent e) {
                clearDropRow();
            }
        });
        new DropTarget(canvas, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void dragEnter(java.awt.dnd.DropTargetDragEvent e) {
                dragOver(e);
            }

            @Override
            public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
                if (e.isDataFlavorSupported(ART_FLAVOR) || e.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
                    e.acceptDrag(DnDConstants.ACTION_COPY);
                else e.rejectDrag();
            }

            @Override
            public void drop(DropTargetDropEvent e) {
                Transferable transfer = e.getTransferable();
                if (transfer != null && transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    if (index == null) {
                        e.rejectDrop();
                        status.accept("请先打开项目，再拖入图片");
                        return;
                    }
                    e.acceptDrop(DnDConstants.ACTION_COPY);
                    List<Path> files = droppedFiles(transfer);
                    if (files == null) {
                        e.dropComplete(false);
                        return;
                    }
                    try {
                        imageDrop.canvas(files, e.getLocation(), currentFolder());
                        e.dropComplete(true);
                    } catch (RuntimeException ex) {
                        status.accept("拖入图片失败  " + ex.getMessage());
                        e.dropComplete(false);
                    }
                    return;
                }
                AssetIndex.Art art = null;
                if (transfer != null && e.isDataFlavorSupported(ART_FLAVOR)) {
                    try {
                        art = (AssetIndex.Art) transfer.getTransferData(ART_FLAVOR);
                    } catch (RuntimeException | java.awt.datatransfer.UnsupportedFlavorException
                            | java.io.IOException ignored) { /* 回退到源端记录的 drag */ }
                }
                if (art == null) art = drag;
                if (art == null) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                place.accept(art, e.getLocation());
                e.dropComplete(true);
            }
        });
        ToolTipManager.sharedInstance().registerComponent(list);
        bindTreePopup();
        new DropTarget(navigation.tree, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void dragEnter(java.awt.dnd.DropTargetDragEvent e) {
                dragOver(e);
            }

            @Override
            public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
                Path target = treeAtlasAt(e.getLocation());
                if (e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    if (index == null) {
                        navigation.hoverAtlas(null);
                        e.rejectDrag();
                        return;
                    }
                    navigation.hoverAtlas(target != null ? index.root.relativize(target) : null);
                    e.acceptDrag(DnDConstants.ACTION_COPY);
                    return;
                }
                AssetIndex.Art art = singleArt(e.getTransferable());
                navigation.hoverAtlas(target != null && index != null ? index.root.relativize(target) : null);
                if (target != null && art != null) e.acceptDrag(DnDConstants.ACTION_COPY);
                else e.rejectDrag();
            }

            @Override
            public void drop(DropTargetDropEvent e) {
                Path target = treeAtlasAt(e.getLocation());
                Path folder = treeFolderAt(e.getLocation());
                Transferable transfer = e.getTransferable();
                boolean fileDrop = transfer != null && transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
                navigation.hoverAtlas(null);
                if (fileDrop) {
                    if (index == null) {
                        e.rejectDrop();
                        return;
                    }
                    e.acceptDrop(DnDConstants.ACTION_COPY);
                    List<Path> files = droppedFiles(transfer);
                    if (files == null) {
                        e.dropComplete(false);
                        return;
                    }
                    try {
                        if (target != null) imageDrop.atlas(files, target);
                        else imageDrop.folder(files, folder == null ? currentFolder() : folder);
                        e.dropComplete(true);
                    } catch (RuntimeException ex) {
                        status.accept("拖入图片失败  " + ex.getMessage());
                        e.dropComplete(false);
                    }
                    return;
                }
                AssetIndex.Art art = singleArt(transfer);
                if (target == null || art == null) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                try {
                    addToAtlas.accept(target, art);
                    e.dropComplete(true);
                } catch (RuntimeException ex) {
                    status.accept("合入合图失败  " + ex.getMessage());
                    e.dropComplete(false);
                }
            }

            @Override
            public void dragExit(java.awt.dnd.DropTargetEvent e) {
                navigation.hoverAtlas(null);
            }
        });
        JScrollPane dirs = scroll(navigation.tree);
        dirs.getViewport().setBackground(PANEL);
        dirs.setMinimumSize(new Dimension(78, 60));
        JScrollPane results = scroll(list);
        results.setMinimumSize(new Dimension(126, 60));
        JSplitPane split = LayoutStudio.split(true, dirs, results, .35);
        split.setDividerLocation(122);
        add(split);
        JButton createAtlas = button("新建合图", () -> {
            if (index != null) newAtlas.accept(defaultAtlasFolder());
        });
        createAtlas.setToolTipText("新建可编辑合图文件（.atlas.json），把「单图」拖到合图卡片或左侧合图节点上即可合成");
        JButton createFolder = button("新建文件夹", () -> {
            if (index != null) createFolderIn(currentFolder());
        });
        createFolder.setToolTipText("在左侧当前选中的文件夹内新建子文件夹；不同页面可各用一个文件夹放图，拖入的图片会放进所选文件夹");
        JPanel foot = new JPanel(new BorderLayout(6, 0));
        foot.setOpaque(false);
        foot.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
                new EmptyBorder(7, 6, 10, 0)));
        foot.add(row(createFolder, createAtlas, button("打开 / 放入", this::activate)), BorderLayout.WEST);
        JLabel footHint = label("拖单图到合图合成", SMALL, DIM);
        footHint.setToolTipText("拖单图到合图合成；右键目录树或资源列表可新建文件夹 / 删除空文件夹；浏览合图子图后右键子图可「从合图移除」");
        foot.add(footHint, BorderLayout.CENTER);
        add(foot, BorderLayout.SOUTH);
    }

    /** 列表 / 目录树中的可编辑合图文件（.atlas.json）绝对路径；其他条目返回 null。 */
    static Path atlasTarget(AssetIndex index, Object value) {
        if (index == null || !(value instanceof Path) || !AtlasManifest.isManifest((Path) value)) return null;
        Path file = index.root.resolve((Path) value).toAbsolutePath().normalize();
        return file.startsWith(index.root) ? file : null;
    }

    /** 资源库当前浏览范围是可编辑合图文件时返回其绝对路径；普通合图 plist / atlas 与分类返回 null。 */
    static Path editableAtlas(AssetIndex index, Object scope) {
        if (index == null || !(scope instanceof Path) || !AtlasManifest.isManifest((Path) scope)) return null;
        Path file = index.root.resolve((Path) scope).toAbsolutePath().normalize();
        return file.startsWith(index.root) && Files.isRegularFile(file) ? file : null;
    }

    /** 只接受「单图」拖放载荷：合图子图与字体不会被压进新合图。 */
    static AssetIndex.Art singleArt(Transferable transfer) {
        if (transfer == null) return null;
        try {
            if (!transfer.isDataFlavorSupported(ART_FLAVOR)) return null;
            Object value = transfer.getTransferData(ART_FLAVOR);
            if (!(value instanceof AssetIndex.Art)) return null;
            AssetIndex.Art art = (AssetIndex.Art) value;
            return art.region == null && art.texture() ? art : null;
        } catch (RuntimeException | UnsupportedFlavorException | java.io.IOException ignored) {
            return null;
        }
    }

    /** 系统资源管理器拖入的文件列表；不是文件拖放载荷时返回 null。 */
    static List<Path> droppedFiles(Transferable transfer) {
        if (transfer == null || !transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return null;
        try {
            Object data = transfer.getTransferData(DataFlavor.javaFileListFlavor);
            if (!(data instanceof List)) return null;
            List<Path> files = new ArrayList<>();
            for (Object item : (List<?>) data) {
                if (item instanceof java.io.File)
                    files.add(((java.io.File) item).toPath().toAbsolutePath().normalize());
                else if (item instanceof Path)
                    files.add(((Path) item).toAbsolutePath().normalize());
            }
            return files.isEmpty() ? null : files;
        } catch (RuntimeException | UnsupportedFlavorException | java.io.IOException ex) {
            return null;
        }
    }

    /** 导航树 / 列表当前选中的目录（选中文件取所在目录；分类或没有选择时回退到资源根目录）。 */
    Path currentFolder() {
        if (index == null) return null;
        Path folder = folderOf(index, treeKey());
        if (folder == null) folder = folderOf(index, scope);
        return folder == null ? index.root : folder;
    }

    static Path folderOf(AssetIndex index, Object key) {
        if (index == null || !(key instanceof Path)) return null;
        Path abs = index.root.resolve((Path) key).toAbsolutePath().normalize();
        if (!abs.startsWith(index.root)) return null;
        if (Files.isDirectory(abs)) return abs;
        if (Files.isRegularFile(abs) && abs.getParent() != null && abs.getParent().startsWith(index.root))
            return abs.getParent();
        return null;
    }

    private Path treeFolderAt(Point point) {
        if (index == null) return null;
        TreePath path = navigation.tree.getPathForLocation(point.x, point.y);
        Object key = path != null && path.getLastPathComponent() instanceof DefaultMutableTreeNode
                ? ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() : null;
        if (key != null) {
            Path folder = folderOf(index, key);
            if (folder != null) return folder;
            if (key instanceof ResourceTree.Category) return index.root;
        }
        return currentFolder();
    }

    /** 导入新图片后刷新资源树（保留当前选中与展开）和列表。 */
    void assetsChanged() {
        if (index == null) return;
        navigation.reload(index.files, index.folders);
        filter();
        list.repaint();
    }

    /** 删除空文件夹后刷新资源树与列表；若正在浏览被删目录则回到上级目录。 */
    void folderRemoved(Path relativeFolder) {
        if (index == null) return;
        boolean affected = relativeFolder != null && scope instanceof Path && ((Path) scope).startsWith(relativeFolder);
        navigation.reload(index.files, index.folders);
        if (affected && relativeFolder.getParent() != null) navigation.reveal(relativeFolder.getParent());
        filter();
        list.repaint();
    }

    /** 在 parent 目录（须为项目资源根目录或其中已有目录）中新建文件夹。 */
    private void createFolderIn(Path parent) {
        if (index == null || newFolder == null) return;
        newFolder.accept(parent == null ? index.root : parent.toAbsolutePath().normalize());
    }

    private Path defaultAtlasFolder() {
        if (index == null) return null;
        Object key = treeKey();
        if (key instanceof Path) {
            Path selected = index.root.resolve((Path) key).toAbsolutePath().normalize();
            if (Files.isDirectory(selected)) return selected;
            if (selected.getParent() != null) return selected.getParent();
        }
        if (Files.isDirectory(index.layoutRoot) && index.layoutRoot.startsWith(index.root))
            return index.layoutRoot;
        return index.root;
    }

    private int atlasRowAt(Point point) {
        if (index == null) return -1;
        int row = list.locationToIndex(point);
        if (row < 0) return -1;
        Rectangle bounds = list.getCellBounds(row, row);
        if (bounds == null || !bounds.contains(point)) return -1;
        return atlasTarget(index, list.getModel().getElementAt(row)) == null ? -1 : row;
    }

    /** 目录树节点对应的真实目录（分类、资源文件与不存在的路径返回 null）。 */
    private Path treeDirectory(Object key) {
        if (index == null || !(key instanceof Path)) return null;
        Path abs = index.root.resolve((Path) key).toAbsolutePath().normalize();
        if (!abs.startsWith(index.root) || !Files.isDirectory(abs)) return null;
        return abs;
    }

    private static String folderLabel(Path folder) {
        if (folder == null) return "";
        Path name = folder.getFileName();
        return name == null ? folder.toString() : name.toString();
    }

    private Path treeAtlasAt(Point point) {
        if (index == null) return null;
        TreePath path = navigation.tree.getPathForLocation(point.x, point.y);
        if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode)) return null;
        return atlasTarget(index, ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject());
    }

    private void clearDropRow() {
        if (dropRow != -1) {
            dropRow = -1;
            list.repaint();
        }
    }

    /** 合图重新打包后刷新：若正在浏览该合图则重新读子图列表，否则只刷新当前列表。 */
    void atlasUpdated(Path relativeManifest) {
        if (index == null) return;
        if (relativeManifest != null && relativeManifest.equals(scope)) browse(scope);
        else filter();
        list.repaint();
    }

    void reveal(Path relative) {
        navigation.reveal(relative);
    }

    /**
     * 资源条目对应的本地文件：相对 Path 按项目根解析，合图子图定位到所在页面贴图，
     * 导航树的「全部资源」对应资源根目录。
     */
    static Path resourceFile(AssetIndex index, Object value) {
        if (index == null || value == null) return null;
        if (value instanceof AssetIndex.Art) {
            AssetIndex.Art art = (AssetIndex.Art) value;
            Path file = art.page != null ? art.page : art.file;
            return file == null ? null : file.toAbsolutePath().normalize();
        }
        if (value instanceof Path) return index.root.resolve((Path) value).toAbsolutePath().normalize();
        if (value == ResourceTree.Category.ALL) return index.root.toAbsolutePath().normalize();
        return null;
    }

    /** 资源列表右键：新建文件夹、在系统文件管理器中定位、复制完整路径；可编辑合图可移除子图。 */
    private void bindListPopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        JMenuItem copy = new JMenuItem("复制路径");
        JMenuItem newFolderItem = new JMenuItem("新建文件夹");
        newFolderItem.setToolTipText("在当前目录新建文件夹，可把图片拖入其中按页面分类管理");
        JMenuItem removeRegion = new JMenuItem("从合图移除");
        removeRegion.setToolTipText("从当前浏览的可编辑合图中移除所选子图，并重新打包其余子图");
        JMenu removeItems = new JMenu("移除合图图片");
        menu.add(reveal);
        menu.add(copy);
        menu.add(newFolderItem);
        menu.addSeparator();
        menu.add(removeRegion);
        menu.add(removeItems);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object value = list.getSelectedValue();
                Path file = resourceFile(index, value);
                reveal.setEnabled(file != null);
                copy.setEnabled(file != null);
                reveal.setText(file == null || !Files.isDirectory(file) ? "在资源管理器中显示" : "在资源管理器中打开");
                newFolderItem.setEnabled(index != null);

                Path browsed = editableAtlas(index, scope);
                AssetIndex.Art art = value instanceof AssetIndex.Art ? (AssetIndex.Art) value : null;
                boolean region = browsed != null && art != null && art.region != null;
                removeRegion.setVisible(region);
                removeRegion.setEnabled(region);
                removeRegion.setText(region ? "从合图移除  " + art.region : "从合图移除");

                Path card = value instanceof Path ? atlasTarget(index, value) : null;
                fillRemoveMenu(removeItems, card);
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        reveal.addActionListener(e -> {
            Path file = resourceFile(index, list.getSelectedValue());
            if (file != null) SystemFiles.reveal(file, status);
        });
        copy.addActionListener(e -> copyPath(list.getSelectedValue()));
        newFolderItem.addActionListener(e -> createFolderIn(currentFolder()));
        removeRegion.addActionListener(e -> {
            Path browsed = editableAtlas(index, scope);
            Object value = list.getSelectedValue();
            if (browsed == null || !(value instanceof AssetIndex.Art)) return;
            String region = ((AssetIndex.Art) value).region;
            if (region != null) removeAtlasRegion(browsed, region);
        });
        list.setComponentPopupMenu(menu);
    }

    /** 资源目录树右键：目录直接打开，合图或字体文件定位并选中；可编辑合图可移除指定子图。 */
    private void bindTreePopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        JMenuItem newFolderItem = new JMenuItem("新建文件夹");
        JMenuItem removeFolderItem = new JMenuItem("删除空文件夹");
        JMenu removeItems = new JMenu("移除合图图片");
        menu.add(reveal);
        menu.add(newFolderItem);
        menu.add(removeFolderItem);
        menu.addSeparator();
        menu.add(removeItems);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object key = treeKey();
                Path file = resourceFile(index, key);
                reveal.setEnabled(file != null);
                if (file == null) reveal.setText("在资源管理器中显示");
                else if (key == ResourceTree.Category.ALL) reveal.setText("在资源管理器中打开资源目录");
                else reveal.setText(Files.isDirectory(file) ? "在资源管理器中打开" : "在资源管理器中显示");
                newFolderItem.setEnabled(index != null);
                Path createDir = index == null ? null : folderOf(index, key);
                newFolderItem.setToolTipText(index == null ? null
                        : "在 " + (createDir == null ? folderLabel(index.root) : folderLabel(createDir)) + " 中新建文件夹");
                Path realDir = treeDirectory(key);
                boolean dirNode = realDir != null;
                removeFolderItem.setVisible(dirNode);
                removeFolderItem.setEnabled(dirNode && !realDir.equals(index.root) && AssetFolders.isEmpty(realDir));
                removeFolderItem.setText(dirNode && realDir != null ? "删除空文件夹  " + realDir.getFileName() : "删除空文件夹");
                removeFolderItem.setToolTipText(!dirNode ? null
                        : realDir.equals(index.root) ? "不能删除项目资源根目录"
                        : AssetFolders.isEmpty(realDir) ? "删除空文件夹 " + realDir.getFileName()
                        : "只能删除空文件夹（请先移走或删除其中的文件）");
                fillRemoveMenu(removeItems, atlasTarget(index, key));
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        reveal.addActionListener(e -> {
            Path file = resourceFile(index, treeKey());
            if (file != null) SystemFiles.reveal(file, status);
        });
        newFolderItem.addActionListener(e -> {
            if (index == null) return;
            Path dir = folderOf(index, treeKey());
            createFolderIn(dir == null ? index.root : dir);
        });
        removeFolderItem.addActionListener(e -> {
            Path dir = treeDirectory(treeKey());
            if (dir != null && removeFolder != null) removeFolder.accept(dir);
        });
        navigation.tree.setComponentPopupMenu(menu);
        navigation.tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) selectTreeUnder(e.getPoint());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) selectTreeUnder(e.getPoint());
            }
        });
    }

    /** 在右键「移除合图图片」子菜单里列出合图的子图名；只对可编辑合图显示，空合图 / 损坏时给出禁用提示。 */
    private void fillRemoveMenu(JMenu submenu, Path manifest) {
        submenu.removeAll();
        submenu.setVisible(false);
        if (index == null || manifest == null) return;
        List<String> names = new ArrayList<>();
        String failure = null;
        try {
            for (AtlasManifest.Entry entry : AtlasManifest.read(manifest).entries) names.add(entry.region);
        } catch (Exception ex) {
            failure = ex.getMessage() == null ? "无法读取合图" : ex.getMessage();
        }
        if (failure != null) {
            JMenuItem bad = new JMenuItem("无法读取合图");
            bad.setEnabled(false);
            bad.setToolTipText(failure);
            submenu.add(bad);
            submenu.setVisible(true);
            return;
        }
        if (names.isEmpty()) {
            JMenuItem none = new JMenuItem("（空合图）");
            none.setEnabled(false);
            submenu.add(none);
        } else {
            for (String name : names) {
                JMenuItem item = new JMenuItem(name);
                item.setToolTipText("从合图移除子图 " + name + "；原单图文件保留，不删除");
                item.addActionListener(e -> removeAtlasRegion(manifest, name));
                submenu.add(item);
            }
        }
        submenu.setVisible(true);
    }

    private void removeAtlasRegion(Path manifest, String region) {
        if (removeFromAtlas == null) return;
        try {
            removeFromAtlas.accept(manifest, region);
        } catch (RuntimeException ex) {
            status.accept("移除合图图片失败  " + ex.getMessage());
        }
    }

    private Object treeKey() {
        Object node = navigation.tree.getLastSelectedPathComponent();
        return node instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) node).getUserObject() : null;
    }

    /** 右键先选中指针所在条目；点在空白处则清空，避免误操作上一次选中的资源。 */
    private void selectUnder(Point point) {
        int row = list.locationToIndex(point);
        Rectangle bounds = row < 0 ? null : list.getCellBounds(row, row);
        if (bounds != null && bounds.contains(point)) list.setSelectedIndex(row);
        else list.clearSelection();
    }

    private void selectTreeUnder(Point point) {
        TreePath path = navigation.tree.getPathForLocation(point.x, point.y);
        if (path != null) navigation.tree.setSelectionPath(path);
    }

    private void copyPath(Object value) {
        Path file = resourceFile(index, value);
        if (file == null) return;
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(file.toString()), null);
            status.accept("已复制路径  " + file);
        } catch (RuntimeException ex) {
            status.accept("无法复制路径  " + ex.getMessage());
        }
    }

    /** 圆角列表卡片：选中为主色描边，悬停浅色抬升。 */
    private static JPanel card(boolean selected, boolean hover) {
        JPanel item = new JPanel(new BorderLayout(8, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int in = 2;
                int w = getWidth() - in * 2 - 1, h = getHeight() - in * 2 - 1;
                g2.setColor(selected ? ACTIVE : hover ? FIELD : SURFACE);
                g2.fillRoundRect(in, in, w, h, 10, 10);
                g2.setColor(selected ? MINT : hover ? MINT_DARK : LINE);
                g2.setStroke(new BasicStroke(selected || hover ? 1.3f : 1f));
                g2.drawRoundRect(in, in, w, h, 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        item.setOpaque(false);
        item.setBorder(new EmptyBorder(3, 6, 3, 6));
        return item;
    }

    /** 缩略图托盘：圆角底板让透明图片也有清晰边界。 */
    private static JLabel tile() {
        JLabel icon = new JLabel("", SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(FIELD);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.setColor(LINE);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        icon.setHorizontalAlignment(SwingConstants.CENTER);
        icon.setPreferredSize(new Dimension(44, 44));
        icon.setFont(SMALL.deriveFont(Font.BOLD));
        icon.setForeground(BLUE);
        return icon;
    }

    private static ImageIcon icon(Pixmap image, AssetIndex.Art a) {
        boolean rotated = a != null && a.rotate;
        int w = a == null ? image.getWidth() : rotated ? a.h : a.w;
        int h = a == null ? image.getHeight() : rotated ? a.w : a.h;
        float k = 44f / Math.max(w, h);
        int tw = Math.max(1, Math.round(w * k)), th = Math.max(1, Math.round(h * k));
        Pixmap scaled = new Pixmap(tw, th, Pixmap.Format.RGBA8888);
        try {
            scaled.setBlending(Pixmap.Blending.None);
            scaled.drawPixmap(image, a == null ? 0 : a.x, a == null ? 0 : a.y, w, h, 0, 0, tw, th);
            BufferedImage icon = new BufferedImage(rotated ? th : tw, rotated ? tw : th, BufferedImage.TYPE_INT_ARGB);
            boolean plist = rotated && a.file.toString().endsWith(".plist");
            for (int y = 0; y < th; y++)
                for (int x = 0; x < tw; x++) {
                    int rgba = scaled.getPixel(x, y);
                    icon.setRGB(!rotated ? x : plist ? y : th - 1 - y, !rotated ? y : plist ? tw - 1 - x : x,
                            Integer.rotateRight(rgba, 8));
                }
            return new ImageIcon(icon);
        } finally {
            scaled.dispose();
        }
    }

    private void releasePage() {
        if (page != null) page.dispose();
        page = null;
        pagePath = null;
    }

    void dispose() {
        request++;
        generation++;
        loader.submit(this::releasePage);
        loader.shutdown();
    }

    void open(AssetIndex index) {
        loader.submit(this::releasePage);
        this.index = index;
        icons.clear();
        navigation.open(index.files, index.folders);
    }

    private AssetIndex.Art selectedArt() {
        Object item = list.getSelectedValue();
        if (item instanceof AssetIndex.Art) return (AssetIndex.Art) item;
        if (!(item instanceof Path) || pack((Path) item)) return null;
        if (index.invalidFonts.containsKey(item)) {
            status.accept(index.invalidFonts.get(item));
            return null;
        }
        Path path = index.root.resolve((Path) item);
        return new AssetIndex.Art(path, path, null, 0, 0, 0, 0, false);
    }

    private void activate() {
        Object value = list.getSelectedValue();
        if (value == null) return;
        if (value instanceof Path && pack((Path) value)) {
            navigation.reveal((Path) value);
        } else {
            AssetIndex.Art art = selectedArt();
            if (art != null) place.accept(art, null);
        }
    }

    /**
     * 点击文件后的浏览操作，若是合图则读取子图列表
     * @param target
     */
    private void browse(Object target) {
        int ticket = ++request;
        scope = target;
        parts = null;
        boolean atlas = target instanceof Path && pack((Path) target);
        if (atlas) parts = Collections.emptyList();
        if (query.getText().isEmpty()) filter();
        else query.setText("");
        if (!atlas) return;
        Path file = index.root.resolve((Path) target);
        count.setText("读取中");
        loader.submit(() -> {
            if (ticket != request) return;
            try {
                List<AssetIndex.Art> regions = AssetIndex.regions(file);
                SwingUtilities.invokeLater(() -> {
                    if (ticket != request) return;
                    parts = regions;
                    filter();
                    status.accept(file.getFileName() + "    ·    " + parts.size() + " 张子图");
                });
            } catch (RuntimeException ex) {
                SwingUtilities.invokeLater(() -> {
                    if (ticket != request) return;
                    count.setText("读取失败");
                    status.accept("合图读取失败  " + ex.getMessage());
                });
            }
        });
    }

    private void filter() {
        if (index == null) return;
        generation++;
        pending.clear();
        String key = query.getText().trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        List<Object> matches = new ArrayList<>();
        for (Object o : parts == null ? index.files : parts) {
            if (o instanceof Path && !ResourceTree.includes(scope, (Path) o)) continue;
            String text = o instanceof Path ? o.toString() : ((AssetIndex.Art) o).title();
            if (text.toLowerCase(Locale.ROOT).replace('\\', '/').contains(key)) matches.add(o);
        }
        count.setText(matches.size() + " 项");
        list.setListData(matches.toArray());
        if (!matches.isEmpty()) list.ensureIndexIsVisible(0);
    }

    private Icon thumbnail(Object value) {
        if (icons.containsKey(value)) return icons.get(value);
        if (loader.isShutdown() || !pending.add(value)) return null;
        int current = generation;
        Path file = value instanceof Path ? index.root.resolve((Path) value) : ((AssetIndex.Art) value).page;
        loader.submit(() -> {
            if (generation != current) return;
            ImageIcon thumb = null;
            try {
                if (!file.equals(pagePath)) {
                    releasePage();
                    page = new Pixmap(new FileHandle(file.toFile()));
                    pagePath = file;
                }
                if (page != null)
                    thumb = icon(page, value instanceof Path ? null : (AssetIndex.Art) value);
            } catch (
                    RuntimeException ignored) { /* Keep the name visible for unreadable images. */ }
            ImageIcon result = thumb;
            SwingUtilities.invokeLater(() -> {
                if (generation != current) return;
                icons.put(value, result);
                pending.remove(value);
                list.repaint();
            });
        });
        return null;
    }

    /**
     * 拖放载荷：既以本地对象 flavor 传递完整资源（供编辑器内的字体行/画布识别），
     * 又保留 stringFlavor，避免拖到普通文本目标时出现"不支持的格式"。
     */
    static final class ArtTransfer implements Transferable {
        private final AssetIndex.Art art;

        ArtTransfer(AssetIndex.Art art) {
            this.art = art;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{ART_FLAVOR, DataFlavor.stringFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return ART_FLAVOR.equals(flavor) || DataFlavor.stringFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (ART_FLAVOR.equals(flavor)) return art;
            if (DataFlavor.stringFlavor.equals(flavor)) return art.title();
            throw new UnsupportedFlavorException(flavor);
        }
    }
}

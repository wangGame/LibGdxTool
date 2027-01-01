package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.asset.ResourceTree.pack;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.MINT_DARK;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.SURFACE;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.field;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.panel;
import static com.kw.gdx.layout.ui.Style.row;
import static com.kw.gdx.layout.ui.Style.scroll;

import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.asset.AssetFiles;
import com.kw.gdx.layout.asset.AssetFolders;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.SystemFiles;
import com.kw.gdx.layout.util.EditorSettings;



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
import javax.swing.KeyStroke;
import javax.swing.ListModel;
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

/**
 * 资源面板：左侧项目资源树与右侧图片 / 合图列表，支持目录增删改名、文件预览、拖到画布或合图、纹理定位、九宫格压缩导出，以及合图 manifest 的读写。
 */
public final class Library extends JPanel {
    /**
     * 编辑器内部拖放使用的本地对象 flavor。只在同一个 JVM 内传递资源引用，
     * 不要求 Art 可序列化，也不会把绝对路径暴露给外部程序。
     */
    public static final DataFlavor ART_FLAVOR = new DataFlavor(AssetIndex.Art.class, "Layout asset");
    private static final DataFlavor ATLAS_FILE = new DataFlavor(
            DataFlavor.javaJVMLocalObjectMimeType + ";class=java.nio.file.Path", "Layout atlas");
    public BiConsumer<Path, Path> moveAtlas;
    public BiConsumer<List<Path>, Path> moveImages;

    /** 多选单图一起拖进合图时使用的本地对象 flavor（同一 JVM 内传递 List&lt;Art&gt;）。 */
    public static final DataFlavor ARTS_FLAVOR = new DataFlavor(java.util.List.class, "Layout assets");

    /** 从系统资源管理器拖入图片时的回调（由编辑器负责导入并刷新资源库）。 */
    public interface ImageDrop {
        public void canvas(List<Path> files, Point drop, Path folder);

        public void folder(List<Path> files, Path folder);

        public void atlas(List<Path> files, Path manifest);
    }

    private final JTextField query = field();
    private final JLabel count = label("", SMALL, DIM);
    private final JList<Object> list = new JList<>();
    private LibraryView view = new LibraryView();
    private final JButton layoutMode = button("网格", () -> changeView(true, 0));
    private final JButton smaller = button("−", () -> changeView(false, -1));
    private final JButton larger = button("+", () -> changeView(false, 1));
    private final JButton favorites = button("收藏", this::toggleFavorites);
    private List<Object> favoritesList;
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
    /** 「定位资源」待选中项：单图是相对 Path，合图子图是子图名；filter() 填好列表后消费。 */
    private Object pendingSelection;
    private int hoverRow = -1;
    private int dropRow = -1;
    private final ResourceTree navigation = new ResourceTree(this::browse);
    private final Consumer<Path> newAtlas;
    private final BiConsumer<Path, AssetIndex.Art> addToAtlas;
    public BiConsumer<Path, List<AssetIndex.Art>> addManyToAtlas;
    private final BiConsumer<Path, String> removeFromAtlas;
    private final Consumer<Path> newFolder;
    private final Consumer<Path> removeFolder;
    private final Consumer<Path> removeFile;
    private final Consumer<Path> renameFolder;
    private final Consumer<Path> ninePatchExport;
    private final ImageDrop imageDrop;

    public Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status,
            Consumer<Path> newAtlas, BiConsumer<Path, AssetIndex.Art> addToAtlas,
            BiConsumer<Path, String> removeFromAtlas, Consumer<Path> newFolder, Consumer<Path> removeFolder,
            ImageDrop imageDrop) {
        this(canvas, place, status, newAtlas, addToAtlas, removeFromAtlas, newFolder, removeFolder, imageDrop, null, null, null);
    }

    public Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status,
            Consumer<Path> newAtlas, BiConsumer<Path, AssetIndex.Art> addToAtlas,
            BiConsumer<Path, String> removeFromAtlas, Consumer<Path> newFolder, Consumer<Path> removeFolder,
            ImageDrop imageDrop, Consumer<Path> removeFile) {
        this(canvas, place, status, newAtlas, addToAtlas, removeFromAtlas, newFolder, removeFolder,
                imageDrop, removeFile, null, null);
    }

    public Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status,
            Consumer<Path> newAtlas, BiConsumer<Path, AssetIndex.Art> addToAtlas,
            BiConsumer<Path, String> removeFromAtlas, Consumer<Path> newFolder, Consumer<Path> removeFolder,
            ImageDrop imageDrop, Consumer<Path> removeFile, Consumer<Path> renameFolder) {
        this(canvas, place, status, newAtlas, addToAtlas, removeFromAtlas, newFolder, removeFolder,
                imageDrop, removeFile, renameFolder, null);
    }

    public Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status,
            Consumer<Path> newAtlas, BiConsumer<Path, AssetIndex.Art> addToAtlas,
            BiConsumer<Path, String> removeFromAtlas, Consumer<Path> newFolder, Consumer<Path> removeFolder,
            ImageDrop imageDrop, Consumer<Path> removeFile, Consumer<Path> renameFolder,
            Consumer<Path> ninePatchExport) {
        super(new BorderLayout(0, 8));
        this.place = place;
        this.status = status;
        this.newAtlas = newAtlas;
        this.addToAtlas = addToAtlas;
        this.removeFromAtlas = removeFromAtlas;
        this.newFolder = newFolder;
        this.removeFolder = removeFolder;
        this.removeFile = removeFile;
        this.renameFolder = renameFolder;
        this.ninePatchExport = ninePatchExport;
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
        smaller.setToolTipText("缩小缩略图");
        larger.setToolTipText("放大缩略图");
        favorites.setToolTipText("右键资源可加入收藏，点击查看项目内全部收藏");
        for (JButton b : new JButton[]{layoutMode, smaller, larger, favorites})
            b.setBorder(new EmptyBorder(4, 9, 4, 9));
        top.add(row(layoutMode, smaller, larger, favorites), BorderLayout.SOUTH);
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
        list.setToolTipText("单图可多选。拖到目录移动，拖到「全部资源」移回根目录，拖到合图打包，拖到画布放置");
        applyView();
        list.setSelectionBackground(PANEL);
        // 支持 Shift / Ctrl 多选单图后一起拖进合图（画布仍按单张处理）
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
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
            int size = LibraryView.SIZES[view.level];
            icon.setPreferredSize(new Dimension(size, size));
            if (view.stars.contains(LibraryView.key(index.root, value))) name = "★ " + name;
            JLabel title = label(name, view.grid ? SMALL : BODY.deriveFont(Font.BOLD), selected ? MINT : TEXT);
            if (view.grid) {
                item.add(icon);
                title.setHorizontalAlignment(SwingConstants.CENTER);
                item.add(title, BorderLayout.SOUTH);
            } else {
                item.add(icon, BorderLayout.WEST);
                JPanel labels = new JPanel(new GridLayout(2, 1, 0, 3));
                labels.setOpaque(false);
                labels.add(title);
                labels.add(label(path, SMALL, DIM));
                labels.setBorder(new EmptyBorder(2, 0, 2, 0));
                item.add(labels);
            }
            item.setToolTipText(" " + (value instanceof Path
                    ? value + (value instanceof Path && AtlasManifest.isManifest((Path) value)
                    ? "    ·    把「单图」或整个文件夹拖到这里合成合图，可 Shift 多选一起合入；右键可移除合图图片" : "")
                    : AssetIndex.textureTooltip((AssetIndex.Art)value, index.root)));
            return item;
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && rowAt(e.getPoint()) >= 0) activate();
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
                int row = rowAt(e.getPoint());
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
                Path atlas = list.getSelectedIndices().length == 1 ? atlasFile(list.getSelectedValue()) : null;
                if (atlas != null) return new AtlasTransfer(atlas);
                List<AssetIndex.Art> arts = selectedTransferArts();
                drag = arts.isEmpty() ? null : arts.get(0);
                return drag == null ? null : new ArtTransfer(arts);
            }

            @Override
            public int getSourceActions(JComponent c) {
                if (list.getSelectedIndices().length == 1 && atlasFile(list.getSelectedValue()) != null) return MOVE;
                return moveImages != null && !selectedImages().isEmpty() ? COPY_OR_MOVE : COPY;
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
                List<AssetIndex.Art> arts = droppedAtlassableArts(transfer);
                if (target == null || arts.isEmpty()) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                try {
                    dropOnAtlas(target, arts);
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
        navigation.tree.setDragEnabled(true);
        navigation.tree.setTransferHandler(new TransferHandler() {
            @Override protected Transferable createTransferable(JComponent c) {
                Path atlas = atlasFile(treeKey());
                return atlas == null ? null : new AtlasTransfer(atlas);
            }
            @Override public int getSourceActions(JComponent c) { return MOVE; }
        });
        new DropTarget(navigation.tree, DnDConstants.ACTION_COPY_OR_MOVE, new DropTargetAdapter() {
            @Override
            public void dragEnter(java.awt.dnd.DropTargetDragEvent e) {
                dragOver(e);
            }

            @Override
            public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
                if (e.isDataFlavorSupported(ATLAS_FILE)) {
                    Path dir = atlasFolderAt(e.getLocation());
                    navigation.hoverAtlas(dir == null ? null : dir.equals(index.root)
                            ? ResourceTree.Category.ALL : index.root.relativize(dir));
                    if (moveAtlas != null && dir != null) e.acceptDrag(DnDConstants.ACTION_MOVE);
                    else e.rejectDrag();
                    return;
                }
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
                Path dir = moveImages != null && (e.getSourceActions() & DnDConstants.ACTION_MOVE) != 0
                        && e.isDataFlavorSupported(ARTS_FLAVOR) ? atlasFolderAt(e.getLocation()) : null;
                if (dir != null) {
                    navigation.hoverAtlas(dir.equals(index.root) ? ResourceTree.Category.ALL : index.root.relativize(dir));
                    e.acceptDrag(DnDConstants.ACTION_MOVE);
                    return;
                }
                AssetIndex.Art art = singleArt(e.getTransferable());
                navigation.hoverAtlas(target != null && index != null ? index.root.relativize(target) : null);
                if (target != null && art != null) e.acceptDrag(DnDConstants.ACTION_COPY);
                else e.rejectDrag();
            }

            @Override
            public void drop(DropTargetDropEvent e) {
                if (e.isDataFlavorSupported(ATLAS_FILE)) {
                    navigation.hoverAtlas(null);
                    Path dir = atlasFolderAt(e.getLocation());
                    if (dir == null || moveAtlas == null) { e.rejectDrop(); return; }
                    e.acceptDrop(DnDConstants.ACTION_MOVE);
                    try {
                        Path from = (Path)e.getTransferable().getTransferData(ATLAS_FILE);
                        SwingUtilities.invokeLater(() -> moveAtlas.accept(from, dir));
                        e.dropComplete(true);
                    } catch (UnsupportedFlavorException | java.io.IOException ex) {
                        e.dropComplete(false);
                        status.accept("无法读取合图路径  " + ex.getMessage());
                    }
                    return;
                }
                Path target = treeAtlasAt(e.getLocation());
                Path folder = treeFolderAt(e.getLocation());
                Transferable transfer = e.getTransferable();
                boolean fileDrop = transfer != null && transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
                navigation.hoverAtlas(null);
                if (!fileDrop && moveImages != null && e.isDataFlavorSupported(ARTS_FLAVOR)
                        && (e.getSourceActions() & DnDConstants.ACTION_MOVE) != 0) {
                    Path dir = atlasFolderAt(e.getLocation());
                    if (dir != null) {
                        e.acceptDrop(DnDConstants.ACTION_MOVE);
                        List<Path> files = new ArrayList<>();
                        for (AssetIndex.Art art : droppedAtlassableArts(transfer)) files.add(art.file);
                        e.dropComplete(!files.isEmpty());
                        if (!files.isEmpty()) SwingUtilities.invokeLater(() -> moveImages.accept(files, dir));
                        return;
                    }
                }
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
                List<AssetIndex.Art> arts = droppedAtlassableArts(transfer);
                if (target == null || arts.isEmpty()) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                try {
                    dropOnAtlas(target, arts);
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
        JButton renameDir = button("重命名", () -> {
            if (index != null && renameFolder != null) {
                Path dir = treeDirectory(treeKey());
                if (dir != null && !dir.equals(index.root)) renameFolder.accept(dir);
            }
        });
        renameDir.setToolTipText("重命名左侧当前选中的目录，并同步更新布局 / 合图里的图片引用（目录树右键或 F2 也可以）");
        JPanel foot = new JPanel(new BorderLayout(6, 0));
        foot.setOpaque(false);
        foot.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
                new EmptyBorder(7, 6, 10, 0)));
        ToolRow actions = new ToolRow(createFolder, renameDir, createAtlas, button("打开 / 放入", this::activate));
        actions.setToolTipText("拖单图到合图进行打包。整张合图可拖到左侧文件夹，拖到「全部资源」移回根目录");
        foot.add(actions, BorderLayout.CENTER);
        add(foot, BorderLayout.SOUTH);
    }

    private void dropOnAtlas(Path target, List<AssetIndex.Art> arts) {
        if (addManyToAtlas != null && arts.size() > 1) addManyToAtlas.accept(target, arts);
        else for (AssetIndex.Art art : arts) addToAtlas.accept(target, art);
    }

    /** 列表 / 目录树中的可编辑合图文件（.atlas.json）绝对路径；其他条目返回 null。 */
    public static Path atlasTarget(AssetIndex index, Object value) {
        if (index == null || !(value instanceof Path) || !AtlasManifest.isManifest((Path) value)) return null;
        Path file = index.root.resolve((Path) value).toAbsolutePath().normalize();
        return file.startsWith(index.root) ? file : null;
    }

    /** 资源库当前浏览范围是可编辑合图文件时返回其绝对路径；普通合图 plist / atlas 与分类返回 null。 */
    public static Path editableAtlas(AssetIndex index, Object scope) {
        if (index == null || !(scope instanceof Path) || !AtlasManifest.isManifest((Path) scope)) return null;
        Path file = index.root.resolve((Path) scope).toAbsolutePath().normalize();
        return file.startsWith(index.root) && Files.isRegularFile(file) ? file : null;
    }

    /** 只接受「单图」拖放载荷：合图子图与字体不会被压进新合图。 */
    public static AssetIndex.Art singleArt(Transferable transfer) {
        List<AssetIndex.Art> arts = droppedAtlassableArts(transfer);
        return arts.isEmpty() ? null : arts.get(0);
    }

    /**
     * 从拖放载荷里取出所有可合入的单图（合图子图 / 字体忽略）。
     * 兼容单张 ART_FLAVOR 与多选 ARTS_FLAVOR 两种载荷。
     */
    public static List<AssetIndex.Art> droppedAtlassableArts(Transferable transfer) {
        List<AssetIndex.Art> result = new ArrayList<>();
        if (transfer == null) return result;
        try {
            List<AssetIndex.Art> candidates = new ArrayList<>();
            if (transfer.isDataFlavorSupported(ARTS_FLAVOR)) {
                Object value = transfer.getTransferData(ARTS_FLAVOR);
                if (value instanceof List) {
                    for (Object item : (List<?>) value)
                        if (item instanceof AssetIndex.Art) candidates.add((AssetIndex.Art) item);
                }
            } else if (transfer.isDataFlavorSupported(ART_FLAVOR)) {
                Object value = transfer.getTransferData(ART_FLAVOR);
                if (value instanceof AssetIndex.Art) candidates.add((AssetIndex.Art) value);
            }
            for (AssetIndex.Art art : candidates)
                if (art.region == null && art.texture()) result.add(art);
        } catch (RuntimeException | UnsupportedFlavorException | java.io.IOException ignored) {
            result.clear();
        }
        return result;
    }

    /**
     * 列表中所有选中项转换成可拖放的 Art。合图子图、字体、单图都保留，
     * 由 drop 目标自行过滤（画布接受纹理 / 字体，合图只接受单图）。
     */
    private List<AssetIndex.Art> selectedTransferArts() {
        List<AssetIndex.Art> result = new ArrayList<>();
        for (Object item : list.getSelectedValuesList()) {
            AssetIndex.Art art = null;
            if (item instanceof AssetIndex.Art) art = (AssetIndex.Art) item;
            else if (item instanceof Path && index != null && !pack((Path) item)
                    && !index.invalidFonts.containsKey(item)) {
                Path path = index.root.resolve((Path) item);
                art = new AssetIndex.Art(path, path, null, 0, 0, 0, 0, false);
            }
            if (art != null) result.add(art);
        }
        return result;
    }

    private List<Path> selectedImages() {
        List<AssetIndex.Art> arts = selectedTransferArts();
        if (arts.size() != list.getSelectedIndices().length) return Collections.emptyList();
        List<Path> result = new ArrayList<>();
        for (AssetIndex.Art art : arts) {
            if (art.region != null || !art.texture()) return Collections.emptyList();
            result.add(art.file);
        }
        return result;
    }

    /** 系统资源管理器拖入的文件列表；不是文件拖放载荷时返回 null。 */
    public static List<Path> droppedFiles(Transferable transfer) {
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
    public Path currentFolder() {
        if (index == null) return null;
        Path folder = folderOf(index, treeKey());
        if (folder == null) folder = folderOf(index, scope);
        return folder == null ? index.root : folder;
    }

    // 判断拖放目标属于哪个资源目录。
    public static Path folderOf(AssetIndex index, Object key) {
        if (index == null || !(key instanceof Path)) return null;
        Path abs = index.root.resolve((Path) key).toAbsolutePath().normalize();
        if (!abs.startsWith(index.root)) return null;
        if (Files.isDirectory(abs)) return abs;
        if (Files.isRegularFile(abs) && abs.getParent() != null && abs.getParent().startsWith(index.root))
            return abs.getParent();
        return null;
    }

    // 把鼠标位置映射到资源树中的目录节点。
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
    public void assetsChanged() {
        if (index == null) return;
        navigation.reload(index.files, index.folders);
        if (favoritesList != null) loadFavorites();
        else filter();
        list.repaint();
    }

    public void atlasDeleted(Path file) {
        Path rel = index.root.relativize(file);
        if (rel.equals(scope)) browse(ResourceTree.Category.PACKS);
        reloadPreviews();
        assetsChanged();
    }

    public void atlasMoved(Path target, Map<Path, Path> paths) {
        if (view.relocate(index.root, paths)) saveView();
        generation++;
        pending.clear();
        icons.clear();
        loader.submit(this::releasePage);
        navigation.reload(index.files, index.folders);
        navigation.reveal(index.root.relativize(target));
    }

    public void imagesMoved(Map<Path, Path> paths) {
        if (view.relocate(index.root, paths)) saveView();
        clearThumbnails();
        navigation.reload(index.files, index.folders);
        Path folder = paths.values().iterator().next().getParent();
        Object target = folder.equals(index.root) ? ResourceTree.Category.ALL : index.root.relativize(folder);
        if (target == ResourceTree.Category.ALL) navigation.tree.setSelectionRow(0);
        else navigation.reveal((Path)target);
        browse(target);
        java.util.Set<Path> moved = new HashSet<>();
        for (Path path : paths.values()) moved.add(index.root.relativize(path));
        for (int i = 0; i < list.getModel().getSize(); i++)
            if (moved.contains(list.getModel().getElementAt(i))) list.addSelectionInterval(i, i);
        if (list.getSelectedIndex() >= 0) list.ensureIndexIsVisible(list.getSelectedIndex());
    }

    private Path atlasFolderAt(Point point) {
        TreePath path = navigation.tree.getClosestPathForLocation(point.x, point.y);
        if (index == null || path == null) return null;
        java.awt.Rectangle row = navigation.tree.getPathBounds(path);
        if (row == null || point.y < row.y || point.y >= row.y + row.height) return null;
        Object key = ((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject();
        return key == ResourceTree.Category.ALL ? index.root : treeDirectory(key);
    }

    /** 重命名目录后刷新资源树与列表；若正在浏览被改目录则切换到新目录。 */
    public void folderRenamed(Path oldRelative, Path newRelative) {
        if (index == null) return;
        if (view.renameFolder(oldRelative, newRelative)) saveView();
        if (scope instanceof Path && ((Path) scope).startsWith(oldRelative)) {
            Path suffix = oldRelative.relativize((Path) scope);
            Object next = suffix.getNameCount() == 0 ? newRelative : newRelative.resolve(suffix);
            browse(next);
        }
        navigation.reload(index.files, index.folders);
        navigation.reveal(newRelative);
        filter();
        list.repaint();
    }

    /** 删除空文件夹后刷新资源树与列表；若正在浏览被删目录则回到上级目录。 */
    public void folderRemoved(Path relativeFolder) {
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

    // 把鼠标位置映射到合图列表中的行。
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

    // 把鼠标位置映射到资源树中的合图文件节点。
    private Path treeAtlasAt(Point point) {
        if (index == null) return null;
        TreePath path = navigation.tree.getPathForLocation(point.x, point.y);
        if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode)) return null;
        return atlasTarget(index, ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject());
    }

    // 清除拖放时高亮的目标行。
    private void clearDropRow() {
        if (dropRow != -1) {
            dropRow = -1;
            list.repaint();
        }
    }

    /** 合图重新打包后刷新：若正在浏览该合图则重新读子图列表，否则只刷新当前列表。 */
    public void atlasUpdated(Path relativeManifest) {
        if (index == null) return;
        clearThumbnails();
        if (favoritesList != null) loadFavorites();
        else if (relativeManifest != null && relativeManifest.equals(scope)) browse(scope);
        else filter();
        list.repaint();
    }

    // 在资源树中展开并定位到给定的项目相对路径。
    public void reveal(Path relative) {
        navigation.reveal(relative);
    }

    /**
     * 定位到布局引用的纹理：在资源树展开所在目录 / 合图，并在列表里选中高亮。
     * 单图按相对路径匹配，合图子图按子图名匹配；生成的 plist / png 会回退到其 manifest。
     */
    public void locate(AssetIndex.Art art) {
        if (index == null || art == null || art.file == null) return;
        Path rel = index.root.relativize(art.file.toAbsolutePath().normalize());
        if (rel.startsWith("..")) {
            status.accept("纹理不在当前项目内，无法定位");
            return;
        }
        query.setText("");
        if (art.region == null) {
            Path folder = rel.getParent();
            if (folder != null) navigation.reveal(folder);
            browse(folder == null ? ResourceTree.Category.ALL : folder);
            pendingSelection = rel;
            filter();
            status.accept("已定位纹理    " + rel);
        } else {
            Path pack = packManifest(rel);
            navigation.reveal(pack);
            browse(pack);
            pendingSelection = art.region;
            filter();
            status.accept("已定位合图子图    " + pack + "  /  " + art.region);
        }
        list.repaint();
    }

    /** 可编辑合图生成的 plist 不在树里，回退到它对应的 .atlas.json manifest。 */
    private Path packManifest(Path relative) {
        if (index == null || !index.generated.contains(relative)) return relative;
        for (Path candidate : index.files) {
            if (!AtlasManifest.isManifest(candidate)) continue;
            for (Path out : AtlasManifest.outputs(index.root.resolve(candidate))) {
                Path outRel = index.root.relativize(out.toAbsolutePath().normalize());
                if (outRel.equals(relative)) return candidate;
            }
        }
        return relative;
    }

    /**
     * 资源条目对应的本地文件：相对 Path 按项目根解析，合图子图定位到所在页面贴图，
     * 导航树的「全部资源」对应资源根目录。
     */
    public static Path resourceFile(AssetIndex index, Object value) {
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

    /** 是否为可做九宫格压缩的位图文件（合图 atlas 页也算，字体 / JSON 不算）。 */
    private static boolean isImageFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) return false;
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    /** 资源列表右键：新建文件夹、在系统文件管理器中定位、复制完整路径；可编辑合图可移除子图。 */
    public BiConsumer<Path, String> findReferences;
    public Consumer<AssetIndex.Art> batchReplace;
    public Consumer<Path> syncAtlas;

    private JMenuItem syncAtlasItem(java.util.function.Supplier<Object> selection) {
        JMenuItem item = new JMenuItem("将布局单图切换到此合图…");
        item.setToolTipText("按合图清单匹配整个项目中的单图，预览后选择要修改的布局");
        item.addActionListener(e -> {
            Path manifest = editableAtlas(index, selection.get());
            if (manifest != null && syncAtlas != null) syncAtlas.accept(manifest);
        });
        return item;
    }

    private void references(Object value) {
        if (findReferences == null) return;
        if (value instanceof AssetIndex.Art) {
            AssetIndex.Art art = (AssetIndex.Art) value;
            findReferences.accept(art.file, art.region);
        } else {
            Path file = resourceFile(index, value);
            if (file != null) findReferences.accept(file, null);
        }
    }

    private void bindListPopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        JMenuItem copy = new JMenuItem("复制路径");
        JMenuItem references = new JMenuItem("查找资源引用…");
        references.addActionListener(e -> references(list.getSelectedValue()));
        JMenuItem replace = new JMenuItem("批量替换图片…");
        replace.addActionListener(e -> {
            AssetIndex.Art art = selectedArt();
            if (batchReplace != null && art != null && art.texture()) batchReplace.accept(art);
        });
        JMenuItem star = new JMenuItem("加入收藏");
        star.addActionListener(e -> starSelection());
        JMenuItem newFolderItem = new JMenuItem("新建文件夹");
        newFolderItem.setToolTipText("在当前目录新建文件夹，可把图片拖入其中按页面分类管理");
        JMenuItem moveItem = new JMenuItem("移动到目录…");
        moveItem.addActionListener(e -> {
            List<Path> images = selectedImages();
            if (moveImages == null || images.isEmpty()) return;
            java.io.File dir = Dialogs.chooseDirectory(this, "移动 " + images.size() + " 张单图到项目内目录", index.root.toFile());
            if (dir != null) moveImages.accept(images, dir.toPath());
        });
        JMenuItem removeRegion = new JMenuItem("从合图移除");
        removeRegion.setToolTipText("从当前浏览的可编辑合图中移除所选子图，并重新打包其余子图");
        JMenuItem deleteFileItem = new JMenuItem("删除文件");
        JMenuItem ninePatchItem = new JMenuItem("九宫格压缩导出");
        ninePatchItem.setToolTipText("把大图四个角拼成小 PNG，导出九宫格参数；运行时拉伸小图即可还原大图效果");
        JMenu removeItems = new JMenu("移除合图图片");
        menu.add(reveal);
        menu.add(copy);
        menu.add(references);
        menu.add(replace);
        JMenuItem sync = syncAtlasItem(list::getSelectedValue);
        menu.add(sync);
        menu.add(star);
        menu.add(newFolderItem);
        menu.add(moveItem);
        menu.add(deleteFileItem);
        menu.add(ninePatchItem);
        menu.addSeparator();
        menu.add(removeRegion);
        menu.add(removeItems);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object value = list.getSelectedValue();
                boolean many = list.getSelectedIndices().length > 1;
                Path file = many ? null : resourceFile(index, value);
                reveal.setEnabled(file != null);
                copy.setEnabled(file != null);
                references.setVisible(findReferences != null && file != null && !Files.isDirectory(file));
                replace.setVisible(batchReplace != null && list.getSelectedIndices().length == 1 &&
                        (isImageFile(file) || value instanceof AssetIndex.Art && ((AssetIndex.Art)value).texture()));
                star.setEnabled(value != null);
                star.setText(value != null && allStarred() ? "取消收藏" : "加入收藏");
                reveal.setText(file == null || !Files.isDirectory(file) ? "在资源管理器中显示" : "在资源管理器中打开");
                newFolderItem.setEnabled(index != null);
                moveItem.setVisible(moveImages != null && !selectedImages().isEmpty());
                boolean atlas = !many && atlasFile(value) != null;
                boolean regionSelected = value instanceof AssetIndex.Art && ((AssetIndex.Art) value).region != null;
                String why = atlas ? null : AssetFiles.reject(index, file);
                deleteFileItem.setVisible(!regionSelected);
                deleteFileItem.setEnabled(why == null && removeFile != null);
                deleteFileItem.setText(atlas ? "删除合图…    Delete" : why == null && file != null
                        ? "删除文件  " + file.getFileName() : "删除文件");
                deleteFileItem.setToolTipText(atlas ? "检查布局引用并备份合图，保留源图" : why == null
                        ? "从磁盘删除所选图片 / 字体（需确认）"
                        : why);
                ninePatchItem.setVisible(isImageFile(file));
                ninePatchItem.setEnabled(why == null && ninePatchExport != null);
                ninePatchItem.setText(file == null ? "九宫格压缩导出"
                        : "九宫格压缩导出  " + file.getFileName());

                Path browsed = !many && favoritesList == null ? editableAtlas(index, scope) : null;
                AssetIndex.Art art = value instanceof AssetIndex.Art ? (AssetIndex.Art) value : null;
                boolean region = browsed != null && art != null && art.region != null;
                removeRegion.setVisible(region);
                removeRegion.setEnabled(region);
                removeRegion.setText(region ? "从合图移除  " + art.region : "从合图移除");

                Path card = !many && value instanceof Path ? atlasTarget(index, value) : null;
                sync.setVisible(card != null && syncAtlas != null);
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
        deleteFileItem.addActionListener(e -> {
            if (list.getSelectedIndices().length != 1 || list.getSelectedValue() instanceof AssetIndex.Art
                    && ((AssetIndex.Art) list.getSelectedValue()).region != null) return;
            Path file = resourceFile(index, list.getSelectedValue());
            if (file != null && removeFile != null) removeFile.accept(file);
        });
        ninePatchItem.addActionListener(e -> {
            Path file = resourceFile(index, list.getSelectedValue());
            if (file != null && ninePatchExport != null) ninePatchExport.accept(file);
        });
        removeRegion.addActionListener(e -> {
            Path browsed = editableAtlas(index, scope);
            Object value = list.getSelectedValue();
            if (browsed == null || !(value instanceof AssetIndex.Art)) return;
            String region = ((AssetIndex.Art) value).region;
            if (region != null) removeAtlasRegion(browsed, region);
        });
        list.setComponentPopupMenu(menu);
        list.registerKeyboardAction(e -> {
            if (list.getSelectedIndices().length == 1) deleteAtlas(list.getSelectedValue());
        }, KeyStroke.getKeyStroke("DELETE"), JComponent.WHEN_FOCUSED);
    }

    private Path atlasFile(Object key) {
        if (index == null || !(key instanceof Path) || !pack((Path) key)) return null;
        Path path = index.root.resolve((Path) key).normalize();
        return Files.isRegularFile(path) ? path : null;
    }

    private void deleteAtlas(Object key) {
        Path path = atlasFile(key);
        if (path != null && removeFile != null) removeFile.accept(path);
    }

    /** 资源目录树右键：目录直接打开，合图或字体文件定位并选中；可编辑合图可移除指定子图。 */
    private void bindTreePopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        JMenuItem newFolderItem = new JMenuItem("新建文件夹");
        JMenuItem renameFolderItem = new JMenuItem("重命名目录  F2");
        JMenuItem references = new JMenuItem("查找资源引用…");
        references.addActionListener(e -> references(treeKey()));
        menu.add(references);
        JMenuItem sync = syncAtlasItem(this::treeKey);
        menu.add(sync);
        JMenuItem removeFolderItem = new JMenuItem("删除空文件夹");
        JMenu removeItems = new JMenu("移除合图图片");
        menu.add(reveal);
        menu.add(newFolderItem);
        menu.add(renameFolderItem);
        menu.add(removeFolderItem);
        JMenuItem deleteAtlas = menu.add("删除合图…    Delete");
        deleteAtlas.addActionListener(e -> deleteAtlas(treeKey()));
        menu.addSeparator();
        menu.add(removeItems);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object key = treeKey();
                Path file = resourceFile(index, key);
                deleteAtlas.setVisible(removeFile != null && atlasFile(key) != null);
                sync.setVisible(syncAtlas != null && editableAtlas(index, key) != null);
                references.setVisible(findReferences != null && file != null && !Files.isDirectory(file));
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
                renameFolderItem.setVisible(dirNode);
                renameFolderItem.setEnabled(dirNode && !realDir.equals(index.root) && renameFolder != null);
                renameFolderItem.setToolTipText(!dirNode ? null
                        : realDir.equals(index.root) ? "不能重命名项目资源根目录"
                        : "重命名目录，并同步更新布局 / 合图里指向该目录的图片引用");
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
        renameFolderItem.addActionListener(e -> {
            Path dir = treeDirectory(treeKey());
            if (dir != null && renameFolder != null) renameFolder.accept(dir);
        });
        removeFolderItem.addActionListener(e -> {
            Path dir = treeDirectory(treeKey());
            if (dir != null && removeFolder != null) removeFolder.accept(dir);
        });
        navigation.tree.setComponentPopupMenu(menu);
        navigation.tree.registerKeyboardAction(e -> deleteAtlas(treeKey()),
                KeyStroke.getKeyStroke("DELETE"), JComponent.WHEN_FOCUSED);
        navigation.tree.registerKeyboardAction(e -> {
            Path dir = treeDirectory(treeKey());
            if (dir != null && !dir.equals(index.root) && renameFolder != null) renameFolder.accept(dir);
        }, KeyStroke.getKeyStroke("F2"), JComponent.WHEN_FOCUSED);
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

    private int rowAt(Point point) {
        int row = list.locationToIndex(point);
        Rectangle bounds = row < 0 ? null : list.getCellBounds(row, row);
        return bounds != null && bounds.contains(point) ? row : -1;
    }

    /** 右键保留多选，点击空白处清空，避免误操作上一次选中的资源。 */
    private void selectUnder(Point point) {
        int row = rowAt(point);
        if (row < 0) list.clearSelection();
        else if (!list.isSelectedIndex(row)) list.setSelectedIndex(row);
    }

    private void selectTreeUnder(Point point) {
        TreePath path = navigation.tree.getPathForLocation(point.x, point.y);
        if (path != null) navigation.tree.setSelectionPath(path);
        else navigation.tree.clearSelection();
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
        icon.setFont(SMALL.deriveFont(Font.BOLD));
        icon.setForeground(BLUE);
        return icon;
    }

    private static ImageIcon icon(Pixmap image, AssetIndex.Art a, int size) {
        boolean rotated = a != null && a.rotate;
        int w = a == null ? image.getWidth() : rotated ? a.h : a.w;
        int h = a == null ? image.getHeight() : rotated ? a.w : a.h;
        float k = (float)size / Math.max(w, h);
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

    public void dispose() {
        request++;
        generation++;
        loader.submit(this::releasePage);
        loader.shutdown();
    }

    private void changeView(boolean switchMode, int delta) {
        if (index == null) return;
        if (switchMode) view.grid = !view.grid;
        int first = list.getSelectedIndex();
        if (first < 0) first = list.getFirstVisibleIndex();
        view.level = Math.max(0, Math.min(LibraryView.SIZES.length - 1, view.level + delta));
        applyView();
        if (first >= 0) list.ensureIndexIsVisible(first);
        saveView();
    }

    private void applyView() {
        generation++;
        icons.clear();
        pending.clear();
        int size = LibraryView.SIZES[view.level];
        list.setLayoutOrientation(view.grid ? JList.HORIZONTAL_WRAP : JList.VERTICAL);
        list.setVisibleRowCount(-1);
        list.setFixedCellHeight(size + (view.grid ? 30 : 14));
        list.setFixedCellWidth(view.grid ? size + 26 : 142);
        layoutMode.setText(view.grid ? "列表" : "网格");
        smaller.setEnabled(view.level > 0);
        larger.setEnabled(view.level < LibraryView.SIZES.length - 1);
        list.revalidate();
        list.repaint();
    }

    private void saveView() {
        try { view.save(index.root); }
        catch (java.io.IOException e) { status.accept("资源栏设置保存失败    " + e.getMessage()); }
    }

    private boolean allStarred() {
        for (Object value : list.getSelectedValuesList())
            if (!view.stars.contains(LibraryView.key(index.root, value))) return false;
        return true;
    }

    private void starSelection() {
        if (index == null || list.isSelectionEmpty()) return;
        boolean remove = allStarred();
        for (Object value : list.getSelectedValuesList()) {
            String key = LibraryView.key(index.root, value);
            if (remove) view.stars.remove(key);
            else view.stars.add(key);
        }
        if (favoritesList != null) loadFavorites();
        else list.repaint();
        status.accept(remove ? "已取消收藏" : "已加入当前项目的收藏夹");
        saveView();
    }

    private void toggleFavorites() {
        if (index == null) return;
        if (favoritesList != null) browse(scope);
        else {
            query.setText("");
            loadFavorites();
        }
    }

    private void loadFavorites() {
        int ticket = ++request;
        favorites.setText("返回目录");
        favoritesList = new ArrayList<>();
        Set<String> stars = new HashSet<>(view.stars);
        Path root = index.root;
        List<Path> atlases = new ArrayList<>();
        Set<String> packs = new HashSet<>();
        for (String key : stars) {
            int split = key.indexOf('\n');
            if (split >= 0) packs.add(key.substring(0, split));
        }
        for (Path rel : index.files) {
            if (stars.contains(LibraryView.key(root, rel))) favoritesList.add(rel);
            if (!pack(rel)) continue;
            Path file = root.resolve(rel);
            if (AtlasManifest.isManifest(file)) file = AtlasManifest.atlasPath(file);
            if (packs.contains(AssetIndex.relative(root, file))) atlases.add(file);
        }
        filter();
        if (atlases.isEmpty()) return;
        loader.submit(() -> {
            List<Object> regions = new ArrayList<>();
            for (Path file : atlases) {
                if (ticket != request) return;
                try {
                    for (AssetIndex.Art art : AssetIndex.regions(file))
                        if (stars.contains(LibraryView.key(root, art))) regions.add(art);
                } catch (RuntimeException ignored) { /* 缺失的合图恢复后可再次显示 */ }
            }
            SwingUtilities.invokeLater(() -> {
                if (ticket != request) return;
                favoritesList.addAll(regions);
                filter();
            });
        });
    }

    public void open(AssetIndex index) {
        request++;
        loader.submit(this::releasePage);
        this.index = index;
        view = LibraryView.read(EditorSettings.read(EditorSettings.file(index.root, "library")));
        favoritesList = null;
        applyView();
        icons.clear();
        navigation.open(index.files, index.folders);
    }

    /** 文件在外部替换后，让资源栏和画布使用同一版贴图，同时保留浏览目录。 */
    private void clearThumbnails() {
        generation++;
        pending.clear();
        icons.clear();
        loader.submit(this::releasePage);
    }

    public void reloadPreviews() {
        if (index == null || loader.isShutdown()) return;
        clearThumbnails();
        index.invalidateTextures();
        if (favoritesList != null) loadFavorites();
        else if (scope instanceof Path && pack((Path)scope)) {
            String search = query.getText();
            browse(scope);
            if (!search.isEmpty()) query.setText(search);
        } else list.repaint();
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

    // 双击资源：图片放进画布，合图 / 目录则展开或打开。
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
        favoritesList = null;
        favorites.setText("收藏");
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
        for (Object o : favoritesList != null ? favoritesList : parts == null ? index.files : parts) {
            if (favoritesList == null && o instanceof Path && !ResourceTree.includes(scope, (Path) o)) continue;
            String text = o instanceof Path ? o.toString() : ((AssetIndex.Art) o).title();
            if (text.toLowerCase(Locale.ROOT).replace('\\', '/').contains(key)) matches.add(o);
        }
        count.setText(matches.size() + " 项");
        list.setListData(matches.toArray());
        applyPendingSelection();
        if (pendingSelection == null && !matches.isEmpty()) list.ensureIndexIsVisible(0);
    }

    /** 「定位资源」：列表填好后选中目标项并滚动到可见；单图按相对路径匹配，合图子图按子图名匹配。 */
    private void applyPendingSelection() {
        if (pendingSelection == null) return;
        Object target = pendingSelection;
        ListModel<Object> model = list.getModel();
        for (int i = 0; i < model.getSize(); i++) {
            Object value = model.getElementAt(i);
            boolean hit = target instanceof Path && value.equals(target)
                    || target instanceof String && value instanceof AssetIndex.Art
                    && target.equals(((AssetIndex.Art) value).region);
            if (hit) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
                pendingSelection = null;
                return;
            }
        }
        // 合图子图是异步载入的，列表尚未含目标时保留待选项，等 regions 载入后再次 filter() 命中。
        if (!(scope instanceof Path) || !ResourceTree.pack((Path) scope)) pendingSelection = null;
    }

    private Icon thumbnail(Object value) {
        if (icons.containsKey(value)) return icons.get(value);
        if (loader.isShutdown() || !pending.add(value)) return null;
        int current = generation;
        int size = LibraryView.SIZES[view.level];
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
                    thumb = icon(page, value instanceof Path ? null : (AssetIndex.Art) value, size);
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
    private static final class AtlasTransfer implements Transferable {
        final Path path;
        AtlasTransfer(Path path) { this.path = path; }
        public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{ATLAS_FILE}; }
        public boolean isDataFlavorSupported(DataFlavor f) { return ATLAS_FILE.equals(f); }
        public Object getTransferData(DataFlavor f) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(f)) throw new UnsupportedFlavorException(f);
            return path;
        }
    }

    public static final class ArtTransfer implements Transferable {
        private final List<AssetIndex.Art> arts;

        public ArtTransfer(AssetIndex.Art art) {
            this(art == null ? Collections.emptyList() : Collections.singletonList(art));
        }

        public ArtTransfer(List<AssetIndex.Art> arts) {
            this.arts = arts == null ? Collections.emptyList() : new ArrayList<>(arts);
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{ARTS_FLAVOR, ART_FLAVOR, DataFlavor.stringFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return ARTS_FLAVOR.equals(flavor) || ART_FLAVOR.equals(flavor) || DataFlavor.stringFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (ARTS_FLAVOR.equals(flavor)) return arts;
            if (ART_FLAVOR.equals(flavor)) return arts.isEmpty() ? null : arts.get(0);
            if (DataFlavor.stringFlavor.equals(flavor)) {
                StringBuilder text = new StringBuilder();
                for (AssetIndex.Art art : arts) {
                    if (text.length() > 0) text.append('\n');
                    text.append(art.title());
                }
                return text.toString();
            }
            throw new UnsupportedFlavorException(flavor);
        }
    }
}

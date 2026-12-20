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
    private final ResourceTree navigation = new ResourceTree(this::browse);

    Library(Canvas canvas, BiConsumer<AssetIndex.Art, Point> place, Consumer<String> status) {
        super(new BorderLayout(0, 8));
        this.place = place;
        this.status = status;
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
        list.setFixedCellHeight(58);
        list.setFixedCellWidth(142);
        list.setSelectionBackground(PANEL);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, value, i, selected, focus) -> {
            JPanel item = card(selected, i == hoverRow);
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
                    icon.setText(name.toLowerCase(Locale.ROOT).endsWith(".plist") ? "PLIST" : "ATLAS");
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
            item.setToolTipText(" " + (value instanceof Path ? value : ((AssetIndex.Art) value).title()));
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
        new DropTarget(canvas, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void drop(DropTargetDropEvent e) {
                AssetIndex.Art art = null;
                if (e.isDataFlavorSupported(ART_FLAVOR)) {
                    try {
                        art = (AssetIndex.Art) e.getTransferable().getTransferData(ART_FLAVOR);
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
        JScrollPane dirs = scroll(navigation.tree);
        dirs.getViewport().setBackground(PANEL);
        dirs.setMinimumSize(new Dimension(78, 60));
        JScrollPane results = scroll(list);
        results.setMinimumSize(new Dimension(126, 60));
        JSplitPane split = LayoutStudio.split(true, dirs, results, .35);
        split.setDividerLocation(122);
        add(split);
        JPanel foot = row(button("打开 / 放入", this::activate), label("双击 / 拖到画布或属性栏", SMALL, DIM));
        foot.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
                new EmptyBorder(7, 6, 10, 0)));
        add(foot, BorderLayout.SOUTH);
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

    /** 资源列表右键：在系统文件管理器中定位、复制完整路径。 */
    private void bindListPopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        JMenuItem copy = new JMenuItem("复制路径");
        menu.add(reveal);
        menu.add(copy);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Path file = resourceFile(index, list.getSelectedValue());
                reveal.setEnabled(file != null);
                copy.setEnabled(file != null);
                reveal.setText(file == null || !Files.isDirectory(file) ? "在资源管理器中显示" : "在资源管理器中打开");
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
        list.setComponentPopupMenu(menu);
    }

    /** 资源目录树右键：目录直接打开，合图或字体文件定位并选中，分类「全部资源」打开资源根目录。 */
    private void bindTreePopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem reveal = new JMenuItem("在资源管理器中显示");
        menu.add(reveal);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Object key = treeKey();
                Path file = resourceFile(index, key);
                reveal.setEnabled(file != null);
                if (file == null) reveal.setText("在资源管理器中显示");
                else if (key == ResourceTree.Category.ALL) reveal.setText("在资源管理器中打开资源目录");
                else reveal.setText(Files.isDirectory(file) ? "在资源管理器中打开" : "在资源管理器中显示");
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
        navigation.open(index.files);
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

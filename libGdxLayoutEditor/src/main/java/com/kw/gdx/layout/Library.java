package com.kw.gdx.layout;

import static com.kw.gdx.layout.ResourceTree.pack;
import static com.kw.gdx.layout.Style.ACTIVE;
import static com.kw.gdx.layout.Style.BLUE;
import static com.kw.gdx.layout.Style.BODY;
import static com.kw.gdx.layout.Style.BOLD;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.GOLD;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.PANEL;
import static com.kw.gdx.layout.Style.SMALL;
import static com.kw.gdx.layout.Style.TEXT;
import static com.kw.gdx.layout.Style.button;
import static com.kw.gdx.layout.Style.field;
import static com.kw.gdx.layout.Style.label;
import static com.kw.gdx.layout.Style.panel;
import static com.kw.gdx.layout.Style.row;
import static com.kw.gdx.layout.Style.scroll;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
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

import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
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

final class Library extends JPanel {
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
        list.setFixedCellHeight(54);
        list.setFixedCellWidth(142);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, value, i, selected, focus) -> {
            JPanel item = panel(selected ? ACTIVE : PANEL, 10);
            item.setBorder(new EmptyBorder(3, 5, 3, 5));
            JLabel icon = label("", SMALL, BLUE);
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            icon.setPreferredSize(new Dimension(46, 46));
            String name, path;
            if (value instanceof Path) {
                Path p = (Path) value;
                name = p.getFileName().toString();
                path = p.getParent() == null ? "." : p.getParent().toString();
                if (index.invalidFonts.containsKey(p)) {
                    icon.setText("缺失");
                    icon.setForeground(GOLD);
                    path = index.invalidFonts.get(p);
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".fnt")) icon.setText("FNT");
                else if (pack(p))
                    icon.setText(name.toLowerCase(Locale.ROOT).endsWith(".plist") ? "PLIST" : "ATLAS");
            } else {
                AssetIndex.Art a = (AssetIndex.Art) value;
                String title = a.title();
                name = title.substring(Math.max(title.lastIndexOf('/'), title.lastIndexOf('\\')) + 1);
                path = a.w + " × " + a.h;
            }
            if (icon.getText().isEmpty()) icon.setIcon(thumbnail(value));
            item.add(icon, BorderLayout.WEST);
            JPanel labels = new JPanel(new GridLayout(2, 1));
            labels.setOpaque(false);
            labels.add(label(name, BODY, selected ? MINT : TEXT));
            labels.add(label(path, SMALL, DIM));
            item.add(labels);
            item.setToolTipText(" " + (value instanceof Path ? value : ((AssetIndex.Art) value).title()));
            return item;
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) activate();
            }
        });
        list.setDragEnabled(true);
        list.setTransferHandler(new TransferHandler() {
            @Override
            protected Transferable createTransferable(JComponent c) {
                drag = selectedArt();
                return drag == null ? null : new StringSelection(drag.title());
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
                if (drag == null) {
                    e.rejectDrop();
                    return;
                }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                place.accept(drag, e.getLocation());
                e.dropComplete(true);
            }
        });
        ToolTipManager.sharedInstance().registerComponent(list);
        JScrollPane dirs = scroll(navigation.tree);
        dirs.getViewport().setBackground(PANEL);
        dirs.setMinimumSize(new Dimension(78, 60));
        JScrollPane results = scroll(list);
        results.setMinimumSize(new Dimension(126, 60));
        JSplitPane split = LayoutStudio.split(true, dirs, results, .35);
        split.setDividerLocation(122);
        add(split);
        JPanel foot = row(button("打开 / 放入", this::activate), label("双击或拖入画布", SMALL, DIM));
        foot.setBorder(new EmptyBorder(0, 6, 10, 0));
        add(foot, BorderLayout.SOUTH);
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
}

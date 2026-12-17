package com.kw.gdx.layout;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.files.FileHandle;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.dnd.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;

import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.kw.gdx.layout.Style.*;

final class Library extends JPanel {
    private final JTextField query = field();
    private final JButton back = button("返回", this::back);
    private final JLabel caption = label("图片、合图与字体", BOLD, TEXT);
    private final JList<Object> list = new JList<>();
    private final Consumer<String> status;
    private final BiConsumer<AssetIndex.Art,Point> place;
    private AssetIndex index;
    private List<AssetIndex.Art> parts;
    private String previous = "";
    private final Map<Object,Icon> icons = new LinkedHashMap<Object,Icon>(256,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Object,Icon> entry) { return size() > 256; }
    };
    private final Set<Object> pending = new HashSet<>();
    private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Layout thumbnails");
        t.setDaemon(true);
        return t;
    });
    private Pixmap page;
    private Path pagePath;
    private AssetIndex.Art drag;
    private volatile int generation;

    Library(Canvas canvas, BiConsumer<AssetIndex.Art,Point> place, Consumer<String> status) {
        super(new BorderLayout(0,8));
        this.place = place;
        this.status = status;
        setBackground(PANEL);
        JPanel top = panel(PANEL,8);
        top.setBorder(new EmptyBorder(8,12,0,12));
        JPanel heading = panel(PANEL,4);
        heading.add(caption);
        heading.add(back, BorderLayout.EAST);
        back.setVisible(false);
        top.add(heading, BorderLayout.NORTH);
        JPanel filter = panel(PANEL,8);
        filter.add(label("筛选", SMALL, DIM), BorderLayout.WEST);
        filter.add(query);
        top.add(filter);
        add(top, BorderLayout.NORTH);
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void changedUpdate(DocumentEvent e) { filter(); }
            public void insertUpdate(DocumentEvent e) { filter(); }
            public void removeUpdate(DocumentEvent e) { filter(); }
        });
        Style.list(list);
        list.setFixedCellHeight(54);
        list.setFixedCellWidth(245);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, value, i, selected, focus) -> {
            JPanel item = panel(selected ? ACTIVE : PANEL,10);
            item.setBorder(new EmptyBorder(3,10,3,10));
            JLabel icon = label("",SMALL,BLUE);
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            icon.setPreferredSize(new Dimension(46,46));
            String name, path;
            if (value instanceof Path) {
                Path p = (Path)value;
                name = p.getFileName().toString();
                path = p.getParent() == null ? "." : p.getParent().toString();
                if (index.invalidFonts.containsKey(p)) {
                    icon.setText("缺失");
                    icon.setForeground(GOLD);
                    path=index.invalidFonts.get(p);
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".fnt")) icon.setText("FNT");
                else if (pack(p)) icon.setText(name.toLowerCase(Locale.ROOT).endsWith(".plist") ? "PLIST" : "ATLAS");
            } else {
                AssetIndex.Art a = (AssetIndex.Art)value;
                name = a.title();
                path = a.w + " × " + a.h;
            }
            if (icon.getText().isEmpty()) icon.setIcon(thumbnail(value));
            item.add(icon,BorderLayout.WEST);
            JPanel labels = new JPanel(new GridLayout(2,1));
            labels.setOpaque(false);
            labels.add(label(name,BODY,selected ? MINT : TEXT));
            labels.add(label(path,SMALL,DIM));
            item.add(labels);
            item.setToolTipText(" " + (value instanceof Path ? value : name));
            return item;
        });
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) activate();
            }
        });
        list.setDragEnabled(true);
        list.setTransferHandler(new TransferHandler() {
            @Override protected Transferable createTransferable(JComponent c) {
                drag = selectedArt();
                return drag == null ? null : new StringSelection(drag.title());
            }
            @Override public int getSourceActions(JComponent c) { return COPY; }
            @Override protected void exportDone(JComponent c, Transferable t, int action) { drag = null; }
        });
        new DropTarget(canvas, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override public void drop(DropTargetDropEvent e) {
                if (drag == null) { e.rejectDrop(); return; }
                e.acceptDrop(DnDConstants.ACTION_COPY);
                place.accept(drag,e.getLocation());
                e.dropComplete(true);
            }
        });
        ToolTipManager.sharedInstance().registerComponent(list);
        add(scroll(list));
        JPanel foot = row(button("打开 / 放入", this::activate),label("双击或拖入画布",SMALL,DIM));
        foot.setBorder(new EmptyBorder(0,6,10,0));
        add(foot, BorderLayout.SOUTH);
    }

    private void releasePage() {
        if (page != null) page.dispose();
        page = null;
        pagePath = null;
    }

    void dispose() {
        generation++;
        loader.submit(this::releasePage);
        loader.shutdown();
    }

    void open(AssetIndex index) {
        loader.submit(this::releasePage);
        this.index = index;
        icons.clear();
        previous = "";
        back();
    }

    private static boolean pack(Path p) {
        String s = p.toString().toLowerCase(Locale.ROOT);
        return s.endsWith(".atlas") || s.endsWith(".plist");
    }

    private AssetIndex.Art selectedArt() {
        Object item = list.getSelectedValue();
        if (item instanceof AssetIndex.Art) return (AssetIndex.Art)item;
        if (!(item instanceof Path) || pack((Path)item)) return null;
        if(index.invalidFonts.containsKey(item)) { status.accept(index.invalidFonts.get(item)); return null; }
        Path path = index.root.resolve((Path)item);
        return new AssetIndex.Art(path,path,null,0,0,0,0,false);
    }

    private void activate() {
        Object value = list.getSelectedValue();
        if (value == null) return;
        if (value instanceof Path && pack((Path)value)) {
            Path file = index.root.resolve((Path)value);
            try {
                parts = AssetIndex.regions(file);
                previous = query.getText();
                caption.setText(file.getFileName().toString());
                back.setVisible(true);
                query.setText("");
                filter();
                status.accept("合图包含 " + parts.size() + " 张图片");
            } catch (RuntimeException e) { status.accept("合图读取失败  " + e.getMessage()); }
        } else {
            AssetIndex.Art art=selectedArt();
            if(art!=null) place.accept(art,null);
        }
    }

    private void back() {
        parts = null;
        caption.setText("图片、合图与字体");
        back.setVisible(false);
        query.setText(previous);
        filter();
    }

    private void filter() {
        if (index == null) return;
        generation++;
        pending.clear();
        String key = query.getText().trim().toLowerCase(Locale.ROOT).replace('\\','/');
        List<Object> matches = new ArrayList<>();
        for (Object o : parts == null ? index.files : parts) {
            String text = o instanceof Path ? o.toString() : ((AssetIndex.Art)o).title();
            if (text.toLowerCase(Locale.ROOT).replace('\\','/').contains(key)) matches.add(o);
        }
        list.setListData(matches.toArray());
        if (!matches.isEmpty()) list.ensureIndexIsVisible(0);
    }

    private Icon thumbnail(Object value) {
        if (icons.containsKey(value)) return icons.get(value);
        if (loader.isShutdown() || !pending.add(value)) return null;
        int current = generation;
        Path file = value instanceof Path ? index.root.resolve((Path)value) : ((AssetIndex.Art)value).page;
        loader.submit(() -> {
            if (generation != current) return;
            ImageIcon thumb = null;
            try {
                if (!file.equals(pagePath)) {
                    releasePage();
                    page = new Pixmap(new FileHandle(file.toFile()));
                    pagePath = file;
                }
                if (page != null) thumb = icon(page, value instanceof Path ? null : (AssetIndex.Art)value);
            } catch (RuntimeException ignored) { /* Keep the name visible for unreadable images. */ }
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

    private static ImageIcon icon(Pixmap image, AssetIndex.Art a) {
        boolean rotated = a != null && a.rotate;
        int w = a == null ? image.getWidth() : rotated ? a.h : a.w;
        int h = a == null ? image.getHeight() : rotated ? a.w : a.h;
        float k = 44f / Math.max(w,h);
        int tw = Math.max(1,Math.round(w*k)), th = Math.max(1,Math.round(h*k));
        Pixmap scaled = new Pixmap(tw,th,Pixmap.Format.RGBA8888);
        try {
            scaled.setBlending(Pixmap.Blending.None);
            scaled.drawPixmap(image,a == null ? 0 : a.x,a == null ? 0 : a.y,w,h,0,0,tw,th);
            BufferedImage icon = new BufferedImage(rotated ? th : tw,rotated ? tw : th,BufferedImage.TYPE_INT_ARGB);
            boolean plist = rotated && a.file.toString().endsWith(".plist");
            for (int y=0; y<th; y++) for (int x=0; x<tw; x++) {
                int rgba = scaled.getPixel(x,y);
                icon.setRGB(!rotated ? x : plist ? y : th-1-y, !rotated ? y : plist ? tw-1-x : x,
                    Integer.rotateRight(rgba,8));
            }
            return new ImageIcon(icon);
        } finally { scaled.dispose(); }
    }
}

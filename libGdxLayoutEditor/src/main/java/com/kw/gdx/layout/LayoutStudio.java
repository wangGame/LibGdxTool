package com.kw.gdx.layout;

import static com.kw.gdx.layout.Style.ACTIVE;
import static com.kw.gdx.layout.Style.BACK;
import static com.kw.gdx.layout.Style.BLUE;
import static com.kw.gdx.layout.Style.BODY;
import static com.kw.gdx.layout.Style.BOLD;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.GOLD;
import static com.kw.gdx.layout.Style.LINE;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.PANEL;
import static com.kw.gdx.layout.Style.SMALL;
import static com.kw.gdx.layout.Style.TEXT;
import static com.kw.gdx.layout.Style.button;
import static com.kw.gdx.layout.Style.divider;
import static com.kw.gdx.layout.Style.field;
import static com.kw.gdx.layout.Style.label;
import static com.kw.gdx.layout.Style.panel;
import static com.kw.gdx.layout.Style.primary;
import static com.kw.gdx.layout.Style.row;
import static com.kw.gdx.layout.Style.scroll;

import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.backends.lwjgl.LwjglCanvas;
import com.kw.gdx.layout.LayerOrder.Move;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

public final class LayoutStudio extends JFrame {
    private final JLabel project = label("选择项目或 assets 目录", BODY, DIM);
    private final JLabel title = label("未命名", BOLD, TEXT);
    private final JLabel zoom = label("100%", BODY, MINT);
    private final JLabel status = label("滚轮缩放   ·   按住右键或中键平移", SMALL, DIM);
    private final JLabel count = label("", SMALL, DIM);
    private final JLabel infoProject = label("未选择项目", SMALL, TEXT);
    private final JLabel infoLayout = label("未打开", SMALL, TEXT);
    private final JLabel infoCanvas = label("—", SMALL, TEXT);
    private final JLabel infoSelection = label("未选中", SMALL, DIM);
    private final JLabel infoNodes = label("0", SMALL, TEXT);
    private final JLabel infoZoom = label("100%", SMALL, MINT);
    private final JLabel infoState = label("就绪", SMALL, DIM);
    private final JTextField filter = field();
    private final Map<Node, TreePath> paths = new IdentityHashMap<>();
    /** 场景树里锁定的节点：不能被点选 / 选中，点击会穿透到它的子节点或下层节点。只在当前会话生效。 */
    private final Set<Node> locked = Collections.newSetFromMap(new IdentityHashMap<>());
    private Node menuNode;
    private final LwjglCanvas gl;
    private final Library library;
    private final Board board = new Board(this::select, this::error, this::zoomChanged);
    private final LayoutBrowser layouts = new LayoutBrowser(this::open);
    private final SceneTree tree = new SceneTree(this::focusNode);
    private final PropertiesPanel properties = new PropertiesPanel(board, this::warning);
    private final JButton undo = button("撤销", () -> step(false)), redo = button("重做", () -> step(true));
    private final JButton save = button("保存", () -> save(false));
    private final JButton check = button("检查", this::audit);
    private final JButton problems = button("资源提示", this::warnings);
    private RuntimePanel runtime;
    private AssetIndex index;
    private boolean loading;
    private LayoutFile file;

    private LayoutStudio() {
        super("Scene2D Layout Studio");

        LwjglApplicationConfiguration.disableAudio = true;
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.foregroundFPS = 60;
        config.backgroundFPS = 10;
        config.forceExit = false;
        gl = new LwjglCanvas(board, config);
        Canvas canvas = gl.getCanvas();
        canvas.enableInputMethods(false);
        canvas.setMinimumSize(new Dimension(100, 100));
        board.attach(canvas);

        board.toggle = node -> {
            TreePath path = paths.get(node);
            if (board.selected == board.scene.doc.root) {
                tree.setSelectionPath(path);
            } else if (tree.isPathSelected(path)) {
                if (tree.getSelectionCount() > 1) {
                    tree.removeSelectionPath(path);
                }
            } else {
                tree.addSelectionPath(path);
            }
            tree.scrollPathToVisible(path);
        };
        properties.confirmRename = this::confirmRename;
        // 字体选择器：字体列表与切换动作由项目状态实时提供（base 随布局变化）
        properties.fontSources = () -> {
            AssetIndex current = index;
            if (current == null || board.scene == null) return java.util.Collections.emptyList();
            return current.fonts(board.scene.base);
        };
        properties.fontChange = this::changeFont;
        properties.fontDrop = this::dropFont;
        // 纹理选择器：项目内单图 + 合图子图，切换同样复用 History 与 GL 线程
        properties.textureSources = () -> {
            AssetIndex current = index;
            return current == null ? java.util.Collections.emptyList() : current.textures();
        };
        properties.textureChange = this::changeTexture;
        properties.textureDrop = this::dropTexture;
        properties.restore.addActionListener(e -> restoreSize());
        board.locked = node -> locked.contains(node);
        board.live = () -> {
            properties.refresh();
            refreshInfo();
        };
        board.validate = properties::apply;
        board.committed = () -> {
            properties.refresh();
            DefaultMutableTreeNode current = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (current != null) ((DefaultTreeModel) tree.getModel()).nodeChanged(current);
            updateHistory();
        };
        board.shortcut = key -> {
            if (key == com.badlogic.gdx.Input.Keys.FORWARD_DEL) deleteFromKeyboard();
            if (key == com.badlogic.gdx.Input.Keys.G) arrange(-1);
            if (key == com.badlogic.gdx.Input.Keys.S) {
                boolean as = com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                        || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT);
                EventQueue.invokeLater(() -> save(as));
            }
            if (key == com.badlogic.gdx.Input.Keys.Z) step(false);
            if (key == com.badlogic.gdx.Input.Keys.Y) step(true);
        };
        shortcut("control G", () -> arrange(-1));
        shortcut("DELETE", this::deleteFromKeyboard);
        shortcut("control S", () -> save(false));
        shortcut("control shift S", () -> save(true));
        shortcut("control Z", () -> step(false));
        shortcut("control Y", () -> step(true));
        updateHistory();
        library = new Library(canvas, this::place, this::message);

        JPanel main = panel(BACK, 1);
        setContentPane(main);

        //top bar
        JPanel bar = panel(PANEL, 14);
        bar.setBorder(new EmptyBorder(10, 12, 10, 12));
        //editor name
        JLabel brand = label("◆  Layout Studio", BOLD, MINT);
        brand.setBorder(new EmptyBorder(0, 4, 0, 10));
        bar.add(
                row(
                        brand, divider(),
                        primary("打开项目", () -> choose(true)),
                        button("打开 JSON", () -> choose(false)),
                        button("空白画布", () -> open(null))
                ),
                BorderLayout.WEST);
        bar.add(project);
        bar.add(
                row(
                        button("Inspector", () -> {
                            if (!ready()) return;
                            if (runtime == null) {
                                runtime = new RuntimePanel(this, board, this::ready, this::select);
                            }
                            runtime.setVisible(true);
                            runtime.toFront();
                        }),
                        divider(),
                        button("+  Group", () -> place(null, null)),
                        undo,
                        redo,
                        divider(),
                        save,
                        button("另存为", () -> save(true)),
                        button("导出合图", this::exportAtlas)),
                BorderLayout.EAST
        );
        main.add(bar, BorderLayout.NORTH);

        JPanel browser = left();
        JPanel middle = panel(BACK, 0);

        JPanel tools = panel(PANEL, 4);
        tools.setBorder(new EmptyBorder(7, 14, 7, 6));
        tools.add(title);
        tools.add(row(zoom, button("1 : 1", () -> board.zoom(1)), button("适应画布", board::fit)), BorderLayout.EAST);

        JPanel commands = panel(PANEL, 0);
        commands.add(tools, BorderLayout.NORTH);

        JButton align = button("对齐…");
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        for (int i = 0; i < Arrange.commands.length; i++) {
            int mode = i;
            JMenuItem item = new JMenuItem(Arrange.commands[i]);
            item.addActionListener(e -> arrange(mode));
            menu.add(item);
        }
        align.addActionListener(e -> menu.show(align, 0, align.getHeight()));

        JCheckBox snap = Style.check("吸附", true);
        snap.addActionListener(e -> board.snapping = snap.isSelected());
        snap.setToolTipText("移动时吸附父容器、同级节点和参考线的边缘或中心，Ctrl 临时关闭；拖动参考线也会吸附到画布与节点边缘/中心");
        JButton prefab = button("预制体");
        JPopupMenu components = new JPopupMenu();
        components.setLightWeightPopupEnabled(false);
        components.add("保存选中节点…").addActionListener(e -> prefab(true));
        components.add("插入独立副本…").addActionListener(e -> prefab(false));
        prefab.addActionListener(e -> components.show(prefab, 0, prefab.getHeight()));
        JCheckBox guides = Style.check("参考线", board.guidesVisible());
        guides.addActionListener(e -> board.setGuidesVisible(guides.isSelected()));
        guides.setToolTipText("显示 / 隐藏参考线。从标尺拖入画布可新建，Alt + 拖动可移动，拖出画布或双击标尺手柄删除；拖动参考线会吸附到画布和节点边缘/中心，移动节点也会吸附到参考线");
        JButton animate = button("动画…", this::animation);
        animate.setToolTipText("为选中节点配置动画（平移 / 缩放 / 旋转 / 透明度），保存到节点 JSON 并生成 Java Action 代码");
        JButton wrap = button("包裹", this::wrapGroup);
        wrap.setToolTipText("让选中的分组重新包裹全部子节点：分组位置与尺寸收紧到子节点范围，子节点保持原位");
        JPanel actions = row(snap, align, button("分组", () -> arrange(-1)), wrap, button("九宫格", this::ninePatch),
                animate, prefab, button("分辨率", this::resolution), divider(), guides,
                button("清除参考线", board::clearGuides), divider(), check);
        actions.setBorder(new EmptyBorder(0, 6, 7, 0));
        commands.add(actions);
        middle.add(commands, BorderLayout.NORTH);
        // 画布周围包一圈标尺：上=水平，左=垂直，左上角为交叉区。
        // LWJGL sizes the native surface to the entire parent, including on HiDPI screens.
        Ruler hRuler = new Ruler(board, true);
        Ruler vRuler = new Ruler(board, false);
        JPanel corner = new JPanel() {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                super.paintComponent(g);
                g.setColor(PANEL);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(LINE);
                g.drawLine(0, 0, getWidth() - 1, getHeight() - 1);
                g.drawLine(getWidth() - 1, 0, 0, getHeight() - 1);
            }
        };
        corner.setPreferredSize(new Dimension(Ruler.SIZE, Ruler.SIZE));
        JPanel rulerHeader = new JPanel(new BorderLayout(0, 0));
        rulerHeader.setBackground(PANEL);
        rulerHeader.add(corner, BorderLayout.WEST);
        rulerHeader.add(hRuler, BorderLayout.CENTER);
        JPanel rulerBody = new JPanel(new BorderLayout(0, 0));
        rulerBody.setBackground(BACK);
        rulerBody.add(vRuler, BorderLayout.WEST);
        JPanel surface = panel(BACK, 0);
        surface.add(canvas);
        rulerBody.add(surface, BorderLayout.CENTER);
        JPanel canvasWithRulers = new JPanel(new BorderLayout(0, 0));
        canvasWithRulers.setBackground(BACK);
        canvasWithRulers.add(rulerHeader, BorderLayout.NORTH);
        canvasWithRulers.add(rulerBody, BorderLayout.CENTER);
        middle.add(canvasWithRulers);
        middle.setMinimumSize(new Dimension(actions.getPreferredSize().width, 260));
        browser.setMinimumSize(new Dimension(205, 260));
        properties.setPreferredSize(new Dimension(308, 346));
        properties.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                new EmptyBorder(12, 14, 12, 14)));
        // The viewport fills spare height. Keep the grid at its preferred height.
        JPanel propertyArea = panel(PANEL, 0);
        propertyArea.add(properties, BorderLayout.NORTH);
        JScrollPane inspector = scroll(propertyArea);
        inspector.setMinimumSize(new Dimension(230, 110));
        inspector.setPreferredSize(new Dimension(320, 350));
        inspector.getVerticalScrollBar().setUnitIncrement(22);
        library.setMinimumSize(new Dimension(230, 150));
        JSplitPane right = split(false, inspector, library, 0);
        right.setPreferredSize(new Dimension(320, 500));
        JSplitPane work = split(true, middle, right, 1);
        main.add(split(true, browser, work, 0));
        // 底部两行：上行是编辑器信息条（项目/布局/画布/选中/节点/缩放/状态），下行是消息与快捷提示
        JPanel bottom = panel(PANEL, 0);
        JPanel infoBar = panel(PANEL, 0);
        infoBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
                new EmptyBorder(5, 12, 5, 12)));
        infoBar.add(row(
                chip("项目", infoProject), divider(),
                chip("布局", infoLayout), divider(),
                chip("画布", infoCanvas), divider(),
                chip("选中", infoSelection), divider(),
                chip("节点", infoNodes), divider(),
                chip("缩放", infoZoom), divider(),
                chip("状态", infoState)), BorderLayout.WEST);
        JPanel statusRow = panel(PANEL, 8);
        statusRow.setBorder(new EmptyBorder(3, 14, 5, 10));
        statusRow.add(status);
        problems.setVisible(false);
        statusRow.add(row(problems, label("Shift 多选 / 缩放    Alt 移锚点    Ctrl+G 分组    右键平移", SMALL, DIM)), BorderLayout.EAST);
        bottom.add(infoBar, BorderLayout.NORTH);
        bottom.add(statusRow, BorderLayout.CENTER);
        main.add(bottom, BorderLayout.SOUTH);
        refreshInfo();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(1150, 710));
        setSize(Math.min(1440, screen.width), Math.min(940, screen.height));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (!discard()) return;
                library.dispose();
                gl.stop();
                // LwjglCanvas.stop posts native teardown on the event queue.
                EventQueue.invokeLater(LayoutStudio.this::dispose);
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Style.installTheme();
            LayoutStudio studio = new LayoutStudio();
            studio.setVisible(true);
            Path path = Paths.get(args.length == 0 ? "." : args[0]).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                studio.project(assetRoot(path), path);
            } else if (args.length > 0 || Files.isDirectory(path.resolve("assets"))) {
                studio.project(path, null);
            } else {
                studio.open(null);
            }
        });
    }

    static Path assetRoot(Path file) {
        for (Path p = file.getParent(); p != null && p.getFileName() != null; p = p.getParent())
            if (p.getFileName().toString().equalsIgnoreCase("assets")) return p;
        return file.getParent();
    }

    static JSplitPane split(boolean horizontal, JComponent first, JComponent second, double weight) {
        JSplitPane split = new JSplitPane(horizontal ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT, true, first, second);
        split.setUI(new javax.swing.plaf.basic.BasicSplitPaneUI() {
            @Override
            public javax.swing.plaf.basic.BasicSplitPaneDivider createDefaultDivider() {
                return new javax.swing.plaf.basic.BasicSplitPaneDivider(this) {
                    @Override
                    public void paint(Graphics g) {
                        g.setColor(BACK);
                        g.fillRect(0, 0, getWidth(), getHeight());
                        g.setColor(isMouseOver() ? MINT : LINE.brighter());
                        if (horizontal) g.fillRoundRect(2, getHeight() / 2 - 20, 2, 40, 2, 2);
                        else g.fillRoundRect(getWidth() / 2 - 20, 2, 40, 2, 2, 2);
                    }
                };
            }
        });
        split.setBorder(null);
        split.setDividerSize(6);
        split.setResizeWeight(weight);
        split.setDividerLocation(horizontal && weight == 1 ? -1 : horizontal ? 255 : first.getPreferredSize().height);
        return split;
    }

    private JPanel left() {
        JPanel left = panel(PANEL, 10);
        left.setPreferredSize(new Dimension(255, 0));
        JPanel files = panel(PANEL, 8);
        files.setPreferredSize(new Dimension(250, 238));
        files.setBorder(new EmptyBorder(12, 12, 0, 10));
        JPanel header = panel(PANEL, 8);
        JPanel title = panel(PANEL, 4);
        title.add(label("布局", BOLD, TEXT));
        JButton folder = button("+ 目录", () -> createLayoutItem(false));
        JButton scene = button("+ 场景", () -> createLayoutItem(true));
        folder.setToolTipText("在选中的目录下新建文件夹");
        scene.setToolTipText("在选中的目录下新建场景 JSON");
        JButton move = button("移动", this::chooseLayoutFolder);
        JButton rename = button("重命名", this::renameLayout);
        for (JButton b : new JButton[]{folder, scene, move, rename})
            b.setBorder(new EmptyBorder(6, 6, 6, 6));
        rename.setToolTipText("重命名选中的布局 JSON 或目录，F2 也可以");
        title.add(row(folder, scene, move, rename), BorderLayout.EAST);
        layouts.enableMove(this::moveLayout);
        layouts.tree.registerKeyboardAction(e -> renameLayout(), KeyStroke.getKeyStroke("F2"), JComponent.WHEN_FOCUSED);
        JPopupMenu fileMenu = new JPopupMenu();
        fileMenu.setLightWeightPopupEnabled(false);
        JMenuItem fileRename = fileMenu.add("重命名  F2");
        fileRename.addActionListener(e -> renameLayout());
        JMenuItem fileSize = fileMenu.add("设置画布尺寸…");
        fileSize.addActionListener(e -> resizeLayoutDialog());
        fileMenu.addSeparator();
        JMenuItem fileReveal = fileMenu.add("在资源管理器中显示");
        fileReveal.addActionListener(e -> revealLayout());
        fileMenu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Path selected = layouts.selected();
                fileSize.setEnabled(selected != null && Files.isRegularFile(selected));
                fileReveal.setEnabled(selected != null);
                fileReveal.setText(selected != null && Files.isDirectory(selected) ? "在资源管理器中打开" : "在资源管理器中显示");
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        layouts.tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) layouts.selectAt(e.getPoint());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) layouts.selectAt(e.getPoint());
            }
        });
        layouts.tree.setComponentPopupMenu(fileMenu);
        header.add(title, BorderLayout.NORTH);
        header.add(label("搜索", SMALL, DIM), BorderLayout.WEST);
        header.add(filter);
        files.add(header, BorderLayout.NORTH);
        filter.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                refreshFiles();
            }

            public void removeUpdate(DocumentEvent e) {
                refreshFiles();
            }

            public void changedUpdate(DocumentEvent e) {
                refreshFiles();
            }
        });
        files.add(scroll(layouts.tree));
        files.setMinimumSize(new Dimension(185, 105));
        JPanel hierarchy = panel(PANEL, 8);
        JPanel head = panel(PANEL, 6);
        head.setBorder(new EmptyBorder(6, 12, 2, 12));
        head.add(label("场景树", BOLD, TEXT));
        JButton delete = button("删除", this::deleteSelection);
        delete.setBorder(new EmptyBorder(3, 7, 3, 7));
        delete.setToolTipText("Delete 删除所选节点及子节点，Ctrl+Z 恢复");
        head.add(row(count, delete), BorderLayout.EAST);
        hierarchy.add(head, BorderLayout.NORTH);
        tree.setModel(null);
        tree.setFont(BODY);
        tree.setBackground(PANEL);
        tree.setRowHeight(28);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION);
        tree.setSelectable(path -> {
            Object value = path == null || path.getLastPathComponent() == null ? null
                    : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            return !(value instanceof Node) || !locked.contains(value);
        });
        tree.lockSupport(path -> {
            Object value = path == null || path.getLastPathComponent() == null ? null
                    : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            return value instanceof Node && ((Node) value).parent != null;
        }, path -> {
            Object value = path == null || path.getLastPathComponent() == null ? null
                    : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (value instanceof Node) toggleLock((Node) value);
        });
        tree.setLocked(path -> {
            Object value = path == null || path.getLastPathComponent() == null ? null
                    : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            return value instanceof Node && locked.contains(value);
        });
        tree.setCellRenderer((t, item, s, expanded, leaf, row, focus) -> {
            Node node = (Node) ((DefaultMutableTreeNode) item).getUserObject();
            boolean group = "Group".equals(node.kind());
            boolean font = "BitmapFont".equals(node.kind());
            boolean isLocked = locked.contains(node);
            Color typeColor = group ? MINT : font ? GOLD : BLUE;
            String mark = group ? "组" : font ? "字" : "图";
            JLabel icon = Style.badge(mark, typeColor);
            JLabel name = label(node.toString(), BODY, s ? MINT : isLocked ? GOLD :
                    node.data.getBoolean("VisibleForFrame", true) ? TEXT : DIM);
            JPanel cell = new JPanel(new BorderLayout(8, 0));
            cell.setOpaque(false);
            cell.add(icon, BorderLayout.WEST);
            cell.add(name, BorderLayout.CENTER);
            cell.setBorder(new EmptyBorder(0, 4, 0, node.parent == null ? 0 : SceneTree.LOCK_WIDTH));
            JTree.DropLocation drop = t.getDropLocation();
            boolean target = drop != null && drop.getChildIndex() < 0 && drop.getPath() != null &&
                    drop.getPath().getLastPathComponent() == item;
            if (target) {
                cell.setOpaque(true);
                cell.setBackground(MINT);
                name.setForeground(BACK);
            }
            return cell;
        });
        tree.addTreeSelectionListener(e -> {
            TreePath[] selected = tree.getSelectionPaths();
            if (selected == null) {
                board.multi.clear();
                refreshInfo();
                return;
            }
            TreePath lead = e.getNewLeadSelectionPath();
            if (lead == null || !tree.isPathSelected(lead)) lead = selected[selected.length - 1];
            Node next = (Node) ((DefaultMutableTreeNode) lead.getLastPathComponent()).getUserObject();
            if (next != board.selected && paths.containsKey(board.selected) && !properties.apply()) {
                tree.setSelectionPath(paths.get(board.selected));
                return;
            }
            board.multi.clear();
            for (TreePath path : selected)
                board.multi.add((Node) ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject());
            board.selected = next;
            count.setText(paths.size() + " 节点" + (selected.length > 1 ? "  /  已选 " + selected.length : ""));
            properties.refresh();
            refreshInfo();
        });
        tree.setDragEnabled(true);
        tree.setDropMode(DropMode.ON_OR_INSERT);
        tree.setTransferHandler(new TransferHandler() {
            private Node source;

            @Override
            public int getSourceActions(JComponent c) {
                return MOVE;
            }

            @Override
            protected Transferable createTransferable(JComponent c) {
                if (loading || board.selected == null || board.selected.parent == null) return null;
                source = board.selected;
                return new StringSelection(source.name);
            }

            @Override
            public boolean canImport(TransferSupport support) {
                if (!support.isDrop() || source == null || source != board.selected || loading)
                    return false;
                JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
                if (drop.getPath() == null) return false;
                Node target = (Node) ((DefaultMutableTreeNode) drop.getPath().getLastPathComponent()).getUserObject();
                if (target == source.parent)
                    return board.multi.stream().allMatch(n -> n.parent == target);
                return Reparent.allowed(board.scene, board.multi, target);
            }

            @Override
            public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
                Node target = (Node) ((DefaultMutableTreeNode) drop.getPath().getLastPathComponent()).getUserObject();
                int gap = drop.getChildIndex() < 0 ? target.children.size() : drop.getChildIndex();
                return moveSelection(Move.DROP, gap, target);
            }

            @Override
            protected void exportDone(JComponent c, Transferable data, int action) {
                source = null;
            }
        });
        JScrollPane treeScroll = scroll(tree);
        treeScroll.getViewport().setBackground(PANEL);
        hierarchy.add(treeScroll);
        JPanel layerTools = new JPanel(new GridLayout(1, 4, 4, 0));
        layerTools.setBackground(PANEL);
        layerTools.setBorder(new EmptyBorder(0, 6, 7, 6));
        layerTools.add(layerButton("置底", Move.BACK, "移到同级开头，最先绘制"));
        layerTools.add(layerButton("↑ 上移", Move.UP, "树中上移一行，画面退后一层  Alt + ↑"));
        layerTools.add(layerButton("↓ 下移", Move.DOWN, "树中下移一行，画面前进一层  Alt + ↓"));
        layerTools.add(layerButton("置顶", Move.FRONT, "移到同级末尾，最后绘制"));
        hierarchy.add(layerTools, BorderLayout.SOUTH);
        tree.registerKeyboardAction(e -> reorder(Move.UP, -1), KeyStroke.getKeyStroke("alt UP"), JComponent.WHEN_FOCUSED);
        tree.registerKeyboardAction(e -> reorder(Move.DOWN, -1), KeyStroke.getKeyStroke("alt DOWN"), JComponent.WHEN_FOCUSED);
        tree.registerKeyboardAction(e -> renameNode(), KeyStroke.getKeyStroke("F2"), JComponent.WHEN_FOCUSED);
        JPopupMenu nodeMenu = new JPopupMenu();
        nodeMenu.setLightWeightPopupEnabled(false);
        JMenuItem renameItem = nodeMenu.add("重命名  F2");
        renameItem.addActionListener(e -> renameNode());
        JMenuItem lockItem = nodeMenu.add("锁定节点");
        lockItem.addActionListener(e -> toggleLock(menuNode != null ? menuNode : board.selected));
        JMenuItem deleteItem = nodeMenu.add("删除");
        deleteItem.addActionListener(e -> deleteSelection());
        nodeMenu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Node target = menuNode != null ? menuNode : board.selected;
                boolean canLock = target != null && target.parent != null;
                lockItem.setEnabled(canLock);
                lockItem.setText(target != null && locked.contains(target) ? "解锁节点" : "锁定节点");
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                contextNode(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                contextNode(e);
            }

            private void contextNode(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode)) {
                    menuNode = null;
                    return;
                }
                Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
                menuNode = value instanceof Node ? (Node) value : null;
                if (menuNode != null && !locked.contains(menuNode) && board.selected != menuNode)
                    select(menuNode);
            }
        });
        tree.setComponentPopupMenu(nodeMenu);
        hierarchy.setMinimumSize(new Dimension(185, 130));
        left.add(split(false, files, hierarchy, 0));
        return left;
    }

    /** 切换节点的锁定状态：锁定后不可在画布或场景树中选中，点击会穿透到子节点 / 下层节点。 */
    private void toggleLock(Node node) {
        if (loading || board.scene == null || node == null || node.parent == null) return;
        boolean lock = !locked.contains(node);
        if (lock) {
            if (board.selected == node && !properties.apply()) return;
            board.finish(true);
            locked.add(node);
            board.multi.remove(node);
            TreePath path = paths.get(node);
            if (board.selected == node) {
                Node fallback = node.parent;
                while (fallback != null && locked.contains(fallback)) fallback = fallback.parent;
                board.selected = fallback == null ? board.scene.doc.root : fallback;
                select(board.selected);
            } else if (path != null && tree.isPathSelected(path)) {
                tree.removeSelectionPath(path);
            }
            message("已锁定    " + node + "    ·    画布与场景树中点击会穿透，不会选中该节点");
        } else {
            locked.remove(node);
            message("已解锁    " + node);
        }
        menuNode = null;
        tree.repaint();
        refreshInfo();
    }

    private void deleteFromKeyboard() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof javax.swing.text.JTextComponent || (focus instanceof JTree && focus != tree))
            return;
        deleteSelection();
    }

    /** 场景树节点改名：复用属性面板的校验与 History 撤销链路。 */
    private void renameNode() {
        if (loading || file == null || board.device != null || board.selected == null) return;
        Node node = board.selected;
        if (node.parent == null) {
            warning("画布根节点不能改名");
            return;
        }
        if (!ready()) return;
        String oldName = node.name;
        String input = Dialogs.input(this, "重命名节点", "节点名称", oldName);
        if (input == null) return;
        if (properties.rename(input)) {
            DefaultMutableTreeNode current = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (current != null) ((DefaultTreeModel) tree.getModel()).nodeChanged(current);
            updateHistory();
            message("已重命名节点    " + oldName + " → " + node.name + "    ·    Ctrl+Z 恢复");
        }
    }

    private void deleteSelection() {
        if (loading || file == null || board.device != null || board.selected == null) return;
        if (board.selected.parent == null && board.multi.size() <= 1) return;
        if (!ready()) return;
        Set<Node> selection = new LinkedHashSet<>(board.multi);
        selection.add(board.selected);
        int removed = board.history.delete(board.scene, board.selected, selection);
        if (removed == 0) return;
        rebuild(board.scene.doc.root);
        updateHistory();
        message("已删除 " + removed + " 个节点    ·    Ctrl+Z 恢复");
    }

    private JButton layerButton(String name, Move move, String tip) {
        JButton b = button(name, () -> reorder(move, -1));
        b.setBorder(new EmptyBorder(6, 0, 6, 0));
        b.setFont(SMALL);
        b.setToolTipText(tip);
        return b;
    }

    private boolean reorder(Move move, int gap) {
        return moveSelection(move, gap, null);
    }

    private boolean moveSelection(Move move, int gap, Node target) {
        if (!ready()) return false;
        Node lead = board.selected;
        Set<Node> selection = new LinkedHashSet<>(board.multi);
        try {
            boolean transfer = target != null && target != lead.parent;
            if (transfer) Reparent.move(board.scene, board.history, lead, selection, target, gap);
            else if (!LayerOrder.move(board.scene, board.history, lead, selection, move, gap)) {
                message("节点已在目标位置");
                return false;
            }
            rebuild(lead);
            if (selection.size() > 1) {
                selection.remove(lead);
                selection.add(lead);
                tree.setSelectionPaths(selection.stream().map(paths::get).toArray(TreePath[]::new));
            }
            updateHistory();
            message(transfer ? "已移入 " + target + "    ·    保持画布位置" : "已调整同级顺序    ·    场景树中越靠下，画面中越靠前");
            return true;
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
            return false;
        }
    }

    private void refreshFiles() {
        if (index == null) return;
        layouts.refresh(index, filter.getText());
    }

    private void registerLayout(Path target) {
        if (index == null || !target.startsWith(index.root)) return;
        Path rel = index.root.relativize(target);
        if (!index.layouts.contains(rel)) {
            index.layouts.add(rel);
            Collections.sort(index.layouts);
            for (Path dir = target.getParent(); dir != null && dir.startsWith(index.layoutRoot); dir = dir.getParent())
                index.layoutFolders.add(dir);
            project.setText(index.projectRoot().getFileName() + "    /    " + index.layouts.size() + " 个布局");
            filter.setText("");
            refreshFiles();
        }
        layouts.reveal(target);
    }

    private void chooseLayoutFolder() {
        Path source = layouts.selectedFile();
        if (loading) return;
        if (source == null) {
            warning("请先选择要移动的布局 JSON");
            return;
        }
        java.io.File picked = Dialogs.chooseDirectory(this, "移到此目录", source.getParent().toFile());
        if (picked != null) moveLayout(source, picked.toPath().toAbsolutePath().normalize());
    }

    private boolean moveLayout(Path source, Path dir) {
        if (loading || index == null) return false;
        if (!dir.startsWith(index.layoutRoot) || !Files.isDirectory(dir)) {
            warning("请在布局目录内移动    " + index.layoutRoot);
            return false;
        }
        Path target = dir.resolve(source.getFileName());
        if (Files.exists(target)) {
            warning("目标目录已有同名文件    " + target);
            return false;
        }
        boolean active = file != null && source.equals(file.path);
        if (active && !ready()) return false;
        boolean dirty = active && board.history.dirty();
        String prompt = (dirty ? "保存当前修改并移动" : "移动") + " " + source.getFileName() + " 到\n" + dir +
                "\n游戏代码或其他布局中引用的 JSON 路径需另行更新。";
        if (!Dialogs.confirm(this, "移动布局", prompt, "移动", false))
            return false;
        try {
            LayoutFile moving = file;
            if (!active) {
                LayoutDocument doc = LayoutDocument.read(source);
                moving = new LayoutFile(doc, doc.resourceBase());
            }
            moving.move(target, dirty);
            if (active) board.history.markSaved();
            index.layouts.remove(index.root.relativize(source));
            registerLayout(target);
            updateHistory();
            message("已移动    " + target);
            return true;
        } catch (Exception ex) {
            warning("移动失败    " + ex.getMessage());
            return false;
        }
    }

    /** 在系统文件管理器中打开选中的布局目录，或定位并选中布局 JSON。 */
    private void revealLayout() {
        Path selected = layouts.selected();
        if (selected == null) {
            warning("请先选择布局或目录");
            return;
        }
        SystemFiles.reveal(selected, this::message);
    }

    /** 每个布局 JSON 单独的画布尺寸：修改根节点 Size，当前布局可撤销，其余布局直接写回文件。 */
    private void resizeLayoutDialog() {
        if (loading) return;
        Path target = layouts.selectedFile();
        if (target == null) {
            warning("请先选择要设置尺寸的布局 JSON");
            return;
        }
        boolean active = file != null && target.equals(file.path);
        LayoutDocument stored = null;
        float currentW, currentH;
        if (active) {
            if (!ready()) return;
            currentW = board.scene.doc.width;
            currentH = board.scene.doc.height;
        } else {
            try {
                stored = LayoutDocument.read(target);
            } catch (Exception ex) {
                warning("无法读取布局尺寸    " + ex.getMessage());
                return;
            }
            currentW = stored.width;
            currentH = stored.height;
        }
        JTextField width = Style.field(), height = Style.field();
        width.setText(numberText(currentW));
        height.setText(numberText(currentH));
        width.setPreferredSize(new Dimension(100, 32));
        height.setPreferredSize(new Dimension(100, 32));
        width.enableInputMethods(false);
        height.enableInputMethods(false);
        JComboBox<String> presets = Style.combo();
        for (String preset : new String[]{"自定义", "720 × 1280", "1080 × 1920", "1080 × 2400", "1280 × 720", "1920 × 1080", "2048 × 1536"})
            presets.addItem(preset);
        presets.setPreferredSize(new Dimension(220, 32));
        presets.addActionListener(e -> {
            if (presets.getSelectedIndex() == 0) return;
            String[] pair = presets.getSelectedItem().toString().split(" × ");
            width.setText(pair[0]);
            height.setText(pair[1]);
        });
        JPanel form = Dialogs.column(
                Style.label(target.toString(), SMALL, DIM),
                Dialogs.labeled("预设尺寸", presets),
                Dialogs.labeled("画布尺寸", Style.row(width, Style.label("×", BODY, DIM), height,
                        Style.label("像素", SMALL, DIM))),
                Style.label("只修改此布局 JSON 根节点的 Size，其他布局不受影响。", SMALL, DIM));
        LayoutDocument fileDoc = stored;
        Dialogs.Sheet sheet = new Dialogs.Sheet(this, "设置画布尺寸", null);
        sheet.content(form);
        JButton cancel = Style.button("取消", sheet::close);
        JButton ok = Style.primary("应用", () -> {
            float nextW, nextH;
            try {
                nextW = Float.parseFloat(width.getText().trim());
                nextH = Float.parseFloat(height.getText().trim());
                if (!Float.isFinite(nextW) || !Float.isFinite(nextH) || nextW < 1 || nextH < 1 || nextW > 1e7f || nextH > 1e7f)
                    throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                sheet.note("宽高必须为大于零的数字", true);
                return;
            }
            nextW = Pose.hundredths(nextW).floatValue();
            nextH = Pose.hundredths(nextH).floatValue();
            try {
                if (active) {
                    if (!resizeCurrentLayout(nextW, nextH)) return;
                } else {
                    JsonValue size = fileDoc.root.data.get("Size");
                    if (size == null || !size.isObject()) {
                        size = new JsonValue(JsonValue.ValueType.object);
                        fileDoc.root.data.addChild("Size", size);
                    }
                    putSize(size, "X", nextW);
                    putSize(size, "Y", nextH);
                    new LayoutFile(fileDoc, fileDoc.resourceBase()).save(target, true);
                    fileDoc.syncSize();
                    message("已设置 " + target.getFileName() + " 的画布尺寸    " + numberText(nextW) + " × " + numberText(nextH));
                }
                sheet.close();
            } catch (Exception ex) {
                sheet.note("设置尺寸失败    " + ex.getMessage(), true);
            }
        });
        width.addActionListener(e -> ok.doClick());
        height.addActionListener(e -> ok.doClick());
        sheet.buttons(cancel, ok);
        sheet.defaultButton(ok);
        sheet.show();
    }

    private static void putSize(JsonValue size, String key, float value) {
        JsonValue old = size.get(key);
        if (old == null) size.addChild(key, Pose.number(value));
        else old.set(Pose.number(value).asDouble(), null);
    }

    private static String numberText(float value) {
        java.math.BigDecimal decimal = Pose.hundredths(value).stripTrailingZeros();
        return decimal.scale() < 0 ? decimal.setScale(0).toPlainString() : decimal.toPlainString();
    }

    /** 修改当前打开布局的画布尺寸，接入 History 撤销 / 重做并刷新文档、画布与信息条。 */
    private boolean resizeCurrentLayout(float w, float h) {
        if (!ready()) return false;
        Node root = board.scene.doc.root;
        com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene.actors.get(root);
        Pose old = new Pose(root, actor), next = new Pose(old);
        next.w = w;
        next.h = h;
        if (next.w == old.w && next.h == old.h) return true;
        board.history.edit(root, actor, old, next);
        board.scene.doc.syncSize();
        if (com.badlogic.gdx.Gdx.graphics != null) board.fit();
        properties.refresh();
        updateHistory();
        message("已设置当前布局画布尺寸    " + numberText(w) + " × " + numberText(h) + "    ·    可 Ctrl+Z 撤销");
        return true;
    }

    /** 重命名布局 JSON 或目录，并同步磁盘、索引与当前文档引用。 */
    private void renameLayout() {
        if (loading || index == null) return;
        Path source = layouts.selected();
        if (source == null) {
            warning("请先选择要重命名的布局或目录");
            return;
        }
        boolean dir = Files.isDirectory(source);
        Path parent = source.getParent();
        if (parent == null || !parent.startsWith(index.layoutRoot)) {
            warning("只能在布局目录内重命名    " + index.layoutRoot);
            return;
        }
        String oldName = source.getFileName().toString();
        String initial = dir ? oldName : oldName.substring(0, Math.max(0, oldName.length() - 5));
        String input = Dialogs.input(this, "重命名", "新名称", initial);
        if (input == null) return;
        Path target;
        try {
            target = LayoutBrowser.destination(parent, input, !dir);
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
            return;
        }
        if (target.equals(source)) return;
        boolean active = file != null && source.equals(file.path);
        if (active && !ready()) return;
        boolean dirty = active && board.history.dirty();
        try {
            if (active) {
                // 当前打开的布局：走 LayoutFile.move 保留未保存修改并更新 path 引用
                file.move(target, dirty);
                if (dirty) board.history.markSaved();
            } else if (dir) {
                Files.move(source, target);
            } else {
                Files.move(source, target);
            }
        } catch (Exception ex) {
            warning("重命名失败    " + ex.getMessage());
            return;
        }
        // 更新索引：layouts 存相对路径，layoutFolders 存绝对路径
        Path oldRel = index.root.relativize(source), newRel = index.root.relativize(target);
        if (dir) {
            // 目录改名：更新目录本身及其下所有 layout / 文件夹引用
            java.util.List<Path> folders = new java.util.ArrayList<>();
            for (Path folder : index.layoutFolders) {
                if (folder.equals(source)) folders.add(target);
                else if (folder.startsWith(source)) folders.add(target.resolve(source.relativize(folder)));
                else folders.add(folder);
            }
            index.layoutFolders.clear();
            index.layoutFolders.addAll(folders);
            java.util.List<Path> layoutsList = new java.util.ArrayList<>();
            for (Path rel : index.layouts) {
                Path abs = index.root.resolve(rel);
                layoutsList.add(abs.startsWith(source) ? newRel.resolve(source.relativize(abs)) : rel);
            }
            index.layouts.clear();
            index.layouts.addAll(layoutsList);
            Collections.sort(index.layouts);
            if (file != null && file.path != null && file.path.startsWith(source))
                file.path = target.resolve(source.relativize(file.path));
        } else {
            int at = index.layouts.indexOf(oldRel);
            if (at >= 0) index.layouts.set(at, newRel);
            Collections.sort(index.layouts);
        }
        filter.setText("");
        refreshFiles();
        layouts.select(target);
        layouts.reveal(target);
        updateHistory();
        message("已重命名    " + oldName + " → " + target.getFileName()
                + (dir ? "    ·    目录下引用已同步" : ""));
    }

    private void createLayoutItem(boolean scene) {
        if (loading) return;
        Path dir;
        if (index != null) dir = layouts.directory();
        else {
            java.io.File picked = Dialogs.chooseDirectory(this, "选择项目目录", null);
            if (picked == null) return;
            dir = picked.toPath().toAbsolutePath().normalize();
            if (Files.isDirectory(dir.resolve("assets"))) dir = dir.resolve("assets");
            if (Files.isDirectory(dir.resolve("cocos"))) dir = dir.resolve("cocos");
        }
        JTextField name = Style.field();
        name.setText(scene ? "Scene" : "新建目录");
        name.setPreferredSize(new Dimension(300, 32));
        int w = board.scene == null ? 1080 : Math.max(1, Math.round(board.scene.doc.width));
        int h = board.scene == null ? 1920 : Math.max(1, Math.round(board.scene.doc.height));
        JTextField width = Style.field(), height = Style.field();
        width.setText(String.valueOf(w));
        height.setText(String.valueOf(h));
        width.setPreferredSize(new Dimension(88, 32));
        height.setPreferredSize(new Dimension(88, 32));
        width.enableInputMethods(false);
        height.enableInputMethods(false);
        JPanel sizeRow = Style.row(Style.label("画布宽度", SMALL, DIM), width,
                Style.label("×", SMALL, DIM), height, Style.label("高度", SMALL, DIM));
        JPanel form = Dialogs.column(
                Style.label(dir.toString(), SMALL, DIM),
                Dialogs.labeled(scene ? "场景名称" : "目录名称", name),
                scene ? sizeRow : null);
        final Path targetDir = dir;
        Dialogs.Sheet sheet = new Dialogs.Sheet(this, scene ? "新建场景 JSON" : "新建目录", null);
        sheet.content(form);
        JButton cancel = Style.button("取消", sheet::close);
        JButton ok = Style.primary(scene ? "创建" : "新建", () -> {
            try {
                Path target = LayoutBrowser.destination(targetDir, name.getText(), scene);
                if (scene) {
                    int nextW = Integer.parseInt(width.getText().trim());
                    int nextH = Integer.parseInt(height.getText().trim());
                    if (nextW < 1 || nextH < 1) throw new NumberFormatException();
                    if (!discard()) return;
                    LayoutBrowser.createScene(target, nextW, nextH);
                    sheet.close();
                    if (index == null) scanProject(assetRoot(target), target);
                    else {
                        registerLayout(target);
                        board.blocked = loading = true;
                        load(target, index);
                    }
                } else {
                    if (index == null && !discard()) return;
                    Files.createDirectory(target);
                    sheet.close();
                    if (index != null) {
                        index.layoutFolders.add(target);
                        filter.setText("");
                        refreshFiles();
                        layouts.reveal(target);
                    } else scanProject(assetRoot(target), null, target);
                    message("已创建目录    " + target);
                }
            } catch (Exception ex) {
                sheet.note(ex instanceof NumberFormatException ? "宽高必须为正整数" : ex.getMessage(), true);
            }
        });
        name.addActionListener(e -> ok.doClick());
        width.addActionListener(e -> ok.doClick());
        height.addActionListener(e -> ok.doClick());
        sheet.buttons(cancel, ok);
        sheet.defaultButton(ok);
        sheet.dialog().addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                name.requestFocusInWindow();
                name.selectAll();
            }
        });
        sheet.show();
    }

    private void choose(boolean directory) {
        if (loading) return;
        Path path;
        if (directory) {
            java.io.File picked = Dialogs.chooseDirectory(this, "打开项目", index == null ? null : index.root.toFile());
            if (picked == null) return;
            path = picked.toPath().toAbsolutePath().normalize();
        } else {
            java.io.File picked = Dialogs.openFile(this, "打开布局 JSON", index == null ? null : index.root.toFile(),
                    new javax.swing.filechooser.FileNameExtensionFilter("Cocos JSON", "json"));
            if (picked == null) return;
            path = picked.toPath().toAbsolutePath().normalize();
        }
        if (directory) project(path, null);
        else if (index != null && path.startsWith(index.root)) open(path);
        else project(assetRoot(path), path);
    }

    private void shortcut(String key, Runnable action) {
        getRootPane().registerKeyboardAction(e -> action.run(), KeyStroke.getKeyStroke(key), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** 底部信息条的「标题 + 值」小单元。 */
    private static JPanel chip(String caption, JLabel value) {
        JPanel chip = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        chip.setOpaque(false);
        chip.add(label(caption, SMALL, DIM));
        chip.add(value);
        return chip;
    }

    private static String brief(String text, int max) {
        return text.length() <= max ? text : text.substring(0, Math.max(0, max - 1)) + "…";
    }

    /**
     * 选中节点的摘要：多选时显示数量，根节点显示画布尺寸，普通节点显示类型、名称与位置尺寸。
     * box 为 [x, y, w, h]（场景坐标），为空时省略几何信息。
     */
    static String selectionInfo(Node selected, Node root, int multi, float rootWidth, float rootHeight, float[] box) {
        if (multi > 1) return "多选 " + multi + " 项";
        if (selected == null) return "未选中";
        if (selected == root) return "根节点   " + Math.round(rootWidth) + " × " + Math.round(rootHeight);
        StringBuilder text = new StringBuilder(selected.kind());
        if (!selected.name.isEmpty()) text.append("  ").append(brief(selected.name, 18));
        if (box != null && box.length == 4)
            text.append("   ").append(Math.round(box[2])).append(" × ").append(Math.round(box[3]))
                    .append(" @ ").append(Math.round(box[0])).append(", ").append(Math.round(box[1]));
        return text.toString();
    }

    private void zoomChanged(String text) {
        zoom.setText(text);
        infoZoom.setText(text);
    }

    /** 刷新底部编辑器信息条；只读取当前状态，不触发任何编辑或渲染。 */
    private void refreshInfo() {
        AssetIndex current = index;
        if (current == null) {
            infoProject.setText("未选择项目");
            infoProject.setToolTipText(null);
        } else {
            Path root = current.root;
            Path name = root.getFileName();
            infoProject.setText(name == null ? root.toString() : name.toString());
            infoProject.setToolTipText(root.toString());
        }
        if (loading) {
            infoLayout.setText("加载中…");
            infoLayout.setToolTipText(null);
        } else if (file == null) {
            infoLayout.setText("未打开");
            infoLayout.setToolTipText(null);
        } else if (file.path == null) {
            infoLayout.setText("空白画布");
            infoLayout.setToolTipText(null);
        } else {
            infoLayout.setText(file.path.getFileName().toString());
            infoLayout.setToolTipText(file.path.toString());
        }
        PreviewScene scene = board.scene;
        LayoutDocument doc = scene == null ? null : scene.doc;
        if (doc == null) {
            infoCanvas.setText("—");
            infoCanvas.setToolTipText(null);
            infoSelection.setText("未选中");
            infoSelection.setForeground(DIM);
            infoSelection.setToolTipText(null);
            infoNodes.setText("0");
            infoState.setText(loading ? "加载中" : "就绪");
            infoState.setForeground(loading ? GOLD : DIM);
            return;
        }
        boolean preview = board.device != null;
        infoCanvas.setText((int) doc.width + " × " + (int) doc.height + (preview ? "    ·    预览 " + board.device : ""));
        infoCanvas.setToolTipText(preview ? "分辨率预览  " + board.device : "画布尺寸 " + (int) doc.width + " × " + (int) doc.height);
        Node selected = board.selected;
        float[] box = null;
        if (board.multi.size() <= 1 && selected != null && selected != doc.root) {
            com.badlogic.gdx.scenes.scene2d.Actor actor = scene.actors.get(selected);
            if (actor != null) box = new float[]{actor.getX(), actor.getY(), actor.getWidth(), actor.getHeight()};
        }
        infoSelection.setText(selectionInfo(selected, doc.root, board.multi.size(), doc.width, doc.height, box));
        boolean picked = board.multi.size() > 1 || (selected != null && selected != doc.root);
        infoSelection.setForeground(picked ? MINT : DIM);
        infoSelection.setToolTipText(selected == null ? null : selected.kind() + (selected.name.isEmpty() ? "" : "  " + selected.name));
        infoNodes.setText(String.valueOf(paths.size()));
        if (loading) {
            infoState.setText("加载中");
            infoState.setForeground(GOLD);
        } else if (board.history.dirty() || file == null || file.path == null) {
            infoState.setText("未保存");
            infoState.setForeground(GOLD);
        } else {
            infoState.setText("已保存");
            infoState.setForeground(MINT);
        }
    }

    private void updateHistory() {
        boolean dirty = board.history.dirty();
        undo.setEnabled(board.history.canUndo());
        redo.setEnabled(board.history.canRedo());
        undo.setForeground(undo.isEnabled() ? TEXT : DIM);
        redo.setForeground(redo.isEnabled() ? TEXT : DIM);
        save.setForeground(dirty ? GOLD : MINT);
        if (file != null) {
            LayoutDocument doc = board.scene.doc;
            // 根节点 Size 变化（属性面板改画布尺寸或撤销 / 重做）后同步文档尺寸并重新适配视图
            boolean resized = doc.syncSize();
            if (resized && com.badlogic.gdx.Gdx.graphics != null) board.fit();
            String name = file.path == null ? "空白画布" : file.path.getFileName().toString();
            title.setText((dirty ? "*  " : "") + name + "    /    " + (int) doc.width + " × " + (int) doc.height);
            if (board.device != null) title.setText("预览  ·  " + board.device);
            setTitle((dirty ? "* " : "") + name + "  ·  Scene2D Layout Studio");
        }
        refreshInfo();
    }

    private void step(boolean forward) {
        if (loading || file == null) return;
        board.finish(false);
        if (!properties.apply()) return;
        if (forward ? !board.history.canRedo() : !board.history.canUndo()) return;
        Node node = board.history.step(forward);
        rebuild(node);
        updateHistory();
        message((forward ? "已重做   " : "已撤销   ") + node);
    }

    private void exportAtlas() {
        if (!ready()) return;
        String name = file.path == null ? "Layout.json" : file.path.getFileName().toString();
        Path root = file.path == null ? board.scene.base : file.path.getParent();
        java.io.File picked = Dialogs.saveFile(this, "导出合图 · 输入新目录名，保留原布局", root.toFile(),
                root.resolve(name.replaceFirst("(?i)[.]json$", "") + "_packed").toFile(), null, "导出到新目录");
        if (picked == null) return;
        Path folder = picked.toPath().toAbsolutePath().normalize();
        if (Files.exists(folder)) {
            warning("请输入新目录名，已有文件和目录不会覆盖");
            return;
        }
        byte[] copy;
        try {
            copy = file.encode(folder);
        } catch (RuntimeException ex) {
            warning("请在与资源相同的磁盘导出    " + ex.getMessage());
            return;
        }
        message("正在打包当前布局的单图…");
        new SwingWorker<Integer, Void>() {
            protected Integer doInBackground() throws Exception {
                return AtlasExport.write(copy, folder, name);
            }

            protected void done() {
                try {
                    message("已打包 " + get() + " 张单图    " + folder.resolve(name));
                } catch (Exception ex) {
                    warning("合图导出失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private boolean save(boolean as) {
        if (loading || file == null) return false;
        board.finish(true);
        if (!properties.apply()) return false;
        Path target = file.path;
        if (target == null || as) {
            Path dir = target == null ? (index == null ? board.scene.base : layouts.directory()) : target.getParent();
            java.io.File picked = Dialogs.saveFile(this, as ? "另存为" : "保存布局", dir.toFile(),
                    dir.resolve(target == null ? "Layout.json" : "Copy_" + target.getFileName()).toFile(),
                    new javax.swing.filechooser.FileNameExtensionFilter("Cocos JSON", "json"), "保存");
            if (picked == null) return false;
            target = picked.toPath().toAbsolutePath().normalize();
            if (!target.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                target = target.resolveSibling(target.getFileName() + ".json");
        }
        try {
            boolean exists = Files.exists(target);
            boolean same = target.equals(file.path);
            if ((same && file.externalChange()) || (!same && exists)) {
                String question = same ? "文件在编辑器外已更改或被删除。仍要写入？" : "目标已存在。确认覆盖？";
                if (!Dialogs.confirm(this, "确认保存", question + "\n" + target, "写入", true)) return false;
            }
            file.save(target, exists);
            board.history.markSaved();
            registerLayout(target);
            updateHistory();
            message("已保存    " + target);
            return true;
        } catch (Exception ex) {
            warning("保存失败   " + ex.getMessage());
            return false;
        }
    }

    private boolean discard() {
        board.finish(true);
        if (!properties.apply()) return false;
        if (!board.history.dirty()) return true;
        String[] options = {"保存", "放弃修改", "取消"};
        int choice = Dialogs.choose(this, "布局编辑", "当前布局有未保存的修改。", options, 0, true);
        return choice == 1 || (choice == 0 && save(false));
    }

    private void project(Path path, Path file) {
        if (loading || !discard()) return;
        scanProject(path, file);
    }

    private void scanProject(Path path, Path file) {
        scanProject(path, file, null);
    }

    private void scanProject(Path path, Path file, Path newDirectory) {
        board.blocked = loading = true;
        message("正在扫描 " + path);
        new SwingWorker<AssetIndex, Void>() {
            protected AssetIndex doInBackground() throws Exception {
                return new AssetIndex(path);
            }

            protected void done() {
                try {
                    AssetIndex next = get();
                    load(file, next, newDirectory);
                } catch (Exception ex) {
                    error(ex.toString());
                }
            }
        }.execute();
    }

    private void open(Path file) {
        if (loading) return;
        if (!discard()) {
            board.blocked = loading = true;
            layouts.reveal(this.file == null ? null : this.file.path);
            board.blocked = loading = false;
            return;
        }
        board.blocked = loading = true;
        load(file, index);
    }

    private void load(Path file, AssetIndex next) {
        load(file, next, null);
    }

    private void load(Path file, AssetIndex next, Path newDirectory) {
        try {
            LayoutDocument doc = file == null ? LayoutDocument.blank() : LayoutDocument.read(file);
            Path base = file == null ? (next == null ? Paths.get(".").toAbsolutePath() :
                                        Files.isDirectory(next.root.resolve("cocos")) ? next.root.resolve("cocos") : next.root) : doc.resourceBase();
            message("正在加载画布…");
            board.open(doc, base, () -> {
                if (next != index) {
                    index = next;
                    Path folder = index.root.endsWith("assets") && index.root.getParent() != null ? index.root.getParent() : index.root;
                    project.setText(folder.getFileName() + "    /    " + index.layouts.size() + " 个布局");
                    project.setToolTipText(index.root.toString());
                    library.open(index);
                    filter.setText("");
                    refreshFiles();
                }
                if (index != null && file != null) registerLayout(file);
                else layouts.reveal(newDirectory);
                this.file = new LayoutFile(doc, base);
                locked.clear();
                menuNode = null;
                board.blocked = loading = false;
                updateHistory();
                rebuild(doc.root);
                problems.setVisible(!board.scene.warnings.isEmpty());
                problems.setText("资源提示  " + board.scene.warnings.size());
                if (!board.scene.missingFonts.isEmpty())
                    warning("有 " + board.scene.missingFonts.size()
                            + " 个位图字体缺失，已用默认字体显示    ·    选中对应文字后在右侧「字体」中重新选择");
                else
                    message((file == null ? "选中布局，或双击右侧图片放入画布" : file.toString()));
            });
        } catch (Exception e) {
            error(e.toString());
        }
    }

    private boolean confirmRename(String name) {
        if (index == null || index.sources.references(name).isEmpty()) return true;
        return Dialogs.confirm(this, "检查名称引用",
                "项目中有 findActor 调用使用「" + name + "」，改名不会修改 Java 代码。继续？",
                AuditReport.page(index.sources.references(name)), "继续", true);
    }

    private boolean ready() {
        if (loading || file == null) return false;
        board.finish(true);
        return properties.apply();
    }

    private void audit() {
        if (!ready()) return;
        AssetIndex project = index;
        PreviewScene scene = board.scene;
        String json = scene.doc.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
        String selected = board.selected == null ? "" : board.selected.name;
        Map<String, String> renamed = new LinkedHashMap<>();
        Prefab.walk(scene.doc.root, n -> {
            if (!n.name.equals(n.originalName)) renamed.put(n.originalName, n.name);
        });
        List<Path> layouts = new ArrayList<>();
        if (index != null) for (Path relative : index.layouts) {
            Path path = index.root.resolve(relative);
            if (!path.equals(file.path)) layouts.add(path);
        }
        message("正在检查当前布局并扫描 Java 引用…");
        check.setEnabled(false);
        new SwingWorker<AuditReport, Void>() {
            protected AuditReport doInBackground() throws Exception {
                return new AuditReport(project == null ? null : project.projectRoot(), scene.base, json, selected, renamed, layouts);
            }

            protected void done() {
                check.setEnabled(true);
                if (board.scene != scene || loading) return;
                try {
                    AuditReport report = get();
                    if (project != null) project.sources = report.sources;
                    message("检查完成    " + report.audit.issues.size() + " 个资源问题");
                    Dialogs.showContent(LayoutStudio.this, "布局检查", "点击检查时的快照", report.tabs(), "关闭");
                } catch (Exception ex) {
                    warning("检查失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void prefab(boolean saveComponent) {
        if (!ready()) return;
        Node selected = board.selected;
        if (selected == null || board.multi.size() > 1) {
            warning("请选择单个节点，多选内容可先分组");
            return;
        }
        if (saveComponent && selected.parent == null) {
            warning("请选中画布下的组或单个节点");
            return;
        }
        Path root = index == null ? (file.path == null ? board.scene.base : file.path.getParent()) : index.projectRoot();
        Path folder = root.resolve("layout-prefabs");
        javax.swing.filechooser.FileFilter prefabFilter =
                new javax.swing.filechooser.FileNameExtensionFilter("布局预制体 (*.prefab)", "prefab");
        if (saveComponent) {
            try {
                Files.createDirectories(folder);
            } catch (java.io.IOException ex) {
                warning(ex.getMessage());
                return;
            }
            java.io.File picked = Dialogs.saveFile(this, "保存预制体", folder.toFile(),
                    folder.resolve(selected.name.replaceAll("[^\\p{L}\\p{N}_-]", "_") + ".prefab").toFile(),
                    prefabFilter, "保存");
            if (picked == null) return;
            Path path = picked.toPath().toAbsolutePath().normalize();
            if (!path.toString().endsWith(".prefab"))
                path = path.resolveSibling(path.getFileName() + ".prefab");
            boolean replace = Files.exists(path);
            if (replace && !Dialogs.confirm(this, "保存预制体", "覆盖 " + path + "？", "覆盖", true))
                return;
            try {
                Prefab.save(selected, board.scene.base, path, replace);
                message("已保存预制体    " + path);
            } catch (Exception ex) {
                warning("保存预制体失败    " + ex.getMessage());
            }
            return;
        }
        java.io.File picked = Dialogs.openFile(this, "插入预制体",
                (Files.isDirectory(folder) ? folder : root).toFile(), prefabFilter);
        if (picked == null) return;
        Path path = picked.toPath();
        Node target = selected;
        while (target != null && (!"Group".equals(target.kind()) ||
                !(board.scene.actors.get(target) instanceof com.badlogic.gdx.scenes.scene2d.Group)))
            target = target.parent;
        if (target == null) target = board.scene.doc.root;
        Node parent = target;
        PreviewScene scene = board.scene;
        board.enqueue(() -> {
            if (board.scene != scene || board.blocked || !scene.actors.containsKey(parent)) return;
            try {
                Node copy = scene.instantiate(path, parent);
                board.history.insert(scene, copy);
                updateHistory();
                rebuild(copy);
                problems.setVisible(!scene.warnings.isEmpty());
                problems.setText("资源提示  " + scene.warnings.size());
                message("已插入独立副本    " + copy + "    →    " + parent);
            } catch (Exception ex) {
                warning("插入预制体失败    " + ex.getMessage());
            }
        });
    }

    private void resolution() {
        if (!ready()) return;
        DeviceFrame d = board.device;
        JSpinner width = Style.spinner(new SpinnerNumberModel(d == null ? 1080 : d.width, 1, 16384, 1));
        JSpinner height = Style.spinner(new SpinnerNumberModel(d == null ? 1920 : d.height, 1, 16384, 1));
        ((JSpinner.DefaultEditor) width.getEditor()).getTextField().enableInputMethods(false);
        ((JSpinner.DefaultEditor) height.getEditor()).getTextField().enableInputMethods(false);
        width.setPreferredSize(new Dimension(96, 30));
        height.setPreferredSize(new Dimension(96, 30));
        JComboBox<String> sizes = Style.combo();
        for (String preset : new String[]{"自定义", "720 × 1280", "1080 × 1920", "1080 × 2400", "1536 × 2048", "1920 × 1080"})
            sizes.addItem(preset);
        sizes.setPreferredSize(new Dimension(220, 30));
        sizes.addActionListener(e -> {
            if (sizes.getSelectedIndex() == 0) return;
            String[] pair = sizes.getSelectedItem().toString().split(" × ");
            width.setValue(Integer.valueOf(pair[0]));
            height.setValue(Integer.valueOf(pair[1]));
        });
        JComboBox<String> mode = Style.combo();
        for (String item : new String[]{"Extend   扩展视野", "Fit   完整留边", "Fill   铺满裁切"}) mode.addItem(item);
        if (d != null) mode.setSelectedIndex(d.mode.ordinal());
        mode.setPreferredSize(new Dimension(220, 30));
        JPanel form = Dialogs.column(
                Dialogs.labeled("预设尺寸", sizes),
                Dialogs.labeled("画布尺寸", Style.row(width, Style.label("×", BODY, DIM), height,
                        Style.label("像素", SMALL, DIM))),
                Dialogs.labeled("预览模式", mode));
        String[] options = {"预览", "返回编辑", "取消"};
        int result = Dialogs.choose(this, "分辨率预览", "预览按设计中心对齐，保留原始布局尺寸。", form, options, 0);
        // 模态弹窗关闭后把焦点还给 GL 画布，避免画布收不到鼠标/键盘事件
        EventQueue.invokeLater(() -> gl.getCanvas().requestFocus());
        // 取消 / 关闭(✕、Esc) / 返回编辑：一律退回编辑模式。
        // 之前取消/关闭直接 return 导致停留在预览模式，画布禁止拖动，表现为"点不了节点"。
        if (result != 0) {
            if (board.device != null) {
                board.device = null;
                board.fit();
                updateHistory();
            }
            message("已返回编辑模式    ·    现在可以正常选中和拖动节点");
            return;
        }
        try {
            width.commitEdit();
            height.commitEdit();
        } catch (java.text.ParseException ex) {
            warning("请输入 1 至 16384 之间的整数");
            return;
        }
        board.device = new DeviceFrame((Integer) width.getValue(), (Integer) height.getValue(), DeviceFrame.Mode.values()[mode.getSelectedIndex()]);
        board.fit();
        updateHistory();
        message("分辨率预览    " + board.device + "    ·    可正常点选和拖动节点；关闭弹窗或再点分辨率选「返回编辑」即可退出预览");
    }

    private void arrange(int mode) {
        if (loading || file == null || !properties.apply()) return;
        board.finish(true);
        try {
            Arrange arrange = new Arrange(board.scene, board.multi);
            if (mode < 0) {
                Node group = arrange.group(board.history);
                rebuild(group);
                message("已分组    " + group + "    ·    原节点保留名称，父节点已变化");
            } else {
                arrange.align(board.history, mode);
                properties.refresh();
                message(Arrange.commands[mode] + "    ·    " + arrange.nodes.size() + " 个节点");
            }
            updateHistory();
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
        }
    }

    /** 包裹：让选中的分组重新收紧到全部子节点的范围，子节点在画布上的位置保持不变。 */
    private void wrapGroup() {
        if (loading || file == null || !properties.apply()) return;
        board.finish(true);
        Node lead = board.selected;
        if (lead == null || board.scene == null) {
            warning("请先选中要包裹的分组（Group 节点）");
            return;
        }
        Set<Node> selection = new LinkedHashSet<>(board.multi);
        selection.add(lead);
        try {
            List<Node> changed = Arrange.wrap(board.scene, board.history, selection, lead);
            if (changed.isEmpty()) {
                message("分组已紧贴子节点，无需调整    " + lead);
                return;
            }
            properties.refresh();
            updateHistory();
            Node first = changed.get(0);
            message(changed.size() == 1
                    ? "已重新包裹    " + first + "    ·    子节点 " + first.children.size() + " 个，位置保持不变"
                    : "已重新包裹    " + changed.size() + " 个分组    ·    子节点位置保持不变");
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
        }
    }

    private void focusNode() {
        if (ready()) board.focusSelection();
    }

    private void restoreSize() {
        if (!ready()) return;
        PreviewScene current = board.scene;
        Node n = board.selected;
        board.enqueue(() -> {
            if (board.scene != current || board.selected != n || board.blocked) return;
            try {
                Artwork.originalSize(current, board.history, n);
                board.committed.run();
                message("已恢复图片原始尺寸和 1 倍缩放，锚点位置保持不变");
            } catch (RuntimeException ex) {
                warning("恢复失败    " + ex.getMessage());
            }
        });
    }

    private void ninePatch() {
        if (loading || file == null || !properties.apply()) return;
        board.finish(true);
        try {
            Artwork.editPatch(this, board.scene, board.history, board.selected);
            board.committed.run();
        } catch (RuntimeException ex) {
            warning("九宫格    " + ex.getMessage());
        }
    }

    /** 动画设置：编辑当前节点的动画方案，保存写入节点 JSON 并导出 Java Action 代码。 */
    private void animation() {
        if (loading || file == null || !properties.apply()) return;
        board.finish(true);
        Node node = board.selected;
        if (node == null || node.parent == null) {
            warning("请先选中画布中的节点");
            return;
        }
        if (board.multi.size() > 1) {
            warning("请选择单个节点设置动画，多选可先分组");
            return;
        }
        com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene == null ? null : board.scene.actors.get(node);
        if (actor == null) {
            warning("当前节点尚未生成预览，无法设置动画");
            return;
        }
        LayoutAnim.Initial initial = new LayoutAnim.Initial(new Pose(node, actor));
        List<LayoutAnim.Clip> clips = LayoutAnim.read(node.data);
        AnimationEditor editor = new AnimationEditor(node.name, initial, clips);
        JDialog dialog = new JDialog(this, "动画 · " + node, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        editor.close = dialog::dispose;
        editor.apply = result -> {
            if (saveAnimations(node, result)) dialog.dispose();
        };
        dialog.setContentPane(editor);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setVisible(true);
        // 模态弹窗关闭后把焦点还给 GL 画布，避免画布收不到鼠标/键盘事件
        EventQueue.invokeLater(() -> gl.getCanvas().requestFocus());
    }

    /** 把动画方案写入节点 JSON 的 LayoutAnimations 字段并接入撤销 / 重做。 */
    private boolean saveAnimations(Node node, List<LayoutAnim.Clip> clips) {
        String error = LayoutAnim.validate(clips);
        if (error != null) {
            warning("动画    " + error);
            return false;
        }
        boolean changed = LayoutAnim.apply(node, board.history, clips);
        if (changed) {
            updateHistory();
            message("已保存动画    " + node + "    ·    " + clips.size() + " 个方案");
        } else {
            message("动画没有变化");
        }
        return true;
    }

    private void place(AssetIndex.Art art, Point drop) {
        if (loading || file == null) return;
        // 从资源库拖 .fnt 到画布上已有的文字，或双击 .fnt 且选中文字：直接更换字体
        if (art != null && art.font()) {
            Node target = drop != null ? board.labelAt(drop) : selectedLabel();
            if (target != null) {
                switchFont(target, art.file, art.title());
                return;
            }
        }
        // 从资源库拖纹理到画布上已有的图片，或双击图片且选中图片：直接更换纹理
        if (art != null && art.texture()) {
            Node target = drop != null ? board.imageAt(drop) : selectedImage();
            if (target != null) {
                switchTexture(target, art);
                return;
            }
        }
        if (!properties.apply()) return;
        board.finish(true);
        if (board.device != null) {
            warning("请在分辨率中返回编辑再添加节点");
            return;
        }
        board.insert(art, drop, node -> {
            updateHistory();
            rebuild(node);
            message("已添加 " + node + " 到 " + node.parent);
        });
    }

    private Node selectedLabel() {
        return board.scene != null && board.scene.actors.get(board.selected)
                instanceof com.badlogic.gdx.scenes.scene2d.ui.Label ? board.selected : null;
    }

    private Node selectedImage() {
        return Artwork.replaceable(board.scene, board.selected) ? board.selected : null;
    }

    /** 属性面板下拉框切换字体：把相对 base 的路径还原为绝对路径。 */
    private void changeFont(String relative) {
        if (board.scene == null) return;
        switchFont(board.selected, board.scene.base.resolve(relative), relative);
    }

    /** 属性面板字体行接受从资源库拖上来的 .fnt。 */
    private void dropFont(AssetIndex.Art art) {
        if (art == null || !art.font() || board.scene == null) return;
        String relative = board.scene.base.relativize(art.file).toString().replace('\\', '/');
        switchFont(board.selected, art.file, relative);
    }

    /** 属性面板纹理下拉框选择纹理：把资源对象交给统一切换链路。 */
    private void changeTexture(AssetIndex.Art art) {
        if (art == null || !art.texture() || board.scene == null) return;
        switchTexture(board.selected, art);
    }

    /** 属性面板纹理行接受从资源库拖上来的图片 / 合图子图。 */
    private void dropTexture(AssetIndex.Art art) {
        if (art == null || !art.texture() || board.scene == null) return;
        switchTexture(board.selected, art);
    }

    /**
     * 下拉选择、双击、拖放三条入口共用的字体切换：先提交未落盘的属性编辑，
     * 再在 GL 线程复用 Artwork.replaceFont 的 History 撤销链路，并即时刷新预览。
     */
    private void switchFont(Node label, Path absolute, String display) {
        if (loading || file == null || !properties.apply()) return;
        if (label == null || absolute == null || board.scene == null
                || !(board.scene.actors.get(label) instanceof com.badlogic.gdx.scenes.scene2d.ui.Label)) return;
        if (label != board.selected && paths.containsKey(label)) select(label);
        PreviewScene current = board.scene;
        board.finish(true);
        board.enqueue(() -> {
            if (board.scene != current || board.blocked) return;
            try {
                Artwork.replaceFont(current, board.history, label, absolute);
                board.committed.run();
                message("已切换字体    " + display);
            } catch (RuntimeException ex) {
                warning("切换字体    " + ex.getMessage());
            }
        });
    }

    /**
     * 下拉选择、双击、拖放三条入口共用的纹理切换：先提交未落盘的属性编辑，
     * 再在 GL 线程复用 Artwork.replaceTexture 的 History 撤销链路，并即时刷新预览。
     */
    private void switchTexture(Node image, AssetIndex.Art art) {
        if (loading || file == null || !properties.apply()) return;
        if (image == null || art == null || !art.texture() || board.scene == null
                || !Artwork.replaceable(board.scene, image)) return;
        if (image != board.selected && paths.containsKey(image)) select(image);
        PreviewScene current = board.scene;
        board.finish(true);
        board.enqueue(() -> {
            if (board.scene != current || board.blocked) return;
            try {
                Artwork.replaceTexture(current, board.history, image, art);
                board.committed.run();
                message("已切换纹理    " + art.title()
                        + (art.region == null ? "" : "    ·    " + art.file.getFileName()));
            } catch (RuntimeException ex) {
                warning("切换纹理    " + ex.getMessage());
            }
        });
    }

    private void rebuild(Node selected) {
        boolean firstView = !paths.containsKey(board.scene.doc.root);
        Set<Node> expanded = new HashSet<>();
        for (Map.Entry<Node, TreePath> entry : paths.entrySet())
            if (tree.isExpanded(entry.getValue())) expanded.add(entry.getKey());
        paths.clear();
        tree.setModel(new DefaultTreeModel(branch(board.scene.doc.root, null)));
        tree.expandRow(0);
        if (firstView && board.scene.doc.root.children.size() == 1) tree.expandRow(1);
        for (Node node : expanded) if (paths.containsKey(node)) tree.expandPath(paths.get(node));
        count.setText(paths.size() + " 节点");
        select(selected);
        refreshInfo();
    }

    private DefaultMutableTreeNode branch(Node node, TreePath parent) {
        DefaultMutableTreeNode branch = new DefaultMutableTreeNode(node);
        TreePath path = parent == null ? new TreePath(branch) : parent.pathByAddingChild(branch);
        paths.put(node, path);
        for (Node child : LayerOrder.displayed(board.scene, node)) branch.add(branch(child, path));
        return branch;
    }

    private void select(Node node) {
        if (node != null && locked.contains(node)) return;
        board.selected = node;
        TreePath path = paths.get(node);
        if (tree.getSelectionCount() != 1 || !path.equals(tree.getSelectionPath())) {
            tree.setSelectionPath(path);
            tree.scrollPathToVisible(path);
            return;
        }
        properties.refresh();
        refreshInfo();
    }

    private void warning(String text) {
        message(text);
        status.setForeground(GOLD);
    }

    private void message(String text) {
        status.setText(text);
        status.setForeground(DIM);
        status.setToolTipText(" " + text);
    }

    private void error(String text) {
        board.blocked = loading = false;
        if (board.scene != null) properties.refresh();
        layouts.reveal(file == null ? null : file.path);
        message("加载失败    " + text);
        status.setForeground(GOLD);
        refreshInfo();
    }

    private void warnings() {
        JScrollPane page = AuditReport.page(board.scene.warnings);
        page.setPreferredSize(new Dimension(680, 320));
        page.getVerticalScrollBar().setUnitIncrement(20);
        Dialogs.showContent(this, "资源提示", "当前布局的资源引用问题", page, "关闭");
    }

}

package com.kw.gdx.layout;
import com.kw.gdx.layout.edit.LayerOrder.Move;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.divider;
import static com.kw.gdx.layout.ui.Style.field;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.panel;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.row;
import static com.kw.gdx.layout.ui.Style.scroll;

import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.animation.AnimationEditor;
import com.kw.gdx.layout.animation.AnimationPreviewDialog;
import com.kw.gdx.layout.asset.ImageMove;
import com.kw.gdx.layout.asset.AtlasMove;
import com.kw.gdx.layout.asset.AtlasRemoval;
import com.kw.gdx.layout.asset.AssetRename;
import com.kw.gdx.layout.util.EditorSettings;
import com.kw.gdx.layout.asset.ProjectDeletion;
import com.kw.gdx.layout.asset.TrashEntry;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.asset.AssetFolders;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasExport;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ImageImport;
import com.kw.gdx.layout.asset.ResourceReferences;
import com.kw.gdx.layout.asset.NodeTarget;
import com.kw.gdx.layout.asset.NodeSearch;
import com.kw.gdx.layout.ui.NodeFinder;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.DeviceFrame;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.canvas.Ruler;
import com.kw.gdx.layout.canvas.SceneTree;
import com.kw.gdx.layout.codegen.CodeDialog;
import com.kw.gdx.layout.codegen.LayoutCodeGen;
import com.kw.gdx.layout.codegen.EventDialog;
import com.kw.gdx.layout.ui.InteractionDialog;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.edit.Arrange;
import com.kw.gdx.layout.edit.LayerOrder;
import com.kw.gdx.layout.edit.PropertyClipboard;
import com.kw.gdx.layout.edit.Reparent;
import com.kw.gdx.layout.io.CsdFormat;
import com.kw.gdx.layout.io.CsdProject;
import com.kw.gdx.layout.io.FinalExport;
import com.kw.gdx.layout.io.NinePatchShrinkDialog;
import com.kw.gdx.layout.io.PsBatch;
import com.kw.gdx.layout.io.PsdFormat;
import com.kw.gdx.layout.io.SlicedImportFormat;
import com.kw.gdx.layout.ui.AuditReport;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.GuideDialog;
import com.kw.gdx.layout.ui.LayoutBrowser;
import com.kw.gdx.layout.ui.LayoutTabs;
import com.kw.gdx.layout.ui.Library;
import com.kw.gdx.layout.ui.PropertiesPanel;
import com.kw.gdx.layout.ui.RuntimePanel;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.ui.ToolRow;
import com.kw.gdx.layout.ui.WelcomePanel;
import com.kw.gdx.layout.util.LayoutWatch;
import com.kw.gdx.layout.util.ImeGuard;
import com.kw.gdx.layout.util.RecentProjects;
import com.kw.gdx.layout.util.RecoveryDraft;
import com.kw.gdx.layout.util.SystemFiles;




import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.backends.lwjgl.LwjglCanvas;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.CardLayout;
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
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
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

/**
 * 编辑器顶层主窗口：组合项目首页、布局树、场景树、属性面板、资源面板和唯一的 LWJGL 画布；负责项目打开 / 刷新、布局编辑与保存、拖放插入、撤销重做、导入导出、九宫格、动画和代
 * 码生成等完整流程。
 */
public final class LayoutStudio extends JFrame {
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
    private final PropertyClipboard clipboard = new PropertyClipboard();
    private final Prefab.Clipboard copiedNodes = new Prefab.Clipboard();
    private final LwjglCanvas gl;
    private final Library library;
    private final Board board = new Board(this::select, this::error, this::zoomChanged);
    private final LayoutBrowser layouts = new LayoutBrowser(path -> {
        if (!this.welcomeShown && (this.file == null || !path.equals(this.file.path))) open(path);
    }, () -> this.loading);
    private final SceneTree tree = new SceneTree(this::focusNode);
    private final JButton backToLayout = button("返回布局", this::leaveGroup);
    private final JLabel sceneTitle = label("场景树", BOLD, TEXT);
    private String lastNodeQuery = "";
    private final PropertiesPanel properties = new PropertiesPanel(board, this::warning);
    private final JButton undo = button("撤销", () -> step(false)), redo = button("重做", () -> step(true));
    private final JButton save = button("保存", () -> save(false));
    private final JButton check = button("检查", this::audit);
    private final JButton problems = button("资源提示", this::warnings);
    private RuntimePanel runtime;
    private AssetIndex index;
    private boolean loading;
    private LayoutFile file;
    private final List<LayoutTab> tabs = new ArrayList<>();
    private final LayoutTabs<LayoutTab> tabBar = new LayoutTabs<>(this::activateTab, this::closeTab, () -> reloadTab(false));
    private LayoutTab activeTab, switchingTo, pendingTab;
    private int untitledCount;
    private boolean checkingDisk, switching;
    private final javax.swing.Timer diskTimer = new javax.swing.Timer(2000, e -> checkDisk());
    // Swing 默认用 Ctrl+Tab 切换焦点，早于窗口快捷键处理。仅在本窗口的 Swing 控件内接管。
    private final java.awt.KeyEventDispatcher tabKeys = e -> {
        if (e.getID() != java.awt.event.KeyEvent.KEY_PRESSED || e.getKeyCode() != java.awt.event.KeyEvent.VK_TAB
                || !e.isControlDown() || e.isAltDown() || !(e.getComponent() instanceof JComponent)
                || SwingUtilities.getWindowAncestor(e.getComponent()) != this || tabs.size() < 2
                || this.welcomeShown) return false;
        cycleTab(e.isShiftDown() ? -1 : 1);
        return true;
    };
    private final javax.swing.Timer draftTimer = new javax.swing.Timer(15000, e -> captureDraft());
    private RecoveryDraft restoring;
    /** 最近打开的项目，启动时只读本机记录，不扫描任何目录。 */
    private final RecentProjects recent;
    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final WelcomePanel welcome;
    /** 当前显示的是启动首页（欢迎页）还是编辑器。 */
    private boolean welcomeShown;
    /** 动画预览弹窗（Spine / 粒子，离屏渲染到编辑器唯一 GL 上下文）。 */
    private AnimationPreviewDialog animationPreview;

    private LayoutStudio(RecentProjects recent) {
        super("Scene2D Layout Studio");
        java.awt.Image icon = LayoutStudio.class.getResource("layout-studio.png") == null
                ? null : Toolkit.getDefaultToolkit().getImage(LayoutStudio.class.getResource("layout-studio.png"));
        if (icon != null) setIconImage(icon);
        this.recent = recent;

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
        board.marquee = this::selectMany;
        board.overlap = nodes -> chooseOverlap(canvas, nodes);
        board.duplicate = this::duplicateSelection;

        board.toggle = node -> {
            TreePath path = paths.get(node);
            if (board.selected == board.editRoot()) {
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
        properties.textureLocate = this::locateTexture;
        properties.codeGenToggle = this::toggleCodeGen;
        properties.restore.addActionListener(e -> restoreSize());
        board.locked = node -> locked.contains(node);
        board.live = () -> {
            properties.refreshGeometry();
            if (board.scene != null) refreshSelectionInfo(board.scene.doc);
        };
        board.validate = properties::apply;
        board.committed = () -> {
            properties.refresh();
            DefaultMutableTreeNode current = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (current != null) ((DefaultTreeModel) tree.getModel()).nodeChanged(current);
            updateHistory();
        };
        board.shortcut = key -> {
            if (key == com.badlogic.gdx.Input.Keys.F6) EventQueue.invokeLater(this::interactionPreview);
            if (key == com.badlogic.gdx.Input.Keys.ESCAPE) leaveGroup();
            if (key == com.badlogic.gdx.Input.Keys.ENTER) enterGroup(board.selected);
            if (key == com.badlogic.gdx.Input.Keys.F) {
                boolean global = com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                        || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT);
                EventQueue.invokeLater(() -> findNodes(global));
            }
            if (key == com.badlogic.gdx.Input.Keys.FORWARD_DEL) deleteFromKeyboard();
            if (key == com.badlogic.gdx.Input.Keys.G) arrange(-1);
            if (key == com.badlogic.gdx.Input.Keys.D) duplicateFromKeyboard();
            if (key == com.badlogic.gdx.Input.Keys.C) nodeShortcut(false);
            if (key == com.badlogic.gdx.Input.Keys.V) nodeShortcut(true);
            if (key == com.badlogic.gdx.Input.Keys.W) EventQueue.invokeLater(() -> closeTab(activeTab));
            if (key == com.badlogic.gdx.Input.Keys.PAGE_DOWN) cycleTab(1);
            if (key == com.badlogic.gdx.Input.Keys.PAGE_UP) cycleTab(-1);
            if (key == com.badlogic.gdx.Input.Keys.R) EventQueue.invokeLater(() -> reloadTab(false));
            if (key == com.badlogic.gdx.Input.Keys.TAB) cycleTab(com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT) ? -1 : 1);
            if (key == com.badlogic.gdx.Input.Keys.S) {
                boolean as = com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                        || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT);
                boolean all = com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.ALT_LEFT)
                        || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.ALT_RIGHT);
                EventQueue.invokeLater(() -> { if (all) saveAll(); else save(as); });
            }
            if (key == com.badlogic.gdx.Input.Keys.Z) step(false);
            if (key == com.badlogic.gdx.Input.Keys.Y) step(true);
        };
        shortcut("control G", () -> arrange(-1));
        shortcut("control F", () -> findNodes(false));
        shortcut("control shift F", () -> findNodes(true));
        shortcut("control ENTER", () -> enterGroup(board.selected));
        shortcut("ESCAPE", this::leaveGroup);
        shortcut("control D", this::duplicateFromKeyboard);
        shortcut("control C", () -> nodeShortcut(false));
        shortcut("control V", () -> nodeShortcut(true));
        shortcut("control W", () -> closeTab(activeTab));
        shortcut("control R", () -> reloadTab(false));
        shortcut("control alt S", this::saveAll);
        shortcut("control PAGE_DOWN", () -> cycleTab(1));
        shortcut("control PAGE_UP", () -> cycleTab(-1));
        shortcut("F5", this::refreshProject);
        shortcut("F6", this::interactionPreview);
        shortcut("DELETE", this::deleteFromKeyboard);
        shortcut("control S", () -> save(false));
        shortcut("control shift S", () -> save(true));
        shortcut("control Z", () -> step(false));
        shortcut("control Y", () -> step(true));
        updateHistory();
        library = new Library(canvas, this::place, this::message, this::createAtlas, this::addSingleToAtlas,
                this::removeFromAtlas, this::newFolder, this::deleteFolder,
                new Library.ImageDrop() {
                    @Override
                    public void canvas(List<Path> files, Point drop, Path folder) {
                        dropImagesOnCanvas(files, drop, folder);
                    }

                    @Override
                    public void atlas(java.util.List<Path> files, Path target) {
                        dropImagesIntoAtlas(files, target);
                    }

                    @Override
                    public void folder(java.util.List<Path> files, Path folder) {
                        dropImagesIntoFolder(files, folder);
                    }
                }, this::deleteResourceFile, this::renameAssetFolder, this::ninePatchExport);
        library.findReferences = this::findReferences;
        library.batchReplace = this::batchReplace;
        library.syncAtlas = manifest -> replaceImages(null, manifest);
        library.addManyToAtlas = this::addImagesToAtlas;
        library.moveAtlas = this::moveAtlas;
        library.moveImages = this::moveImages;

        JPanel main = panel(BACK, 1);

        //top bar
        JPanel bar = panel(PANEL, 6);
        bar.setBorder(new EmptyBorder(8, 8, 8, 10));
        //editor name
        JLabel brand = label("◆  Layout Studio", BOLD, MINT);
        brand.setBorder(new EmptyBorder(0, 4, 0, 10));
        JButton home = primary("项目首页", this::home);
        home.setToolTipText("返回首页：创建项目 / 打开已有项目，并查看最近打开的项目");
        JButton create = button("创建项目", this::createProject);
        create.setToolTipText("输入项目名称并选择存放目录，在该目录下新建项目并打开");
        bar.add(row(brand, divider()), BorderLayout.WEST);
        JButton refresh = button("刷新目录", this::refreshProject);
        refresh.setToolTipText("重新扫描项目目录（F5）：外部新增 / 删除的图片、布局、字体等会立即出现在资源与布局列表中；当前画布不会被重新加载");
        // 只把 PSD / CSD 这类格式互转收进二级菜单，其余操作仍直接放在顶部。
        JPopupMenu formatMenu = new JPopupMenu();
        formatMenu.setLightWeightPopupEnabled(false);
        menuItem(formatMenu, "导入 CSD", "把 Cocos Studio .csd 转成当前可编辑的布局 JSON", this::importCsd);
        menuItem(formatMenu, "导出当前 JSON…", "导出当前画布副本，或连同引用资源一起导出", this::exportCurrentJson);
        formatMenu.addSeparator();
        menuItem(formatMenu, "导出 CSD", "把当前布局导出为 Cocos Studio .csd（原 JSON 不变）", this::exportCsd);
        menuItem(formatMenu, "全部导出 CSD", "按项目资源目录结构导出所有布局", this::exportAllCsd);
        menuItem(formatMenu, "导出 Cocos 工程（含场景尺寸）…", "导出可直接打开的 .ccs 工程，按布局尺寸设置画布并复制资源", this::exportCocosProject);
        formatMenu.addSeparator();
        menuItem(formatMenu, "恢复草稿…", "打开上次异常退出时自动保存的布局副本", () -> recover(false));
        menuItem(formatMenu, "导入 PSD", "扫描目录里的 .psd 并转换成布局（纯 Java，不烘焙图层样式）", this::importPsd);
        menuItem(formatMenu, "PS 切图（烘焙效果）", "后台调用本机 Photoshop 切图：投影 / 内阴影 / 描边等图层样式由 PS 原生烘焙进 PNG，无需手动打开 PS", this::importPsdViaPhotoshop);
        JButton formatMore = button("导入导出…");
        formatMore.setToolTipText("导出当前 JSON、导入 / 导出 CSD、导入 PSD");
        formatMore.addActionListener(e -> ToolRow.popup(formatMore, formatMenu));
        JButton finish = button("完成导出", this::finishExport);
        finish.setToolTipText("把所有布局 JSON 与实际用到的资源复制到输出目录：合图整张带走、位图字体连贴图一起带走；建议选择空目录，已存在的无关文件不会被删除");
        JButton genCode = button("生成代码", this::generateCode);
        genCode.setToolTipText("在属性面板配置事件绑定，检查节点引用并生成 Java 绑定类与接入示例");
        bar.add(new ToolRow(home, create, button("打开 JSON", () -> choose(false)),
                        button("空白画布", () -> open(null)),
                        button("Inspector", () -> {
                            if (!ready()) return;
                            if (runtime == null) {
                                runtime = new RuntimePanel(this, board, this::ready, this::select);
                                ImeGuard.disable(runtime);
                            }
                            runtime.setVisible(true);
                            runtime.toFront();
                        }),
                        button("+  Group", () -> place(null, null)),
                        undo,
                        redo,
                        save, button("保存全部", this::saveAll),
                        refresh,
                        button("另存为", () -> save(true)),
                        formatMore,
                        finish,
                        button("导出合图", this::exportAtlas),
                        button("导入切图", this::importSlices),
                        genCode));
        main.add(bar, BorderLayout.NORTH);

        JPanel browser = left();
        JPanel middle = panel(BACK, 0);

        JPanel tools = panel(PANEL, 4);
        tools.setBorder(new EmptyBorder(7, 14, 7, 6));
        tools.add(title);
        JButton interact = primary("交互预览", this::interactionPreview);
        interact.setToolTipText("F6  在布局副本中试用按钮和动画，Esc 返回编辑");
        tools.add(row(zoom, button("1 : 1", () -> board.zoom(1)), button("适应画布", board::fit), interact), BorderLayout.EAST);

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
        align.addActionListener(e -> ToolRow.popup(align, menu));

        JCheckBox snap = Style.check("吸附", true);
        snap.addActionListener(e -> board.snapping = snap.isSelected());
        snap.setToolTipText("同级多选按整体外框吸附。拖动中按 Shift 锁定方向，Ctrl 暂停吸附，Esc 取消");
        JButton prefab = button("预制体");
        JPopupMenu components = new JPopupMenu();
        components.setLightWeightPopupEnabled(false);
        components.add("保存选中节点…").addActionListener(e -> prefab(true));
        components.add("插入独立副本…").addActionListener(e -> prefab(false));
        prefab.addActionListener(e -> ToolRow.popup(prefab, components));
        JCheckBox guides = Style.check("参考线", board.guidesVisible());
        guides.addActionListener(e -> board.setGuidesVisible(guides.isSelected()));
        guides.setToolTipText("显示 / 隐藏参考线。点「参考线位置…」可输入精确坐标添加 / 修改 / 删除；从标尺拖入画布可新建，Alt + 拖动可移动，拖出画布或双击标尺手柄删除；拖动参考线会吸附到画布和节点边缘/中心，移动节点也会吸附到参考线");
        JButton animate = button("动画…", this::animation);
        animate.setToolTipText("为选中节点配置动画（平移 / 缩放 / 旋转 / 透明度），保存到节点 JSON 并生成 Java Action 代码");
        JButton previewButton = button("动画预览…", this::animationPreview);
        previewButton.setToolTipText("弹窗播放 Spine 动画与粒子特效：可设置布局尺寸、切换动画 / 皮肤、替换附件贴图（updateAttribute），按布局大小查看显示效果");
        JButton wrap = button("包裹", this::wrapGroup);
        wrap.setToolTipText("选中的分组重新包裹全部可见子节点：隐藏（可见=false）的节点不撑大范围；子节点保持原位；选中的文本节点则收紧尺寸贴合文字实际大小，锚点位置不变");
        JButton groupButton = button("分组", () -> arrange(-1));
        groupButton.setToolTipText("把选中的节点包进一个新的父 Group；单个节点也可以分组，画布位置保持不变");
        JPanel actions = new ToolRow(snap, align, groupButton, wrap, button("九宫格", this::ninePatch),
                animate, previewButton, prefab, button("分辨率", this::resolution), guides,
                button("参考线位置…", this::editGuides), check);
        actions.setBorder(new EmptyBorder(0, 12, 7, 10));
        commands.add(actions);
        JPanel top = panel(PANEL, 0);
        top.add(tabBar, BorderLayout.NORTH);
        top.add(commands);
        middle.add(top, BorderLayout.NORTH);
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
        middle.setMinimumSize(new Dimension(355, 260));
        middle.setPreferredSize(new Dimension(470, 500));
        browser.setMinimumSize(new Dimension(205, 260));
        properties.setPreferredSize(new Dimension(278, 350));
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
        right.setPreferredSize(new Dimension(340, 500));
        right.setMinimumSize(new Dimension(294, 270));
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
        JLabel hints = label("空格平移    Shift 框选    右键穿透    Alt 移锚点    Ctrl+D 复制", SMALL, DIM);
        hints.setToolTipText("空白处拖动框选，Shift 追加。Ctrl+Alt 拖出副本，Ctrl+G 分组。方向键移动 1，Shift + 方向键移动 10。右键 / 中键拖动平移。F5 刷新目录");
        statusRow.add(row(problems, hints), BorderLayout.EAST);
        bottom.add(infoBar, BorderLayout.NORTH);
        bottom.add(statusRow, BorderLayout.CENTER);
        main.add(bottom, BorderLayout.SOUTH);
        refreshInfo();
        // 启动为空白首页：不扫描任何目录；打开项目后才切到编辑器。
        welcome = new WelcomePanel(recent, this::createProject, () -> choose(true), this::openRecent);
        content.add(welcome, "welcome");
        content.add(main, "editor");
        setContentPane(content);
        showWelcome();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(1150, 710));
        setSize(Math.min(1440, screen.width), Math.min(940, screen.height));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        draftTimer.start();
        diskTimer.start();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(tabKeys);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (restoring != null || loading) return;
                if (!discard()) return;
                try {
                    Workspace.resumeOnLaunch(welcomeShown || index == null ? null : index.root);
                } catch (java.io.IOException ex) {
                    warning("记录启动项目失败    " + ex.getMessage());
                }
                draftTimer.stop();
                diskTimer.stop();
                KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(tabKeys);
                forgetTabs();
                closeAnimationPreview();
                library.dispose();
                gl.stop();
                // LwjglCanvas.stop posts native teardown on the event queue.
                EventQueue.invokeLater(LayoutStudio.this::dispose);
            }
        });
    }

    // ════ 一、入口与通用工具 ════

    public static void main(String[] args) {
        // 打包后的 exe 从开始菜单启动时工作目录不是仓库根目录：
        // 允许用参数 / -Dlayoutstudio.project / LAYOUT_STUDIO_REPO 指定仓库，
        // 否则从当前目录向上寻找本仓库；都没有时仍停留在空白首页。
        final String[] launchArgs = args.length > 0 ? args : initialProject(args);
        // 中文 Windows 上焦点事件会触发 WInputMethod 的 native 调用并可能永久挂起 EDT，
        // 导致整个界面无响应。JDK 17 已不再读取 sun.awt.enableInputMethods 属性，
        // 因此改用 ImeGuard：对所有组件 enableInputMethods(false)，从源头阻断 native 输入法创建。
        ImeGuard.installGlobal();
        SwingUtilities.invokeLater(() -> {
            Style.installTheme();
            LayoutStudio studio = new LayoutStudio(RecentProjects.load());
            ImeGuard.disable(studio);
            studio.setVisible(true);
            if (studio.recover(true)) return;
            // 不带参数且找不到仓库时停留在空白首页（不扫描目录）。
            if (launchArgs.length == 0) return;
            Path path = Paths.get(launchArgs[0]).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                studio.project(assetRoot(path), path);
            } else if (Files.isDirectory(path)) {
                studio.project(path, null);
            } else {
                studio.welcome.message("路径不存在    " + path, true);
            }
        });
    }

    /** 显式配置优先，其次恢复上次项目，再从当前目录向上找本仓库。 */
    private static String[] initialProject(String[] fallback) {
        String configured = System.getProperty("layoutstudio.project");
        if (configured == null || configured.isBlank()) configured = System.getenv("LAYOUT_STUDIO_REPO");
        if (configured != null && !configured.isBlank()) {
            Path path = Paths.get(configured.trim()).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) return new String[]{path.toString()};
        }
        Path last = Workspace.lastProject();
        if (last != null) return new String[]{last.toString()};
        Path dir = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("assets"))
                    && Files.isDirectory(p.resolve("libGdxLayoutEditor"))
                    && Files.isRegularFile(p.resolve("settings.gradle"))) {
                return new String[]{p.toString()};
            }
        }
        return fallback;
    }

    // 从布局文件路径向上寻找 assets 目录作为资源相对路径基准；找不到时用布局文件所在目录。
    public static Path assetRoot(Path file) {
        for (Path p = file.getParent(); p != null && p.getFileName() != null; p = p.getParent())
            if (p.getFileName().toString().equalsIgnoreCase("assets")) return p;
        return file.getParent();
    }

    // 构造带 tooltip 的菜单项并绑定动作，供顶部「导入导出 ▾」等二级菜单复用。
    private static JMenuItem menuItem(JPopupMenu menu, String text, String tooltip, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.setToolTipText(tooltip);
        item.addActionListener(e -> action.run());
        menu.add(item);
        return item;
    }

    public static JSplitPane split(boolean horizontal, JComponent first, JComponent second, double weight) {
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

    // 组装左侧工作区：布局列表、场景树和资源面板三块。
    private JPanel left() {
        JPanel left = panel(PANEL, 10);
        left.setPreferredSize(new Dimension(255, 0));
        JPanel files = panel(PANEL, 8);
        files.setPreferredSize(new Dimension(250, 238));
        files.setBorder(new EmptyBorder(12, 12, 0, 10));
        JPanel header = panel(PANEL, 8);
        JPanel title = panel(PANEL, 4);
        JButton folder = button("+ 目录", () -> createLayoutItem(false));
        JButton scene = button("+ 场景", () -> createLayoutItem(true));
        folder.setToolTipText("在选中的目录下新建文件夹");
        scene.setToolTipText("在选中的目录下新建场景 JSON");
        JButton move = button("移动", this::chooseLayoutFolder);
        JButton rename = button("重命名", this::renameLayout);
        for (JButton b : new JButton[]{folder, scene, move, rename})
            b.setBorder(new EmptyBorder(6, 6, 6, 6));
        rename.setToolTipText("重命名选中的布局 JSON 或目录，F2 也可以");
        title.add(new ToolRow(folder, scene, move, rename), BorderLayout.CENTER);
        layouts.enableMove(this::moveLayout);
        layouts.tree.registerKeyboardAction(e -> renameLayout(), KeyStroke.getKeyStroke("F2"), JComponent.WHEN_FOCUSED);
        layouts.tree.registerKeyboardAction(e -> deleteLayout(), KeyStroke.getKeyStroke("DELETE"), JComponent.WHEN_FOCUSED);
        JPopupMenu fileMenu = new JPopupMenu();
        fileMenu.setLightWeightPopupEnabled(false);
        JMenuItem fileOpen = fileMenu.add("打开布局");
        fileOpen.addActionListener(e -> {
            Path selected = layouts.selectedFile();
            if (selected != null) open(selected);
        });
        JMenuItem fileMove = fileMenu.add("移动到目录…");
        fileMove.addActionListener(e -> chooseLayoutFolder());
        JMenuItem fileRename = fileMenu.add("重命名  F2");
        fileRename.addActionListener(e -> renameLayout());
        JMenuItem fileSize = fileMenu.add("设置画布尺寸…");
        fileSize.addActionListener(e -> resizeLayoutDialog());
        fileMenu.addSeparator();
        JMenuItem fileReveal = fileMenu.add("在资源管理器中显示");
        fileReveal.addActionListener(e -> revealLayout());
        fileMenu.addSeparator();
        JMenuItem fileDelete = fileMenu.add("删除布局…    Delete");
        fileDelete.addActionListener(e -> deleteLayout());
        fileMenu.add("回收站…").addActionListener(e -> showTrash());
        fileMenu.add("打开删除备份").addActionListener(e -> {
            if (index == null) return;
            Path backups = ProjectDeletion.backups(index.root);
            if (Files.isDirectory(backups)) SystemFiles.reveal(backups, this::warning);
            else message("当前项目没有删除备份");
        });
        fileMenu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Path selected = layouts.selected();
                boolean file = selected != null && Files.isRegularFile(selected);
                fileOpen.setEnabled(file);
                fileMove.setEnabled(file);
                fileRename.setEnabled(selected != null);
                fileSize.setEnabled(file);
                fileDelete.setEnabled(file && !loading);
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
        header.add(label("布局", BOLD, TEXT), BorderLayout.WEST);
        filter.setToolTipText("搜索布局名称或目录");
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
        head.setBorder(new EmptyBorder(6, 7, 2, 7));
        head.add(sceneTitle);
        backToLayout.setBorder(new EmptyBorder(3, 6, 3, 6));
        backToLayout.setToolTipText("退出独立编辑，恢复完整布局和画布视图    Esc");
        backToLayout.setVisible(false);
        head.add(backToLayout, BorderLayout.WEST);
        JPanel actions = new JPanel(new GridLayout(1, 4, 4, 0));
        actions.setOpaque(false);
        JButton local = button("查找", () -> findNodes(false));
        JButton global = button("全局", () -> findNodes(true));
        local.setToolTipText("查找当前布局的节点    Ctrl+F");
        global.setToolTipText("在整个项目查找节点    Ctrl+Shift+F");
        for (JButton b : new JButton[]{local, global, button("展开", () -> expandTree(true)),
                button("收起", () -> expandTree(false))}) {
            b.setBorder(new EmptyBorder(4, 0, 4, 0));
            b.setFont(SMALL);
            actions.add(b);
        }
        head.add(actions, BorderLayout.SOUTH);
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
            return value instanceof Node && board.scene != null && value != board.editRoot();
        }, path -> {
            Object value = path == null || path.getLastPathComponent() == null ? null
                    : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (value instanceof Node) toggleLock((Node) value);
        });
        tree.visibilitySupport(path -> {
            Node node = (Node)((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject();
            return node.data.getBoolean("VisibleForFrame", true);
        }, path -> toggleVisible((Node)((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject()));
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
            if (CodeGenMarks.marked(node)) cell.add(Style.badge(
                    CodeGenMarks.hasEvents(node) ? "事件" : CodeGenMarks.animation(node) ? "动画" : "引用", MINT),
                    BorderLayout.EAST);
            cell.setBorder(new EmptyBorder(0, 4, 0, node.parent == null ? 0 : 2 * SceneTree.LOCK_WIDTH));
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
                if (loading || board.selected == null || board.selected == board.editRoot()) return null;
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
        tree.registerKeyboardAction(e -> copyNodes(), KeyStroke.getKeyStroke("control C"), JComponent.WHEN_FOCUSED);
        tree.registerKeyboardAction(e -> pasteNodes(), KeyStroke.getKeyStroke("control V"), JComponent.WHEN_FOCUSED);
        JPopupMenu nodeMenu = new JPopupMenu();
        nodeMenu.setLightWeightPopupEnabled(false);
        JMenuItem solo = nodeMenu.add("独立编辑组  Ctrl+Enter");
        solo.addActionListener(e -> enterGroup(menuNode));
        JMenuItem exitSolo = nodeMenu.add("返回完整布局  Esc");
        exitSolo.addActionListener(e -> leaveGroup());
        nodeMenu.addSeparator();
        JMenuItem renameItem = nodeMenu.add("重命名  F2");
        renameItem.addActionListener(e -> renameNode());
        JMenuItem duplicateItem = nodeMenu.add("创建副本  Ctrl+D");
        duplicateItem.addActionListener(e -> duplicateSelection(10, -10));
        JMenuItem copyNodes = nodeMenu.add("复制节点  Ctrl+C");
        copyNodes.addActionListener(e -> copyNodes());
        JMenuItem pasteNodes = nodeMenu.add("粘贴节点  Ctrl+V");
        pasteNodes.addActionListener(e -> pasteNodes());
        nodeMenu.addSeparator();
        JMenuItem copyItem = nodeMenu.add("复制属性");
        copyItem.addActionListener(e -> {
            if (!ready() || board.selected == null || board.selected.parent == null) return;
            clipboard.copy(board.selected, board.scene.actors.get(board.selected));
            message("已复制 " + board.selected + " 的属性    ·    右键目标节点选择「粘贴属性」");
        });
        javax.swing.JMenu paste = new javax.swing.JMenu("粘贴属性");
        paste.getPopupMenu().setLightWeightPopupEnabled(false);
        for (PropertyClipboard.Field field : PropertyClipboard.Field.values())
            paste.add(field.title).addActionListener(e -> pasteProperties(field));
        nodeMenu.add(paste);
        nodeMenu.addSeparator();
        JMenuItem lockItem = nodeMenu.add("锁定节点");
        lockItem.addActionListener(e -> toggleLock(menuNode != null ? menuNode : board.selected));
        JMenuItem deleteItem = nodeMenu.add("删除");
        deleteItem.addActionListener(e -> deleteSelection());
        nodeMenu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Node target = menuNode != null ? menuNode : board.selected;
                boolean canLock = target != null && target != board.editRoot();
                boolean editable = canLock && !locked.contains(target) && !loading && board.device == null;
                solo.setVisible(target != null && "Group".equals(target.kind()) && canLock);
                solo.setEnabled(editable);
                exitSolo.setVisible(board.isolated());
                renameItem.setEnabled(editable && board.multi.size() <= 1);
                duplicateItem.setEnabled(editable);
                copyNodes.setEnabled(editable);
                pasteNodes.setEnabled(copiedNodes.size() > 0 && target != null && !locked.contains(target)
                        && !loading && board.device == null);
                copyItem.setEnabled(editable && board.multi.size() <= 1);
                paste.setEnabled(editable && clipboard.available());
                deleteItem.setEnabled(editable);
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

            // 场景树右键菜单：删除、层级移动、锁定穿透和代码生成标记。
            private void contextNode(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode)) {
                    menuNode = null;
                    return;
                }
                Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
                menuNode = value instanceof Node ? (Node) value : null;
                if (menuNode == null || !properties.apply()) return;
                if (!locked.contains(menuNode) && !board.multi.contains(menuNode)) select(menuNode);
                // 先同步目标和多选，再计算菜单可用状态，避免上一节点的锁定状态影响这一次右键。
                nodeMenu.show(tree, e.getX(), e.getY());
                e.consume();
            }
        });
        tree.registerKeyboardAction(e -> {
            if (tree.getSelectionPath() == null) return;
            java.awt.Rectangle row = tree.getPathBounds(tree.getSelectionPath());
            if (row == null || !properties.apply()) return;
            menuNode = board.selected;
            nodeMenu.show(tree, row.x, row.y + row.height);
        }, KeyStroke.getKeyStroke("shift F10"), JComponent.WHEN_FOCUSED);
        hierarchy.setMinimumSize(new Dimension(185, 130));
        left.add(split(false, files, hierarchy, 0));
        return left;
    }

    private void expandTree(boolean expand) {
        if (loading || board.scene == null) return;
        if (expand) {
            for (int row = 0; row < tree.getRowCount(); row++) tree.expandRow(row);
        } else {
            if (!ready()) return;
            select(board.editRoot());
            for (int row = tree.getRowCount() - 1; row > 0; row--) tree.collapseRow(row);
            tree.expandRow(0);
        }
    }

    private void toggleVisible(Node node) {
        if (board.scene == null || node == board.editRoot() || !ready()) return;
        if (locked.contains(node)) {
            warning("请先解锁节点    " + node);
            return;
        }
        com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene.actors.get(node);
        if (actor == null) return;
        Pose before = new Pose(node, actor), after = new Pose(before);
        after.visible = !before.visible;
        board.history.edit(node, actor, before, after);
        if (board.selected == node) properties.refresh();
        tree.repaint();
        updateHistory();
        message((after.visible ? "已显示    " : "已隐藏    ") + node + "    ·    Ctrl+Z 撤销");
    }

    private void enterGroup(Node group) {
        if (group == null || !ready() || board.device != null || group == board.editRoot()
                || !paths.containsKey(group) || locked.contains(group) || !"Group".equals(group.kind())) return;
        if (!board.isolated()) {
            activeTab.fullExpanded.clear();
            paths.forEach((n, path) -> { if (tree.isExpanded(path)) activeTab.fullExpanded.add(n); });
            activeTab.fullTreeY = tree.getVisibleRect().y;
        }
        board.isolate(group);
        if (!board.isolated()) return;
        rebuild(group);
        message("独立编辑    " + group + "    ·    Esc 返回布局，保存仍写入整份布局");
    }

    private void leaveGroup() {
        if (board.isolated() && ready()) restoreFullTree(board.editRoot());
    }

    private void restoreFullTree(Node target) {
        board.leaveGroup();
        paths.clear();
        rebuild(board.scene.actors.containsKey(target) ? target : board.scene.doc.root);
        for (Node n : activeTab.fullExpanded) if (paths.containsKey(n)) tree.expandPath(paths.get(n));
        activeTab.fullExpanded.clear();
        Rectangle rect = tree.getVisibleRect();
        rect.y = activeTab.fullTreeY;
        tree.scrollRectToVisible(rect);
        message("已返回完整布局");
    }

    /** 切换节点的锁定状态：锁定后不可在画布或场景树中选中，点击会穿透到子节点 / 下层节点。 */
    // ════ 二、场景树编辑 ════

    private void toggleLock(Node node) {
        if (loading || board.scene == null || node == null || node == board.editRoot()) return;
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

    private void selectMany(List<Node> nodes, boolean additive) {
        Set<Node> result = new LinkedHashSet<>();
        if (additive) result.addAll(board.multi);
        result.addAll(nodes);
        result.removeIf(n -> n == board.editRoot() || locked.contains(n) || !paths.containsKey(n));
        if (result.isEmpty()) {
            select(board.editRoot());
            return;
        }
        TreePath[] selection = result.stream().map(paths::get).toArray(TreePath[]::new);
        tree.setSelectionPaths(selection);
        tree.scrollPathToVisible(selection[selection.length - 1]);
    }

    private void chooseOverlap(Canvas canvas, List<Node> nodes) {
        if (nodes.isEmpty()) {
            message("这里没有可选节点");
            return;
        }
        Point point = new Point(board.pointerX() * canvas.getWidth() / Math.max(1, board.glWidth()),
                board.pointerY() * canvas.getHeight() / Math.max(1, board.glHeight()));
        PreviewScene scene = board.scene;
        EventQueue.invokeLater(() -> {
            if (scene != board.scene || loading || !canvas.isShowing()) return;
            JPopupMenu menu = new JPopupMenu();
            menu.setLightWeightPopupEnabled(false);
            for (Node n : nodes) {
                String label = n.name.isEmpty() ? n.kind() : n.name + "  ·  " + n.kind();
                if (n.parent != scene.doc.root) label += "    /    " + n.parent.name;
                JMenuItem item = menu.add(label);
                if (n == board.selected) item.setForeground(MINT);
                item.addActionListener(e -> {
                    if (scene == board.scene && paths.containsKey(n) && ready()) select(n);
                });
            }
            menu.show(canvas, point.x, point.y);
        });
    }

    private Set<Node> editableSelection() {
        Set<Node> result = new LinkedHashSet<>(board.multi);
        if (board.selected != null) result.add(board.selected);
        result.removeIf(n -> n == board.editRoot() || locked.contains(n) || !paths.containsKey(n));
        return result;
    }

    private void pasteProperties(PropertyClipboard.Field field) {
        if (board.device != null || !ready()) return;
        Set<Node> targets = editableSelection();
        if (targets.isEmpty()) return;
        try {
            clipboard.paste(board.scene, board.history, targets, field);
            board.committed.run();
            tree.repaint();
            message("已向 " + targets.size() + " 个节点粘贴" + field.title);
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
        }
    }

    private void nodeShortcut(boolean paste) {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof javax.swing.text.JTextComponent || focus instanceof JTree && focus != tree
                || focus != null && SwingUtilities.isDescendingFrom(focus, library)) return;
        if (paste) pasteNodes();
        else copyNodes();
    }

    private void copyNodes() {
        if (!ready() || board.device != null) return;
        Set<Node> source = editableSelection();
        if (source.isEmpty()) return;
        copiedNodes.copy(board.scene, source);
        message("已复制 " + copiedNodes.size() + " 个节点    ·    在其他布局选中目标组后按 Ctrl+V");
    }

    private void pasteNodes() {
        if (copiedNodes.size() == 0 || board.device != null || !ready()) return;
        PreviewScene scene = board.scene;
        Node target = board.selected;
        while (target != null && target != scene.doc.root && (!"Group".equals(target.kind())
                || !(scene.actors.get(target) instanceof com.badlogic.gdx.scenes.scene2d.Group))) target = target.parent;
        Node parent = target == null ? scene.doc.root : target;
        if (locked.contains(parent)) {
            warning("目标组已锁定");
            return;
        }
        board.enqueue(() -> {
            if (board.scene != scene || board.blocked || !scene.actors.containsKey(parent)) return;
            try {
                List<Node> result = board.history.paste(scene, copiedNodes, parent);
                if (result.isEmpty()) return;
                rebuild(result.get(0));
                if (result.size() > 1) selectMany(result, false);
                updateHistory();
                problems.setVisible(!scene.warnings.isEmpty());
                problems.setText("资源提示  " + scene.warnings.size());
                message("已粘贴到 " + parent + "    ·    " + result.size() + " 个节点    ·    Ctrl+Z 一起撤销");
            } catch (RuntimeException ex) {
                warning("粘贴失败    " + ex.getMessage());
            }
        });
    }

    private void duplicateFromKeyboard() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof javax.swing.text.JTextComponent || (focus instanceof JTree && focus != tree)) return;
        duplicateSelection(10, -10);
    }

    private void duplicateSelection(float dx, float dy) {
        if (board.device != null || board.dragging() || !ready()) return;
        PreviewScene scene = board.scene;
        Set<Node> sources = editableSelection();
        if (sources.isEmpty()) return;
        board.enqueue(() -> {
            if (scene != board.scene || loading || !sources.stream().allMatch(scene.actors::containsKey)) return;
            try {
                List<Node> copies = board.history.duplicate(scene, sources, dx, dy);
                if (copies.isEmpty()) return;
                rebuild(copies.get(0));
                if (copies.size() > 1) selectMany(copies, false);
                updateHistory();
                message("已创建 " + copies.size() + " 个副本    ·    Ctrl+Z 一起撤销");
            } catch (RuntimeException ex) {
                warning("复制失败    " + ex.getMessage());
            }
        });
    }

    // Delete 键删除当前选中的节点；焦点在输入框时不触发。
    private void deleteFromKeyboard() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof javax.swing.text.JTextComponent || (focus instanceof JTree && focus != tree)
                || (focus != null && SwingUtilities.isDescendingFrom(focus, library)))
            return;
        deleteSelection();
    }

    /** 场景树节点改名：复用属性面板的校验与 History 撤销链路。 */
    private void renameNode() {
        if (loading || file == null || board.device != null || board.selected == null) return;
        Node node = board.selected;
        if (node == board.editRoot()) {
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

    // 删除按钮 / 右键菜单共用的删除入口：走 History 记录，删完刷新场景树和属性面板。
    private void deleteSelection() {
        if (loading || file == null || board.device != null || board.selected == null) return;
        if (board.selected == board.editRoot() || board.multi.contains(board.editRoot())) return;
        if (!ready()) return;
        Set<Node> selection = new LinkedHashSet<>(board.multi);
        selection.add(board.selected);
        int removed = board.history.delete(board.scene, board.selected, selection);
        if (removed == 0) return;
        rebuild(board.editRoot());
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

    // 把选中节点在兄弟节点中上移 / 下移 / 置顶 / 置底，gap 指定等间距调整量。
    private boolean reorder(Move move, int gap) {
        return moveSelection(move, gap, null);
    }

    private boolean moveSelection(Move move, int gap, Node target) {
        if (!ready()) return false;
        Node lead = board.selected;
        if (lead == board.editRoot() || board.multi.contains(board.editRoot())) return false;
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

    // ════ 三、项目与首页 ════

    private void refreshFiles() {
        if (index == null) return;
        layouts.refresh(index, filter.getText());
    }

    // 把新建或导入的布局登记到 AssetIndex 并打开到画布。
    // ════ 四、布局树与文件管理 ════

    private void registerLayout(Path target) {
        if (index == null || !target.startsWith(index.root)) return;
        Path rel = index.root.relativize(target);
        if (!index.layouts.contains(rel)) {
            index.layouts.add(rel);
            Collections.sort(index.layouts);
            for (Path dir = target.getParent(); dir != null && dir.startsWith(index.layoutRoot); dir = dir.getParent())
                index.layoutFolders.add(dir);
            filter.setText("");
            refreshFiles();
        }
        layouts.revealLoaded(target);
    }

    // 弹出目录选择器，把当前布局移动到选中的目录。
    private void chooseLayoutFolder() {
        Path source = layouts.selectedFile();
        if (source == null) {
            warning("请先选择要移动的布局 JSON");
            return;
        }
        java.io.File picked = Dialogs.chooseDirectory(this, "移到此目录", source.getParent().toFile());
        if (picked != null) moveLayout(source, picked.toPath().toAbsolutePath().normalize());
    }

    // 移动布局 JSON 并同步画布路径与最近项目；正在编辑的布局会先检查未保存修改。
    private boolean moveLayout(Path source, Path dir) {
        if (index == null || source == null || dir == null) return false;
        // 不再因 loading 静默拒绝：拖拽落点只与磁盘目录有关。若移动的是当前打开且正在加载的布局，
        // 下面的 active && !ready() 仍会拦下；移动其他布局则与画布加载状态无关。
        if (!dir.startsWith(index.layoutRoot) || !Files.isDirectory(dir)) {
            warning("请在布局目录内移动    " + index.layoutRoot);
            return false;
        }
        Path target = dir.resolve(source.getFileName());
        if (Files.exists(target) || findTab(target) != null) {
            warning("目标目录已有同名文件    " + target);
            return false;
        }
        LayoutTab opened = findTab(source);
        if (opened != null && !ready()) return false;
        boolean dirty = opened != null && opened.dirty();
        String prompt = (dirty ? "保存当前修改并移动" : "移动") + " " + source.getFileName() + " 到\n" + dir +
                "\n游戏代码或其他布局中引用的 JSON 路径需另行更新。";
        if (!Dialogs.confirm(this, "移动布局", prompt, "移动", false))
            return false;
        try {
            LayoutFile moving = opened == null ? null : opened.file;
            if (moving == null) {
                LayoutDocument doc = LayoutDocument.read(source);
                moving = new LayoutFile(doc, doc.resourceBase(index.root));
            }
            moving.move(target, dirty);
            if (opened != null) opened.saved();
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

    /** 已打开的布局通过各自的历史栈修改，未打开的文件直接写回磁盘。 */
    private void resizeLayoutDialog() {
        if (loading) return;
        Path target = layouts.selectedFile();
        if (target == null) {
            warning("请先选择要设置尺寸的布局 JSON");
            return;
        }
        LayoutTab opened = findTab(target);
        boolean active = opened != null && opened == activeTab;
        if (opened != null && !active) {
            if (!ready()) return;
            resumeTab(opened, null, null, () -> {
                if (opened == activeTab && target.equals(layouts.selectedFile())) resizeLayoutDialog();
            });
            return;
        }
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
                    new LayoutFile(fileDoc, fileDoc.resourceBase(index.root)).save(target, true);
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
        LayoutTab opened = findTab(source);
        if (!ready()) return;
        if (findTab(target) != null) {
            warning("目标已在另一个标签中打开    " + target);
            return;
        }
        boolean dirty = opened != null && opened.dirty();
        if (dirty && !Dialogs.confirm(this, "重命名布局", "同时保存此布局未保存的修改？\n" + source, "保存并重命名", false)) return;
        try {
            if (opened != null) {
                opened.file.move(target, dirty);
                opened.saved();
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
            layouts.rename(source, target);
            java.util.List<Path> layoutsList = new java.util.ArrayList<>();
            for (Path rel : index.layouts) {
                Path abs = index.root.resolve(rel);
                layoutsList.add(abs.startsWith(source) ? newRel.resolve(source.relativize(abs)) : rel);
            }
            index.layouts.clear();
            index.layouts.addAll(layoutsList);
            Collections.sort(index.layouts);
            for (LayoutTab tab : tabs) {
                Path old = tab.file.path;
                if (old != null && old.startsWith(source)) tab.file.path = target.resolve(source.relativize(old));
            }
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
                    if (index != null && !ready()) return;
                    LayoutBrowser.createScene(target, nextW, nextH);
                    sheet.close();
                    if (index == null) scanProject(assetRoot(target), target);
                    else {
                        registerLayout(target);
                        open(target);
                    }
                } else {
                    if (index == null && !discard()) return;
                    Files.createDirectory(target);
                    sheet.close();
                    if (index != null) {
                        index.layoutFolders.add(target);
                        layouts.keep(target);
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

    // 文件选择器：directory=true 时打开项目根目录，否则打开单个布局 JSON。
    private void choose(boolean directory) {
        if (loading) return;
        Path path;
        if (directory) {
            java.io.File picked = Dialogs.chooseDirectory(this, "打开项目", startFolder().toFile());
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

    /** 目录选择器的起始目录：当前项目根目录，否则最近的可用项目，最后用户主目录。 */
    private Path startFolder() {
        if (index != null) return index.projectRoot();
        for (RecentProjects.Entry entry : recent.entries()) {
            if (entry.exists()) return entry.directory;
            Path parent = entry.directory.getParent();
            if (parent != null && Files.isDirectory(parent)) return parent;
        }
        return homeFolder();
    }

    /** 创建项目时存放位置的默认值：当前 / 最近项目所在目录，否则用户主目录。 */
    private Path defaultProjectParent() {
        if (index != null) {
            Path root = index.projectRoot(), parent = root.getParent();
            return parent != null && Files.isDirectory(parent) ? parent : root;
        }
        for (RecentProjects.Entry entry : recent.entries()) {
            Path parent = entry.directory.getParent();
            if (parent != null && Files.isDirectory(parent)) return parent;
        }
        return homeFolder();
    }

    private static Path homeFolder() {
        return Paths.get(System.getProperty("user.home", ".")).toAbsolutePath().normalize();
    }

    /** 校验「存放位置 + 项目名称」，返回将要创建的项目目录；名称非法时抛出带提示的异常。 */
    public static Path projectDestination(String location, String name) {
        String parentText = location == null ? "" : location.trim();
        if (parentText.isEmpty()) throw new IllegalArgumentException("请选择项目存放位置");
        Path parent;
        try {
            parent = Paths.get(parentText).toAbsolutePath().normalize();
        } catch (java.nio.file.InvalidPathException ex) {
            throw new IllegalArgumentException("存放位置不是有效路径");
        }
        if (Files.exists(parent) && !Files.isDirectory(parent))
            throw new IllegalArgumentException("存放位置不是目录  " + parent);
        String projectName = name == null ? "" : name.trim();
        if (projectName.isEmpty() || projectName.equals(".") || projectName.equals("..")
                || projectName.endsWith(".") || projectName.matches(".*[\\\\/:*?\"<>|].*"))
            throw new IllegalArgumentException("请输入有效的项目名称，不要包含路径或特殊字符");
        Path target = parent.resolve(projectName).normalize();
        if (!parent.equals(target.getParent()))
            throw new IllegalArgumentException("请输入有效的项目名称，不要包含路径");
        return target;
    }

    /** 创建项目目录：不存在则新建；已是空目录直接沿用；同名文件或非空目录拒绝并给出提示。 */
    public static void prepareProjectFolder(Path target) {
        try {
            if (Files.exists(target)) {
                if (!Files.isDirectory(target)) throw new IllegalArgumentException("同名文件已存在    " + target);
                try (java.util.stream.Stream<Path> inside = Files.list(target)) {
                    if (inside.findAny().isPresent())
                        throw new IllegalArgumentException("目录已存在且不为空：换个项目名称，或返回首页用「打开已有项目…」");
                }
            }
            Files.createDirectories(target);
        } catch (IOException ex) {
            throw new IllegalArgumentException("无法创建目录    " + ex.getMessage());
        }
    }

    /** 创建项目：输入项目名称并选择存放位置，在位置下新建项目目录后立即作为项目打开。 */
    private void createProject() {
        if (loading) return;
        Path base = defaultProjectParent();
        JTextField name = Style.field();
        name.setText("新项目");
        name.setPreferredSize(new Dimension(300, 32));
        JTextField location = Style.field();
        location.setText(base.toString());
        location.setPreferredSize(new Dimension(300, 32));
        JButton browse = button("浏览…", () -> {
            java.io.File initial = null;
            try {
                Path current = Paths.get(location.getText().trim()).toAbsolutePath().normalize();
                if (Files.isDirectory(current)) initial = current.toFile();
            } catch (java.nio.file.InvalidPathException ignored) { /* 用默认起始目录 */ }
            java.io.File picked = Dialogs.chooseDirectory(this, "选择项目存放位置", initial);
            if (picked != null) location.setText(picked.getAbsolutePath());
        });
        JLabel preview = label(" ", SMALL, DIM);
        Runnable update = () -> {
            try {
                Path target = projectDestination(location.getText(), name.getText());
                preview.setForeground(DIM);
                preview.setText("将创建并打开  " + target);
                preview.setToolTipText(target.toString());
            } catch (IllegalArgumentException ex) {
                preview.setForeground(GOLD);
                preview.setText(ex.getMessage());
                preview.setToolTipText(null);
            }
        };
        DocumentListener watch = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                update.run();
            }

            public void removeUpdate(DocumentEvent e) {
                update.run();
            }

            public void changedUpdate(DocumentEvent e) {
                update.run();
            }
        };
        name.getDocument().addDocumentListener(watch);
        location.getDocument().addDocumentListener(watch);
        update.run();
        JPanel form = Dialogs.column(
                Dialogs.labeled("项目名称", name),
                Dialogs.labeled("存放位置", Style.row(location, browse)),
                preview,
                Style.label("会在存放位置下新建项目目录并打开；已有项目请返回首页用「打开已有项目…」。", SMALL, DIM));
        Dialogs.Sheet sheet = new Dialogs.Sheet(this, "创建项目", null);
        sheet.content(form);
        JButton cancel = button("取消", sheet::close);
        JButton ok = primary("创建", () -> {
            Path target;
            try {
                target = projectDestination(location.getText(), name.getText());
                prepareProjectFolder(target);
            } catch (IllegalArgumentException ex) {
                sheet.note(ex.getMessage(), true);
                return;
            }
            sheet.close();
            project(target, null);
        });
        name.addActionListener(e -> ok.doClick());
        location.addActionListener(e -> ok.doClick());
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

    /** 打开最近项目：目录已不存在时只在首页提示，不切换页面。 */
    private void openRecent(Path directory) {
        if (loading || directory == null) return;
        if (!Files.isDirectory(directory)) {
            welcome.message("项目目录不存在    " + directory + "    ·    右键可从最近列表移除", true);
            welcome.refresh();
            return;
        }
        project(directory, null);
    }

    /** 返回首页：当前布局有未保存修改时先询问，取消则留在编辑器。 */
    private void home() {
        if (loading || welcomeShown) return;
        if (!discard()) return;
        closeAnimationPreview();
        forgetTabs();
        file = null;
        showWelcome();
    }

    private void showWelcome() {
        welcomeShown = true;
        setTitle("Scene2D Layout Studio");
        welcome.message("", false);
        welcome.refresh();
        pages.show(content, "welcome");
    }

    private void showEditor() {
        if (!welcomeShown) return;
        welcomeShown = false;
        // board.open 的回调运行在 GL 线程，切换卡片交给事件线程执行。
        if (SwingUtilities.isEventDispatchThread()) pages.show(content, "editor");
        else SwingUtilities.invokeLater(() -> { if (!welcomeShown) pages.show(content, "editor"); });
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
    public static String selectionInfo(Node selected, Node root, int multi, float rootWidth, float rootHeight, float[] box) {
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

    // ════ 五、属性面板与状态栏 ════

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
            Path root = current.projectRoot();
            Path name = root.getFileName();
            infoProject.setText(brief(name == null ? root.toString() : name.toString(), 18));
            infoProject.setToolTipText(current.root + "    /    " + current.layouts.size() + " 个布局");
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
        refreshSelectionInfo(doc);
        Node selected = board.selected;
        boolean picked = board.multi.size() > 1 || (selected != null && selected != doc.root);
        infoSelection.setForeground(picked ? MINT : DIM);
        infoSelection.setToolTipText(selected == null ? null : selected.kind() + (selected.name.isEmpty() ? "" : "  " + selected.name));
        infoNodes.setText(String.valueOf(paths.size()));
        if (loading) {
            infoState.setText("加载中");
            infoState.setForeground(GOLD);
        } else if (board.history.dirty() || file == null || file.path == null) {
            infoState.setText(activeTab != null && activeTab.drafts.saved(board.history.revision()) ? "草稿已存" : "未保存");
            infoState.setForeground(GOLD);
        } else {
            infoState.setText("已保存");
            infoState.setForeground(MINT);
        }
    }

    private void refreshSelectionInfo(LayoutDocument doc) {
        Node selected = board.selected;
        float[] box = null;
        if (board.multi.size() <= 1 && selected != null && selected != doc.root) {
            com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene.actors.get(selected);
            if (actor != null) box = new float[]{actor.getX(), actor.getY(), actor.getWidth(), actor.getHeight()};
        }
        String info = selectionInfo(selected, doc.root, board.multi.size(), doc.width, doc.height, box);
        String movement = board.moveFeedback();
        if (!movement.isEmpty()) info = movement + "    " + info;
        if (board.snap.gapX != null) info += "   水平间距 " + numberText(board.snap.gapX.length);
        if (board.snap.gapY != null) info += "   垂直间距 " + numberText(board.snap.gapY.length);
        infoSelection.setText(info);
    }

    private void updateHistory() {
        boolean dirty = board.history.dirty();
        if (!dirty) {
            if (activeTab != null) activeTab.drafts.clear();
            infoState.setToolTipText(null);
        }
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
            String name = activeTab.title();
            updateCanvasTitle();
            if (board.device != null) title.setText("预览  ·  " + board.device);
            setTitle((dirty ? "* " : "") + name + "  ·  Scene2D Layout Studio");
        }
        updateTabs();
        refreshInfo();
    }

    private void updateCanvasTitle() {
        if (activeTab == null || board.scene == null || board.device != null) return;
        LayoutDocument doc = board.scene.doc;
        String detail = board.isolated() ? "独立编辑    " + board.editRoot()
                : (int) doc.width + " × " + (int) doc.height;
        title.setText((board.history.dirty() ? "*  " : "") + activeTab.title() + "    /    " + detail);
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

    /**
     * 在项目资源目录内新建文件夹（支持在所选目录下建子文件夹）。
     * 创建后刷新资源树并自动选中新文件夹；把图片拖到目录树节点或画布即可放入该目录。
     */
    // ════ 六、资源与合图 ════

    private void newFolder(Path parent) {
        if (loading || index == null) return;
        Path dir = parent == null ? index.root : parent.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root) || !Files.isDirectory(dir)) {
            warning("请在项目资源目录内新建文件夹    " + index.root);
            return;
        }
        JTextField name = Style.field();
        name.setText(AssetFolders.suggest(index, dir));
        name.setPreferredSize(new Dimension(300, 32));
        JPanel form = Dialogs.column(
                Style.label(folderLabel(dir), SMALL, DIM),
                Dialogs.labeled("文件夹名称", name),
                Style.label("新文件夹创建在 " + folderLabel(dir) + " 内；不同页面可各用一个文件夹放图，把图片拖到该文件夹即可放入。", SMALL, DIM));
        Dialogs.Sheet sheet = new Dialogs.Sheet(this, "新建文件夹", null);
        sheet.content(form);
        JButton cancel = Style.button("取消", sheet::close);
        JButton ok = Style.primary("创建", () -> {
            try {
                Path target = AssetFolders.create(index, dir, name.getText());
                sheet.close();
                library.assetsChanged();
                Path rel = index.root.relativize(target);
                library.reveal(rel);
                message("已创建文件夹  " + rel + "    ·    可把图片拖到该文件夹（或画布）放入");
            } catch (Exception ex) {
                sheet.note(ex.getMessage() == null ? ex.toString() : ex.getMessage(), true);
            }
        });
        name.addActionListener(e -> ok.doClick());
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

    /** 删除项目资源目录内的空文件夹（根目录、含文件或子目录的文件夹会被拒绝）。 */
    private void deleteFolder(Path folder) {
        if (loading || index == null) return;
        Path target = folder == null ? null : folder.toAbsolutePath().normalize();
        try {
            AssetFolders.removeEmpty(index, target);
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
            return;
        }
        Path rel = target.equals(index.root) ? null : index.root.relativize(target);
        library.folderRemoved(rel);
        message("已删除空文件夹  " + folderLabel(target));
    }

    /** 只迁移引用，保持所有打开页面的未保存编辑、选区与撤销记录。 */
    private void renameAssetFolder(Path folder) {
        if (folder == null || loading || index == null || board.blocked || (file != null && !ready())) return;
        Path source = folder.toAbsolutePath().normalize();
        String name = source.getFileName().toString();
        String input = Dialogs.input(this, "重命名资源目录", "新名称（同步布局和合图引用）", name);
        if (input == null || input.trim().isEmpty() || name.equals(input.trim())) return;
        rememberTab();
        Path project = index.projectRoot();
        board.blocked = loading = true;
        message("正在检查布局和合图引用…");
        new SwingWorker<AssetFolders.RenameResult, Void>() {
            private AssetIndex disk;
            @Override protected AssetFolders.RenameResult doInBackground() throws IOException {
                disk = new AssetIndex(project);
                AssetFolders.RenameResult result = AssetFolders.rename(disk, source, input);
                disk.prepareTextures();
                return result;
            }
            @Override protected void done() {
                board.blocked = loading = false;
                AssetFolders.RenameResult result;
                try { result = get(); }
                catch (Exception ex) {
                    warning("目录改名失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                    return;
                }
                Path target = result.target;
                AssetRename.migrateIndex(index, source, target);
                index.useTextures(disk);
                for (LayoutTab tab : tabs) {
                    PreviewScene scene = tab.page.scene;
                    Path base = scene.base;
                    result.references.sync(tab.file);
                    Runnable fix = () -> AssetRename.remap(scene.doc, base, source, target);
                    fix.run();
                    tab.page.history.afterExistingSteps(fix);
                    scene.relocateFolder(source, target);
                    tab.file.relocate(AssetRename.shifted(tab.file.path, source, target), scene.base);
                    if (tab.dirty()) {
                        tab.drafts.invalidatePaths(index.root, tab.file.path);
                        captureDraft(tab);
                    }
                }
                copiedNodes.visitCopies((doc, base) -> AssetRename.remap(doc, base, source, target));
                copiedNodes.relocateBase(source, target);
                library.folderRenamed(index.root.relativize(source), index.root.relativize(target));
                layouts.rename(source, target);
                refreshFiles();
                if (file != null) {
                    layouts.revealLoaded(file.path);
                    properties.refresh();
                }
                updateTabs();
                message("已重命名目录    " + name + " → " + target.getFileName()
                        + "    ·    同步 " + result.references.references + " 处引用");
            }
        }.execute();
    }

    private void moveImages(List<Path> images, Path directory) {
        if (loading || index == null || board.blocked || images.isEmpty() || (file != null && !ready())) return;
        Path folder = directory.toAbsolutePath().normalize();
        if (images.stream().allMatch(image -> folder.equals(image.getParent()))) {
            message("所选单图已在此目录");
            return;
        }
        rememberTab();
        Path root = index.projectRoot();
        board.blocked = loading = true;
        message("正在移动 " + images.size() + " 张单图并检查布局、预制体和合图引用…");
        new SwingWorker<ImageMove, Void>() {
            private AssetIndex disk;
            @Override protected ImageMove doInBackground() throws IOException {
                disk = new AssetIndex(root);
                ImageMove move = new ImageMove(disk, images, folder);
                disk.prepareTextures();
                return move;
            }
            @Override protected void done() {
                board.blocked = loading = false;
                ImageMove move;
                try { move = get(); }
                catch (Exception ex) {
                    warning("移动单图失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                    return;
                }
                move.updateIndex(index);
                index.useTextures(disk);
                syncMovedAssets(move.paths, move.references::sync);
                library.imagesMoved(move.paths);
                String name = folder.equals(index.root) ? "资源根目录" : index.root.relativize(folder).toString();
                message("已移动 " + move.paths.size() + " 张单图到 " + name
                        + "    ·    更新 " + move.references.updatedFiles.size() + " 个引用文件");
            }
        }.execute();
    }

    private void syncMovedAssets(Map<Path, Path> moved, java.util.function.Consumer<LayoutFile> sync) {
        for (LayoutTab tab : tabs) {
            PreviewScene scene = tab.page.scene;
            sync.accept(tab.file);
            scene.relocateAssets(moved);
            if (AssetRename.remap(scene.doc, scene.base, moved) > 0 && tab.dirty()) {
                tab.drafts.invalidatePaths(index.root, tab.file.path);
                captureDraft(tab);
            }
            tab.page.history.afterExistingSteps(() -> AssetRename.remap(scene.doc, scene.base, moved));
        }
        copiedNodes.visitCopies((doc, base) -> AssetRename.remap(doc, base, moved));
        if (file != null) properties.refresh();
        updateTabs();
    }

    private void moveAtlas(Path source, Path folder) {
        if (loading || index == null || board.blocked || !ready()) return;
        if (folder.equals(source.getParent())) { message("合图已在此目录"); return; }
        Path root = index.projectRoot();
        board.blocked = loading = true;
        message("正在移动合图并更新布局引用…");
        new SwingWorker<AtlasMove, Void>() {
            @Override protected AtlasMove doInBackground() throws IOException {
                return AtlasMove.move(new AssetIndex(root), source, folder);
            }
            @Override protected void done() {
                board.blocked = loading = false;
                AtlasMove move;
                try { move = get(); }
                catch (Exception ex) {
                    warning("移动合图失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                    return;
                }
                move.updateIndex(index);
                Map<Path, Path> moved = move.paths;
                syncMovedAssets(moved, move::sync);
                library.atlasMoved(moved.get(source), moved);
                message("已移动到 " + index.root.relativize(moved.get(source)) + "    ·    更新 " + move.layouts + " 个布局或预制体");
            }
        }.execute();
    }

    private void showTrash() {
        if (index == null || loading || board.blocked) return;
        Path backups = ProjectDeletion.backups(index.root);
        board.blocked = loading = true;
        new SwingWorker<List<TrashEntry>, Void>() {
            @Override protected List<TrashEntry> doInBackground() throws IOException {
                return TrashEntry.list(backups);
            }
            @Override protected void done() {
                board.blocked = loading = false;
                try {
                    List<TrashEntry> entries = get();
                    if (entries.isEmpty()) { message("当前项目没有删除备份"); return; }
                    javax.swing.JList<TrashEntry> list = new javax.swing.JList<>(entries.toArray(new TrashEntry[0]));
                    int choice = Dialogs.choose(LayoutStudio.this, "回收站", "恢复到原目录，保留备份，不覆盖已有文件。",
                            resultList(list), new String[]{"取消", "恢复所选版本"}, 0);
                    if (choice == 1 && list.getSelectedValue() != null) restoreEntry(list.getSelectedValue());
                } catch (Exception ex) {
                    warning("打开回收站失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                }
            }
        }.execute();
    }

    private void restoreEntry(TrashEntry entry) {
        Path project = index.projectRoot();
        if (findTab(index.root.resolve(entry.relative)) != null) {
            warning("请先关闭同名布局标签，再恢复备份");
            return;
        }
        board.blocked = loading = true;
        message("正在恢复    " + entry.relative);
        new SwingWorker<AssetIndex, Void>() {
            boolean restored;
            @Override protected AssetIndex doInBackground() throws IOException {
                entry.restore(new AssetIndex(project));
                restored = true;
                return new AssetIndex(project).prepareTextures();
            }
            @Override protected void done() {
                board.blocked = loading = false;
                try {
                    index = get();
                    library.open(index);
                    refreshFiles();
                    if (index.files.contains(entry.relative)) library.reveal(entry.relative);
                    else layouts.reveal(index.root.resolve(entry.relative));
                    message("已恢复    " + entry.relative);
                } catch (Exception ex) {
                    warning((restored ? "已恢复，刷新目录失败    " : "恢复失败    ")
                            + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                }
            }
        }.execute();
    }

    private void deleteLayout() {
        Path path = layouts.selectedFile();
        if (path == null || loading) return;
        layouts.cancelOpen();
        deleteProjectFile(path);
    }

    // 磁盘上和未保存的布局都要检查。删除合图不会顺带改写布局。
    private void deleteProjectFile(Path path) {
        if (index == null || loading || board.blocked || (file != null && !ready())) return;
        AssetIndex project = index;
        boolean atlas = ResourceTree.pack(path);
        boolean resource = atlas || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json");
        LayoutTab opened = resource ? null : findTab(path);
        List<RecoveryDraft.Snapshot> live = new ArrayList<>();
        if (resource) for (LayoutTab tab : tabs) {
            if (tab.dirty() || tab.file.path == null)
                live.add(new RecoveryDraft.Snapshot(project.root, tab.page.scene.base, tab.location(), tab.page.scene.doc));
        }
        board.blocked = loading = true;
        message(resource ? "正在检查资源引用…" : "正在检查布局文件…");
        new SwingWorker<ProjectDeletion, Void>() {
            ResourceReferences refs;
            @Override protected ProjectDeletion doInBackground() throws IOException {
                AssetIndex disk = resource ? new AssetIndex(project.projectRoot()) : project;
                ProjectDeletion plan = resource && !atlas ? ProjectDeletion.resource(disk, path) : new ProjectDeletion(disk, path);
                if (resource) {
                    refs = new ResourceReferences(disk.root, path, null, disk.files);
                    refs.scan(disk.layouts, null);
                    for (RecoveryDraft.Snapshot s : live)
                        refs.inspect(s.document(), s.base, null, true, "未保存    " + s.name);
                }
                return plan;
            }

            @Override protected void done() {
                boolean started = false;
                try {
                    ProjectDeletion plan = get();
                    StringBuilder prompt = new StringBuilder("将以下文件移到删除备份：");
                    for (Path item : plan.paths()) prompt.append("\n").append(project.root.relativize(item));
                    boolean dirty = opened != null && opened.dirty();
                    if (resource) {
                        if (atlas) prompt.append("\n\n保留原始单图。");
                        if (atlas && !AtlasManifest.isManifest(path)) prompt.append("外部合图只移走描述文件，保留贴图。");
                        if (!refs.hits.isEmpty()) {
                            prompt.append("\n仍有 ").append(refs.hits.size()).append(" 处引用，删除后会缺失资源。");
                            for (int i = 0; i < Math.min(3, refs.hits.size()); i++)
                                prompt.append("\n").append(brief(refs.hits.get(i).toString(), 65));
                            prompt.append("\n建议先取消，通过「查找资源引用」替换后再删除。");
                        }
                        if (!refs.issues.isEmpty()) prompt.append("\n有 ").append(refs.issues.size()).append(" 项无法检查，可能还有其他引用。");
                    } else {
                        if (dirty) prompt.append("\n此标签有未保存的修改，将单独备份并关闭标签。");
                        prompt.append("\n不会删除图片、字体，也不会修改游戏代码。");
                    }
                    prompt.append("\n可在布局树右键选择「回收站」恢复。");
                    boolean risk = resource && (!refs.hits.isEmpty() || !refs.issues.isEmpty());
                    int choice = Dialogs.choose(LayoutStudio.this, atlas ? "删除合图" : resource ? "删除资源" : "删除布局",
                            prompt.toString(), new String[]{"取消", risk ? "仍然删除" : "备份并删除"}, 0, true);
                    if (choice != 1) {
                        message("已取消删除");
                        return;
                    }
                    archiveProjectFile(plan, path, opened, dirty ? opened.file.encode(path.getParent()) : null);
                    started = true;
                } catch (Exception ex) {
                    warning("无法删除    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                } finally {
                    if (!started) board.blocked = loading = false;
                }
            }
        }.execute();
    }

    private void archiveProjectFile(ProjectDeletion plan, Path path, LayoutTab opened, byte[] unsaved) {
        Path backups = ProjectDeletion.backups(index.root);
        message("正在备份并删除    " + path.getFileName());
        new SwingWorker<Path, Void>() {
            @Override protected Path doInBackground() throws IOException {
                return plan.archive(backups, unsaved);
            }

            @Override protected void done() {
                board.blocked = loading = false;
                Path backup;
                try {
                    backup = get();
                } catch (Exception ex) {
                    warning("删除失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                    return;
                }
                if (plan.atlas || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")) {
                    for (Path removed : plan.paths()) index.unregisterFile(index.root.relativize(removed));
                    index.invalidateTextures();
                    if (plan.atlas) library.atlasDeleted(path);
                    else library.assetsChanged();
                    if (file != null) properties.refresh();
                } else {
                    index.layouts.remove(index.root.relativize(path));
                    refreshFiles();
                    if (opened != null) closeConfirmed(opened);
                    else if (file != null) layouts.revealLoaded(file.path);
                }
                refreshInfo();
                message("已删除 " + path.getFileName() + "    ·    备份 " + backup);
            }
        }.execute();
    }

    private void deleteResourceFile(Path path) {
        if (path != null) deleteProjectFile(path.toAbsolutePath().normalize());
    }

    /** 资源列表右键「九宫格压缩导出」：把大图四角拼成小 PNG 并写出九宫格参数 JSON。 */
    private void ninePatchExport(Path file) {
        if (loading || file == null) return;
        Path abs = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(abs)) {
            warning("请选择一张图片再导出九宫格");
            return;
        }
        new NinePatchShrinkDialog(this, abs, this::message).show(exportDirectory("patch", abs.getParent()),
                dir -> rememberExport("patch", dir));
    }

    /** 新建可编辑合图文件（.atlas.json + 空白 .plist / .png），已有合图文件保持不变。 */
    private void createAtlas(Path folder) {
        if (loading || index == null) return;
        Path dir = folder == null ? index.root : folder.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root) || !Files.isDirectory(dir)) {
            warning("请在项目资源目录内新建合图文件    " + index.root);
            return;
        }
        JTextField name = Style.field();
        name.setText("Atlas");
        name.setPreferredSize(new Dimension(300, 32));
        JPanel form = Dialogs.column(
                Style.label(dir.toString(), SMALL, DIM),
                Dialogs.labeled("合图名称", name),
                Style.label("生成 名称.atlas.json / .plist / .png；把「单图」拖到合图文件上即可合成。", SMALL, DIM));
        final Path targetDir = dir;
        Dialogs.Sheet sheet = new Dialogs.Sheet(this, "新建合图文件", null);
        sheet.content(form);
        JButton cancel = Style.button("取消", sheet::close);
        JButton ok = Style.primary("创建", () -> {
            try {
                Path target = AtlasManifest.destination(targetDir, name.getText());
                AtlasManifest.create(target);
                index.registerAtlas(target);
                Path rel = index.root.relativize(target);
                sheet.close();
                library.open(index);
                library.reveal(rel);
                message("已创建合图文件  " + rel + "    ·    拖入单图后，右键合图可切换其他布局的引用");
            } catch (Exception ex) {
                sheet.note(ex.getMessage() == null ? ex.toString() : ex.getMessage(), true);
            }
        });
        name.addActionListener(e -> ok.doClick());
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

    /**
     * 把一张单图合入可编辑合图文件并重新生成 plist / png。
     * 若当前打开了布局，GL 线程里把引用该单图的图片节点切换到合图子图（History 可撤销）。
     */
    private void addSingleToAtlas(Path manifest, AssetIndex.Art art) {
        addImagesToAtlas(manifest, Collections.singletonList(art));
    }

    private void addImagesToAtlas(Path manifest, List<AssetIndex.Art> images) {
        addImagesToAtlas(manifest, images, "");
    }

    private void addImagesToAtlas(Path manifest, List<AssetIndex.Art> images, String suffix) {
        if (loading || board.blocked || index == null || manifest == null || images.isEmpty()) return;
        if (file != null && !ready()) return;
        Path root = index.root;
        Set<Path> sources = new LinkedHashSet<>();
        for (AssetIndex.Art art : images) {
            if (art == null || art.region != null || !art.texture() || !art.file.toAbsolutePath().normalize().startsWith(root)) {
                warning("请使用当前项目的单图");
                return;
            }
            sources.add(art.file.toAbsolutePath().normalize());
        }
        rememberTab();
        LayoutTab current = activeTab;
        board.blocked = loading = true;
        message("正在合并 " + sources.size() + " 张图片…");
        new SwingWorker<Map<Path, AssetIndex.Art>, Void>() {
            String summary;
            boolean repacked;
            AssetIndex disk;
            AtlasManifest.Atlas atlas;

            @Override protected Map<Path, AssetIndex.Art> doInBackground() throws IOException {
                disk = new AssetIndex(root);
                List<AtlasManifest.AddResult> results = AtlasManifest.addAll(manifest, new ArrayList<>(sources), root);
                atlas = results.get(0).atlas;
                long added = results.stream().filter(item -> item.added).count();
                repacked = added != 0;
                disk.prepareTextures();
                summary = manifest.getFileName() + "    ·    新增 " + added + " 张，已有 "
                        + (sources.size() - added) + " 张" + suffix;
                Map<Path, AssetIndex.Art> frames = TextureBatch.atlasSources(root, manifest);
                frames.keySet().retainAll(sources);
                return frames;
            }

            @Override protected void done() {
                boolean queued = false;
                try {
                    Map<Path, AssetIndex.Art> frames = get();
                    index.useTextures(disk);
                    library.atlasUpdated(root.relativize(manifest.toAbsolutePath().normalize()));
                    board.enqueue(() -> {
                        try {
                            if (repacked) refreshAtlas(atlas.file, atlas.plist, atlas.page, null);
                            if (current == null || activeTab != current) {
                                message(summary);
                                return;
                            }
                            TextureBatch row = new TextureBatch(root, current, null, null, frames);
                            if (row.nodes.isEmpty()) {
                                message(summary + "    ·    右键合图可切换其他布局的引用"
                                        + (row.locked == 0 ? "" : "    ·    跳过 " + row.locked + " 个锁定节点"));
                                return;
                            }
                            row.validateAtlas();
                            row.apply(null, board, LayoutStudio.this::warning);
                            board.committed.run();
                            message(summary + "    ·    当前布局已切换 " + row.nodes.size()
                                    + " 处引用，Ctrl+Z 撤销    ·    右键合图可切换其他布局");
                        } catch (RuntimeException ex) {
                            warning("合图已生成，当前布局引用未切换    " + ex.getMessage());
                        } finally { board.blocked = loading = false; }
                    });
                    queued = true;
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (cause instanceof AtlasManifest.Conflict) {
                        Dialogs.choose(LayoutStudio.this, "这张图片已属于其他合图", cause.getMessage(),
                                new String[]{"知道了"}, 0, true);
                    }
                    warning((repacked ? "合图已生成，切换引用失败    " : "合入合图失败    ") + cause.getMessage());
                } finally {
                    if (!queued) board.blocked = loading = false;
                }
            }
        }.execute();
    }

    private void refreshAtlas(Path manifest, Path plist, Path page, Path restored) {
        int failures = 0;
        for (LayoutTab tab : tabs)
            failures += Artwork.refreshAtlas(tab.page.scene, manifest, plist, page, restored);
        if (failures > 0) warning("有 " + failures + " 张图片未能刷新，请检查布局资源");
    }

    private void removeFromAtlas(Path manifestFile, String region) {
        if (loading || board.blocked || index == null || manifestFile == null || region == null || region.isEmpty()) return;
        if (file != null && !ready()) return;
        rememberTab();
        Path project = index.projectRoot();
        board.blocked = loading = true;
        message("正在检查所有布局并准备重新打包…");
        new SwingWorker<AtlasRemoval, Void>() {
            private AssetIndex disk;
            @Override protected AtlasRemoval doInBackground() throws IOException {
                disk = new AssetIndex(project);
                return new AtlasRemoval(disk, manifestFile, region);
            }
            @Override protected void done() {
                try {
                    AtlasRemoval plan = get();
                    String affected = "将从合图中移除 " + region + "，保留原始单图。\n磁盘上的 "
                            + plan.layouts.size() + " 个布局或预制体共 " + plan.references + " 处引用将切回单图。"
                            + "\n打开的标签也会同步，其他未保存的修改将保留。";
                    if (Dialogs.confirm(LayoutStudio.this, "移除合图子图", affected, "移除并切回单图", true)) {
                        commitRemoval(plan, disk);
                        return;
                    }
                    message("已取消移除");
                } catch (Exception ex) {
                    warning("移除子图失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                }
                board.blocked = loading = false;
            }
        }.execute();
    }

    private void commitRemoval(AtlasRemoval plan, AssetIndex disk) {
        message("正在写入合图和 " + plan.layouts.size() + " 个布局或预制体…");
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws IOException {
                plan.commit();
                disk.prepareTextures();
                return null;
            }
            @Override protected void done() {
                try { get(); }
                catch (Exception ex) {
                    board.blocked = loading = false;
                    warning("移除子图失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                    return;
                }
                AtlasRemoval.Link link = plan.link;
                index.useTextures(disk);
                library.atlasUpdated(index.root.relativize(link.manifest));
                board.enqueue(() -> {
                    try {
                        for (LayoutTab tab : tabs) {
                            plan.sync(tab.file);
                            PreviewScene scene = tab.page.scene;
                            if (link.restore(scene.doc, scene.base) > 0 && tab.dirty()) {
                                tab.drafts.invalidatePaths(index.root, tab.file.path);
                                captureDraft(tab);
                            }
                            tab.page.history.afterExistingSteps(() -> link.restore(scene.doc, scene.base));
                        }
                        copiedNodes.visitCopies(link::restore);
                        if (activeTab != null) board.committed.run();
                        message("已移除 " + link.region + "    ·    更新 " + plan.layouts.size()
                                + " 个布局或预制体    ·    合图剩余 " + plan.remaining + " 张");
                        refreshAtlas(link.manifest, link.plist, link.page, link.source);
                    } catch (RuntimeException ex) {
                        warning("已写入磁盘，刷新布局失败    " + ex.getMessage());
                    } finally { board.blocked = loading = false; }
                });
            }
        }.execute();
    }

    /**
     * 合图内容变化后丢弃旧缓存，并把当前布局中引用该合图子图的图片节点切回原单图（不写撤销栈）。
     * 原单图不存在时不切换节点，只丢弃缓存。
     *
     * @return 实际切换的节点数
     */
    public static int rebindRemovedRegion(PreviewScene scene, Path plist, String region, Path sourceFile) {
        if (scene == null || plist == null || region == null) return 0;
        scene.invalidateAtlas(plist);
        if (sourceFile == null || !Files.isRegularFile(sourceFile)) return 0;
        AssetIndex.Art source = new AssetIndex.Art(sourceFile, sourceFile, null, 0, 0, 0, 0, false);
        String expectedPlist = AssetIndex.normalizePath(AssetIndex.relative(scene.base, plist));
        List<Node> nodes = new ArrayList<>();
        Prefab.walk(scene.doc.root, n -> {
            if (!(scene.actors.get(n) instanceof com.badlogic.gdx.scenes.scene2d.ui.Image)) return;
            JsonValue data = n.data.get("FileData");
            if (data == null || !data.isObject()) return;
            if (!AssetIndex.normalizePath(data.getString("Plist", "")).equals(expectedPlist)) return;
            String path = AssetIndex.normalizePath(data.getString("Path", ""));
            if (path.replaceFirst("(?i)\\.png$", "").equals(region)) nodes.add(n);
        });
        for (Node node : nodes) Artwork.replaceTexture(scene, node, source);
        return nodes.size();
    }

    // 把项目资源导出为 atlas.json / plist / png；只处理当前项目索引内的资源。
    private void exportAtlas() {
        if (!ready()) return;
        String name = file.path == null ? "Layout.json" : file.path.getFileName().toString();
        Path root = exportDirectory("atlas", file.path == null ? board.scene.base : file.path.getParent());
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
                    rememberExport("atlas", folder.getParent());
                } catch (Exception ex) {
                    warning("合图导出失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    /**
     * 导入 Cocos Studio 项目：把目录内所有 .csd 转成同目录的 cocos JSON 布局，
     * 保留原 .csd 不动（仍需 Cocos Studio 打开时可直接用），转换完成后打开该项目。
     * 原地转换让 JSON 里的图片相对路径天然命中原资源，无需复制图片。
     */
    // ════ 七、格式导入导出 ════

    private void importCsd() {
        if (loading) return;
        Path start = index == null ? Paths.get(".") : index.projectRoot();
        java.io.File picked = Dialogs.chooseDirectory(this, "导入 Cocos Studio 项目（含 .csd 的目录）", start.toFile());
        if (picked == null) return;
        Path dir = picked.toPath().toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            warning("目录不存在：" + dir);
            return;
        }
        if (!welcomeShown && !discard()) return;

        final Path base = dir;
        board.blocked = loading = true;
        message("正在导入 Cocos Studio 项目  " + dir);
        new SwingWorker<CsdImportResult, Void>() {
            protected CsdImportResult doInBackground() throws Exception {
                List<Path> csd = new ArrayList<>();
                try (java.util.stream.Stream<Path> paths = Files.walk(base)) {
                    paths.filter(Files::isRegularFile)
                            .filter(CsdFormat::isCsd)
                            .forEach(csd::add);
                }
                Collections.sort(csd);
                CsdImportResult result = new CsdImportResult();
                for (Path source : csd) {
                    String name = source.getFileName().toString();
                    Path target = source.resolveSibling(name.substring(0, name.length() - 4) + ".json");
                    // 目标 JSON 比源 .csd 新：视为在编辑器里改过，跳过以免覆盖编辑成果。
                    if (Files.isRegularFile(target) && Files.getLastModifiedTime(target).compareTo(
                            Files.getLastModifiedTime(source)) > 0) {
                        result.skipped++;
                        continue;
                    }
                    byte[] json = CsdFormat.csdToJsonBytes(Files.readAllBytes(source), base);
                    Path tmp = Files.createTempFile(source.getParent(), ".csd-", ".json.tmp");
                    try {
                        Files.write(tmp, json);
                        LayoutDocument.read(tmp); // 转换自检：结构必须能被编辑器识别
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        Files.deleteIfExists(tmp);
                    }
                    result.written.add(target);
                }
                return result;
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    CsdImportResult result = get();
                    if (result.written.isEmpty()) {
                        warning(result.skipped > 0
                                ? "所有 .csd 都已有更新的 JSON（可能在编辑器里改过），未覆盖；请先备份或手动处理"
                                : "该目录里没有找到 .csd 布局文件");
                        return;
                    }
                    String note = result.skipped > 0 ? "    ·    跳过 " + result.skipped + " 个已有更新 JSON 的布局" : "";
                    message("已从 Cocos Studio 导入 " + result.written.size() + " 个布局" + note);
                    scanProject(base, result.written.get(0));
                } catch (Exception ex) {
                    error("导入 CSD 失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    /** CSD 批量导入结果：成功转换的布局 + 因目标 JSON 更新而跳过的数量。 */
    private static final class CsdImportResult {
        public final List<Path> written = new ArrayList<>();
        public int skipped;
    }

    /**
     * 导入 Photoshop 设计稿：把目录内所有 .psd 原地转成 Cocos JSON 布局，
     * 图层 PNG 放在各自主名的子目录里（见 PsdFormat）。原 .psd 保留不动。
     * 转换完成后打开第一个布局。
     */
    private void importPsd() {
        if (loading) return;
        Path start = index == null ? Paths.get(".") : index.projectRoot();
        java.io.File picked = Dialogs.chooseDirectory(this, "导入 PSD 设计稿（含 .psd 的目录）", start.toFile());
        if (picked == null) return;
        Path dir = picked.toPath().toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            warning("目录不存在：" + dir);
            return;
        }
        if (!welcomeShown && !discard()) return;

        final Path base = dir;
        board.blocked = loading = true;
        message("正在导入 PSD 设计稿  " + dir);
        new SwingWorker<PsdImportResult, Void>() {
            protected PsdImportResult doInBackground() throws Exception {
                List<Path> psds = new ArrayList<>();
                try (java.util.stream.Stream<Path> paths = Files.walk(base)) {
                    paths.filter(Files::isRegularFile)
                            .filter(PsdFormat::isPsd)
                            .forEach(psds::add);
                }
                Collections.sort(psds);
                PsdImportResult result = new PsdImportResult();
                for (Path source : psds) {
                    String name = source.getFileName().toString();
                    Path target = source.resolveSibling(name.substring(0, name.length() - 4) + ".json");
                    // 目标 JSON 比源 PSD 新：视为在编辑器里改过，跳过以免覆盖编辑成果。
                    if (Files.isRegularFile(target) && Files.getLastModifiedTime(target).compareTo(
                            Files.getLastModifiedTime(source)) > 0) {
                        result.skipped++;
                        continue;
                    }
                    try {
                        PsdFormat.Result converted = PsdFormat.convert(source, true);
                        result.written.add(converted.json);
                        result.images += converted.imagesWritten;
                        result.nodes += converted.nodes;
                    } catch (Exception ex) {
                        result.failed.add(name + "：" + ex.getMessage());
                    }
                }
                return result;
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    PsdImportResult result = get();
                    if (result.written.isEmpty()) {
                        warning(result.failed.isEmpty()
                                ? (result.skipped > 0
                                    ? "所有 PSD 都已有更新的 JSON（可能在编辑器里改过），未覆盖"
                                    : "该目录里没有找到 .psd 文件")
                                : "PSD 转换全部失败：" + String.join("；", result.failed));
                        return;
                    }
                    StringBuilder note = new StringBuilder();
                    note.append("已从 ").append(result.written.size()).append(" 个 PSD 生成布局")
                            .append("，导出 ").append(result.images).append(" 张图层图片");
                    if (result.skipped > 0) note.append("    ·    跳过 ").append(result.skipped).append(" 个已改过的");
                    if (!result.failed.isEmpty()) note.append("    ·    失败 ").append(result.failed.size()).append(" 个");
                    message(note.toString());
                    if (!result.failed.isEmpty()) warning("部分 PSD 转换失败：" + String.join("；", result.failed));
                    scanProject(base, result.written.get(0));
                } catch (Exception ex) {
                    error("导入 PSD 失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    /**
     * 后台调用本机 Photoshop 切图并烘焙图层样式。
     *
     * <p>纯 Java 的 PsdFormat 无法渲染投影 / 描边等图层样式，本入口让 Photoshop 原生
     * 渲染每个图层，产物直接是可打开的 .layout.json。PS 进程会短暂启动，结束后由
     * PsBatch 负责回收；整个过程不阻塞 EDT。</p>
     */
    private void importPsdViaPhotoshop() {
        if (loading) return;
        Path start = index == null ? Paths.get(".") : index.projectRoot();
        java.io.File picked = Dialogs.chooseDirectory(this, "PS 切图（含 .psd 的目录）", start.toFile());
        if (picked == null) return;
        Path dir = picked.toPath().toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            warning("目录不存在：" + dir);
            return;
        }
        if (!welcomeShown && !discard()) return;

        final Path base = dir;
        board.blocked = loading = true;
        message("正在后台启动 Photoshop 切图  " + dir);
        new SwingWorker<PsBatch.Result, Void>() {
            protected PsBatch.Result doInBackground() throws Exception {
                Path psExe;
                try {
                    psExe = PsBatch.findPhotoshop();
                } catch (PsBatch.NotFoundException e) {
                    throw e;
                }
                List<Path> psds = new ArrayList<>();
                try (java.util.stream.Stream<Path> paths = Files.walk(base)) {
                    paths.filter(Files::isRegularFile).filter(PsdFormat::isPsd).forEach(psds::add);
                }
                Collections.sort(psds);
                if (psds.isEmpty()) throw new IOException("该目录里没有找到 .psd 文件");
                // 每个 PSD 留出约 90 秒（大设计稿 + PS 冷启动）
                long timeout = Math.max(120_000L, psds.size() * 90_000L);
                return PsBatch.run(psExe, psds, timeout);
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    PsBatch.Result result = get();
                    if (!result.ok || result.succeeded == 0) {
                        warning("Photoshop 切图失败：" + tailLines(result.log)
                                + "\n\n请确认：PS 可正常启动、PSD 未被占用、脚本未被安全软件拦截。"
                                + "\n若 PS 装在非标准位置，可设置环境变量 LAYOUT_STUDIO_PS 指向 Photoshop.exe。");
                        return;
                    }
                    message("Photoshop 切图完成：" + result.succeeded + " 个 PSD，"
                            + result.images + " 张带效果的图层图片");
                    // 切图直接产出 <名>.layout.json，扫描后打开第一个
                    List<Path> layouts = new ArrayList<>();
                    try (java.util.stream.Stream<Path> paths = Files.walk(base)) {
                        paths.filter(Files::isRegularFile)
                                .filter(p -> p.getFileName().toString().endsWith(".layout.json"))
                                .forEach(layouts::add);
                    } catch (IOException ignored) { }
                    Collections.sort(layouts);
                    scanProject(base, layouts.isEmpty() ? null : layouts.get(0));
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (cause instanceof PsBatch.NotFoundException) {
                        warning(cause.getMessage());
                    } else {
                        error("PS 切图失败    " + cause.getMessage());
                    }
                }
            }
        }.execute();
    }

    /** 取日志末尾几行，便于在提示里定位失败原因。 */
    private static String tailLines(String log) {
        if (log == null || log.trim().isEmpty()) return "（无日志）";
        String[] lines = log.trim().split("\\R");
        int from = Math.max(0, lines.length - 6);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < lines.length; i++) sb.append(lines[i]).append('\n');
        return sb.toString().trim();
    }

    /** PSD 批量导入结果。 */
    private static final class PsdImportResult {
        public final List<Path> written = new ArrayList<>();
        public final List<String> failed = new ArrayList<>();
        public int skipped, images, nodes;
    }

    /**
     * 导入 Photoshop 切图脚本产物：目录内所有 Spine 风格 JSON + 同目录 PNG，
     * 转成编辑器原生 Cocos 布局（见 SlicedImportFormat）。原切图 JSON 与 PNG 保留不动。
     */
    private void importSlices() {
        if (loading) return;
        Path start = index == null ? Paths.get(".") : index.projectRoot();
        java.io.File picked = Dialogs.chooseDirectory(this, "导入切图产物（含切图 JSON 与 PNG 的目录）", start.toFile());
        if (picked == null) return;
        Path dir = picked.toPath().toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            warning("目录不存在：" + dir);
            return;
        }
        if (!welcomeShown && !discard()) return;

        final Path base = dir;
        board.blocked = loading = true;
        message("正在导入切图产物  " + dir);
        new SwingWorker<SlicedImportResult, Void>() {
            protected SlicedImportResult doInBackground() throws Exception {
                return convertSlices(base);
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    SlicedImportResult result = get();
                    if (result.written.isEmpty()) {
                        warning(result.failed.isEmpty()
                                ? (result.skipped > 0
                                    ? "所有切图都已有更新的布局（可能在编辑器里改过），未覆盖"
                                    : "该目录里没有找到切图脚本生成的 JSON")
                                : "切图导入全部失败：" + String.join("；", result.failed));
                        return;
                    }
                    StringBuilder note = new StringBuilder();
                    note.append("已从 ").append(result.written.size()).append(" 份切图生成布局，共 ")
                            .append(result.nodes).append(" 个图元");
                    if (result.missing > 0) note.append("    ·    缺图 ").append(result.missing);
                    if (result.skipped > 0) note.append("    ·    跳过 ").append(result.skipped).append(" 个已改过的");
                    if (!result.failed.isEmpty()) note.append("    ·    失败 ").append(result.failed.size()).append(" 个");
                    message(note.toString());
                    if (!result.failed.isEmpty()) warning("部分切图导入失败：" + String.join("；", result.failed));
                    scanProject(base, result.written.get(0));
                } catch (Exception ex) {
                    error("导入切图失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    /** Photoshop 切图批量导入结果。 */
    private static final class SlicedImportResult {
        public final List<Path> written = new ArrayList<>();
        public final List<String> failed = new ArrayList<>();
        public int skipped, nodes, missing;
    }

    /**
     * 扫描 base 下所有切图脚本产出的描述 JSON，生成对应的 .layout.json。
     * 带时间戳保护：若布局比源 JSON 新（说明在编辑器里改过），跳过不覆盖。
     * 供「导入切图」和「刷新目录」共用。
     */
    private static SlicedImportResult convertSlices(Path base) {
        SlicedImportResult result = new SlicedImportResult();
        List<Path> sources = new ArrayList<>();
        try (java.util.stream.Stream<Path> paths = Files.walk(base)) {
            paths.filter(Files::isRegularFile)
                    .filter(SlicedImportFormat::isSlicedJson)
                    .forEach(sources::add);
        } catch (java.io.IOException ignored) {
            return result;
        }
        Collections.sort(sources);
        for (Path source : sources) {
            String name = source.getFileName().toString();
            String stem = name.substring(0, name.length() - 5);
            Path target = source.resolveSibling(stem + ".layout.json");
            try {
                if (Files.isRegularFile(target) && Files.getLastModifiedTime(target).compareTo(
                        Files.getLastModifiedTime(source)) > 0) {
                    result.skipped++;
                    continue;
                }
                SlicedImportFormat.Result converted = SlicedImportFormat.convert(source);
                result.written.add(converted.json);
                result.nodes += converted.nodes;
                result.missing += converted.missing.size();
            } catch (Exception ex) {
                result.failed.add(name + "：" + ex.getMessage());
            }
        }
        return result;
    }

    // ════ 八、动画与代码生成 ════

    private void toggleCodeGen(Node node, String kind) {
        if (board.blocked || node == null || node.parent == null || node != board.selected || !ready()) return;
        try {
            if (CodeGenMarks.EVENTS.equals(kind)) {
                CodeGenMarks.Settings settings = new EventDialog(this, board.scene.doc.root, node).show();
                if (settings == null || !CodeGenMarks.configure(node, board.history, settings)) return;
                message("已更新 " + node + "    ·    " + settings.events.size() + " 个事件");
            } else {
                if (!CodeGenMarks.toggle(node, board.history, kind)) return;
                message((CodeGenMarks.animation(node) ? "已启用 " : "已取消 ") + node + " 的初始化动画");
            }
            board.committed.run();
            tree.repaint();
        } catch (IllegalArgumentException ex) {
            warning("无法设置事件    " + ex.getMessage());
        }
    }

    private void generateCode() {
        if (loading || file == null || file.path == null || board.scene == null) {
            warning("请先打开一个布局，再生成代码");
            return;
        }
        if (board.blocked || !ready()) return;
        LayoutDocument doc = board.scene.doc;
        if (doc == null) {
            warning("当前布局尚未加载，无法生成代码");
            return;
        }
        LayoutCodeGen.Options options = LayoutCodeGen.defaultsForPath(file.path);
        if (index != null) {
            String rel = AssetIndex.relative(index.root, file.path);
            if (!rel.isEmpty() && !rel.startsWith("..")) options.cocosPath = rel.replaceFirst("(?i)[.]layout[.]json$", ".json");
        }
        // 事件也可播放其他节点的动画，无需为目标开启初始化播放。
        Prefab.walk(doc.root, node -> {
            if (node.name == null) return;
            List<LayoutAnim.Clip> clips = LayoutAnim.read(node.data);
            if (clips.isEmpty()) return;
            com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene.actors.get(node);
            LayoutAnim.Initial initial = actor == null ? new LayoutAnim.Initial()
                    : new LayoutAnim.Initial(new Pose(node, actor));
            options.animations.put(node.name, LayoutAnim.actionExpr(clips, initial, 2));
        });
        Path dest = index == null ? null : index.projectRoot().resolve("core/src/com/tony/dominoes/dialog");
        boolean dominoes = dest != null && Files.isRegularFile(dest.resolve("DmnBaseDialog.java"));
        new CodeDialog(this, doc, options, dominoes, dominoes ? dest : null).show();
    }

    /**
     * 完成导出：把项目里的布局 JSON 与实际用到的资源复制到代码可用目录。
     * 合图会把整张图集页一起复制；没有被引用的图片不会导出。
     */
    private void finishExport() {
        exportJsonFolder(false);
    }

    private void exportCurrentJson() {
        if (!ready()) return;
        int choice = Dialogs.choose(this, "导出当前 JSON",
                "仅导出 JSON 会生成当前画布的副本。连同资源导出会读取磁盘版本，并保留项目目录结构。",
                new String[]{"仅导出 JSON", "JSON 和资源", "取消"}, 0, false);
        if (choice == 1) {
            exportJsonFolder(true);
            return;
        }
        if (choice != 0) return;
        Path dir = exportDirectory("json", file.path == null ? board.scene.base : file.path.getParent());
        String name = file.path == null ? "Layout.json" : file.path.getFileName().toString();
        java.io.File picked = Dialogs.saveFile(this, "导出当前 JSON 副本", dir.toFile(),
                dir.resolve("Copy_" + name).toFile(),
                new javax.swing.filechooser.FileNameExtensionFilter("布局 JSON", "json"), "导出");
        if (picked == null) return;
        Path target = picked.toPath().toAbsolutePath().normalize();
        if (!target.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
            target = target.resolveSibling(target.getFileName() + ".json");
        try {
            boolean exists = Files.exists(target);
            if (findTab(target) != null || (exists && file.path != null && Files.exists(file.path)
                    && Files.isSameFile(file.path, target))) {
                warning("请为副本选择其他文件名，更新原文件请用保存");
                return;
            }
            if (exists && !Dialogs.confirm(this, "文件已存在", "覆盖 " + target + "？", "覆盖", true)) return;
            new LayoutFile(board.scene.doc, board.scene.base).save(target, exists);
            rememberExport("json", target.getParent());
            message("已导出当前布局副本    " + target);
        } catch (Exception ex) {
            warning("导出 JSON 失败    " + ex.getMessage());
        }
    }

    private void exportJsonFolder(boolean single) {
        if (loading) return;
        if (index == null) {
            warning("请先打开一个项目，再完成导出");
            return;
        }
        if (single && file != null && file.path == null) {
            if (!save(false)) return;
        } else if (!prepareDiskExport(single)) return;
        Path current = single ? file.path : null;
        AssetIndex projectIndex = index;
        if (single && !current.startsWith(projectIndex.root)) {
            warning("请先将布局保存到本项目资源目录内");
            return;
        }
        java.io.File picked = Dialogs.chooseDirectory(this, single ? "导出当前 JSON 和资源" : "完成导出：选择输出目录（建议空目录）",
                exportDirectory("jsonFolder", index.projectRoot()).toFile());
        if (picked == null) return;
        Path out = picked.toPath().toAbsolutePath().normalize();
        if (out.startsWith(index.root)) {
            warning("输出目录不能放在项目目录内部    " + out);
            return;
        }
        board.blocked = loading = true;
        message("正在检查布局、合图和字体依赖…");
        new SwingWorker<FinalExport.Plan, Void>() {
            protected FinalExport.Plan doInBackground() throws Exception {
                return single ? FinalExport.plan(Collections.singletonList(current), projectIndex.root, out)
                        : FinalExport.plan(projectIndex, out);
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    FinalExport.Plan plan = get();
                    List<String> lines = new ArrayList<>();
                    lines.add("输出目录    " + out);
                    for (String fix : plan.repairs) lines.add("仅修复导出副本    " + fix);
                    for (String issue : plan.missing) lines.add("缺失或异常    " + issue);
                    for (String path : plan.overwrite) lines.add("将覆盖    " + path);
                    for (Path path : plan.layouts.values()) lines.add("布局    " + path);
                    for (Path path : plan.resources.values()) lines.add("资源    " + path);
                    if (plan.layouts.isEmpty()) {
                        Dialogs.showContent(LayoutStudio.this, "没有可导出的布局", "请检查布局文件",
                                AuditReport.page(lines), "关闭");
                        message("未导出文件");
                        return;
                    }
                    String summary = String.format(Locale.ROOT, "%d 个布局  /  %d 个资源  /  %.2f MB  /  %d 个问题  /  覆盖 %d 项",
                            plan.layouts.size(), plan.resources.size(), plan.bytes / 1048576.0,
                            plan.missing.size(), plan.overwrite.size());
                    String action = !plan.missing.isEmpty() ? "仍导出可用文件"
                            : plan.repairs.isEmpty() ? "确认导出" : "导出修复后的副本";
                    int choice = Dialogs.choose(LayoutStudio.this, "导出前检查", summary,
                            AuditReport.page(lines), new String[]{action, "取消"},
                            plan.missing.isEmpty() && plan.overwrite.isEmpty() ? 0 : 1);
                    if (choice == 0) writeExport(plan);
                    else message("已取消导出，未写入文件");
                } catch (Exception ex) {
                    error("导出检查失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void writeExport(FinalExport.Plan plan) {
        Path out = plan.out;
        board.blocked = loading = true;
        message("正在完成导出  " + out);
        new SwingWorker<FinalExport.Result, Void>() {
            protected FinalExport.Result doInBackground() throws Exception {
                return plan.write();
            }

            protected void done() {
                board.blocked = loading = false;
                try {
                    FinalExport.Result result = get();
                    rememberExport("jsonFolder", out);
                    String note = "已完成导出    " + out + "    ·    " + result.layouts
                            + " 个布局 / " + result.resources + " 个资源";
                    if (!result.missing.isEmpty()) {
                        warning(note + "    ·    缺失 " + result.missing.size());
                        Dialogs.showContent(LayoutStudio.this, "导出时未找到的资源",
                                "以下资源未复制，请检查项目目录",
                                AuditReport.page(result.missing), "关闭");
                    } else message(note);
                } catch (Exception ex) {
                    error("完成导出失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private Path exportDirectory(String type, Path fallback) {
        if (index == null) return fallback;
        JsonValue data = EditorSettings.read(EditorSettings.file(index.root, "exports"));
        for (String key : new String[]{type, "last"}) {
            String path = data.getString(key, "");
            try {
                if (!path.isEmpty() && Files.isDirectory(Paths.get(path))) return Paths.get(path);
            } catch (java.nio.file.InvalidPathException ignored) { /* 设置来自其他电脑时回退 */ }
        }
        return fallback;
    }

    private void rememberExport(String type, Path directory) {
        if (index == null || directory == null) return;
        Path store = EditorSettings.file(index.root, "exports");
        JsonValue data = EditorSettings.read(store);
        for (String key : new String[]{type, "last"}) {
            data.remove(key);
            data.addChild(key, new JsonValue(directory.toString()));
        }
        try { EditorSettings.write(store, data); }
        catch (IOException ex) { warning("保存导出目录失败    " + ex.getMessage()); }
    }

    private boolean prepareDiskExport(boolean single) {
        if (!ready()) return false;
        if (single ? !board.history.dirty() : tabs.stream().noneMatch(LayoutTab::dirty)) return true;
        int choice = Dialogs.choose(this, "导出前保存", (single ? "当前布局" : "已打开的布局") + "有未保存的修改。导出只读取磁盘文件。",
                new String[]{"保存并继续", "使用磁盘版本", "取消"}, 0, true);
        return choice == 1 || (choice == 0 && (single ? save(false) : saveAll()));
    }

    private void exportCocosProject() {
        if (loading || index == null || !ready()) return;
        int choice = Dialogs.choose(this, "导出 Cocos 工程", "Cocos Studio 的画布尺寸由工程统一设置。\n"
                + "全部导出会按场景宽高分组，每组新建一个工程，分别复制所需资源。\n"
                + "用生成的 .ccs 打开工程即可应用尺寸。已有工程会保留。",
                new String[]{"当前布局", "全部布局（按尺寸分组）", "取消"}, 0, false);
        if (choice != 0 && choice != 1) return;
        boolean single = choice == 0;
        if (!prepareDiskExport(single)) return;
        Path root = index.root;
        if (single && (file.path == null || !file.path.startsWith(root))) {
            warning("请先将当前布局保存到项目资源目录");
            return;
        }
        List<Path> scenes = single ? Collections.singletonList(root.relativize(file.path)) : new ArrayList<>(index.layouts);
        if (scenes.isEmpty()) { warning("项目中没有可导出的布局"); return; }
        java.io.File picked = Dialogs.chooseDirectory(this, "选择新建 Cocos 工程的父目录", exportDirectory("project", index.projectRoot()).toFile());
        if (picked == null) return;
        Path out = picked.toPath().toAbsolutePath().normalize();
        board.blocked = loading = true;
        message("正在按场景尺寸导出 Cocos 工程…");
        new SwingWorker<CsdProject.Result, Void>() {
            @Override protected CsdProject.Result doInBackground() throws IOException {
                return CsdProject.export(root, scenes, out);
            }

            @Override protected void done() {
                board.blocked = loading = false;
                try {
                    CsdProject.Result result = get();
                    if (!result.projects.isEmpty()) rememberExport("project", out);
                    String summary = "已导出 " + result.scenes + " 个布局，" + result.projects.size() + " 个 Cocos 工程";
                    Path location = result.projects.size() == 1 ? result.projects.get(0) : out;
                    message(summary + "    " + location);
                    if (!result.errors.isEmpty()) {
                        Dialogs.showContent(LayoutStudio.this, "工程导出问题", summary, AuditReport.page(result.errors), "关闭");
                    } else if (Dialogs.choose(LayoutStudio.this, "工程导出完成", summary + "\n" + location
                            + "\n请打开工程内的 .ccs，让 Cocos 读取同目录的 .cfg 场景尺寸。",
                            new String[]{"打开所在目录", "关闭"}, 0, false) == 0) {
                        SystemFiles.reveal(location, LayoutStudio.this::warning);
                    }
                } catch (Exception ex) {
                    warning("导出 Cocos 工程失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                }
            }
        }.execute();
    }

    private void exportAllCsd() {
        if (loading) return;
        if (index == null) {
            warning("请先打开项目");
            return;
        }
        if (!prepareDiskExport(false)) return;
        List<Path> layouts = new ArrayList<>(index.layouts);
        if (layouts.isEmpty()) {
            warning("项目中没有可导出的布局");
            return;
        }
        Path root = index.root;
        java.io.File picked = Dialogs.chooseDirectory(this, "全部导出 CSD · 选择输出目录", exportDirectory("csdAll", index.projectRoot()).toFile());
        if (picked == null) return;
        Path out = picked.toPath().toAbsolutePath().normalize();
        int choice = Dialogs.choose(this, "全部导出 CSD", "按资源目录结构导出 " + layouts.size()
                + " 个布局及引用的图片、合图和字体到\n" + out + "\n同名 CSD 和资源文件如何处理？",
                new String[]{"跳过已有文件", "覆盖已有文件", "取消"}, 0, true);
        if (choice != 0 && choice != 1) return;
        board.blocked = loading = true;
        message("正在导出 " + layouts.size() + " 个 CSD 布局…");
        new SwingWorker<CsdFormat.ExportResult, Void>() {
            protected CsdFormat.ExportResult doInBackground() {
                return CsdFormat.exportAll(root, layouts, out, choice == 1);
            }

            protected void done() {
                board.blocked = loading = false;
                refreshInfo();
                try {
                    CsdFormat.ExportResult result = get();
                    if (result.written + result.skipped > 0) rememberExport("csdAll", out);
                    String summary = "CSD " + result.written + "（跳过 " + result.skipped + "）    资源 "
                            + result.resources + "（跳过 " + result.skippedResources + "）    问题 " + result.errors.size();
                    message(summary + "    " + out);
                    if (!result.errors.isEmpty()) Dialogs.showContent(LayoutStudio.this, "布局或资源导出问题",
                            summary, AuditReport.page(result.errors), "关闭");
                } catch (Exception ex) {
                    warning("批量导出失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    /** 把当前布局导出为 Cocos Studio 的 .csd（XML）。保留当前 JSON 布局不变。 */
    private void exportCsd() {
        if (!prepareDiskExport(true)) return;
        if (file == null || file.path == null) {
            warning("请先打开一个布局再导出 CSD");
            return;
        }
        Path current = file.path;
        String name = current.getFileName().toString().replaceFirst("(?i)[.]json$", ".csd");
        Path dir = exportDirectory("csd", current.getParent());
        java.io.File picked = Dialogs.saveFile(this, "导出为 Cocos Studio .csd", dir.toFile(),
                dir.resolve(name).toFile(),
                new javax.swing.filechooser.FileNameExtensionFilter("Cocos Studio .csd", "csd"), "导出");
        if (picked == null) return;
        Path target = picked.toPath().toAbsolutePath().normalize();
        if (!target.toString().toLowerCase(Locale.ROOT).endsWith(".csd"))
            target = target.resolveSibling(target.getFileName() + ".csd");
        boolean exists = Files.exists(target);
        if (exists && !Dialogs.confirm(this, "覆盖导出", "覆盖 " + target
                + " ？\n导出到项目外时，将同步更新内容有变化的同名资源和 .csi。", "覆盖并更新", true)) return;
        Path output = target;
        Path assets = index == null ? null : index.root;
        board.blocked = loading = true;
        message("正在导出 CSD 和单图…");
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws IOException {
                CsdFormat.exportFile(current, output, exists, assets);
                return null;
            }
            @Override protected void done() {
                board.blocked = loading = false;
                try {
                    get();
                    rememberExport("csd", output.getParent());
                    message("已导出 Cocos Studio 布局  " + output);
                } catch (Exception ex) {
                    warning("导出 CSD 失败    " + (ex.getCause() == null ? ex : ex.getCause()).getMessage());
                }
            }
        }.execute();
    }

    private void captureDraft() {
        if (loading || welcomeShown || index == null || activeTab == null || board.dragging()) return;
        for (LayoutTab tab : tabs) captureDraft(tab);
    }

    private void captureDraft(LayoutTab tab) {
        if (index == null || !tab.dirty()) return;
        try {
            Board.Page page = tab.page;
            tab.drafts.capture(index.root, page.scene.base, tab.file.path, page.scene.doc, page.history.revision(),
                    () -> {
                        if (tab != activeTab) return;
                        infoState.setToolTipText("草稿已自动保存    " + java.time.LocalTime.now().withNano(0));
                        refreshInfo();
                    });
        } catch (RuntimeException ex) {
            warning("自动保存失败    " + ex.getMessage());
        }
    }

    private static JScrollPane resultList(javax.swing.JList<?> list) {
        Style.list(list);
        list.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        list.setSelectedIndex(0);
        JScrollPane pane = scroll(list);
        pane.setPreferredSize(new Dimension(740, 310));
        return pane;
    }

    private boolean recover(boolean startup) {
        if (loading || restoring != null) return false;
        try {
            while (true) {
                List<RecoveryDraft> drafts = RecoveryDraft.available(RecoveryDraft.FOLDER);
                if (drafts.isEmpty()) {
                    if (!startup) message("没有可恢复的草稿");
                    return false;
                }
                javax.swing.JList<RecoveryDraft> list = new javax.swing.JList<>(drafts.toArray(new RecoveryDraft[0]));
                int choice = Dialogs.choose(this, "恢复草稿", "按保存时间排列。恢复后以未保存副本打开，原文件保持不变。",
                        resultList(list), new String[]{"恢复所选", "稍后处理", "删除所选草稿"}, 0);
                RecoveryDraft draft = list.getSelectedValue();
                if (draft == null || choice < 0 || choice == 1) return false;
                if (choice == 2) {
                    if (Dialogs.confirm(this, "删除草稿", "确认删除此恢复副本？\n" + draft, "删除", true))
                        draft.delete();
                    continue;
                }
                if (!welcomeShown && !discard()) return false;
                if (!draft.claim()) throw new java.io.IOException("该草稿正在其他编辑器中使用");
                restoring = draft;
                closeAnimationPreview();
                board.blocked = loading = true;
                new SwingWorker<AssetIndex, Void>() {
                    public RecoveryDraft.Snapshot snapshot;
                    protected AssetIndex doInBackground() throws Exception {
                        snapshot = draft.read();
                        if (!Files.isDirectory(snapshot.root))
                            throw new java.io.IOException("项目目录不存在，草稿已保留    " + snapshot.root);
                        return new AssetIndex(snapshot.root).prepareTextures();
                    }
                    protected void done() {
                        try { loadPage(null, get(), null, snapshot, null, LoadMode.PROJECT); }
                        catch (Exception ex) { error("恢复失败，草稿已保留    " + ex.getMessage()); }
                    }
                }.execute();
                return true;
            }
        } catch (Exception ex) {
            error("无法读取恢复草稿    " + ex.getMessage());
            return false;
        }
    }

    private boolean save(boolean as) {
        return ready() && saveTab(activeTab, as);
    }

    private boolean saveTab(LayoutTab tab, boolean as) {
        LayoutFile targetFile = tab.file;
        Path target = targetFile.path;
        if (target == null || as) {
            Path dir = target == null ? (index == null ? tab.page.scene.base : layouts.directory()) : target.getParent();
            java.io.File picked = Dialogs.saveFile(this, (as ? "另存为    " : "保存布局    ") + tab.title(), dir.toFile(),
                    dir.resolve(target == null ? "Layout.json" : "Copy_" + target.getFileName()).toFile(),
                    new javax.swing.filechooser.FileNameExtensionFilter("Cocos JSON", "json"), "保存");
            if (picked == null) return false;
            target = picked.toPath().toAbsolutePath().normalize();
            if (!target.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                target = target.resolveSibling(target.getFileName() + ".json");
        }
        try {
            LayoutTab owner = findTab(target);
            if (owner != null && owner != tab) {
                warning("目标已在另一个标签中打开，请选择其他文件    " + target);
                return false;
            }
            boolean exists = Files.exists(target);
            boolean same = target.equals(targetFile.path);
            if ((same && targetFile.externalChange()) || (!same && exists)) {
                String question = same ? "文件在编辑器外已更改或被删除。仍要写入？" : "目标已存在。确认覆盖？";
                if (!Dialogs.confirm(this, "确认保存", question + "\n" + target, "写入", true)) return false;
            }
            targetFile.save(target, exists);
            tab.saved();
            registerLayout(target);
            if (tab != activeTab) layouts.revealLoaded(file.path);
            updateHistory();
            message("已保存    " + target);
            return true;
        } catch (Exception ex) {
            warning("保存失败   " + ex.getMessage());
            return false;
        }
    }

    private boolean saveAll() {
        if (welcomeShown || !ready()) return false;
        int count = 0;
        for (LayoutTab tab : tabs) {
            if (!tab.dirty()) continue;
            if (!saveTab(tab, false)) return false;
            count++;
        }
        message(count == 0 ? "没有需要保存的修改" : "已保存 " + count + " 个布局");
        return true;
    }

    private boolean discard() {
        if (activeTab == null || welcomeShown) return true;
        if (!ready()) return false;
        List<String> names = new ArrayList<>();
        for (LayoutTab tab : tabs) if (tab.dirty()) names.add(tab.location());
        if (names.isEmpty()) return rememberWorkspace();
        javax.swing.JList<String> list = new javax.swing.JList<>(names.toArray(new String[0]));
        int choice = Dialogs.choose(this, "未保存的布局", "以下 " + names.size() + " 个布局有未保存的修改。",
                resultList(list), new String[]{"保存全部", "放弃这些修改", "取消"}, 0);
        // 只有新项目成功打开或确认退出后才释放原标签，加载失败仍能继续编辑。
        return (choice == 1 || (choice == 0 && saveAll())) && rememberWorkspace();
    }

    private boolean rememberWorkspace() {
        if (activeTab == null || index == null) return true;
        rememberTab();
        try {
            Workspace.save(index.root, tabs, activeTab);
        } catch (java.io.IOException ex) {
            warning("保存工作区失败    " + ex.getMessage());
        }
        return true;
    }

    // 打开一个项目根目录（可同时指定要打开的布局），触发资源扫描与首页切换。
    private void project(Path path, Path file) {
        if (loading) return;
        // 首页上没有正在编辑的布局，不需要询问未保存修改。
        if (!welcomeShown && !discard()) return;
        closeAnimationPreview();
        scanProject(path, file);
    }

    /**
     * 重新扫描当前项目目录。外部资源管理器里新增 / 删除的文件不会被文件系统监听器感知，
     * 这里重建 AssetIndex 并刷新资源 / 布局列表；当前画布与未保存修改保持不动。
     */
    private void refreshProject() {
        if (loading) return;
        if (index == null) {
            warning("请先打开一个项目，再刷新目录");
            return;
        }
        Path root = index.projectRoot();
        Path current = file == null ? null : file.path;
        board.blocked = loading = true;
        message("正在刷新目录  " + root);
        new SwingWorker<AssetIndex, Void>() {
            protected AssetIndex doInBackground() throws Exception {
                // 刷新时自动把新切图脚本产出的描述 JSON 转成布局，省去再点一次「导入切图」。
                convertSlices(root);
                return new AssetIndex(root).prepareTextures();
            }

            protected void done() {
                try {
                    AssetIndex next = get();
                    index = next;
                    library.open(index);
                    refreshFiles();
                    if (current != null) layouts.reveal(current);
                    recent.record(index.projectRoot());
                    board.blocked = loading = false;
                    if (current != null && !Files.isRegularFile(current)) {
                        warning("当前布局文件已在外部删除：" + current);
                        if (Dialogs.confirm(LayoutStudio.this, "布局文件已删除",
                                "当前布局文件已在外部删除：\n" + current + "\n\n是否切换到空白画布？",
                                "切换空白画布", true)) open(null);
                        return;
                    }
                    String suffix = index.layouts.isEmpty()
                            ? "    ·    未发现布局：若刚用脚本切图，请确认 .json 与图片目录在本项目内"
                            : "";
                    message("已刷新目录    ·    " + index.layouts.size() + " 个布局 / "
                            + index.files.size() + " 个资源" + suffix);
                } catch (Exception ex) {
                    error(ex.toString());
                }
            }
        }.execute();
    }

    // 扫描项目目录构造 AssetIndex；可选地同时打开某个布局或切换到新目录。
    private void scanProject(Path path, Path file) {
        scanProject(path, file, null);
    }

    private void scanProject(Path path, Path file, Path newDirectory) {
        board.blocked = loading = true;
        message("正在扫描 " + path);
        if (welcomeShown) welcome.message("正在打开项目  " + path + " …", false);
        new SwingWorker<AssetIndex, Void>() {
            protected AssetIndex doInBackground() throws Exception {
                Path root = path;
                if (file != null && path.equals(file.getParent()) && LayoutDocument.assetRoot(path) == null)
                    root = LayoutDocument.read(file).resourceBase();
                return new AssetIndex(root).prepareTextures();
            }

            protected void done() {
                try {
                    AssetIndex next = get();
                    loadPage(file, next, newDirectory, null, null, LoadMode.PROJECT);
                } catch (Exception ex) {
                    error(ex.toString());
                }
            }
        }.execute();
    }

    private LayoutTab findTab(Path path) {
        if (path == null) return null;
        Path key = path.toAbsolutePath().normalize();
        for (LayoutTab tab : tabs) if (key.equals(tab.file.path)) return tab;
        return null;
    }

    private void updateTabs() {
        LayoutWatch.Change change = activeTab == null ? null : activeTab.change;
        String text = file == null || file.path == null ? null : "重新加载";
        String tip = null;
        if (change != null) {
            text = change.label() + (change.kind == LayoutWatch.Kind.MISSING ? " · 另存" : " · 重载");
            tip = change.label() + "    " + change.path + "    ·    Ctrl+R";
        }
        tabBar.update(tabs, activeTab, text, tip);
    }

    private void rememberTab() {
        if (activeTab == null) return;
        activeTab.page = board.snapshot();
        activeTab.locked.clear();
        activeTab.locked.addAll(locked);
        activeTab.expanded.clear();
        paths.forEach((node, path) -> {
            if (tree.isExpanded(path)) activeTab.expanded.add(node);
        });
        activeTab.treeY = tree.getVisibleRect().y;
        captureDraft(activeTab);
    }

    private void removeTab(LayoutTab tab) {
        tabs.remove(tab);
        tab.drafts.shutdown();
        board.releasePage(tab.page);
    }

    private void forgetTabs() {
        pendingTab = null;
        lastNodeQuery = "";
        copiedNodes.clear();
        for (LayoutTab tab : new ArrayList<>(tabs)) removeTab(tab);
        activeTab = null;
        untitledCount = 0;
    }

    private void cycleTab(int delta) {
        if (welcomeShown || tabs.size() < 2) return;
        LayoutTab from = pendingTab != null ? pendingTab : switchingTo != null ? switchingTo : activeTab;
        int i = tabs.indexOf(from);
        activateTab(tabs.get(Math.floorMod(i + delta, tabs.size())));
    }

    private void activateTab(LayoutTab tab) {
        if (switching) {
            pendingTab = tab;
            return;
        }
        if (tab == activeTab || welcomeShown || !tabs.contains(tab) || !ready()) return;
        resumeTab(tab, null, null);
    }

    private void resumeTab(LayoutTab tab, LayoutTab closing, NodeTarget hit) {
        resumeTab(tab, closing, hit, null);
    }

    private void resumeTab(LayoutTab tab, LayoutTab closing, NodeTarget hit, Runnable after) {
        if (closing == null) rememberTab();
        switchingTo = tab;
        board.blocked = loading = switching = true;
        board.resumePage(tab.page, () -> {
            if (closing != null) removeTab(closing);
            showTab(tab, null, hit, true);
            if (after != null) EventQueue.invokeLater(after);
        });
    }

    private void closeTab(LayoutTab tab) {
        if (tab == null || welcomeShown || !tabs.contains(tab) || !ready()) return;
        if (tab.dirty()) {
            int answer = Dialogs.choose(this, "关闭布局", tab.location() + "\n是否保存修改？",
                    new String[]{"保存", "放弃修改", "取消"}, 0, true);
            if (answer != 1 && (answer != 0 || !saveTab(tab, false))) return;
        }
        closeConfirmed(tab);
    }

    private void closeConfirmed(LayoutTab tab) {
        int at = tabs.indexOf(tab);
        if (tab != activeTab) {
            removeTab(tab);
            updateTabs();
        } else if (tabs.size() > 1) {
            resumeTab(tabs.get(at == tabs.size() - 1 ? at - 1 : at + 1), tab, null);
        } else {
            loadPage(null, index, null, null, null, LoadMode.REPLACE);
        }
    }

    private void open(Path path) {
        open(path, null);
    }

    private void open(Path path, NodeTarget hit) {
        if (loading) return;
        if (activeTab != null && !ready()) {
            layouts.revealLoaded(file.path);
            return;
        }
        LayoutTab tab = findTab(path);
        if (tab != null) {
            if (tab != activeTab) resumeTab(tab, null, hit);
            else if (hit != null) focusReference(hit);
            return;
        }
        boolean empty = activeTab != null && file.path == null && activeTab.pristine()
                && board.guides(0).isEmpty() && board.guides(1).isEmpty();
        loadPage(path, index, null, null, hit, empty ? LoadMode.REPLACE : LoadMode.ADD);
    }

    private enum LoadMode { PROJECT, ADD, REPLACE, RELOAD }

    private void loadPage(Path path, AssetIndex next, Path directory, RecoveryDraft.Snapshot draft,
                          NodeTarget hit, LoadMode mode) {
        if (mode == LoadMode.ADD || mode == LoadMode.RELOAD) rememberTab();
        LayoutTab previous = activeTab;
        board.blocked = loading = true;
        switching = mode != LoadMode.PROJECT;
        message("正在加载画布…");
        new SwingWorker<LayoutDocument, Void>() {
            private Workspace workspace;
            @Override protected LayoutDocument doInBackground() throws Exception {
                if (mode == LoadMode.PROJECT && draft == null && path == null && directory == null && next != null) {
                    workspace = Workspace.load(next.root);
                    if (workspace.active != null) return workspace.active.doc;
                }
                return draft != null ? draft.document() : path == null ? LayoutDocument.blank() : LayoutDocument.read(path);
            }

            @Override protected void done() {
                try {
                    LayoutDocument doc = get();
                    Path base = draft != null ? draft.base : doc.file != null ? doc.resourceBase(next == null ? null : next.root) :
                            next == null ? Paths.get(".").toAbsolutePath() :
                            Files.isDirectory(next.root.resolve("cocos")) ? next.root.resolve("cocos") : next.root;
                    boolean reload = mode == LoadMode.RELOAD;
                    board.openPage(doc, base, mode == LoadMode.ADD, reload ? previous.page : null, () -> {
                        if (mode == LoadMode.PROJECT) forgetTabs();
                        if (next != index) {
                            index = next;
                            library.open(index);
                            filter.setText("");
                            refreshFiles();
                            if (index != null) recent.record(index.projectRoot());
                        }
                        if (workspace != null && workspace.active != null) {
                            restoreWorkspace(workspace);
                            return;
                        }
                        int position = tabs.size();
                        if ((mode == LoadMode.REPLACE || reload) && previous != null) {
                            position = tabs.indexOf(previous);
                            removeTab(previous);
                        }
                        String name = draft != null ? "恢复副本  " + draft.name :
                                path == null ? "空白画布 " + (++untitledCount) : "";
                        LayoutTab tab = new LayoutTab(new LayoutFile(doc, base), board.snapshot(), name, LayoutStudio.this::warning);
                        tabs.add(position, tab);
                        if (draft != null) {
                            tab.drafts.adopt(restoring, draft.name);
                            restoring = null;
                            board.history.touch();
                        }
                        if (reload) {
                            library.reloadPreviews();
                            tab.locked.addAll(tab.remap(previous.locked));
                            tab.expanded.addAll(tab.remap(previous.layoutExpanded()));
                            tab.treeY = previous.layoutTreeY();
                            board.selected = LayoutTab.match(previous.page.selected, doc.root);
                            if (board.selected == null || tab.locked.contains(board.selected)) board.selected = doc.root;
                            board.multi.addAll(tab.remap(previous.page.multi));
                            tab.page = board.snapshot();
                        }
                        showTab(tab, directory, hit, reload);
                        if (draft != null) message("已恢复    " + draft.name + "    ·    请另存为，原文件未修改");
                        if (reload && board.scene.warnings.isEmpty()) message("已重新加载布局和资源    " + path);
                    });
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    error(cause.toString());
                }
            }
        }.execute();
    }

    private void restoreWorkspace(Workspace workspace) {
        LayoutTab selectedTab = null;
        for (Workspace.Entry entry : workspace.entries) {
            boolean selected = entry == workspace.active;
            Path base = entry.doc.resourceBase(index.root);
            PreviewScene scene = selected ? board.scene : new PreviewScene(entry.doc, base);
            Board.Page page = entry.page(scene, selected ? board.history : new History());
            board.restorePage(page);
            LayoutTab tab = new LayoutTab(new LayoutFile(entry.doc, base), page, "", this::warning);
            tab.locked.addAll(entry.locked);
            tab.expanded.addAll(entry.expanded);
            tab.treeY = entry.treeY;
            tabs.add(tab);
            if (selected) selectedTab = tab;
        }
        showTab(selectedTab, null, null, true);
        message("已恢复 " + tabs.size() + " 个布局" + (workspace.skipped == 0 ? "" : "    ·    跳过 " + workspace.skipped + " 个失效文件"));
    }

    private void showTab(LayoutTab tab, Path directory, NodeTarget hit, boolean restore) {
        activeTab = tab;
        file = tab.file;
        locked.clear();
        locked.addAll(tab.locked);
        menuNode = null;
        if (file.path != null) registerLayout(file.path);
        else layouts.revealLoaded(directory);
        infoState.setToolTipText(null);
        board.blocked = loading = switching = false;
        showEditor();
        updateHistory();
        rebuild(tab.page.selected);
        if (restore) {
            for (Node n : tab.expanded) if (paths.containsKey(n)) tree.expandPath(paths.get(n));
            List<Node> nodes = new ArrayList<>(tab.page.multi);
            if (nodes.size() > 1) {
                nodes.remove(tab.page.selected);
                nodes.add(tab.page.selected);
                selectMany(nodes, false);
            }
            Rectangle visible = tree.getVisibleRect();
            visible.y = tab.treeY;
            tree.scrollRectToVisible(visible);
        }
        problems.setVisible(!board.scene.warnings.isEmpty());
        problems.setText("资源提示  " + board.scene.warnings.size());
        if (!board.scene.missingFonts.isEmpty())
            warning("有 " + board.scene.missingFonts.size() + " 个位图字体缺失，已用默认字体显示    ·    选中对应文字后在右侧「字体」中重新选择");
        else message(file.path == null ? "选中布局，或双击右侧图片放入画布" : file.path.toString());
        if (hit != null) focusReference(hit);
        flushPendingTab();
    }

    private void flushPendingTab() {
        LayoutTab tab = pendingTab;
        switchingTo = pendingTab = null;
        if (tab != null && tabs.contains(tab) && tab != activeTab) EventQueue.invokeLater(() -> activateTab(tab));
    }

    /** 文件读取在后台串行进行。完成时再次核对标签和磁盘基线，忽略期间的另存、关闭和项目切换。 */
    private void checkDisk() {
        if (checkingDisk || loading || welcomeShown || activeTab == null || !isDisplayable()) return;
        Map<LayoutTab, LayoutWatch> checks = new java.util.LinkedHashMap<>();
        for (LayoutTab tab : tabs) {
            if (tab.file.path != null) checks.put(tab, new LayoutWatch(tab.file, tab.page.scene.sourceTimes()));
        }
        if (checks.isEmpty()) return;
        checkingDisk = true;
        new SwingWorker<Map<LayoutTab, LayoutWatch.Change>, Void>() {
            @Override protected Map<LayoutTab, LayoutWatch.Change> doInBackground() {
                Map<LayoutTab, LayoutWatch.Change> changes = new IdentityHashMap<>();
                checks.forEach((tab, watch) -> changes.put(tab, watch.check()));
                return changes;
            }

            @Override protected void done() {
                checkingDisk = false;
                if (loading || welcomeShown || activeTab == null) return;
                boolean refresh = false, stable = false;
                try {
                    for (Map.Entry<LayoutTab, LayoutWatch.Change> entry : get().entrySet()) {
                        LayoutTab tab = entry.getKey();
                        if (!tabs.contains(tab) || !checks.get(tab).current(tab.file)) continue;
                        LayoutWatch.Change change = entry.getValue();
                        if (change == null && tab.change == null) continue;
                        if (change != null && change.same(tab.change)) {
                            if (tab == activeTab && change.reloadable()) stable = true;
                            continue;
                        }
                        tab.change = change;
                        tab.reloadFailed = false;
                        refresh = true;
                    }
                    if (refresh) updateTabs();
                    // 连续两次检测到同一版本才尝试，避开保存一半的 JSON 和贴图。
                    if (stable && !activeTab.reloadFailed && isActive()
                            && !board.interacting() && board.device == null && !properties.hasPendingInput()
                            && !(getFocusOwner() instanceof javax.swing.text.JTextComponent)
                            && javax.swing.MenuSelectionManager.defaultManager().getSelectedPath().length == 0) {
                        if (activeTab.pristine() && !board.isolated()) reloadTab(true);
                        else if (activeTab.change.kind == LayoutWatch.Kind.RESOURCE) refreshEditedImage(activeTab);
                    }
                } catch (Exception ex) {
                    warning("检测磁盘变化失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void refreshEditedImage(LayoutTab tab) {
        LayoutWatch.Change change = tab.change;
        tab.reloadFailed = true;
        board.enqueue(() -> {
            if (activeTab != tab || tab.change != change || loading) {
                if (tab.change == change) tab.reloadFailed = false;
                return;
            }
            try {
                if (!tab.page.scene.refreshImage(change)) {
                    warning("资源尺寸或类型已变化，请保存后手动重载    " + change.path.getFileName());
                    return;
                }
                tab.change = null;
                tab.reloadFailed = false;
                library.reloadPreviews();
                updateTabs();
                message("图片已更新，保留当前修改和撤销记录    " + change.path.getFileName());
            } catch (RuntimeException ex) {
                warning("图片刷新失败    " + ex.getMessage());
            }
        });
    }

    private void reloadTab(boolean automatic) {
        if (welcomeShown || activeTab == null || file.path == null || !ready()) return;
        if (!Files.isRegularFile(file.path)) {
            if (!automatic) save(true);
            return;
        }
        if (!activeTab.pristine()) {
            if (automatic) return;
            String prompt = activeTab.dirty() ? "重载会放弃当前修改并清空撤销记录。" : "重载会清空此布局的撤销和重做记录。";
            if (Dialogs.choose(this, "重新加载布局", prompt + "\n" + file.path,
                    new String[]{"重载", "取消"}, 1, true) != 0) return;
        }
        // 仅在加载失败、旧标签仍然存活时生效，防止对损坏的文件每两秒反复加载。
        activeTab.reloadFailed = true;
        loadPage(file.path, index, null, null, null, LoadMode.RELOAD);
    }

    private boolean confirmRename(String name) {
        if (index == null || index.sources.references(name).isEmpty()) return true;
        return Dialogs.confirm(this, "检查名称引用",
                "项目中有 findActor 调用使用「" + name + "」，改名不会修改 Java 代码。继续？",
                AuditReport.page(index.sources.references(name)), "继续", true);
    }

    // 画布与布局是否都已加载完成；未就绪时大部分编辑操作会直接返回。
    private boolean ready() {
        if (loading || file == null) return false;
        board.finish(true);
        return properties.apply();
    }

    // 对当前布局运行静态检查，把结果交给 AuditReport 展示。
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

    // 设置画布预览分辨率，仅影响预览效果，不改动布局 JSON。
    private void resolution() {
        if (!ready()) return;
        if (board.isolated()) restoreFullTree(board.editRoot());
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

    /** 打开「参考线位置」弹窗：输入精确坐标添加 / 修改 / 删除参考线（分割线），应用后立即刷新画布与标尺。 */
    private void editGuides() {
        if (loading) return;
        float x = board.scene == null ? 0f : board.scene.doc.width / 2f;
        float y = board.scene == null ? 0f : board.scene.doc.height / 2f;
        GuideDialog.show(this, board.guides(0), board.guides(1), x, y, (vertical, horizontal) -> {
            board.setGuides(0, vertical);
            board.setGuides(1, horizontal);
            message("参考线已更新    ·    垂直 " + vertical.size() + " 条 / 水平 " + horizontal.size() + " 条");
        });
    }

    private void arrange(int mode) {
        if (loading || file == null || !properties.apply()) return;
        if (board.isolated() && (board.selected == board.editRoot() || board.multi.contains(board.editRoot()))) return;
        board.finish(true);
        try {
            Set<Node> selection = new LinkedHashSet<>();
            if (board.multi.size() > 1 && board.multi.contains(board.selected)) selection.addAll(board.multi);
            else if (board.selected != null) selection.add(board.selected);
            else selection.addAll(board.multi);
            Arrange arrange = new Arrange(board.scene, selection);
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

    /** 包裹：选中的分组重新收紧到全部子节点的范围（子节点在画布上的位置保持不变）；选中的文本节点收紧尺寸贴合文字实际大小。 */
    private void wrapGroup() {
        if (loading || file == null || !properties.apply()) return;
        board.finish(true);
        Node lead = board.selected;
        if (lead == null || board.scene == null) {
            warning("请先选中要包裹的分组或文本节点");
            return;
        }
        Set<Node> selection = new LinkedHashSet<>(board.multi);
        selection.add(lead);
        try {
            List<Node> changed = Arrange.wrap(board.scene, board.history, selection, lead);
            if (changed.isEmpty()) {
                Node subject = lead;
                for (Node n : selection) {
                    if (n != null && board.scene.actors.containsKey(n)
                            && ("Group".equals(n.kind()) || Arrange.isText(n, board.scene.actors.get(n)))) {
                        subject = n;
                        break;
                    }
                }
                boolean text = Arrange.isText(subject, board.scene.actors.get(subject));
                message((text ? "文本 " : "分组") + "已紧贴" + (text ? "文字" : "子节点") + "，无需调整    " + subject);
                return;
            }
            properties.refresh();
            updateHistory();
            if (changed.size() == 1) {
                Node only = changed.get(0);
                com.badlogic.gdx.scenes.scene2d.Actor actor = board.scene.actors.get(only);
                if (Arrange.isText(only, actor)) {
                    message("已包裹文本    " + only + "    ·    尺寸 " + numberText(actor.getWidth())
                            + " × " + numberText(actor.getHeight()) + "，锚点位置保持不变");
                } else {
                    message("已重新包裹    " + only + "    ·    子节点 " + only.children.size() + " 个，位置保持不变");
                }
            } else {
                int groups = 0, texts = 0;
                for (Node n : changed) {
                    if (Arrange.isText(n, board.scene.actors.get(n))) texts++;
                    else groups++;
                }
                StringBuilder detail = new StringBuilder();
                if (groups > 0) detail.append("分组 ").append(groups).append(" 个");
                if (texts > 0) detail.append(detail.length() > 0 ? " / " : "").append("文本 ").append(texts).append(" 个");
                message("已重新包裹    " + changed.size() + " 个节点    ·    " + detail);
            }
        } catch (IllegalArgumentException ex) {
            warning(ex.getMessage());
        }
    }

    private void batchReplace(AssetIndex.Art source) {
        if (source != null && source.texture()) replaceImages(source, null);
    }

    private void replaceImages(AssetIndex.Art source, Path manifest) {
        if (index == null || board.blocked || !ready()) return;
        if (board.device != null) {
            warning("请先退出分辨率预览，再切换图片引用");
            return;
        }
        rememberTab();
        Path root = index.root;
        List<Path> files = new ArrayList<>(index.files);
        List<Path> remaining = new ArrayList<>(index.layouts);
        List<TextureBatch> rows = new ArrayList<>();
        List<LayoutTab> openTabs = new ArrayList<>(tabs);
        for (LayoutTab tab : openTabs) {
            if (tab.file.path != null && tab.file.path.startsWith(root))
                remaining.remove(root.relativize(tab.file.path));
        }
        board.blocked = loading = true;
        message(manifest == null ? "正在查找可替换的图片…" : "正在匹配各布局中的单图引用…");
        new SwingWorker<List<AssetIndex.Art>, Void>() {
            final List<String> errors = new ArrayList<>();
            Map<Path, AssetIndex.Art> atlas;

            @Override protected List<AssetIndex.Art> doInBackground() throws IOException {
                if (manifest != null) atlas = TextureBatch.atlasSources(root, manifest);
                for (Path rel : remaining) {
                    try {
                        LayoutDocument doc = LayoutDocument.read(root.resolve(rel));
                        TextureBatch match = new TextureBatch(root, null, doc, source, atlas);
                        if (!match.nodes.isEmpty()) rows.add(match);
                    } catch (Exception e) { errors.add(rel + "    " + e.getMessage()); }
                }
                if (atlas != null) return Collections.emptyList();
                List<AssetIndex.Art> choices = new ArrayList<>(AssetIndex.collectTextures(root, files));
                choices.removeIf(art -> art.file.equals(source.file) && java.util.Objects.equals(art.region, source.region));
                return choices;
            }

            @Override protected void done() {
                boolean queued = false;
                try {
                    List<AssetIndex.Art> choices = get();
                    int at = 0;
                    for (LayoutTab tab : openTabs) rows.add(at++, new TextureBatch(root, tab, null, source, atlas));
                    int lockedCount = rows.stream().mapToInt(row -> row.locked).sum();
                    rows.removeIf(row -> row.nodes.isEmpty());
                    String summary = "跳过 " + lockedCount + " 个锁定节点    ·    " + errors.size() + " 个文件读取失败";
                    if (rows.isEmpty() || (manifest == null && choices.isEmpty())) {
                        String reason = (manifest != null ? "没有需要切换到该合图的单图引用"
                                : rows.isEmpty() ? "未找到可替换的图片节点" : "没有其他可用图片") + "    " + summary;
                        warning(reason);
                        if (!errors.isEmpty()) Dialogs.showContent(LayoutStudio.this,
                                manifest == null ? "批量替换图片" : "切换合图引用", reason,
                                AuditReport.page(errors), "关闭");
                        return;
                    }
                    if (manifest != null) {
                        List<TextureBatch> selected = TextureBatchDialog.confirmAtlas(LayoutStudio.this, root, manifest,
                                rows, summary, errors);
                        if (selected.isEmpty()) {
                            message("已取消切换合图引用");
                            return;
                        }
                        board.enqueue(() -> applyBatch(selected, null));
                        queued = true;
                        return;
                    }
                    TextureBatchDialog dialog = new TextureBatchDialog(root, choices, rows);
                    AssetIndex.Art target = dialog.show(LayoutStudio.this, AssetIndex.textureTooltip(source, root), summary, errors);
                    if (target == null) {
                        message("已取消批量替换");
                        return;
                    }
                    List<TextureBatch> selected = dialog.selected();
                    AssetIndex.Art resolved = resolveTexture(target);
                    if (resolved == null) return;
                    board.enqueue(() -> applyBatch(selected, resolved));
                    queued = true;
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    warning("批量替换失败    " + cause.getMessage());
                } finally {
                    if (!queued) board.blocked = loading = false;
                }
            }
        }.execute();
    }

    private void applyBatch(List<TextureBatch> selected, AssetIndex.Art target) {
        int changed = 0, count = 0;
        TextureBatch current = null;
        try {
            // 只解码目标图，提前检查所有九宫格，避免在替换到一半时才发现尺寸不兼容。
            PreviewScene probe = new PreviewScene(board.scene.doc, board.scene.base);
            try {
                com.badlogic.gdx.graphics.g2d.TextureRegion region = target == null ? null : probe.textureRegion(target);
                Set<AssetIndex.Art> checked = new HashSet<>();
                for (TextureBatch row : selected) {
                    current = row;
                    if (region != null) row.validate(region.getRegionWidth(), region.getRegionHeight());
                    else {
                        for (AssetIndex.Art frame : row.regions().values())
                            if (checked.add(frame)) probe.textureRegion(frame);
                        row.validateAtlas();
                    }
                }
            } finally { probe.dispose(); }
            for (TextureBatch row : selected) {
                current = row;
                if (target == null && row.scene.root != null)
                    row.scene.invalidateAtlas(row.regions().values().iterator().next().file);
                LayoutTab tab = row.apply(target, board, this::warning);
                if (row.open == null) tabs.add(tab);
                changed++;
                count += row.nodes.size();
            }
            message("已替换 " + count + " 处图片    ·    " + changed + " 个布局    ·    尚未保存，可在各页撤销");
        } catch (RuntimeException e) {
            warning("已更改 " + changed + " 个布局，替换中止    " + (current == null ? "" : current + "    ") + e.getMessage());
        } finally {
            board.blocked = loading = false;
            if (changed > 0) {
                rebuild(board.selected);
                updateHistory();
            }
        }
    }

    private void findReferences(Path resource, String region) {
        if (index == null || resource == null || !ready()) return;
        AssetIndex projectIndex = index;
        History history = board.history;
        long revision = history.revision();
        Path current = file.path;
        List<Path> files = new ArrayList<>(index.files);
        List<Path> layouts = new ArrayList<>(index.layouts);
        // 用各标签的当前 JSON 替代磁盘旧版本。未命名标签也按身份定位，不能只依赖路径。
        List<LayoutTab> openTabs = new ArrayList<>(tabs);
        List<RecoveryDraft.Snapshot> snapshots = new ArrayList<>();
        List<Path> sources = new ArrayList<>();
        Map<ResourceReferences.Hit, LayoutTab> owners = new IdentityHashMap<>();
        for (LayoutTab tab : openTabs) {
            String label = (tab == activeTab ? "当前画布    " : "已打开    ") + tab.location();
            snapshots.add(new RecoveryDraft.Snapshot(index.root, tab.page.scene.base, label, tab.page.scene.doc));
            sources.add(tab.file.path);
            if (tab.file.path != null && tab.file.path.startsWith(index.root))
                layouts.remove(index.root.relativize(tab.file.path));
        }
        message("正在扫描 " + (layouts.size() + openTabs.size()) + " 个布局的资源引用…");
        new SwingWorker<ResourceReferences, Void>() {
            protected ResourceReferences doInBackground() {
                ResourceReferences refs = new ResourceReferences(projectIndex.root, resource, region, files);
                for (int i = 0; i < snapshots.size(); i++) {
                    RecoveryDraft.Snapshot snapshot = snapshots.get(i);
                    int start = refs.hits.size();
                    refs.inspect(snapshot.document(), snapshot.base, sources.get(i), true, snapshot.name);
                    for (int j = start; j < refs.hits.size(); j++) owners.put(refs.hits.get(j), openTabs.get(i));
                }
                refs.scan(layouts, current);
                return refs;
            }

            protected void done() {
                if (index != projectIndex || loading || welcomeShown || board.history != history) return;
                if (revision != history.revision() || !java.util.Objects.equals(current, file.path)) {
                    warning("查询期间布局已修改，请重新查找引用");
                    return;
                }
                try {
                    ResourceReferences refs = get();
                    String name = resource.getFileName() + (region == null ? "" : "  /  " + region);
                    String summary = refs.hits.size() + " 处引用    ·    " + refs.issues.size() + " 个文件读取失败";
                    message(name + "    " + summary);
                    if (refs.hits.isEmpty()) {
                        if (refs.issues.isEmpty()) Dialogs.alert(LayoutStudio.this, "查找资源引用",
                                name + "\n当前画布和项目布局中没有找到引用。", false);
                        else Dialogs.showContent(LayoutStudio.this, "未找到引用，部分文件未能检查",
                                name, AuditReport.page(refs.issues), "关闭");
                        return;
                    }
                    List<Object> rows = new ArrayList<>(refs.hits);
                    for (String issue : refs.issues) rows.add("读取失败    " + issue);
                    javax.swing.JList<Object> list = new javax.swing.JList<>(rows.toArray());
                    int choice = Dialogs.choose(LayoutStudio.this, "资源引用    " + name, summary,
                            resultList(list), new String[]{"打开并定位", "关闭"}, 0);
                    if (choice != 0 || !(list.getSelectedValue() instanceof ResourceReferences.Hit)) return;
                    ResourceReferences.Hit hit = (ResourceReferences.Hit) list.getSelectedValue();
                    LayoutTab owner = owners.get(hit);
                    if (owner == null) open(hit.file, hit);
                    else if (owner == activeTab) focusReference(hit);
                    else if (tabs.contains(owner) && ready()) resumeTab(owner, null, hit);
                    else warning("目标标签已关闭，请重新查找引用");
                } catch (Exception ex) {
                    warning("查找引用失败    " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void findNodes(boolean global) {
        if (welcomeShown || index == null || !ready()) return;
        List<Path> remaining = new ArrayList<>(index.layouts);
        List<LayoutTab> openTabs = new ArrayList<>(tabs);
        NodeSearch search = new NodeSearch(index.root);
        int active = openTabs.indexOf(activeTab);
        // 当前页排在最前。含未保存修改和未命名标签，跳过它们对应的磁盘旧版本。
        for (int i = 0; i < openTabs.size(); i++) {
            int at = (i + active) % openTabs.size();
            LayoutTab tab = openTabs.get(at);
            if (tab.file.path != null && tab.file.path.startsWith(index.root))
                remaining.remove(index.root.relativize(tab.file.path));
            search.add(tab.page.scene.doc, tab.file.path, tab.title(), at);
        }
        NodeSearch.Result result;
        board.blocked = loading = true;
        try {
            NodeFinder finder = new NodeFinder(this, index.root, search, active, remaining);
            result = finder.show(global, lastNodeQuery);
            lastNodeQuery = finder.query();
        } finally { board.blocked = loading = false; }
        if (result == null) return;
        if (result.tab < 0) open(result.file, result);
        else if (result.tab == active) focusReference(result);
        else resumeTab(openTabs.get(result.tab), null, result);
    }

    private void focusReference(NodeTarget hit) {
        Node node = hit.locate(board.scene.doc);
        if (node != null && !board.inScope(node)) restoreFullTree(board.editRoot());
        if (hit.address == null) message("仅资源清单中存在此引用，没有对应节点");
        else if (node == null) warning("布局已发生变化，请重新查找");
        else if (locked.contains(node)) {
            tree.scrollPathToVisible(paths.get(node));
            warning("已定位到场景树，目标节点已锁定    " + node.name);
        }
        else {
            select(node);
            board.focusSelection();
            message(hit.label);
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

    private void interactionPreview() {
        if (board.blocked || board.scene == null || !ready()) return;
        closeAnimationPreview();
        board.blocked = true;
        try {
            new InteractionDialog().show(this, board);
        } finally {
            board.blocked = false;
        }
    }

    /** 动画预览弹窗：按布局尺寸播放 Spine 动画（动画 / 皮肤 / 替换贴图）与粒子特效。 */
    private void animationPreview() {
        if (index == null) {
            warning("请先创建或打开项目，再预览 Spine 动画 / 粒子特效");
            return;
        }
        if (animationPreview != null && animationPreview.isShowing()) {
            animationPreview.toFront();
            return;
        }
        float w = board.scene != null ? board.scene.doc.width : 1080f;
        float h = board.scene != null ? board.scene.doc.height : 1920f;
        animationPreview = new AnimationPreviewDialog(this, board, index.root, w, h);
        animationPreview.show(this);
    }

    private void closeAnimationPreview() {
        if (animationPreview == null) return;
        animationPreview.close();
        animationPreview = null;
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
        ImeGuard.disable(dialog);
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

    /** 统一导入系统资源管理器拖入的图片并刷新资源库；参数或目录不合法时返回 null。 */
    private ImageImport.Result importDropped(List<Path> files, Path folder) {
        if (index == null) {
            warning("请先打开项目");
            return null;
        }
        try {
            ImageImport.Result result = ImageImport.importImages(index, files, folder == null ? index.root : folder);
            if (!result.items.isEmpty()) library.assetsChanged();
            return result;
        } catch (RuntimeException ex) {
            warning("导入图片失败    " + ex.getMessage());
            return null;
        }
    }

    private String folderLabel(Path folder) {
        if (folder == null || index == null) return "";
        Path root = index.root;
        Path target = folder.toAbsolutePath().normalize();
        String rootName = root.getFileName() == null ? root.toString() : root.getFileName().toString();
        if (target.equals(root)) return rootName;
        if (target.startsWith(root))
            return rootName + "/" + root.relativize(target).toString().replace('\\', '/');
        return target.toString();
    }

    private static String skippedText(List<String> skipped, int max) {
        if (skipped == null || skipped.isEmpty()) return "";
        StringBuilder text = new StringBuilder();
        int limit = Math.min(max, skipped.size());
        for (int i = 0; i < limit; i++) {
            if (i > 0) text.append("；");
            text.append(skipped.get(i));
        }
        if (skipped.size() > limit) text.append(" 等 ").append(skipped.size()).append(" 项");
        return text.toString();
    }

    private static String skippedSuffix(ImageImport.Result result) {
        if (result == null || result.skipped.isEmpty()) return "";
        return "    ·    跳过 " + skippedText(result.skipped, 2);
    }

    private void warnImportEmpty(ImageImport.Result result) {
        if (result.skipped.isEmpty()) message("没有可导入的图片");
        else warning("未导入图片    " + skippedText(result.skipped, 3));
    }

    /** 系统资源管理器图片拖到画布：先导入项目资源目录，再按落点依次添加为图片节点。 */
    private void dropImagesOnCanvas(List<Path> files, Point drop, Path folder) {
        if (loading) return;
        if (index == null) {
            warning("请先打开项目，再拖入图片");
            return;
        }
        if (file != null && !properties.apply()) return;
        if (file != null && board.device != null) {
            warning("请在分辨率中返回编辑再添加节点");
            return;
        }
        ImageImport.Result result = importDropped(files, folder == null ? index.root : folder);
        if (result == null) return;
        if (result.items.isEmpty()) {
            warnImportEmpty(result);
            return;
        }
        if (file == null || board.scene == null) {
            message("已导入 " + result.items.size() + " 张图片到 " + folderLabel(result.folder)
                    + "    ·    当前没有打开布局，图片已加入资源库" + skippedSuffix(result));
            return;
        }
        board.finish(true);
        int i = 0;
        for (ImageImport.Item item : result.items) {
            AssetIndex.Art art = new AssetIndex.Art(item.target, item.target, null, 0, 0, 0, 0, false);
            Point at = drop == null ? null : new Point(drop.x + i * 18, drop.y + i * 18);
            i++;
            AssetIndex.Art resolved = resolveTexture(art);
            if (resolved == null) continue;
            board.insert(resolved, at, node -> {
                updateHistory();
                rebuild(node);
                message("已导入并添加 " + node + " 到 " + node.parent
                        + (result.items.size() > 1 ? "    ·    共 " + result.items.size() + " 张图片" : "")
                        + skippedSuffix(result));
            });
        }
        if (result.items.size() > 1)
            message("已导入 " + result.items.size() + " 张图片到 " + folderLabel(result.folder)
                    + "    ·    已依次放入画布" + skippedSuffix(result));
    }

    /** 系统资源管理器图片拖到资源库目录 / 列表：只导入资源，不改动当前布局。 */
    private void dropImagesIntoFolder(List<Path> files, Path folder) {
        if (loading) return;
        if (index == null) {
            warning("请先打开项目");
            return;
        }
        ImageImport.Result result = importDropped(files, folder == null ? index.root : folder);
        if (result == null) return;
        if (result.items.isEmpty()) {
            warnImportEmpty(result);
            return;
        }
        int copied = 0;
        for (ImageImport.Item item : result.items) if (item.copied) copied++;
        message("已导入 " + result.items.size() + " 张图片到 " + folderLabel(result.folder)
                + (copied > 0 ? "    ·    复制 " + copied + " 个文件" : "    ·    使用已有文件")
                + skippedSuffix(result));
    }

    /** 系统资源管理器图片拖到可编辑合图：导入项目后逐张合入该合图。 */
    private void dropImagesIntoAtlas(List<Path> files, Path manifest) {
        if (loading || index == null || manifest == null) return;
        Path target = manifest.toAbsolutePath().normalize();
        if (!target.startsWith(index.root) || !AtlasManifest.isManifest(target)) {
            warning("拖入的合图目标不在项目内");
            return;
        }
        Path folder = target.getParent() == null || !Files.isDirectory(target.getParent()) ? index.root : target.getParent();
        // 目录展开后一次打包，避免反复读取、写出整张图集。
        ImageImport.Result result = importDropped(ImageImport.expandDirectories(files), folder);
        if (result == null) return;
        if (result.items.isEmpty()) {
            warnImportEmpty(result);
            return;
        }
        List<AssetIndex.Art> images = new ArrayList<>();
        for (ImageImport.Item item : result.items)
            images.add(new AssetIndex.Art(item.target, item.target, null, 0, 0, 0, 0, false));
        addImagesToAtlas(target, images, skippedSuffix(result));
    }

    private AssetIndex.Art resolveTexture(AssetIndex.Art art) {
        if (index == null || art == null || art.region != null || !art.texture()) return art;
        try {
            List<AssetIndex.Art> owners = index.packedVersions(art);
            if (owners.isEmpty()) return art;
            AssetIndex.Art owner = owners.get(0);
            if (owners.size() > 1) {
                JComboBox<String> choice = Style.combo();
                for (AssetIndex.Art candidate : owners) choice.addItem(AssetIndex.textureTooltip(candidate, index.root));
                choice.setPreferredSize(new Dimension(530, 32));
                int answer = Dialogs.choose(this, "单图已被多张合图使用", AssetIndex.relative(index.root, art.file),
                        Dialogs.column(Dialogs.labeled("选择本次使用的合图", choice),
                                label("已有重复不会自动删除。清理前请先检查各合图的资源引用。", SMALL, GOLD)),
                        new String[]{"使用所选合图", "取消"}, 0);
                if (answer != 0) return null;
                owner = owners.get(choice.getSelectedIndex());
            }
            return index.packedFrame(owner);
        } catch (IOException | RuntimeException failure) {
            warning("无法解析合图引用，请检查清单或按 F5 刷新    " + failure.getMessage());
            return null;
        }
    }

    // 把资源面板拖入的图片 / Group 插入当前布局；图片一律新增节点，不替换已有节点。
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
        // 图片一律作为新节点加入布局，不再替换落点 / 选中节点的纹理。
        // 需要换图请用属性面板的纹理下拉框或把图片拖到纹理行（显式替换入口）。
        if (!properties.apply()) return;
        board.finish(true);
        if (board.device != null) {
            warning("请在分辨率中返回编辑再添加节点");
            return;
        }
        AssetIndex.Art resolved = resolveTexture(art);
        if (art != null && resolved == null) return;
        board.insert(resolved, drop, node -> {
            updateHistory();
            rebuild(node);
            message("已添加 " + node + " 到 " + node.parent + (resolved == art ? ""
                    : "    ·    已使用合图 " + AssetIndex.relative(index.root, resolved.file)));
        });
    }

    private Node selectedLabel() {
        return board.scene != null && board.scene.actors.get(board.selected)
                instanceof com.badlogic.gdx.scenes.scene2d.ui.Label ? board.selected : null;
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

    /** 属性面板「定位」：按当前节点的 FileData.Path / Plist 在资源索引中匹配纹理并定位到资源面板。 */
    private void locateTexture(Node node) {
        if (node == null || index == null || board.scene == null) return;
        com.badlogic.gdx.utils.JsonValue file = node.data.get("FileData");
        if (file == null) file = node.data.get("LabelBMFontFile_CNB");
        if (file == null) {
            warning("当前节点没有纹理引用");
            return;
        }
        String path = file.getString("Path", "");
        String plist = file.getString("Plist", "");
        Path base = board.scene.base;
        AssetIndex.Art match = null;
        for (AssetIndex.Art art : index.textures())
            if (AssetIndex.matchesTexture(art, path, plist, base)) {
                match = art;
                break;
            }
        if (match == null) {
            warning("资源库中找不到这张纹理    " + (path.isEmpty() ? plist : path));
            return;
        }
        library.locate(match);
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
    private void switchTexture(Node image, AssetIndex.Art selectedArt) {
        if (loading || file == null || !properties.apply()) return;
        AssetIndex.Art art = resolveTexture(selectedArt);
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
        if (board.isolated() && (!board.scene.actors.containsKey(board.editRoot())
                || selected != board.scene.doc.root && !board.inScope(selected))) {
            restoreFullTree(selected);
            return;
        }
        Node root = board.editRoot();
        if (board.isolated() && selected == board.scene.doc.root) selected = root;
        backToLayout.setVisible(board.isolated());
        sceneTitle.setVisible(!board.isolated());
        updateCanvasTitle();
        boolean firstView = !paths.containsKey(root);
        Set<Node> expanded = new HashSet<>();
        for (Map.Entry<Node, TreePath> entry : paths.entrySet())
            if (tree.isExpanded(entry.getValue())) expanded.add(entry.getKey());
        paths.clear();
        tree.setModel(new DefaultTreeModel(branch(root, null)));
        tree.expandRow(0);
        if (firstView && root.children.size() == 1) tree.expandRow(1);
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
        if (node == null || !paths.containsKey(node)) return;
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
        if (restoring != null) {
            try { restoring.close(); } catch (java.io.IOException ignored) { }
            restoring = null;
        }
        board.blocked = loading = switching = false;
        if (board.scene != null && activeTab != null) properties.refresh();
        flushPendingTab();
        layouts.revealLoaded(file == null ? null : file.path);
        message("加载失败    " + text);
        status.setForeground(GOLD);
        refreshInfo();
        // 从首页打开项目失败时，首页仍在前台，错误提示显示在首页底部。
        if (welcomeShown) welcome.message("加载失败    " + text, true);
    }

    private void warnings() {
        JScrollPane page = AuditReport.page(board.scene.warnings);
        page.setPreferredSize(new Dimension(680, 320));
        page.getVerticalScrollBar().setUnitIncrement(20);
        Dialogs.showContent(this, "资源提示", "当前布局的资源引用问题", page, "关闭");
    }

}

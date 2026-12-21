package com.kw.gdx.layout.animation;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.combo;
import static com.kw.gdx.layout.ui.Style.compactField;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.row;
import static com.kw.gdx.layout.ui.Style.scroll;
import static com.kw.gdx.layout.ui.Style.treeIcon;

import com.kw.gdx.layout.canvas.SceneTree;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;



import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.TransferHandler;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * 节点动画配置面板（深色主题）：管理多个动画方案，左侧用树编排线性 / 并行分组与步骤（含延迟），
 * 右侧编辑选中步骤的属性，可保存到节点 JSON（走撤销栈）并查看 / 复制生成的 libGDX Action Java 代码。
 */
public final class AnimationEditor extends JPanel {
    private final String nodeName;
    private final LayoutAnim.Initial initial;

    /** 关闭面板回调（取消 / ×）。 */
    public Runnable close = () -> { };
    /** 保存回调：参数为校验后的动画方案深拷贝，由外部写入节点 JSON 并接入撤销。 */
    public Consumer<List<LayoutAnim.Clip>> apply = clips -> { };

    public final List<LayoutAnim.Clip> clips = new ArrayList<>();
    public LayoutAnim.Clip clip;
    /** 当前选中的树节点；null 表示选中根时间线（或未选择方案）。 */
    public LayoutAnim.AnimNode node;
    /** 当选中节点是步骤叶子时非空。 */
    public LayoutAnim.Step step;
    public boolean sync;

    // 顶部：方案切换
    public final JComboBox<String> clipCombo = combo();
    public final JButton clipAdd = button("+ 新建");
    public final JButton clipRename = button("重命名");
    public final JButton clipRemove = button("删除");

    // 左侧：动画树
    public final DefaultMutableTreeNode treeRoot = new DefaultMutableTreeNode();
    public final DefaultTreeModel treeModel = new DefaultTreeModel(treeRoot);
    public final Map<LayoutAnim.AnimNode, DefaultMutableTreeNode> treeNodes = new IdentityHashMap<>();
    public final JTree tree = new SceneTree(true);
    public final JLabel total = label("", SMALL, DIM);
    public final JButton addMove = button("+ 平移");
    public final JButton addScale = button("+ 缩放");
    public final JButton addRotate = button("+ 旋转");
    public final JButton addAlpha = button("+ 透明度");
    public final JButton addDelay = button("+ 延迟");
    public final JButton addSequence = button("+ 线性");
    public final JButton addParallel = button("+ 并行");
    public final JButton nodeRemove = button("删除");
    public final JButton nodeUp = button("上移");
    public final JButton nodeDown = button("下移");
    public final JButton nodeOut = button("移出");
    private final JButton[] stepAdds = {addMove, addScale, addRotate, addAlpha, addDelay};
    private final JButton[] groupAdds = {addSequence, addParallel};

    // 右侧：通用
    public final JLabel typeTitle = label("未选择节点", BOLD, TEXT);
    /** CardLayout 默认按最高卡片撑高；这里改为跟随当前可见卡片高度，避免不同动画类型之间出现大片空白。 */
    public final JPanel cards = new JPanel(new CardLayout()) {
        @Override
        public Dimension getPreferredSize() {
            for (Component c : getComponents()) if (c.isVisible()) {
                Dimension d = c.getPreferredSize();
                return new Dimension(d.width, d.height);
            }
            return super.getPreferredSize();
        }
    };
    public final JComboBox<String> interpCombo = combo();
    public final JComboBox<String> interpYCombo = combo();
    private JLabel interpLabel;
    private AnimationTimeline timeline;
    final JComboBox<String> rootMode = combo();
    private final JButton switchGroup = button("切换线性 / 并行");
    private JPanel curveBox;
    private JPanel curveYRow;
    public final JTextArea hintArea = new JTextArea();
    public final JLabel status = label(" ", SMALL, DIM);
    public final JButton generate = button("生成 Java 代码");
    public final JButton save = primary("保存到布局", () -> saveNow());
    public final JButton cancel = button("取消");
    private JLabel emptyHint;

    // 平移卡片
    public final JComboBox<String> moveMode = modeCombo();
    public final JCheckBox moveSeparate = check("X / Y 分开设置（各自时长，同步执行）");
    public final JTextField moveX = sizedField(92);
    public final JTextField moveY = sizedField(92);
    public final JTextField moveDurX = sizedField(64);
    public final JTextField moveDurY = sizedField(64);
    private final JLabel moveDurXLabel = label("时长 (秒)", SMALL, DIM);
    private final JLabel moveDurYLabel = label("Y 时长 (秒)", SMALL, DIM);

    // 缩放卡片
    public final JCheckBox scaleSeparate = check("X / Y 分开设置（各自时长，同步执行）");
    public final JTextField scaleX = sizedField(92);
    public final JTextField scaleY = sizedField(92);
    public final JTextField scaleDurX = sizedField(64);
    public final JTextField scaleDurY = sizedField(64);
    private final JLabel scaleDurXLabel = label("时长 (秒)", SMALL, DIM);
    private final JLabel scaleDurYLabel = label("Y 时长 (秒)", SMALL, DIM);

    // 旋转卡片
    public final JComboBox<String> rotateMode = modeCombo();
    public final JTextField rotateAngle = sizedField(92);
    public final JTextField rotateDur = sizedField(64);

    // 透明度卡片
    public final JTextField alphaPercent = sizedField(92);
    public final JTextField alphaDur = sizedField(64);

    // 延迟卡片
    public final JTextField delayDur = sizedField(72);
    public final JLabel delayDurLabel = label("延迟时长 (秒)", SMALL, DIM);

    public AnimationEditor(String nodeName, LayoutAnim.Initial initial, List<LayoutAnim.Clip> clips) {
        super(new BorderLayout(0, 10));
        this.nodeName = nodeName == null || nodeName.isEmpty() ? "Actor" : nodeName;
        this.initial = initial == null ? new LayoutAnim.Initial() : initial.copy();
        if (clips != null) for (LayoutAnim.Clip c : clips) this.clips.add(c.copy());
        if (this.clips.isEmpty()) this.clips.add(new LayoutAnim.Clip("动画 1"));

        setBackground(PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 12, 12, 12)));
        setPreferredSize(new Dimension(940, 640));

        add(buildTop(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildBottom(), BorderLayout.SOUTH);

        bindListeners();
        syncClipCombo(0);
        selectClip(0);
    }

    // ───────────────────────────── 布局构建 ─────────────────────────────

    private JComponent buildTop() {
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 2));
        titles.setOpaque(false);
        titles.add(row(label("动画设置", BOLD, TEXT), label("节点  " + nodeName, SMALL, MINT)));
        titles.add(label("用树编排动画：线性分组从上到下依次执行，并行分组同时执行，可加入延迟；保存写入节点 JSON，并可生成 Java 代码", SMALL, DIM));
        head.add(titles, BorderLayout.WEST);
        JButton shut = button("×", () -> close.run());
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        shut.setToolTipText("关闭 (Esc)");
        head.add(shut, BorderLayout.EAST);

        clipCombo.setPreferredSize(new Dimension(190, 28));
        clipCombo.setToolTipText("当前节点的动画方案；每个方案可单独触发并生成一个 Java 方法");
        clipAdd.setToolTipText("新建一个动画方案");
        clipRename.setToolTipText("重命名当前方案");
        clipRemove.setToolTipText("删除当前方案");
        JPanel clipBar = new JPanel(new BorderLayout());
        clipBar.setOpaque(false);
        clipBar.add(row(label("动画方案", SMALL, DIM), clipCombo, clipAdd, clipRename, clipRemove), BorderLayout.WEST);

        top.add(head, BorderLayout.NORTH);
        top.add(clipBar, BorderLayout.SOUTH);
        return top;
    }

    private JComponent buildCenter() {
        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setBackground(PANEL);
        left.setMinimumSize(new Dimension(320, 100));

        JPanel listHead = new JPanel(new BorderLayout());
        listHead.setOpaque(false);
        rootMode.addItem("线性执行");
        rootMode.addItem("并行执行");
        rootMode.setToolTipText("设置最外层步骤是依次播放还是同时开始");
        listHead.add(fieldLine("根节点", rootMode), BorderLayout.WEST);
        listHead.add(total, BorderLayout.EAST);
        left.add(listHead, BorderLayout.NORTH);

        configureTree();
        JScrollPane treeScroll = scroll(tree);
        treeScroll.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        treeScroll.setPreferredSize(new Dimension(390, 340));
        timeline = new AnimationTimeline(this::selectNode, this::moveOnTimeline, this::resizeOnTimeline);
        javax.swing.JTabbedPane views = new javax.swing.JTabbedPane();
        views.addTab("动画树", treeScroll);
        views.addTab("时间轴", scroll(timeline));
        left.add(views, BorderLayout.CENTER);

        addMove.setToolTipText("添加平移动画：选中分组时加到该组末尾；选中步骤时插到它后面");
        addScale.setToolTipText("添加缩放动画：选中分组时加到该组末尾；选中步骤时插到它后面");
        addRotate.setToolTipText("添加旋转动画：选中分组时加到该组末尾；选中步骤时插到它后面");
        addAlpha.setToolTipText("添加透明度动画：选中分组时加到该组末尾；选中步骤时插到它后面");
        addDelay.setToolTipText("添加延迟：线性分组内会等待指定秒数再继续后续步骤");
        addSequence.setToolTipText("新建线性分组：组内子项从上到下依次执行；新建后添加的步骤会进入该分组");
        addParallel.setToolTipText("新建并行分组：组内子项同时执行；新建后添加的步骤会进入该分组");
        nodeRemove.setToolTipText("删除选中的步骤或分组（分组内的子项一并删除）");
        nodeUp.setToolTipText("在同级中上移（线性分组内决定先后顺序）");
        nodeDown.setToolTipText("在同级中下移");
        nodeOut.setToolTipText("移出当前分组，放到上一级分组中");

        JPanel stepButtons = new JPanel(new GridLayout(0, 1, 0, 6));
        stepButtons.setOpaque(false);
        stepButtons.add(row(addMove, addScale, addRotate, addAlpha));
        stepButtons.add(row(addDelay, addSequence, addParallel));
        stepButtons.add(row(nodeRemove, nodeUp, nodeDown, nodeOut, switchGroup));
        left.add(stepButtons, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(0, 10));
        right.setBackground(PANEL);
        right.setBorder(new EmptyBorder(0, 10, 0, 0));
        right.setMinimumSize(new Dimension(340, 100));
        right.add(typeTitle, BorderLayout.NORTH);

        cards.setOpaque(false);
        cards.add(buildEmptyCard(), "EMPTY");
        cards.add(buildMoveCard(), LayoutAnim.Type.MOVE.name());
        cards.add(buildScaleCard(), LayoutAnim.Type.SCALE.name());
        cards.add(buildRotateCard(), LayoutAnim.Type.ROTATE.name());
        cards.add(buildAlphaCard(), LayoutAnim.Type.ALPHA.name());
        cards.add(buildDelayCard(), LayoutAnim.Type.DELAY.name());

        JPanel common = stack();
        interpCombo.setPreferredSize(new Dimension(190, 28));
        for (String s : LayoutAnim.INTERPOLATION_LABELS) interpCombo.addItem(s);
        interpCombo.addItem("自定义曲线…");
        interpCombo.setSelectedIndex(3);
        interpCombo.setToolTipText("动作的缓动曲线（Interpolation）；平移 / 缩放开启 X / Y 分开设置后可分别设置 X 与 Y 的曲线");
        interpYCombo.setPreferredSize(new Dimension(190, 28));
        for (String s : LayoutAnim.INTERPOLATION_LABELS) interpYCombo.addItem(s);
        interpYCombo.addItem("自定义曲线…");
        interpYCombo.setSelectedIndex(3);
        interpYCombo.setToolTipText("分开设置时 Y 轴单独使用的缓动曲线（Interpolation）；未改动时跟随 X 曲线");
        interpLabel = label("缓动", SMALL, DIM);
        curveBox = new JPanel() {
            @Override
            public Dimension getMaximumSize() {
                Dimension pref = getPreferredSize();
                return new Dimension(Integer.MAX_VALUE, pref.height);
            }
        };
        curveBox.setLayout(new javax.swing.BoxLayout(curveBox, javax.swing.BoxLayout.Y_AXIS));
        curveBox.setOpaque(false);
        curveBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel curveXRow = fieldLine(interpLabel, interpCombo);
        JButton editXCurve = button("编辑曲线…");
        curveXRow.add(editXCurve, BorderLayout.EAST);
        editXCurve.addActionListener(e -> {
            if (step != null && step.type != LayoutAnim.Type.DELAY) editCurve(false);
        });
        curveXRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        curveXRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, curveXRow.getPreferredSize().height));
        curveBox.add(curveXRow);
        curveYRow = fieldLine(label("Y 缓动", SMALL, DIM), interpYCombo);
        JButton editYCurve = button("编辑曲线…");
        editYCurve.addActionListener(e -> { if (step != null) editCurve(true); });
        curveYRow.add(editYCurve, BorderLayout.EAST);
        curveYRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        curveYRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, curveYRow.getPreferredSize().height));
        curveYRow.setBorder(new EmptyBorder(8, 0, 0, 0));
        curveYRow.setVisible(false);
        curveBox.add(curveYRow);
        addRow(common, curveBox, 8);
        hintArea.setEditable(false);
        hintArea.setOpaque(false);
        hintArea.setFont(SMALL);
        hintArea.setForeground(DIM);
        hintArea.setLineWrap(true);
        hintArea.setWrapStyleWord(true);
        hintArea.setFocusable(false);
        hintArea.setBorder(null);
        hintArea.setRows(4);
        hintArea.setAlignmentX(Component.LEFT_ALIGNMENT);
        hintArea.setPreferredSize(new Dimension(300, 76));
        hintArea.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
        common.add(hintArea);
        common.add(javax.swing.Box.createVerticalGlue());

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(cards, BorderLayout.NORTH);
        body.add(common, BorderLayout.CENTER);
        right.add(body, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(8);
        split.setResizeWeight(0.48);
        split.setContinuousLayout(true);
        return split;
    }

    private void configureTreeDrag() {
        if (!GraphicsEnvironment.isHeadless()) tree.setDragEnabled(true);
        tree.setDropMode(DropMode.ON_OR_INSERT);
        tree.setTransferHandler(new TransferHandler() {
            private LayoutAnim.AnimNode source;

            @Override public int getSourceActions(JComponent component) {
                return MOVE;
            }

            @Override protected Transferable createTransferable(JComponent component) {
                source = node;
                return source == null ? null : new StringSelection(LayoutAnim.summary(source));
            }

            @Override public boolean canImport(TransferSupport support) {
                if (!support.isDrop() || source == null) return false;
                JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
                return canMoveNode(source, dropParent(drop));
            }

            @Override public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
                LayoutAnim.AnimNode parent = dropParent(drop);
                int index = drop.getChildIndex() < 0 ? parent.children.size() : drop.getChildIndex();
                return moveNodeTo(source, parent, index);
            }

            @Override protected void exportDone(JComponent component, Transferable data, int action) {
                source = null;
            }

            private LayoutAnim.AnimNode dropParent(JTree.DropLocation drop) {
                if (clip == null || drop.getPath() == null) return null;
                DefaultMutableTreeNode target = (DefaultMutableTreeNode) drop.getPath().getLastPathComponent();
                if (target == treeRoot) return clip.root;
                return (LayoutAnim.AnimNode) target.getUserObject();
            }
        });
    }

    private void configureTree() {
        tree.setModel(treeModel);
        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.setScrollsOnExpand(false);
        tree.setFont(SMALL);
        tree.setRowHeight(28);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        configureTreeDrag();
        tree.setCellRenderer((t, value, selected, expanded, leaf, rowIndex, focus) -> {
            Object key = ((DefaultMutableTreeNode) value).getUserObject();
            String text;
            String kind;
            Color color;
            String tip;
            if (key instanceof LayoutAnim.Clip) {
                LayoutAnim.Clip c = (LayoutAnim.Clip) key;
                boolean sequential = c.root.kind == LayoutAnim.AnimNode.Kind.SEQUENCE;
                text = "根时间线 · " + c.root.kind.label + " · " + c.name;
                kind = sequential ? "seq" : "par";
                color = sequential ? MINT : BLUE;
                tip = "拖到根节点可把步骤或分组移到最外层";
            } else if (key instanceof LayoutAnim.AnimNode) {
                LayoutAnim.AnimNode n = (LayoutAnim.AnimNode) key;
                if (n.isStep()) {
                    text = LayoutAnim.summary(n.step);
                    if (n.step.type == LayoutAnim.Type.DELAY) {
                        kind = "clock";
                        color = GOLD;
                    } else {
                        kind = "step";
                        color = TEXT;
                    }
                    tip = text;
                } else {
                    boolean seq = n.kind == LayoutAnim.AnimNode.Kind.SEQUENCE;
                    text = (seq ? "线性执行" : "并行执行") + " · " + LayoutAnim.leaves(n) + " 步 · "
                            + LayoutAnim.seconds(LayoutAnim.duration(n)) + "s";
                    kind = seq ? "seq" : "par";
                    color = seq ? MINT : BLUE;
                    tip = seq ? "线性分组：子项从上到下依次执行，可放入延迟让后续步骤等待"
                            : "并行分组：子项同时开始、各自持续；可在线性子分组里放延迟让某个分支延后开始";
                }
            } else {
                text = "未选择动画方案";
                kind = "step";
                color = DIM;
                tip = "点击上方「+ 新建」创建动画方案";
            }
            JTree.DropLocation drop = t.getDropLocation();
            boolean dropTarget = drop != null && drop.getChildIndex() == -1
                    && drop.getPath() != null && drop.getPath().getLastPathComponent() == value;
            JLabel cell = label(text, SMALL, selected || dropTarget ? MINT : color);
            if (dropTarget) {
                cell.setOpaque(true);
                cell.setBackground(FIELD);
            }
            cell.setIcon(treeIcon(kind, selected ? MINT : color));
            cell.setBorder(new EmptyBorder(0, 2, 0, 6));
            cell.setToolTipText(tip);
            return cell;
        });
        ToolTipManager.sharedInstance().registerComponent(tree);
    }

    private JComponent buildEmptyCard() {
        JPanel card = new JPanel(new BorderLayout());
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(18, 0, 18, 0));
        emptyHint = label("在左侧选择一个分组或步骤查看属性。", SMALL, DIM);
        card.add(emptyHint, BorderLayout.CENTER);
        return card;
    }

    private JComponent buildMoveCard() {
        JPanel card = card();
        addRow(card, fieldLine("方式", moveMode), 7);
        addRow(card, row(moveSeparate), 7);
        addRow(card, xyRow("X", moveX, "Y", moveY), 7);
        addRow(card, durationRow(moveDurXLabel, moveDurX, moveDurYLabel, moveDurY), 0);
        return card;
    }

    private JComponent buildScaleCard() {
        JPanel card = card();
        addRow(card, row(scaleSeparate), 7);
        addRow(card, xyRow("X 倍率", scaleX, "Y 倍率", scaleY), 7);
        addRow(card, durationRow(scaleDurXLabel, scaleDurX, scaleDurYLabel, scaleDurY), 0);
        return card;
    }

    private JComponent buildRotateCard() {
        JPanel card = card();
        addRow(card, fieldLine("方式", rotateMode), 7);
        addRow(card, xyRow("角度 °", rotateAngle, "", null), 7);
        addRow(card, durationRow(label("时长 (秒)", SMALL, DIM), rotateDur, null, null), 0);
        return card;
    }

    private JComponent buildAlphaCard() {
        JPanel card = card();
        addRow(card, xyRow("透明度 %", alphaPercent, "", null), 7);
        addRow(card, durationRow(label("时长 (秒)", SMALL, DIM), alphaDur, null, null), 0);
        return card;
    }

    private JComponent buildDelayCard() {
        JPanel card = card();
        addRow(card, durationRow(delayDurLabel, delayDur, null, null), 0);
        return card;
    }

    private static JPanel card() {
        JPanel card = stack();
        card.setBorder(new EmptyBorder(4, 0, 6, 0));
        return card;
    }

    /** 纵向堆叠容器：配合 addRow 保持每行首选高度并顶部对齐。 */
    private static JPanel stack() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        return p;
    }

    private static void addRow(JPanel stack, JComponent row, int gap) {
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        Dimension pref = row.getPreferredSize();
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, pref.height));
        stack.add(row);
        if (gap > 0) stack.add(javax.swing.Box.createVerticalStrut(gap));
    }

    private static JPanel xyRow(String first, JTextField firstField, String second, JTextField secondField) {
        JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.add(label(first, SMALL, DIM));
        row.add(firstField);
        if (secondField != null) {
            row.add(label(second, SMALL, DIM));
            row.add(secondField);
        }
        return row;
    }

    private static JPanel durationRow(JLabel firstLabel, JTextField firstField, JLabel secondLabel, JTextField secondField) {
        JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.add(firstLabel);
        row.add(firstField);
        if (secondField != null) {
            row.add(secondLabel);
            row.add(secondField);
        }
        return row;
    }

    private static JPanel fieldLine(String title, JComponent item) {
        return fieldLine(label(title, SMALL, DIM), item);
    }

    private static JPanel fieldLine(JLabel title, JComponent item) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.add(title, BorderLayout.WEST);
        row.add(item, BorderLayout.CENTER);
        return row;
    }

    private JComponent buildBottom() {
        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setOpaque(false);
        south.setBorder(new EmptyBorder(4, 0, 0, 0));
        south.add(status, BorderLayout.CENTER);
        generate.setToolTipText("按当前树配置生成可粘贴的 Java 代码（Actions.sequence / parallel / delay）");
        save.setToolTipText("校验并写入节点 JSON 的 LayoutAnimations 字段，可 Ctrl+Z 撤销");
        cancel.setToolTipText("放弃本次修改并关闭 (Esc)");
        south.add(row(generate, cancel, save), BorderLayout.EAST);
        return south;
    }

    private static JComboBox<String> modeCombo() {
        JComboBox<String> box = combo();
        box.addItem(LayoutAnim.Mode.TO.label + " (to)");
        box.addItem(LayoutAnim.Mode.BY.label + " (by)");
        box.setPreferredSize(new Dimension(180, 28));
        return box;
    }

    private static JCheckBox check(String text) {
        JCheckBox b = Style.check(text, false);
        b.setFont(SMALL);
        return b;
    }

    private static JTextField sizedField(int width) {
        JTextField f = compactField();
        f.setPreferredSize(new Dimension(width, 26));
        return f;
    }

    // ───────────────────────────── 事件绑定 ─────────────────────────────

    private void bindListeners() {
        clipCombo.addActionListener(e -> {
            if (sync) return;
            int i = clipCombo.getSelectedIndex();
            if (i < 0 || i >= clips.size()) return;
            if (clips.get(i) != clip) selectClip(i);
        });
        clipAdd.addActionListener(e -> addClip());
        clipRename.addActionListener(e -> {
            if (clip == null) return;
            String value = Dialogs.input(this, "重命名方案", "动画方案名称", clip.name);
            if (value != null) renameClip(value);
        });
        clipRemove.addActionListener(e -> removeClip());

        addMove.addActionListener(e -> addStep(LayoutAnim.Type.MOVE));
        addScale.addActionListener(e -> addStep(LayoutAnim.Type.SCALE));
        addRotate.addActionListener(e -> addStep(LayoutAnim.Type.ROTATE));
        addAlpha.addActionListener(e -> addStep(LayoutAnim.Type.ALPHA));
        addDelay.addActionListener(e -> addStep(LayoutAnim.Type.DELAY));
        addSequence.addActionListener(e -> addGroup(LayoutAnim.AnimNode.Kind.SEQUENCE));
        addParallel.addActionListener(e -> addGroup(LayoutAnim.AnimNode.Kind.PARALLEL));
        nodeRemove.addActionListener(e -> removeNode());
        nodeUp.addActionListener(e -> moveNode(-1));
        nodeDown.addActionListener(e -> moveNode(1));
        nodeOut.addActionListener(e -> promoteNode());
        tree.addTreeSelectionListener(e -> {
            if (sync || clip == null) return;
            Object last = tree.getLastSelectedPathComponent();
            if (!(last instanceof DefaultMutableTreeNode)) return;
            Object value = ((DefaultMutableTreeNode) last).getUserObject();
            LayoutAnim.AnimNode picked = value instanceof LayoutAnim.AnimNode ? (LayoutAnim.AnimNode) value : null;
            if (picked == node) return;
            selectNode(picked);
        });

        watch(moveX, this::commitMove);
        watch(moveY, this::commitMove);
        watch(moveDurX, this::commitMove);
        watch(moveDurY, this::commitMove);
        watch(scaleX, this::commitScale);
        watch(scaleY, this::commitScale);
        watch(scaleDurX, this::commitScale);
        watch(scaleDurY, this::commitScale);
        watch(rotateAngle, this::commitRotate);
        watch(rotateDur, this::commitRotate);
        watch(alphaPercent, this::commitAlpha);
        watch(alphaDur, this::commitAlpha);
        watch(delayDur, this::commitDelay);

        moveMode.addActionListener(e -> {
            if (sync || step == null || step.type != LayoutAnim.Type.MOVE) return;
            editMoveMode();
        });
        rotateMode.addActionListener(e -> {
            if (sync || step == null || step.type != LayoutAnim.Type.ROTATE) return;
            editRotateMode();
        });
        moveSeparate.addActionListener(e -> {
            if (sync || step == null || step.type != LayoutAnim.Type.MOVE) return;
            applySeparate(step, moveSeparate, moveDurXLabel, moveDurX, moveDurYLabel, moveDurY);
        });
        scaleSeparate.addActionListener(e -> {
            if (sync || step == null || step.type != LayoutAnim.Type.SCALE) return;
            applySeparate(step, scaleSeparate, scaleDurXLabel, scaleDurX, scaleDurYLabel, scaleDurY);
        });
        interpCombo.addActionListener(e -> {
            if (sync || step == null || step.type == LayoutAnim.Type.DELAY) return;
            int i = interpCombo.getSelectedIndex();
            if (i == LayoutAnim.INTERPOLATIONS.length) { editCurve(false); return; }
            if (i >= 0 && i < LayoutAnim.INTERPOLATIONS.length) {
                step.interpolation = LayoutAnim.INTERPOLATIONS[i];
                // 未单独指定 Y 曲线时跟随 X，界面同步显示
                if (step.interpolationY == null) syncCurveY(step);
            }
            refreshSummary();
        });
        interpYCombo.addActionListener(e -> {
            if (sync || step == null || step.type == LayoutAnim.Type.DELAY) return;
            if (!step.supportsSeparate() || !step.separate) return;
            int i = interpYCombo.getSelectedIndex();
            if (i == LayoutAnim.INTERPOLATIONS.length) { editCurve(true); return; }
            if (i >= 0 && i < LayoutAnim.INTERPOLATIONS.length) step.interpolationY = LayoutAnim.INTERPOLATIONS[i];
            refreshSummary();
        });
        rootMode.addActionListener(e -> {
            if (sync || clip == null) return;
            LayoutAnim.AnimNode.Kind kind = rootMode.getSelectedIndex() == 1
                    ? LayoutAnim.AnimNode.Kind.PARALLEL : LayoutAnim.AnimNode.Kind.SEQUENCE;
            if (clip.root.kind == kind) return;
            clip.root = groupWithKind(clip.root, kind);
            rebuildTree();
            selectNode(node);
            updateTotal();
        });
        switchGroup.addActionListener(e -> switchGroupKind());
        generate.addActionListener(e -> showCode());
        cancel.addActionListener(e -> close.run());
    }

    // 监听输入框变化，只有值合法时才提交。
    private void watch(JTextField field, java.util.function.BooleanSupplier edit) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            public void changedUpdate(DocumentEvent e) {
                changed();
            }

            private void changed() {
                if (sync || step == null) return;
                edit.getAsBoolean();
            }
        });
    }

    // ───────────────────────────── 方案管理 ─────────────────────────────

    private void syncClipCombo(int select) {
        boolean was = sync;
        sync = true;
        clipCombo.removeAllItems();
        for (LayoutAnim.Clip c : clips) clipCombo.addItem(c.name == null ? "" : c.name);
        if (select >= 0 && select < clipCombo.getItemCount()) clipCombo.setSelectedIndex(select);
        else clipCombo.setSelectedIndex(-1);
        sync = was;
    }

    // 切换当前编辑的动画片段。
    public void selectClip(int i) {
        boolean valid = i >= 0 && i < clips.size();
        boolean was = sync;
        sync = true;
        if (!valid) {
            clip = null;
            node = null;
            step = null;
            syncClipCombo(-1);
            sync = was;
            rebuildTree();
            updateButtons();
            updateTotal();
            showCards();
            return;
        }
        clip = clips.get(i);
        node = null;
        step = null;
        syncClipCombo(i);
        sync = was;
        rebuildTree();
        updateButtons();
        updateTotal();
        showCards();
    }

    // 新增动画片段并选中。
    public boolean addClip() {
        Set<String> names = new LinkedHashSet<>();
        for (LayoutAnim.Clip c : clips) names.add(c.name == null ? "" : c.name);
        int n = 1;
        String name = "动画 " + n;
        while (names.contains(name)) name = "动画 " + (++n);
        clips.add(new LayoutAnim.Clip(name));
        syncClipCombo(clips.size() - 1);
        selectClip(clips.size() - 1);
        return true;
    }

    // 重命名动画片段，重名时提示。
    public boolean renameClip(String value) {
        if (clip == null) return false;
        String name = value == null ? "" : value.trim();
        if (name.isEmpty()) {
            showError("动画方案名称不能为空");
            return false;
        }
        for (LayoutAnim.Clip c : clips)
            if (c != clip && name.equals(c.name == null ? "" : c.name.trim())) {
                showError("动画方案名称重复：" + name);
                return false;
            }
        clip.name = name;
        int i = clips.indexOf(clip);
        if (i >= 0 && i < clipCombo.getItemCount()) {
            boolean was = sync;
            sync = true;
            clipCombo.removeItemAt(i);
            clipCombo.insertItemAt(name, i);
            clipCombo.setSelectedIndex(i);
            sync = was;
        }
        tree.repaint();
        ok();
        return true;
    }

    // 删除当前动画片段及其所有动作节点。
    public boolean removeClip() {
        if (clip == null) return false;
        int i = clips.indexOf(clip);
        if (i < 0) return false;
        clips.remove(i);
        int next = clips.isEmpty() ? -1 : Math.min(i, clips.size() - 1);
        syncClipCombo(next);
        selectClip(next);
        return true;
    }

    // ───────────────────────────── 动画树展示与选择 ─────────────────────────────

    private void rebuildTree() {
        boolean was = sync;
        sync = true;
        try {
            treeNodes.clear();
            treeRoot.removeAllChildren();
            treeRoot.setUserObject(clip);
            if (clip != null) for (LayoutAnim.AnimNode child : clip.root.children) addTreeNode(treeRoot, child);
            treeModel.reload();
            if (clip == null) {
                tree.clearSelection();
                return;
            }
            for (int i = 0; i < tree.getRowCount(); i++) tree.expandRow(i);
            DefaultMutableTreeNode target = node == null ? treeRoot : treeNodes.get(node);
            if (target == null) target = treeRoot;
            TreePath path = new TreePath(target.getPath());
            tree.setSelectionPath(path);
            tree.scrollPathToVisible(path);
        } finally {
            sync = was;
        }
    }

    private void addTreeNode(DefaultMutableTreeNode parent, LayoutAnim.AnimNode value) {
        DefaultMutableTreeNode tn = new DefaultMutableTreeNode(value);
        treeNodes.put(value, tn);
        parent.add(tn);
        if (value.isGroup()) for (LayoutAnim.AnimNode child : value.children) addTreeNode(tn, child);
    }

    // 选中动作树中的某个节点并刷新右侧表单。
    public void selectNode(LayoutAnim.AnimNode n) {
        if (clip == null || n == clip.root) n = null;
        boolean was = sync;
        sync = true;
        node = n;
        step = n != null && n.isStep() ? n.step : null;
        if (clip != null) {
            DefaultMutableTreeNode target = n == null ? treeRoot : treeNodes.get(n);
            if (target != null) {
                TreePath path = new TreePath(target.getPath());
                if (!path.equals(tree.getSelectionPath())) tree.setSelectionPath(path);
                tree.scrollPathToVisible(path);
            }
        } else {
            tree.clearSelection();
        }
        sync = was;
        showCards();
        if (step != null) populate(step);
        updateButtons();
    }

    // ───────────────────────────── 节点管理 ─────────────────────────────

    /** 新节点插入位置：选中分组则加入其子项末尾；选中步骤则插到它后面；根节点则加到根末尾。 */
    private LayoutAnim.AnimNode targetParent() {
        if (clip == null) return null;
        if (node == null) return clip.root;
        if (node.isGroup()) return node;
        return LayoutAnim.parentOf(clip.root, node);
    }

    private int targetIndex(LayoutAnim.AnimNode parent) {
        if (node != null && node.isStep() && LayoutAnim.parentOf(clip.root, node) == parent)
            return parent.children.indexOf(node) + 1;
        return parent.children.size();
    }

    // 在选中节点下添加平移 / 缩放 / 旋转 / 透明度 / 延迟步骤。
    public void addStep(LayoutAnim.Type type) {
        if (clip == null || type == null) return;
        LayoutAnim.AnimNode parent = targetParent();
        if (parent == null) return;
        LayoutAnim.Step s = newStep(type);
        LayoutAnim.AnimNode leaf = LayoutAnim.AnimNode.leaf(s);
        parent.children.add(targetIndex(parent), leaf);
        node = leaf;
        step = s;
        rebuildTree();
        updateButtons();
        updateTotal();
        showCards();
        populate(s);
    }

    // 在选中节点下添加串行 / 并行分组。
    public void addGroup(LayoutAnim.AnimNode.Kind kind) {
        if (clip == null || kind == null || kind == LayoutAnim.AnimNode.Kind.STEP) return;
        LayoutAnim.AnimNode parent = targetParent();
        if (parent == null) return;
        LayoutAnim.AnimNode group = kind == LayoutAnim.AnimNode.Kind.SEQUENCE
                ? LayoutAnim.AnimNode.sequence() : LayoutAnim.AnimNode.parallel();
        parent.children.add(targetIndex(parent), group);
        node = group;
        step = null;
        rebuildTree();
        updateButtons();
        updateTotal();
        showCards();
    }

    // 创建对应类型的默认动作步骤。
    private LayoutAnim.Step newStep(LayoutAnim.Type type) {
        LayoutAnim.State end = LayoutAnim.stateAfter(clip, initial);
        LayoutAnim.Step s = new LayoutAnim.Step(type);
        s.interpolation = LayoutAnim.DEFAULT_INTERPOLATION;
        s.durationX = s.durationY = .3f;
        switch (type) {
            case MOVE:
                s.mode = LayoutAnim.Mode.TO;
                s.x = end.x;
                s.y = end.y;
                break;
            case SCALE:
                s.mode = LayoutAnim.Mode.TO;
                // 节点默认从 1 倍开始；结束姿态可能为 0 或负值时也保证合法的初始目标
                s.x = end.scaleX > 0f ? end.scaleX : 1f;
                s.y = end.scaleY > 0f ? end.scaleY : 1f;
                break;
            case ROTATE:
                s.mode = LayoutAnim.Mode.TO;
                s.x = end.rotation;
                break;
            case DELAY:
                s.mode = LayoutAnim.Mode.TO;
                s.x = 0f;
                s.y = 0f;
                s.durationX = s.durationY = .5f;
                break;
            default:
                s.mode = LayoutAnim.Mode.TO;
                s.x = Math.max(0f, Math.min(1f, end.alpha));
                break;
        }
        return s;
    }

    // 删除当前动作节点及其子树。
    public void removeNode() {
        if (clip == null || node == null) return;
        LayoutAnim.AnimNode parent = LayoutAnim.parentOf(clip.root, node);
        if (parent == null) return;
        int i = parent.children.indexOf(node);
        if (i < 0) return;
        parent.children.remove(i);
        LayoutAnim.AnimNode next;
        if (!parent.children.isEmpty()) next = parent.children.get(Math.min(i, parent.children.size() - 1));
        else if (parent != clip.root) next = parent;
        else next = null;
        node = next;
        step = next != null && next.isStep() ? next.step : null;
        rebuildTree();
        updateButtons();
        updateTotal();
        showCards();
        if (step != null) populate(step);
    }

    // 在兄弟节点中上移或下移当前节点。
    public void moveNode(int delta) {
        if (clip == null || node == null) return;
        LayoutAnim.AnimNode parent = LayoutAnim.parentOf(clip.root, node);
        if (parent == null) return;
        int i = parent.children.indexOf(node);
        int target = i + delta;
        if (i < 0 || target < 0 || target >= parent.children.size()) return;
        parent.children.remove(i);
        parent.children.add(target, node);
        rebuildTree();
        updateButtons();
        updateTotal();
    }

    // 把当前节点提升为顶层动作节点。
    public boolean promoteNode() {
        if (clip == null || node == null) return false;
        LayoutAnim.AnimNode parent = LayoutAnim.parentOf(clip.root, node);
        if (parent == null || parent == clip.root) return false;
        LayoutAnim.AnimNode grand = LayoutAnim.parentOf(clip.root, parent);
        if (grand == null) return false;
        int pi = grand.children.indexOf(parent);
        if (pi < 0) return false;
        parent.children.remove(node);
        if (parent.children.isEmpty()) {
            grand.children.remove(pi);
            grand.children.add(pi, node);
        } else {
            grand.children.add(pi + 1, node);
        }
        rebuildTree();
        updateButtons();
        updateTotal();
        return true;
    }

    // ───────────────────────────── 面板状态与属性绑定 ─────────────────────────────

    private void updateButtons() {
        boolean hasClip = clip != null;
        rootMode.setEnabled(hasClip);
        boolean wasSync = sync;
        sync = true;
        try {
            rootMode.setSelectedIndex(hasClip && clip.root.kind == LayoutAnim.AnimNode.Kind.PARALLEL ? 1 : 0);
        } finally {
            sync = wasSync;
        }
        clipRename.setEnabled(hasClip);
        clipRemove.setEnabled(hasClip);
        for (JButton b : stepAdds) b.setEnabled(hasClip);
        for (JButton b : groupAdds) b.setEnabled(hasClip);
        boolean hasNode = hasClip && node != null;
        nodeRemove.setEnabled(hasNode);
        switchGroup.setEnabled(hasNode && node.isGroup());
        LayoutAnim.AnimNode parent = hasNode ? LayoutAnim.parentOf(clip.root, node) : null;
        int idx = parent == null ? -1 : parent.children.indexOf(node);
        nodeUp.setEnabled(hasNode && parent != null && idx > 0);
        nodeDown.setEnabled(hasNode && parent != null && idx >= 0 && idx < parent.children.size() - 1);
        nodeOut.setEnabled(hasNode && parent != null && parent != clip.root);
    }

    private static LayoutAnim.AnimNode groupWithKind(LayoutAnim.AnimNode group, LayoutAnim.AnimNode.Kind kind) {
        LayoutAnim.AnimNode replacement = kind == LayoutAnim.AnimNode.Kind.SEQUENCE
                ? LayoutAnim.AnimNode.sequence() : LayoutAnim.AnimNode.parallel();
        replacement.children.addAll(group.children);
        return replacement;
    }

    private void switchGroupKind() {
        if (clip == null || node == null || !node.isGroup()) return;
        LayoutAnim.AnimNode parent = LayoutAnim.parentOf(clip.root, node);
        if (parent == null) return;
        LayoutAnim.AnimNode.Kind kind = node.kind == LayoutAnim.AnimNode.Kind.SEQUENCE
                ? LayoutAnim.AnimNode.Kind.PARALLEL : LayoutAnim.AnimNode.Kind.SEQUENCE;
        LayoutAnim.AnimNode replacement = groupWithKind(node, kind);
        parent.children.set(parent.children.indexOf(node), replacement);
        rebuildTree();
        selectNode(replacement);
        updateTotal();
    }

    private void moveOnTimeline(LayoutAnim.AnimNode source, LayoutAnim.AnimNode destination, int placement) {
        if (clip == null || source == destination) return;
        LayoutAnim.AnimNode parent = placement == 0 ? destination : LayoutAnim.parentOf(clip.root, destination);
        if (parent == null || !parent.isGroup()) return;
        int index = placement == 0 ? parent.children.size() : parent.children.indexOf(destination) + (placement > 0 ? 1 : 0);
        moveNodeTo(source, parent, index);
    }

    private boolean canMoveNode(LayoutAnim.AnimNode source, LayoutAnim.AnimNode parent) {
        return clip != null && parent != null && parent.isGroup() && source != parent
                && LayoutAnim.parentOf(clip.root, source) != null
                && (parent == clip.root || LayoutAnim.parentOf(clip.root, parent) != null)
                && LayoutAnim.parentOf(source, parent) == null;
    }

    boolean moveNodeTo(LayoutAnim.AnimNode source, LayoutAnim.AnimNode parent, int index) {
        if (!canMoveNode(source, parent) || index < 0 || index > parent.children.size()) return false;
        LayoutAnim.AnimNode oldParent = LayoutAnim.parentOf(clip.root, source);
        int oldIndex = oldParent.children.indexOf(source);
        if (oldParent == parent) {
            if (oldIndex < index) index--;
            if (oldIndex == index) return false;
        }
        oldParent.children.remove(oldIndex);
        parent.children.add(index, source);
        if (oldParent != parent && oldParent.children.isEmpty() && oldParent != clip.root) {
            LayoutAnim.AnimNode empty = oldParent;
            while (empty != clip.root && empty.children.isEmpty()) {
                LayoutAnim.AnimNode ancestor = LayoutAnim.parentOf(clip.root, empty);
                ancestor.children.remove(empty);
                empty = ancestor;
            }
        }
        rebuildTree();
        selectNode(source);
        updateTotal();
        return true;
    }

    private void resizeOnTimeline(LayoutAnim.AnimNode target, float duration) {
        target.step.durationX = duration;
        selectNode(target);
        refreshSummary();
    }

    private void editCurve(boolean y) {
        String value = y ? step.curveY() : step.interpolation;
        String chosen = CurveEditor.show(this, value);
        if (chosen != null) {
            if (y) step.interpolationY = chosen;
            else step.interpolation = chosen;
        }
        boolean wasSync = sync;
        sync = true;
        try {
            interpCombo.setSelectedIndex(interpolationIndex(step.interpolation));
            interpYCombo.setSelectedIndex(interpolationIndex(step.curveY()));
        } finally {
            sync = wasSync;
        }
        refreshSummary();
    }

    private void updateTotal() {
        if (timeline != null) timeline.setRoot(clip == null ? null : clip.root);
        if (clip == null) {
            total.setText("");
            return;
        }
        int steps = LayoutAnim.leaves(clip.root);
        if (steps == 0) {
            total.setText("暂无步骤");
            return;
        }
        total.setText("总时长 " + LayoutAnim.seconds(LayoutAnim.duration(clip)) + "s · " + steps + " 步");
    }

    // 按当前节点类型显示对应的参数表单。
    private void showCards() {
        CardLayout layout = (CardLayout) cards.getLayout();
        if (step != null) {
            layout.show(cards, step.type.name());
            updateTypeTitle();
            syncCurveUi(step.type != LayoutAnim.Type.DELAY, step.supportsSeparate() && step.separate);
            updateHint(step);
        } else {
            layout.show(cards, "EMPTY");
            updateTypeTitle();
            syncCurveUi(false, false);
            if (clip == null) {
                emptyHint.setText("尚未选择动画方案");
                hintArea.setText("点击上方「+ 新建」创建动画方案，再在左侧树中添加线性 / 并行分组与动画步骤。");
            } else if (node == null) {
                emptyHint.setText("根时间线 · " + clip.root.kind.label);
                hintArea.setText("可在左上方设置根节点的执行方式。把步骤或分组拖到目标分组上可移入，拖到行间可插入。");
            } else {
                boolean seq = node.kind == LayoutAnim.AnimNode.Kind.SEQUENCE;
                emptyHint.setText(seq ? "当前选中的是「线性执行」分组，继续添加的步骤会进入该组。"
                        : "当前选中的是「并行执行」分组，继续添加的步骤会进入该组。");
                hintArea.setText(seq
                        ? "线性执行：子项从上到下依次播放。点击下方按钮继续添加步骤或子分组，"
                        + "新内容会加到当前分组末尾；加入「+ 延迟」可让后续步骤等待指定秒数。"
                        : "并行执行：子项同时开始、整体以最久的一项结束。点击下方按钮添加同时播放的步骤；"
                        + "若要某个分支「延迟后再执行」，先点「+ 线性」新建子分组，再加入延迟和动画步骤。");
            }
            hintArea.setCaretPosition(0);
        }
        cards.revalidate();
        if (cards.getParent() != null) cards.getParent().revalidate();
        repaint();
    }

    private void updateTypeTitle() {
        if (clip == null) {
            typeTitle.setText("未选择动画方案");
            return;
        }
        if (step != null) {
            typeTitle.setText(step.type == LayoutAnim.Type.DELAY
                    ? "延迟 · " + LayoutAnim.plain(step.durationX) + "s"
                    : "步骤 · " + step.type.label);
            return;
        }
        if (node == null) {
            typeTitle.setText("根时间线 · " + clip.root.kind.label);
            return;
        }
        typeTitle.setText((node.kind == LayoutAnim.AnimNode.Kind.SEQUENCE ? "分组 · 线性执行" : "分组 · 并行执行")
                + "  ·  " + LayoutAnim.leaves(node) + " 步 · " + LayoutAnim.seconds(LayoutAnim.duration(node)) + "s");
    }

    // 把步骤参数填入表单控件。
    private void populate(LayoutAnim.Step s) {
        boolean was = sync;
        sync = true;
        try {
            switch (s.type) {
                case MOVE:
                    moveMode.setSelectedIndex(s.mode == LayoutAnim.Mode.BY ? 1 : 0);
                    moveSeparate.setSelected(s.separate);
                    moveX.setText(LayoutAnim.plain(s.x));
                    moveY.setText(LayoutAnim.plain(s.y));
                    moveDurX.setText(LayoutAnim.plain(s.durationX));
                    moveDurY.setText(LayoutAnim.plain(s.durationY));
                    syncSeparateUi(moveDurXLabel, moveDurYLabel, moveDurY, s.separate);
                    break;
                case SCALE:
                    scaleSeparate.setSelected(s.separate);
                    scaleX.setText(LayoutAnim.plain(s.x));
                    scaleY.setText(LayoutAnim.plain(s.y));
                    scaleDurX.setText(LayoutAnim.plain(s.durationX));
                    scaleDurY.setText(LayoutAnim.plain(s.durationY));
                    syncSeparateUi(scaleDurXLabel, scaleDurYLabel, scaleDurY, s.separate);
                    break;
                case ROTATE:
                    rotateMode.setSelectedIndex(s.mode == LayoutAnim.Mode.BY ? 1 : 0);
                    rotateAngle.setText(LayoutAnim.plain(s.x));
                    rotateDur.setText(LayoutAnim.plain(s.durationX));
                    break;
                case DELAY:
                    delayDur.setText(LayoutAnim.plain(s.durationX));
                    break;
                default:
                    alphaPercent.setText(LayoutAnim.plain(s.x * 100f));
                    alphaDur.setText(LayoutAnim.plain(s.durationX));
                    break;
            }
            int interp = interpolationIndex(s.interpolation);
            interpCombo.setSelectedIndex(interp);
            interpYCombo.setSelectedIndex(interpolationIndex(s.curveY()));
            syncCurveUi(s.type != LayoutAnim.Type.DELAY, s.supportsSeparate() && s.separate);
            updateHint(s);
        } finally {
            sync = was;
        }
    }

    private static int interpolationIndex(String value) {
        if (LayoutAnim.curvePoints(value) != null) return LayoutAnim.INTERPOLATIONS.length;
        String target = value == null ? LayoutAnim.DEFAULT_INTERPOLATION : value;
        for (int i = 0; i < LayoutAnim.INTERPOLATIONS.length; i++)
            if (LayoutAnim.INTERPOLATIONS[i].equals(target)) return i;
        return 0;
    }

    /** 分开设置时显示独立的 Y 缓动下拉，并把 X 缓动标签改为「X 缓动」。 */
    private void syncCurveUi(boolean enabled, boolean separateY) {
        boolean changed = curveYRow != null && curveYRow.isVisible() != separateY;
        if (curveYRow != null) curveYRow.setVisible(separateY);
        if (interpLabel != null) interpLabel.setText(separateY ? "X 缓动" : "缓动");
        interpCombo.setEnabled(enabled);
        interpYCombo.setEnabled(enabled && separateY);
        if (changed && curveBox != null) {
            curveBox.revalidate();
            curveBox.repaint();
            if (curveBox.getParent() != null) curveBox.getParent().revalidate();
        }
    }

    /** 在 sync 保护下把 Y 缓动下拉同步为当前步骤实际生效的 Y 曲线。 */
    private void syncCurveY(LayoutAnim.Step s) {
        boolean was = sync;
        sync = true;
        interpYCombo.setSelectedIndex(interpolationIndex(s.curveY()));
        sync = was;
    }

    private static void syncSeparateUi(JLabel durXLabel, JLabel durYLabel, JTextField durY, boolean separate) {
        durXLabel.setText(separate ? "X 时长 (秒)" : "时长 (秒)");
        durYLabel.setText("Y 时长 (秒)");
        durYLabel.setVisible(separate);
        durY.setVisible(separate);
        durY.getParent().revalidate();
        durY.getParent().repaint();
    }

    private void updateHint(LayoutAnim.Step s) {
        if (s == null) return;
        String text;
        switch (s.type) {
            case MOVE:
                if (s.separate)
                    text = "X / Y 分别设置数值、时长与缓动曲线（X 缓动 / Y 缓动），会生成两个 moveBy 同时执行。";
                else if (s.mode == LayoutAnim.Mode.TO)
                    text = "到目标值：把节点移动到父容器坐标 (X, Y)。";
                else
                    text = "相对变化：在步骤开始时的位置上偏移 (X, Y)。";
                break;
            case SCALE:
                text = s.separate
                        ? "X / Y 各自设置目标倍率、时长与缓动曲线（X 缓动 / Y 缓动）并同时执行，倍率 1 为原始大小。"
                        : "同时缩放到 X、Y 目标倍率；1 为原始大小，1.2 即放大 20%。";
                break;
            case ROTATE:
                text = s.mode == LayoutAnim.Mode.TO
                        ? "旋转到指定角度（逆时针为正，单位度）。"
                        : "在步骤开始角度上继续旋转（逆时针为正，单位度）。";
                break;
            case DELAY:
                text = "延迟指定秒数后再执行后续步骤。放在线性分组中会暂停整条时间线；"
                        + "放在并行分组的线性子分组里，可让该分支的动画延后开始。";
                break;
            default:
                text = "把透明度渐变到目标百分比：100% 不透明，0% 完全透明。";
                break;
        }
        String place = placementHint();
        hintArea.setText(text + (place.isEmpty() ? "" : "\n" + place));
        hintArea.setCaretPosition(0);
    }

    private String placementHint() {
        if (clip == null || node == null) return "";
        LayoutAnim.AnimNode parent = LayoutAnim.parentOf(clip.root, node);
        if (parent == null) return "";
        return parent.kind == LayoutAnim.AnimNode.Kind.PARALLEL
                ? "位于并行分组：与同组其他子项同时开始。"
                : "位于线性分组：等前一项结束后执行。";
    }

    // 读取表单并校验后生成当前步骤对象。
    private boolean readActive() {
        if (step == null) {
            ok();
            return true;
        }
        switch (step.type) {
            case MOVE:
                return commitMove();
            case SCALE:
                return commitScale();
            case ROTATE:
                return commitRotate();
            case DELAY:
                return commitDelay();
            default:
                return commitAlpha();
        }
    }

    // 把移动步骤的表单输入写回动作数据。
    private boolean commitMove() {
        if (step == null || step.type != LayoutAnim.Type.MOVE) return true;
        try {
            float x = parse(moveX), y = parse(moveY);
            boolean sep = moveSeparate.isSelected();
            float dx = parse(moveDurX);
            float dy = sep ? parse(moveDurY) : dx;
            step.mode = moveMode.getSelectedIndex() == 1 ? LayoutAnim.Mode.BY : LayoutAnim.Mode.TO;
            step.separate = sep;
            step.x = x;
            step.y = y;
            step.durationX = dx;
            step.durationY = dy;
        } catch (NumberFormatException ex) {
            return badNumber();
        }
        edited();
        return true;
    }

    // 把缩放步骤的表单输入写回动作数据。
    private boolean commitScale() {
        if (step == null || step.type != LayoutAnim.Type.SCALE) return true;
        try {
            float sx = parse(scaleX), sy = parse(scaleY);
            boolean sep = scaleSeparate.isSelected();
            float dx = parse(scaleDurX);
            float dy = sep ? parse(scaleDurY) : dx;
            step.mode = LayoutAnim.Mode.TO;
            step.separate = sep;
            step.x = sx;
            step.y = sy;
            step.durationX = dx;
            step.durationY = dy;
        } catch (NumberFormatException ex) {
            return badNumber();
        }
        edited();
        return true;
    }

    // 把旋转步骤的表单输入写回动作数据。
    private boolean commitRotate() {
        if (step == null || step.type != LayoutAnim.Type.ROTATE) return true;
        try {
            float angle = parse(rotateAngle);
            float dur = parse(rotateDur);
            step.mode = rotateMode.getSelectedIndex() == 1 ? LayoutAnim.Mode.BY : LayoutAnim.Mode.TO;
            step.separate = false;
            step.x = angle;
            step.y = 0f;
            step.durationX = dur;
            step.durationY = dur;
        } catch (NumberFormatException ex) {
            return badNumber();
        }
        edited();
        return true;
    }

    // 把透明度步骤的表单输入写回动作数据。
    private boolean commitAlpha() {
        if (step == null || step.type != LayoutAnim.Type.ALPHA) return true;
        try {
            float percent = parse(alphaPercent);
            float dur = parse(alphaDur);
            step.mode = LayoutAnim.Mode.TO;
            step.separate = false;
            step.x = percent / 100f;
            step.y = 0f;
            step.durationX = dur;
            step.durationY = dur;
        } catch (NumberFormatException ex) {
            return badNumber();
        }
        edited();
        return true;
    }

    // 把延迟步骤的表单输入写回动作数据。
    private boolean commitDelay() {
        if (step == null || step.type != LayoutAnim.Type.DELAY) return true;
        try {
            float dur = parse(delayDur);
            step.mode = LayoutAnim.Mode.TO;
            step.separate = false;
            step.x = 0f;
            step.y = 0f;
            step.durationX = dur;
            step.durationY = dur;
        } catch (NumberFormatException ex) {
            return badNumber();
        }
        edited();
        return true;
    }

    private void editMoveMode() {
        if (step == null || step.type != LayoutAnim.Type.MOVE) return;
        step.mode = moveMode.getSelectedIndex() == 1 ? LayoutAnim.Mode.BY : LayoutAnim.Mode.TO;
        edited();
    }

    private void editRotateMode() {
        if (step == null || step.type != LayoutAnim.Type.ROTATE) return;
        step.mode = rotateMode.getSelectedIndex() == 1 ? LayoutAnim.Mode.BY : LayoutAnim.Mode.TO;
        edited();
    }

    private void applySeparate(LayoutAnim.Step s, JCheckBox box, JLabel durXLabel,
                               JTextField durX, JLabel durYLabel, JTextField durY) {
        boolean on = box.isSelected();
        s.separate = on;
        s.durationY = s.durationX;
        // 关闭分开设置后恢复单曲线，Y 跟随 X；开启时保留已有独立曲线（默认跟随 X）
        if (!on) s.interpolationY = null;
        boolean was = sync;
        sync = true;
        durY.setText(LayoutAnim.plain(s.durationY));
        interpYCombo.setSelectedIndex(interpolationIndex(s.curveY()));
        sync = was;
        syncSeparateUi(durXLabel, durYLabel, durY, on);
        syncCurveUi(s.type != LayoutAnim.Type.DELAY, s.supportsSeparate() && on);
        edited();
    }

    // 任一参数变化后统一刷新时长与代码预览。
    private void edited() {
        ok();
        tree.repaint();
        updateTotal();
        if (step != null) {
            updateTypeTitle();
            updateHint(step);
            syncCurveUi(step.type != LayoutAnim.Type.DELAY, step.supportsSeparate() && step.separate);
        }
    }

    private static float parse(JTextField field) {
        float value = Float.parseFloat(field.getText().trim());
        if (!Float.isFinite(value)) throw new NumberFormatException();
        return value;
    }

    private void ok() {
        status.setText(" ");
        status.setForeground(DIM);
        status.setToolTipText(null);
    }

    private boolean badNumber() {
        showError("请输入有效的数字");
        return false;
    }

    private void showError(String message) {
        status.setText(message);
        status.setForeground(GOLD);
        status.setToolTipText(message);
    }

    private void refreshSummary() {
        ok();
        tree.repaint();
        updateTotal();
        if (step != null) {
            updateTypeTitle();
            updateHint(step);
        }
    }

    // ───────────────────────────── 保存与代码导出 ─────────────────────────────

    /** 重新读取当前步骤字段并校验全部方案；失败时在底部状态栏给出原因。 */
    public boolean validateAndShow() {
        if (!readActive()) return false;
        for (LayoutAnim.Clip c : clips) if (c.name != null) c.name = c.name.trim();
        String error = LayoutAnim.validate(clips);
        if (error != null) {
            showError(error);
            return false;
        }
        ok();
        int selected = clip == null ? -1 : clips.indexOf(clip);
        syncClipCombo(selected);
        tree.repaint();
        return true;
    }

    // 返回当前动画配置的快照，供保存与代码生成使用。
    public List<LayoutAnim.Clip> snapshot() {
        List<LayoutAnim.Clip> copy = new ArrayList<>();
        for (LayoutAnim.Clip c : clips) copy.add(c.copy());
        return copy;
    }

    /** 校验通过后交给外部写入节点 JSON；无变化时外部回调也会收到当前配置。 */
    public void saveNow() {
        if (!validateAndShow()) return;
        apply.accept(snapshot());
    }

    /** 生成 Java 代码；校验失败返回 null 并在状态栏提示。 */
    public String code() {
        if (!validateAndShow()) return null;
        return LayoutAnim.code(snapshot(), nodeName, initial);
    }

    private void showCode() {
        String source = code();
        if (source != null) showCodeDialog(source);
    }

    // 以只读文本区展示生成代码。
    private void showCodeDialog(String source) {
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Java 代码 · " + nodeName, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(PANEL);
        root.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 12, 12, 12)));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(row(label("Java 代码", BOLD, TEXT), label("节点  " + nodeName, SMALL, MINT)), BorderLayout.WEST);
        JButton shut = button("×", dialog::dispose);
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        shut.setToolTipText("关闭 (Esc)");
        head.add(shut, BorderLayout.EAST);
        root.add(head, BorderLayout.NORTH);

        JTextArea area = new JTextArea(source);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBackground(BACK);
        area.setForeground(TEXT);
        area.setCaretColor(MINT);
        area.setSelectionColor(Style.ACTIVE);
        area.setSelectedTextColor(MINT);
        area.setBorder(new EmptyBorder(8, 8, 8, 8));
        JScrollPane scroll = scroll(area);
        scroll.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        root.add(scroll, BorderLayout.CENTER);

        JLabel copied = label("可粘贴到任意 Java 类中；按 Ctrl+C 或点击右侧按钮复制", SMALL, DIM);
        JButton copy = primary("复制全部", () -> { });
        copy.addActionListener(e -> {
            try {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(source), null);
                copy.setText("已复制");
                copied.setText("已复制到剪贴板，Ctrl+V 即可粘贴");
                copied.setForeground(MINT);
            } catch (RuntimeException ex) {
                copied.setText("复制失败，请手动全选复制");
                copied.setForeground(GOLD);
            }
        });
        JButton close = button("关闭", dialog::dispose);
        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setOpaque(false);
        south.add(copied, BorderLayout.CENTER);
        south.add(row(copy, close), BorderLayout.EAST);
        root.add(south, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        dialog.setSize(new Dimension(780, 560));
        dialog.setLocationRelativeTo(owner != null ? owner : this);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        ImeGuard.disable(dialog);
        SwingUtilities.invokeLater(area::requestFocusInWindow);
        dialog.setVisible(true);
    }
}

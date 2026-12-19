package com.kw.gdx.layout;

import static com.kw.gdx.layout.Style.BACK;
import static com.kw.gdx.layout.Style.BOLD;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.FIELD;
import static com.kw.gdx.layout.Style.GOLD;
import static com.kw.gdx.layout.Style.LINE;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.PANEL;
import static com.kw.gdx.layout.Style.SMALL;
import static com.kw.gdx.layout.Style.TEXT;
import static com.kw.gdx.layout.Style.button;
import static com.kw.gdx.layout.Style.combo;
import static com.kw.gdx.layout.Style.compactField;
import static com.kw.gdx.layout.Style.label;
import static com.kw.gdx.layout.Style.panel;
import static com.kw.gdx.layout.Style.primary;
import static com.kw.gdx.layout.Style.row;
import static com.kw.gdx.layout.Style.scroll;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * 节点动画配置面板（深色主题）：管理多个动画方案、步骤列表与步骤属性，
 * 可保存到节点 JSON（走撤销栈）并查看 / 复制生成的 libGDX Action Java 代码。
 */
final class AnimationEditor extends JPanel {
    private final String nodeName;
    private final LayoutAnim.Initial initial;

    /** 关闭面板回调（取消 / ×）。 */
    Runnable close = () -> { };
    /** 保存回调：参数为校验后的动画方案深拷贝，由外部写入节点 JSON 并接入撤销。 */
    Consumer<List<LayoutAnim.Clip>> apply = clips -> { };

    final List<LayoutAnim.Clip> clips = new ArrayList<>();
    LayoutAnim.Clip clip;
    LayoutAnim.Step step;
    int index = -1;
    boolean sync;

    // 顶部：方案切换
    final JComboBox<String> clipCombo = combo();
    final JButton clipAdd = button("+ 新建");
    final JButton clipRename = button("重命名");
    final JButton clipRemove = button("删除");

    // 左侧：步骤列表
    final DefaultListModel<LayoutAnim.Step> model = new DefaultListModel<>();
    final JList<LayoutAnim.Step> list = new JList<>(model);
    final JLabel total = label("", SMALL, DIM);
    final JButton addMove = button("+ 平移");
    final JButton addScale = button("+ 缩放");
    final JButton addRotate = button("+ 旋转");
    final JButton addAlpha = button("+ 透明度");
    final JButton stepRemove = button("删除步骤");
    final JButton stepUp = button("上移");
    final JButton stepDown = button("下移");
    private final JButton[] stepAdds = {addMove, addScale, addRotate, addAlpha};

    // 右侧：通用
    final JLabel typeTitle = label("未选择步骤", BOLD, TEXT);
    /** CardLayout 默认按最高卡片撑高；这里改为跟随当前可见卡片高度，避免不同动画类型之间出现大片空白。 */
    final JPanel cards = new JPanel(new CardLayout()) {
        @Override
        public Dimension getPreferredSize() {
            for (Component c : getComponents()) if (c.isVisible()) {
                Dimension d = c.getPreferredSize();
                return new Dimension(d.width, d.height);
            }
            return super.getPreferredSize();
        }
    };
    final JComboBox<String> interpCombo = combo();
    final JCheckBox parallelCheck = check("与上一步同时播放（同步）");
    final JTextArea hintArea = new JTextArea();
    final JLabel status = label(" ", SMALL, DIM);
    final JButton generate = button("生成 Java 代码");
    final JButton save = primary("保存到布局", () -> saveNow());
    final JButton cancel = button("取消");

    // 平移卡片
    final JComboBox<String> moveMode = modeCombo();
    final JCheckBox moveSeparate = check("X / Y 分开设置（各自时长，同步执行）");
    final JTextField moveX = sizedField(92);
    final JTextField moveY = sizedField(92);
    final JTextField moveDurX = sizedField(64);
    final JTextField moveDurY = sizedField(64);
    private final JLabel moveDurXLabel = label("时长 (秒)", SMALL, DIM);
    private final JLabel moveDurYLabel = label("Y 时长 (秒)", SMALL, DIM);

    // 缩放卡片
    final JCheckBox scaleSeparate = check("X / Y 分开设置（各自时长，同步执行）");
    final JTextField scaleX = sizedField(92);
    final JTextField scaleY = sizedField(92);
    final JTextField scaleDurX = sizedField(64);
    final JTextField scaleDurY = sizedField(64);
    private final JLabel scaleDurXLabel = label("时长 (秒)", SMALL, DIM);
    private final JLabel scaleDurYLabel = label("Y 时长 (秒)", SMALL, DIM);

    // 旋转卡片
    final JComboBox<String> rotateMode = modeCombo();
    final JTextField rotateAngle = sizedField(92);
    final JTextField rotateDur = sizedField(64);

    // 透明度卡片
    final JTextField alphaPercent = sizedField(92);
    final JTextField alphaDur = sizedField(64);

    AnimationEditor(String nodeName, LayoutAnim.Initial initial, List<LayoutAnim.Clip> clips) {
        super(new BorderLayout(0, 10));
        this.nodeName = nodeName == null || nodeName.isEmpty() ? "Actor" : nodeName;
        this.initial = initial == null ? new LayoutAnim.Initial() : initial.copy();
        if (clips != null) for (LayoutAnim.Clip c : clips) this.clips.add(c.copy());
        if (this.clips.isEmpty()) this.clips.add(new LayoutAnim.Clip("动画 1"));

        setBackground(PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 12, 12, 12)));
        setPreferredSize(new Dimension(920, 600));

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
        titles.add(label("配置 libGDX 平移动画，支持顺序 / 同步执行；保存后写入节点 JSON，可随时导出 Java 代码", SMALL, DIM));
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
        listHead.add(label("步骤（按顺序执行）", SMALL.deriveFont(Font.BOLD), DIM), BorderLayout.WEST);
        listHead.add(total, BorderLayout.EAST);
        left.add(listHead, BorderLayout.NORTH);

        list.setCellRenderer(new StepRenderer());
        list.setFixedCellHeight(30);
        list.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        Style.list(list);
        JScrollPane scroll = scroll(list);
        scroll.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        scroll.setPreferredSize(new Dimension(380, 320));
        left.add(scroll, BorderLayout.CENTER);

        JPanel stepButtons = new JPanel(new GridLayout(0, 1, 0, 6));
        stepButtons.setOpaque(false);
        stepButtons.add(row(addMove, addScale, addRotate, addAlpha));
        stepButtons.add(row(stepRemove, stepUp, stepDown));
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

        JPanel common = stack();
        interpCombo.setPreferredSize(new Dimension(190, 28));
        for (String s : LayoutAnim.INTERPOLATION_LABELS) interpCombo.addItem(s);
        interpCombo.setSelectedIndex(3);
        interpCombo.setToolTipText("动作的缓动曲线（Interpolation）");
        addRow(common, fieldLine("缓动", interpCombo), 7);
        addRow(common, row(parallelCheck), 7);
        hintArea.setEditable(false);
        hintArea.setOpaque(false);
        hintArea.setFont(SMALL);
        hintArea.setForeground(DIM);
        hintArea.setLineWrap(true);
        hintArea.setWrapStyleWord(true);
        hintArea.setFocusable(false);
        hintArea.setBorder(null);
        hintArea.setRows(3);
        hintArea.setAlignmentX(Component.LEFT_ALIGNMENT);
        hintArea.setPreferredSize(new Dimension(300, 54));
        hintArea.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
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
        split.setResizeWeight(0.46);
        split.setContinuousLayout(true);
        return split;
    }

    private JComponent buildEmptyCard() {
        JPanel card = new JPanel(new BorderLayout());
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(18, 0, 18, 0));
        JLabel empty = label("在左侧选择一个步骤，或点击下方按钮添加动画。", SMALL, DIM);
        card.add(empty, BorderLayout.CENTER);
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
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.add(label(title, SMALL, DIM), BorderLayout.WEST);
        row.add(item, BorderLayout.CENTER);
        return row;
    }

    private JComponent buildBottom() {
        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setOpaque(false);
        south.setBorder(new EmptyBorder(4, 0, 0, 0));
        south.add(status, BorderLayout.CENTER);
        generate.setToolTipText("按当前配置生成可粘贴的 Java 代码（Actions.sequence / parallel）");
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
            String value = (String) JOptionPane.showInputDialog(this, "动画方案名称", "重命名方案",
                    JOptionPane.PLAIN_MESSAGE, null, null, clip.name);
            if (value != null) renameClip(value);
        });
        clipRemove.addActionListener(e -> removeClip());

        addMove.addActionListener(e -> addStep(LayoutAnim.Type.MOVE));
        addScale.addActionListener(e -> addStep(LayoutAnim.Type.SCALE));
        addRotate.addActionListener(e -> addStep(LayoutAnim.Type.ROTATE));
        addAlpha.addActionListener(e -> addStep(LayoutAnim.Type.ALPHA));
        stepRemove.addActionListener(e -> removeStep());
        stepUp.addActionListener(e -> moveStep(-1));
        stepDown.addActionListener(e -> moveStep(1));
        list.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || sync) return;
            int selected = list.getSelectedIndex();
            if (selected != index) selectStep(selected);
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
            if (sync || step == null) return;
            int i = interpCombo.getSelectedIndex();
            if (i >= 0 && i < LayoutAnim.INTERPOLATIONS.length) step.interpolation = LayoutAnim.INTERPOLATIONS[i];
            refreshSummary();
        });
        parallelCheck.addActionListener(e -> {
            if (sync || step == null) return;
            if (index <= 0) {
                boolean was = sync;
                sync = true;
                parallelCheck.setSelected(false);
                sync = was;
                return;
            }
            step.parallel = parallelCheck.isSelected();
            updateTypeTitle();
            refreshSummary();
        });
        generate.addActionListener(e -> showCode());
        cancel.addActionListener(e -> close.run());
    }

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

    void selectClip(int i) {
        boolean valid = i >= 0 && i < clips.size();
        boolean was = sync;
        sync = true;
        if (!valid) {
            clip = null;
            model.clear();
            list.clearSelection();
            sync = was;
            syncClipCombo(-1);
            selectStep(-1);
            updateButtons();
            updateTotal();
            return;
        }
        clip = clips.get(i);
        LayoutAnim.normalizeClip(clip);
        syncClipCombo(i);
        model.clear();
        for (LayoutAnim.Step s : clip.steps) model.addElement(s);
        sync = was;
        updateButtons();
        updateTotal();
        selectStep(clip.steps.isEmpty() ? -1 : 0);
    }

    boolean addClip() {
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

    boolean renameClip(String value) {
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
        ok();
        return true;
    }

    boolean removeClip() {
        if (clip == null) return false;
        int i = clips.indexOf(clip);
        if (i < 0) return false;
        clips.remove(i);
        int next = clips.isEmpty() ? -1 : Math.min(i, clips.size() - 1);
        syncClipCombo(next);
        selectClip(next);
        return true;
    }

    // ───────────────────────────── 步骤管理 ─────────────────────────────

    void addStep(LayoutAnim.Type type) {
        if (clip == null || type == null) return;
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
            default:
                s.mode = LayoutAnim.Mode.TO;
                s.x = Math.max(0f, Math.min(1f, end.alpha));
                break;
        }
        clip.steps.add(s);
        boolean was = sync;
        sync = true;
        model.addElement(s);
        sync = was;
        updateTotal();
        selectStep(clip.steps.size() - 1);
    }

    void removeStep() {
        if (clip == null || index < 0 || index >= clip.steps.size()) return;
        int old = index;
        clip.steps.remove(old);
        LayoutAnim.normalizeClip(clip);
        boolean was = sync;
        sync = true;
        model.remove(old);
        sync = was;
        updateTotal();
        selectStep(clip.steps.isEmpty() ? -1 : Math.min(old, clip.steps.size() - 1));
    }

    void moveStep(int delta) {
        if (clip == null || index < 0 || index >= clip.steps.size()) return;
        int target = index + delta;
        if (target < 0 || target >= clip.steps.size()) return;
        LayoutAnim.Step s = clip.steps.remove(index);
        clip.steps.add(target, s);
        LayoutAnim.normalizeClip(clip);
        boolean was = sync;
        sync = true;
        model.remove(index);
        model.add(target, s);
        sync = was;
        updateTotal();
        selectStep(target);
    }

    void selectStep(int i) {
        boolean was = sync;
        sync = true;
        if (clip == null || i < 0 || i >= clip.steps.size()) {
            index = -1;
            step = null;
            if (list.getSelectedIndex() != -1) list.clearSelection();
            showCards();
        } else {
            index = i;
            step = clip.steps.get(i);
            if (list.getSelectedIndex() != i) list.setSelectedIndex(i);
            list.ensureIndexIsVisible(i);
            showCards();
            populate(step);
        }
        sync = was;
        updateStepButtons();
    }

    private void updateButtons() {
        boolean hasClip = clip != null;
        clipRename.setEnabled(hasClip);
        clipRemove.setEnabled(hasClip);
        for (JButton b : stepAdds) b.setEnabled(hasClip);
        updateStepButtons();
    }

    private void updateStepButtons() {
        boolean has = step != null && clip != null;
        stepRemove.setEnabled(has);
        stepUp.setEnabled(has && index > 0);
        stepDown.setEnabled(has && index < clip.steps.size() - 1);
    }

    private void updateTotal() {
        if (clip == null || clip.steps.isEmpty()) {
            total.setText(clip == null ? "" : "暂无步骤");
            return;
        }
        String seconds = LayoutAnim.plain(Math.round(LayoutAnim.duration(clip) * 100f) / 100f);
        total.setText("总时长 " + seconds + "s · " + clip.steps.size() + " 步");
    }

    // ───────────────────────────── 属性面板绑定 ─────────────────────────────

    private void showCards() {
        CardLayout layout = (CardLayout) cards.getLayout();
        if (step == null) {
            layout.show(cards, "EMPTY");
            updateTypeTitle();
            interpCombo.setEnabled(false);
            parallelCheck.setEnabled(false);
            parallelCheck.setSelected(false);
            hintArea.setText(clip == null
                    ? "点击上方「+ 新建」创建动画方案，再添加平移 / 缩放 / 旋转 / 透明度步骤。"
                    : "在左侧选择一个步骤，或点击下方按钮添加动画步骤。");
        } else {
            layout.show(cards, step.type.name());
            updateTypeTitle();
            interpCombo.setEnabled(true);
            parallelCheck.setEnabled(index > 0);
        }
        cards.revalidate();
        if (cards.getParent() != null) cards.getParent().revalidate();
        repaint();
    }

    private void updateTypeTitle() {
        if (step == null) {
            typeTitle.setText(clip == null ? "未选择动画方案" : "未选择步骤");
            return;
        }
        typeTitle.setText("步骤 " + (index + 1) + " · " + step.type.label
                + (index > 0 && step.parallel ? "（同步）" : ""));
    }

    private void populate(LayoutAnim.Step s) {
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
            default:
                alphaPercent.setText(LayoutAnim.plain(s.x * 100f));
                alphaDur.setText(LayoutAnim.plain(s.durationX));
                break;
        }
        int interp = 0;
        for (int i = 0; i < LayoutAnim.INTERPOLATIONS.length; i++)
            if (LayoutAnim.INTERPOLATIONS[i].equals(s.interpolation)) interp = i;
        interpCombo.setSelectedIndex(interp);
        parallelCheck.setEnabled(index > 0);
        parallelCheck.setSelected(index > 0 && s.parallel);
        updateHint(s);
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
                    text = "X / Y 分别设置数值与时长，会生成两个 moveBy 同时执行，可与其他步骤并列同步。";
                else if (s.mode == LayoutAnim.Mode.TO)
                    text = "到目标值：把节点移动到父容器坐标 (X, Y)。";
                else
                    text = "相对变化：在步骤开始时的位置上偏移 (X, Y)。";
                break;
            case SCALE:
                text = s.separate
                        ? "X / Y 各自缩放到目标倍率并同时执行，倍率 1 为原始大小。"
                        : "同时缩放到 X、Y 目标倍率；1 为原始大小，1.2 即放大 20%。";
                break;
            case ROTATE:
                text = s.mode == LayoutAnim.Mode.TO
                        ? "旋转到指定角度（逆时针为正，单位度）。"
                        : "在步骤开始角度上继续旋转（逆时针为正，单位度）。";
                break;
            default:
                text = "把透明度渐变到目标百分比：100% 不透明，0% 完全透明。";
                break;
        }
        hintArea.setText(text + "\n勾选「同步」后与上一项同时开始；否则等上一项播放完再执行。");
        hintArea.setCaretPosition(0);
    }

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
            default:
                return commitAlpha();
        }
    }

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
        boolean was = sync;
        sync = true;
        durY.setText(LayoutAnim.plain(s.durationY));
        syncSeparateUi(durXLabel, durYLabel, durY, on);
        sync = was;
        edited();
    }

    private void edited() {
        ok();
        list.repaint();
        updateTotal();
        if (step != null) updateHint(step);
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
        list.repaint();
        updateTotal();
        if (step != null) updateHint(step);
    }

    // ───────────────────────────── 保存与代码导出 ─────────────────────────────

    /** 重新读取当前步骤字段并校验全部方案；失败时在底部状态栏给出原因。 */
    boolean validateAndShow() {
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
        return true;
    }

    List<LayoutAnim.Clip> snapshot() {
        List<LayoutAnim.Clip> copy = new ArrayList<>();
        for (LayoutAnim.Clip c : clips) copy.add(c.copy());
        return copy;
    }

    /** 校验通过后交给外部写入节点 JSON；无变化时外部回调也会收到当前配置。 */
    void saveNow() {
        if (!validateAndShow()) return;
        apply.accept(snapshot());
    }

    /** 生成 Java 代码；校验失败返回 null 并在状态栏提示。 */
    String code() {
        if (!validateAndShow()) return null;
        return LayoutAnim.code(snapshot(), nodeName, initial);
    }

    private void showCode() {
        String source = code();
        if (source != null) showCodeDialog(source);
    }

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
        SwingUtilities.invokeLater(area::requestFocusInWindow);
        dialog.setVisible(true);
    }

    /** 步骤列表渲染：序号 + 摘要 + 选中高亮。 */
    private final class StepRenderer extends JLabel implements ListCellRenderer<LayoutAnim.Step> {
        StepRenderer() {
            setOpaque(true);
            setFont(SMALL);
            setBorder(new EmptyBorder(0, 9, 0, 9));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends LayoutAnim.Step> list,
                                                      LayoutAnim.Step value, int idx, boolean selected, boolean focus) {
            String text = value == null ? "" : (idx + 1) + ".  " + LayoutAnim.summary(value);
            setText(text);
            setToolTipText(text);
            setBackground(selected ? Style.ACTIVE : idx % 2 == 0 ? PANEL : FIELD);
            setForeground(selected ? MINT : TEXT);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            super.paintComponent(g);
            g.setColor(LINE);
            g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
        }
    }
}

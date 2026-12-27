package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.combo;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.compactField;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.panel;
import static com.kw.gdx.layout.ui.Style.row;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.ui.ColorPicker;
import com.kw.gdx.layout.ui.ColorSwatch;
import com.kw.gdx.layout.ui.Library;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;



import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.JsonValue;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.MouseWheelEvent;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.border.EmptyBorder;

/**
 * 属性面板：把当前节点的 JSON 字段映射为可编辑控件（位置 / 尺寸 / 锚点 / 旋转 / 颜色 / 纹理 / 字体 / 九宫格 / 代码生成标记），应用时通过 History
  记录撤销，并支持滚轮微调与资源拖放。
 */
public final class PropertiesPanel extends JPanel {
    private final Board board;
    private final Consumer<String> warn;

    public final JButton restore = button("原始尺寸");
    public final JButton commit = button("应用", this::apply);
    private final JLabel kind = label("", BOLD, MINT), source = label("", SMALL, DIM);
    private final JTextField
            text = compactField(),
            name = compactField(),
            x = compactField(),
            y = compactField(),
            w = compactField(),
            h = compactField(),
            sx = compactField(),
            sy = compactField(),
            angle = compactField(),
            ax = compactField(),
            ay = compactField(),
            tint = compactField();
    private final JCheckBox visible = check("可见"), touch = check("触摸");
    /** 代码生成标记按钮：切换当前节点是否生成动画调用 / 空点击回调。 */
    public final JButton genAnim = button("加动画调用"), genListen = button("加点击监听");
    private final JButton[] pivots = new JButton[9];
    private final JTextField[] inputs = {name, x, y, w, h, sx, sy, angle, ax, ay, tint, text};
    private final JPanel words = line("文字", text);
    private final JComboBox<String> font = combo();
    private final JPanel fontLine = line("字体", font);
    private final JComboBox<String> texture = combo();
    private final JButton locate = button("定位", this::locateTexture);
    private final JPanel textureLine = line("纹理", texture);
    private final List<AssetIndex.Art> textureItems = new ArrayList<>();
    private List<AssetIndex.Art> textureCacheSource;
    private Path textureCacheBase;
    private List<String> textureCacheLabels;
    private final java.util.Map<String, Integer> textureIndex = new java.util.HashMap<>();
    private String texturePlaceholder;
    private boolean textureModelReady;
    private final ColorSwatch swatch = new ColorSwatch(28, 22, this::openColorPicker);
    private ColorPicker colorPicker;
    private JDialog colorDialog;
    private Node colorNode;
    private final JPanel lines = new JPanel(new GridLayout(0, 1, 0, 5));
    private final JTextField[] numeric = {x, y, w, h, sx, sy, angle, ax, ay};
    private Object wheelGesture, editGesture;
    private long wheelTime;
    private final JButton[] steps = new JButton[3];
    public java.util.function.Predicate<String> confirmRename = name -> true;
    /** 项目内可用字体的相对路径列表；由外部注入（AssetIndex），避免面板依赖资源扫描。 */
    public java.util.function.Supplier<java.util.List<String>> fontSources = java.util.Collections::emptyList;
    /** 选中字体后的回调，参数为该字体相对 base 的路径；由外部注入以走撤销/GL 线程。 */
    public java.util.function.Consumer<String> fontChange = path -> { };
    /** 从资源库拖入 .fnt 到字体行的回调，参数为被拖资源；由外部注入以走撤销/GL 线程。 */
    public java.util.function.Consumer<AssetIndex.Art> fontDrop = art -> { };
    /** 项目内可替换纹理列表；由外部注入（AssetIndex），避免面板依赖资源扫描。 */
    public java.util.function.Supplier<List<AssetIndex.Art>> textureSources = java.util.Collections::emptyList;
    /** 纹理下拉选择后的回调，参数为被选资源；由外部注入以走撤销/GL 线程。 */
    public java.util.function.Consumer<AssetIndex.Art> textureChange = art -> { };
    /** 从资源库拖入纹理到纹理行的回调。 */
    public java.util.function.Consumer<AssetIndex.Art> textureDrop = art -> { };
    /** 「定位」按钮：把当前图片节点的纹理定位到资源面板。由外部注入（需要 AssetIndex）。 */
    public java.util.function.Consumer<Node> textureLocate = node -> { };
    /** 代码生成标记切换回调，参数为当前节点与标记类型（CodeGenMarks.ANIMATION / LISTENER）。 */
    public java.util.function.BiConsumer<Node, String> codeGenToggle = (n, kind) -> { };
    private BigDecimal step;
    private JTextField wheelTarget;
    private double remainder;
    private Node node;
    private boolean updating, pending;
    private boolean driveY;
    private boolean dropActive;
    private boolean textureDropActive;
    private String fontSignature;
    /** 当前项目里可正常加载的字体路径（相对 base），用于在字体下拉中标出缺失项。 */
    private java.util.Set<String> fontValid = java.util.Collections.emptySet();
    private String fontPlaceholder = "默认字体";

    public PropertiesPanel(Board board, Consumer<String> warn) {
        super(new BorderLayout(0, 7));
        this.board = board;
        this.warn = warn;
        setBackground(PANEL);
        JPanel heading = panel(PANEL, 6);
        heading.add(kind, BorderLayout.WEST);
        heading.add(source);
        restore.setBorder(new EmptyBorder(3, 7, 3, 7));
        restore.setToolTipText("恢复图片原始宽高及 1 倍缩放，保持锚点位置");
        heading.add(restore, BorderLayout.EAST);
        JPanel top = panel(PANEL, 7);
        top.add(heading, BorderLayout.NORTH);
        String[] choices = {"0.1", "0.5", "1.0"};
        for (int i = 0; i < choices.length; i++) {
            int index = i;
            steps[i] = button(choices[i], () -> chooseStep(index));
            steps[i].setToolTipText("悬停数值框滚动调整，按住 Alt 临时使用十分之一步长");
        }
        chooseStep(2);
        top.add(line("步长", steps));
        add(top, BorderLayout.NORTH);
        for (JTextField input : numeric) input.addMouseWheelListener(this::adjust);
        lines.setOpaque(false);
        lines.add(line("名称", name));
        JPanel position = numericLine("位置", x, y);
        position.setToolTipText("锚点位置（与布局 JSON 的 Position 一致），不是节点左下角；改锚点时该位置保持不变");
        lines.add(position);
        lines.add(numericLine("大小", w, h));
        JPanel scale = numericLine("缩放", sx, sy);
        JCheckBox link = check("联动");
        link.setSelected(board.linkedScale);
        link.setToolTipText("按当前 X/Y 比例同步缩放，取消后分开调整。Shift 拖动手柄也使用此设置");
        link.addActionListener(e -> board.linkedScale = link.isSelected());
        scale.add(link, BorderLayout.EAST);
        lines.add(scale);
        lines.add(numericLine("锚点", ax, ay));
        JPanel presets = new JPanel(new GridLayout(3, 3, 2, 2));
        presets.setOpaque(false);
        for (int i = 0; i < 9; i++) {
            float u = i % 3 * .5f, v = 1 - i / 3 * .5f;
            JButton b = pivots[i] = new JButton();
            b.setBorder(null);
            b.setFocusPainted(false);
            b.setUI(new javax.swing.plaf.basic.BasicButtonUI());
            b.setToolTipText("锚点  " + u + " / " + v);
            b.addActionListener(e -> {
                ax.setText(number(u));
                ay.setText(number(v));
                apply();
            });
            presets.add(b);
        }
        angle.setToolTipText("逆时针角度");
        lines.add(numericLine("旋转 °", angle, presets));
        tint.setToolTipText("rgba(r,g,b,a)、#RRGGBB、#RRGGBBAA，或点击左侧色块选择颜色");
        JPanel colorRow = panel(PANEL, 7);
        JLabel colorName = label("颜色", SMALL, DIM);
        colorName.setPreferredSize(new Dimension(46, 22));
        colorRow.add(colorName, BorderLayout.WEST);
        JPanel colorFields = new JPanel(new BorderLayout(6, 0));
        colorFields.setOpaque(false);
        colorFields.add(swatch, BorderLayout.WEST);
        colorFields.add(tint);
        colorRow.add(colorFields);
        lines.add(colorRow);
        JPanel actions = panel(PANEL, 2);
        actions.add(row(visible, touch));
        actions.add(commit, BorderLayout.EAST);
        lines.add(actions);
        // 代码生成标记：只影响「生成代码」输出，不改动节点外观 / 运行时。
        JPanel codeGen = panel(PANEL, 2);
        genAnim.setToolTipText("标记当前节点：生成代码时输出该节点动画的 addAction 调用（需在动画面板配置动画）");
        genListen.setToolTipText("标记当前节点：生成代码时输出空的点击事件回调，业务在 TODO 处补充");
        genAnim.addActionListener(e -> codeGenToggle.accept(node, CodeGenMarks.ANIMATION));
        genListen.addActionListener(e -> codeGenToggle.accept(node, CodeGenMarks.LISTENER));
        codeGen.add(row(label("生成代码", SMALL, DIM), genAnim, genListen));
        lines.add(codeGen);
        add(lines);
        for (JTextField field : inputs) {
            field.addActionListener(e -> apply());
            field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) {
                    change();
                }

                public void removeUpdate(javax.swing.event.DocumentEvent e) {
                    change();
                }

                public void changedUpdate(javax.swing.event.DocumentEvent e) {
                    change();
                }

                // 文本字段变化后延迟应用，避免每敲一个字符都重写 JSON 与刷新画布。
                private void change() {
                    if (updating) return;
                    if (field == sx || field == sy) driveY = field == sy;
                    pending = true;
                    commit.setForeground(MINT);
                }
            });
            field.registerKeyboardAction(e -> refresh(), KeyStroke.getKeyStroke("ESCAPE"), WHEN_FOCUSED);
        }
        visible.addActionListener(e -> {
            pending = true;
            apply();
        });
        touch.addActionListener(e -> {
            pending = true;
            apply();
        });
        // 仅显示字体文件名，完整相对路径仍作为选项值传给回调；缺失/无法加载的字体用金色「缺失」标出
        sizeResourceList(font);
        font.setRenderer((JList<? extends String> list, String value, int index, boolean selected, boolean focus) -> {
            String raw = value == null ? "" : value;
            String name = raw;
            boolean missing = false;
            if (raw.isEmpty()) {
                name = fontPlaceholder;
            } else {
                int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
                if (slash >= 0) name = name.substring(slash + 1);
                missing = !fontValid.contains(raw);
                if (missing) name = name + "（缺失）";
            }
            JLabel cell = Style.comboCell(name, SMALL, selected, font.isEnabled());
            if (missing) cell.setForeground(GOLD);
            cell.setToolTipText(raw.isEmpty() ? fontPlaceholder
                    : raw + (missing ? "    ·    字体文件不存在或无法加载，请重新选择其他 .fnt" : ""));
            return cell;
        });
        font.addActionListener(e -> {
            if (updating || node == null || board.blocked) return;
            String selected = (String) font.getSelectedItem();
            if (selected != null && !selected.isEmpty()) fontChange.accept(selected);
        });
        installFontDrop();
        // 纹理选择器：只显示简短名称，完整路径放在悬停提示；选中项通过并行列表映射回资源对象
        textureLine.add(locate, BorderLayout.EAST);
        locate.setBorder(new EmptyBorder(2, 7, 2, 7));
        sizeResourceList(texture);
        texture.setRenderer((JList<? extends String> list, String value, int index, boolean selected, boolean focus) -> {
            JLabel cell = Style.comboCell(value == null ? "" : value, SMALL, selected, texture.isEnabled());
            if (index >= 0 && index < textureItems.size()) {
                AssetIndex.Art art = textureItems.get(index);
                if (art != null)
                    cell.setToolTipText(AssetIndex.textureTooltip(art, board.scene == null ? null : board.scene.base));
            }
            return cell;
        });
        texture.addActionListener(e -> {
            if (updating || node == null || board.blocked) return;
            int index = texture.getSelectedIndex();
            if (index < 0 || index >= textureItems.size()) return;
            AssetIndex.Art art = textureItems.get(index);
            if (art != null) textureChange.accept(art);
        });
        installTextureDrop();
        setVisible(false);
    }

    /** 字体行接受从资源库拖上来的 .fnt：悬停高亮，松手交给外部切换。 */
    private void installFontDrop() {
        // 固定占位边框，高亮时只换颜色，避免拖入瞬间行高跳动
        highlight(false, true);
        fontLine.setTransferHandler(fontDropHandler());
        font.setTransferHandler(fontDropHandler());
        attachExit(fontLine, () -> highlight(false, false));
        attachExit(font, () -> highlight(false, false));
    }

    /** 纹理行的「定位」按钮：把当前节点的纹理在资源面板里展开并选中。 */
    // BasicListUI 在选中项改变时会重新测量整个下拉列表。固定行高和首选宽度，
    // 让 Swing 只为实际可见的资源创建渲染单元，避免几千张贴图拖慢画布选中。
    private static void sizeResourceList(JComboBox<String> combo) {
        combo.setPrototypeDisplayValue("resource_name.png");
        Object child = combo.getUI().getAccessibleChild(combo, 0);
        if (child instanceof javax.swing.plaf.basic.ComboPopup) {
            JList<?> list = ((javax.swing.plaf.basic.ComboPopup) child).getList();
            list.setFixedCellHeight(combo.getFontMetrics(combo.getFont()).getHeight() + 8);
            list.setFixedCellWidth(100);
        }
    }

    private void locateTexture() {
        if (node == null || board.blocked) return;
        textureLocate.accept(node);
    }

    /** 纹理行接受从资源库拖上来的图片 / 合图子图：悬停高亮，松手交给外部切换。 */
    private void installTextureDrop() {
        highlightTexture(false, true);
        textureLine.setTransferHandler(textureDropHandler());
        texture.setTransferHandler(textureDropHandler());
        attachExit(textureLine, () -> highlightTexture(false, false));
        attachExit(texture, () -> highlightTexture(false, false));
    }

    // 接受从资源面板拖来的图片或合图子图，作为图片节点的纹理。
    private TransferHandler textureDropHandler() {
        return new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                boolean ok = support.isDrop() && textureLine.getParent() != null
                        && texture.isEnabled() && textureAsset(support) != null;
                highlightTexture(ok, false);
                return ok;
            }

            @Override
            public boolean importData(TransferSupport support) {
                highlightTexture(false, false);
                AssetIndex.Art art = textureAsset(support);
                if (art == null || textureLine.getParent() == null || !texture.isEnabled()) return false;
                textureDrop.accept(art);
                return true;
            }
        };
    }

    /** 只接受资源库内部传递的纹理对象（单图或合图子图）。 */
    public static AssetIndex.Art textureFrom(java.awt.datatransfer.Transferable transferable) {
        if (transferable == null || !transferable.isDataFlavorSupported(Library.ART_FLAVOR)) return null;
        try {
            Object value = transferable.getTransferData(Library.ART_FLAVOR);
            return value instanceof AssetIndex.Art && ((AssetIndex.Art) value).texture()
                    ? (AssetIndex.Art) value : null;
        } catch (RuntimeException | java.awt.datatransfer.UnsupportedFlavorException
                | java.io.IOException e) {
            return null;
        }
    }

    // 从拖放数据里解析出对应的纹理资源。
    private AssetIndex.Art textureAsset(TransferHandler.TransferSupport support) {
        return support == null ? null : textureFrom(support.getTransferable());
    }

    private void highlightTexture(boolean on, boolean force) {
        if (!force && textureDropActive == on) return;
        textureDropActive = on;
        textureLine.setBackground(on ? Style.ACTIVE : PANEL);
        textureLine.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(on ? MINT : PANEL, 1, true),
                new EmptyBorder(1, 1, 1, 1)));
        textureLine.repaint();
    }

    // 接受从资源面板拖来的字体贴图 / 字体文件，作为文本节点的字体。
    private TransferHandler fontDropHandler() {
        return new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                boolean ok = support.isDrop() && fontLine.getParent() != null
                        && font.isEnabled() && fontAsset(support) != null;
                highlight(ok, false);
                return ok;
            }

            @Override
            public boolean importData(TransferSupport support) {
                highlight(false, false);
                AssetIndex.Art art = fontAsset(support);
                if (art == null || fontLine.getParent() == null || !font.isEnabled()) return false;
                fontDrop.accept(art);
                return true;
            }
        };
    }

    /** 只接受资源库内部传递的字体对象，忽略外部文本/文件拖放。 */
    public static AssetIndex.Art fontFrom(java.awt.datatransfer.Transferable transferable) {
        if (transferable == null || !transferable.isDataFlavorSupported(Library.ART_FLAVOR)) return null;
        try {
            Object value = transferable.getTransferData(Library.ART_FLAVOR);
            return value instanceof AssetIndex.Art && ((AssetIndex.Art) value).font()
                    ? (AssetIndex.Art) value : null;
        } catch (RuntimeException | java.awt.datatransfer.UnsupportedFlavorException
                | java.io.IOException e) {
            return null;
        }
    }

    // 从拖放数据里解析出对应的字体资源。
    private AssetIndex.Art fontAsset(TransferHandler.TransferSupport support) {
        return support == null ? null : fontFrom(support.getTransferable());
    }

    private void highlight(boolean on, boolean force) {
        if (!force && dropActive == on) return;
        dropActive = on;
        fontLine.setBackground(on ? Style.ACTIVE : PANEL);
        fontLine.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(on ? MINT : PANEL, 1, true),
                new EmptyBorder(1, 1, 1, 1)));
        fontLine.repaint();
    }

    /** Swing 的 TransferHandler 没有 dragExit 钩子，补一个监听器清除高亮。 */
    private void attachExit(JComponent target, Runnable clear) {
        java.awt.dnd.DropTarget drop = target.getDropTarget();
        if (drop == null) return;
        try {
            drop.addDropTargetListener(new java.awt.dnd.DropTargetAdapter() {
                @Override
                public void dragExit(java.awt.dnd.DropTargetEvent e) {
                    clear.run();
                }

                // DropTargetAdapter 故意不实现 drop，交由 TransferHandler 处理
                @Override
                public void drop(java.awt.dnd.DropTargetDropEvent e) {
                    clear.run();
                }
            });
        } catch (java.util.TooManyListenersException ignored) { /* 已有监听器，无需重复清理 */ }
    }

    private static JCheckBox check(String text) {
        JCheckBox b = com.kw.gdx.layout.ui.Style.check(text, false);
        b.setFont(SMALL);
        return b;
    }

    private static JPanel line(String title, JComponent... items) {
        JPanel line = panel(PANEL, 7);
        JLabel label = label(title, SMALL, DIM);
        label.setPreferredSize(new Dimension(46, 22));
        line.add(label, BorderLayout.WEST);
        JPanel fields = new JPanel(new GridLayout(1, items.length, 6, 0));
        fields.setOpaque(false);
        for (JComponent item : items) fields.add(item);
        line.add(fields);
        return line;
    }

    private JPanel numericLine(String title, JTextField first, JComponent second) {
        JPanel row = line(title, first, second);
        JLabel label = (JLabel) row.getComponent(0);
        label.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.E_RESIZE_CURSOR));
        label.setToolTipText("左右拖动调整数值，Alt 微调" + (second instanceof JTextField ? "，按住 Shift 拖动调整第二列" : ""));
        java.awt.event.MouseAdapter scrub = new java.awt.event.MouseAdapter() {
            private Node owner;
            private JTextField field;
            private int last;
            private Object token;

            @Override public void mousePressed(java.awt.event.MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e) || board.blocked || node == null || !apply()) return;
                field = e.isShiftDown() && second instanceof JTextField ? (JTextField)second : first;
                if (!field.isEditable()) return;
                last = e.getXOnScreen();
                owner = node;
                token = new Object();
                label.setForeground(MINT);
            }

            @Override public void mouseDragged(java.awt.event.MouseEvent e) {
                if (owner == null || owner != node || board.selected != owner || board.blocked) return;
                int ticks = (e.getXOnScreen() - last) / 4;
                if (ticks == 0) return;
                last += ticks * 4;
                adjustBy(field, ticks, e.isAltDown(), token);
            }

            @Override public void mouseReleased(java.awt.event.MouseEvent e) {
                owner = null;
                label.setForeground(DIM);
            }
        };
        label.addMouseListener(scrub);
        label.addMouseMotionListener(scrub);
        return row;
    }

    private static String number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Pose.hundredths(value).stripTrailingZeros().toPlainString();
    }

    private static float edited(JTextField field, float original) {
        // A rounded display must not rewrite untouched fields when another property changes.
        return field.getText().trim().equals(number(original)) ? original : value(field);
    }

    private static float value(JTextField field) {
        return NumberExpression.evaluate(field.getText());
    }

    // 切换数值滚轮的步长档位。
    private void chooseStep(int index) {
        step = new BigDecimal(steps[index].getText());
        wheelGesture = null;
        remainder = 0;
        for (int i = 0; i < steps.length; i++) {
            steps[i].setForeground(i == index ? MINT : DIM);
            steps[i].setBorder(i == index ? BorderFactory.createMatteBorder(0, 0, 2, 0, MINT) : new EmptyBorder(0, 0, 2, 0));
        }
    }

    // 鼠标滚轮微调数值；按住 Alt 时用更小步长。
    private void adjust(MouseWheelEvent event) {
        JTextField input = (JTextField) event.getSource();
        if (!input.isEditable() || board.blocked || node == null || board.selected != node || node.parent == null)
            return;
        event.consume();
        if (wheelTarget != input) {
            wheelGesture = null;
            wheelTarget = input;
            remainder = 0;
        }
        // High-resolution wheels can send several partial turns per notch.
        remainder -= event.getPreciseWheelRotation();
        int ticks = (int) Math.copySign(Math.floor(Math.abs(remainder) + 1e-7), remainder);
        if (ticks == 0) return;
        remainder -= ticks;
        long now = System.nanoTime();
        if (wheelGesture == null || now - wheelTime > 400_000_000L || pending) wheelGesture = new Object();
        wheelTime = now;
        adjustBy(input, ticks, event.isAltDown(), wheelGesture);
    }

    private void adjustBy(JTextField input, int ticks, boolean fine, Object token) {
        String previous = input.getText();
        boolean wasPending = pending;
        try {
            BigDecimal current = new BigDecimal(Float.toString(value(input)));
            BigDecimal unit = fine ? step.movePointLeft(1) : step;
            float next = current.add(unit.multiply(BigDecimal.valueOf(ticks))).floatValue();
            if (input == w || input == h) next = Math.max(node.parent == null ? 1 : 0, next);
            if (next == current.floatValue()) return;
            if ((input == sx || input == sy) && next == 0) {
                warn.accept("缩放不能为零，请切换步长或直接输入数值");
                return;
            }
            editGesture = token;
            input.setText(number(next));
            if (!apply() && pending) {
                input.setText(previous);
                pending = wasPending;
                commit.setForeground(pending ? MINT : DIM);
            }
        } catch (NumberFormatException ex) {
            invalid("请先填写有效的数字");
        } finally {
            editGesture = null;
        }
    }

    /**
     * 同步 Label 的字体下拉框：当前字体始终可见，并列出项目内全部可用 .fnt。
     * 全程屏蔽事件，避免程序化设置触发切换回调。
     */
    private void refreshFonts(Node labelNode) {
        boolean wasUpdating = updating;
        updating = true;
        try {
            com.badlogic.gdx.utils.JsonValue ref = labelNode.data.get("LabelBMFontFile_CNB");
            String current = ref == null ? "" : ref.getString("Path", "");
            if (current == null) current = "";
            current = current.trim();
            java.util.List<String> sources = fontSources.get();
            java.util.LinkedHashSet<String> valid = new java.util.LinkedHashSet<>();
            if (sources != null) for (String s : sources) if (s != null && !s.isEmpty()) valid.add(s.replace('\\', '/'));
            fontValid = valid;
            java.util.LinkedHashSet<String> items = new java.util.LinkedHashSet<>();
            if (ref == null) {
                // TTF 文本（FontResource）：编辑器预览统一用默认字体，不支持在这里换成位图字体
                fontPlaceholder = "默认字体（TTF 文本）";
                items.add("");
            } else if (current.isEmpty()) {
                fontPlaceholder = "（未设置字体）";
                items.add("");
            } else {
                items.add(current);
            }
            items.addAll(valid);
            // 检测列表或当前字体变化才重建，避免拖动时刷新打断下拉框
            String signature = (ref == null ? "ttf" : "bmp") + "\u0000" + current + "\u0000" + String.join("\u0000", items);
            if (!signature.equals(fontSignature)) {
                fontSignature = signature;
                font.removeAllItems();
                for (String item : items) font.addItem(item);
            }
            String select = items.contains(current) ? current : null;
            if (select != null && !select.equals(font.getSelectedItem())) font.setSelectedItem(select);
            boolean bitmap = ref != null;
            font.setEnabled(bitmap && editableFont(labelNode));
            boolean missing = bitmap && !current.isEmpty() && !valid.contains(current);
            font.setToolTipText(bitmap
                    ? " " + (current.isEmpty() ? "位图字体 .fnt" : current) + (missing
                    ? "    ·    字体文件不存在或无法加载，请下拉选择其他字体，或把资源库的 .fnt 拖到这里"
                    : "    ·    下拉选择，或把资源库的 .fnt 拖到这里即时切换")
                    : " 该文本使用 TTF 字体（FontResource），编辑器预览为默认字体，不支持更换位图字体");
        } finally {
            updating = wasUpdating;
        }
    }

    // 当前节点是否为允许替换字体的文本节点。
    private boolean editableFont(Node labelNode) {
        return labelNode.parent != null && !board.blocked;
    }

    /** 同步图片节点的纹理下拉框：列出项目纹理，当前纹理始终可见并选中。全程屏蔽事件避免误触发切换。 */
    private void refreshTextures(Node imageNode) {
        boolean wasUpdating = updating;
        updating = true;
        try {
            JsonValue f = imageNode.data.get("FileData");
            String currentPath = f == null ? "" : f.getString("Path", "");
            String currentPlist = f == null ? "" : f.getString("Plist", "");
            if (currentPath == null) currentPath = "";
            if (currentPlist == null) currentPlist = "";
            Path base = board.scene == null ? null : board.scene.base;
            List<AssetIndex.Art> sources = textureSources.get();
            if (sources == null) sources = java.util.Collections.emptyList();
            prepareTextureCache(sources, base);
            String pack = AssetIndex.normalizePath(currentPlist);
            String path = AssetIndex.normalizePath(currentPath);
            String region = pack.isEmpty() ? "" : path.replaceFirst("(?i)\\.png$", "");
            int match = textureIndex.getOrDefault(textureKey(pack.isEmpty() ? path : pack, region), -1);
            String placeholder = match >= 0 ? null : path.isEmpty() ? "未设置"
                    : pack.isEmpty() ? path.substring(path.lastIndexOf('/') + 1)
                    : region + "  ·  " + pack.substring(pack.lastIndexOf('/') + 1);
            if (placeholder != null && textureCacheLabels.contains(placeholder)) placeholder = "缺失 · " + path;
            // 已收录的图片之间切换只更改选中项，不再逐个删除并插入上千条纹理。
            if (!textureModelReady || !java.util.Objects.equals(placeholder, texturePlaceholder)) {
                texturePlaceholder = placeholder;
                textureItems.clear();
                List<String> labels = new ArrayList<>(sources.size() + 1);
                if (placeholder != null) {
                    textureItems.add(null);
                    labels.add(placeholder);
                }
                textureItems.addAll(sources);
                labels.addAll(textureCacheLabels);
                texture.setModel(new javax.swing.DefaultComboBoxModel<>(labels.toArray(new String[0])));
                textureModelReady = true;
            }
            int selected = match < 0 ? 0 : match;
            if (texture.getItemCount() > selected && texture.getSelectedIndex() != selected)
                texture.setSelectedIndex(selected);
            texture.setEnabled(editableTexture(imageNode));
            String current = currentPath.isEmpty() ? "图片纹理"
                    : AssetIndex.normalizePath(currentPlist).isEmpty() ? currentPath
                    : AssetIndex.normalizePath(currentPlist) + "  /  " + currentPath;
            texture.setToolTipText(" " + current + "    ·    下拉选择，或把资源库的图片 / 合图子图拖到这里即时切换");
        } finally {
            updating = wasUpdating;
        }
    }

    /** 按资源列表与 base 缓存显示名；列表实例或 base 变化时才重新计算。 */
    private void prepareTextureCache(List<AssetIndex.Art> sources, Path base) {
        if (textureCacheLabels != null && sources == textureCacheSource
                && java.util.Objects.equals(base, textureCacheBase)) return;
        textureCacheSource = sources;
        textureCacheBase = base;
        textureModelReady = false;
        textureIndex.clear();
        List<String> labels = new ArrayList<>(sources.size());
        java.util.Set<String> seen = new java.util.HashSet<>(), duplicates = new java.util.HashSet<>();
        for (AssetIndex.Art art : sources) {
            String filename = AssetIndex.relative(base, art.file);
            textureIndex.putIfAbsent(textureKey(filename, art.region == null ? "" : art.region), labels.size());
            String label = AssetIndex.textureName(art, base);
            if (!seen.add(label)) duplicates.add(label);
            labels.add(label);
        }
        // JComboBox 按值查找选中项。同名资源补齐目录，防止点到另一个文件。
        for (int i = 0; i < sources.size(); i++) {
            if (!duplicates.contains(labels.get(i))) continue;
            AssetIndex.Art art = sources.get(i);
            String filename = AssetIndex.relative(base, art.file);
            labels.set(i, art.region == null ? filename : art.region + "  ·  " + filename);
        }
        textureCacheLabels = labels;
    }

    private static String textureKey(String file, String region) {
        return file + '\0' + region;
    }


    // 当前节点是否为允许替换纹理的图片节点。
    private boolean editableTexture(Node imageNode) {
        return imageNode.parent != null && !board.blocked;
    }

    /** 打开/收起非模态调色器；颜色确定后写入 tint 并走 apply() 的 History 撤销链路。 */
    private void openColorPicker() {
        if (node == null || board.blocked || !tint.isEditable()) return;
        Window owner = SwingUtilities.getWindowAncestor(this);
        if (owner == null) return;
        if (colorDialog != null && colorDialog.isVisible()) {
            hideColorPicker();
            return;
        }
        String current = ColorPicker.parseRgba(tint.getText());
        if (current == null) current = node == null || board.scene == null
                ? "FFFFFFFF" : new Pose(node, board.scene.actors.get(node)).rgba;
        if (colorDialog == null) {
            colorDialog = new JDialog(owner, "颜色", Dialog.ModalityType.MODELESS);
            colorDialog.setUndecorated(true);
            colorDialog.setDefaultCloseOperation(JDialog.HIDE_ON_CLOSE);
            colorPicker = new ColorPicker(current, this::applyPickedColor);
            colorPicker.setClose(this::hideColorPicker);
            colorDialog.setContentPane(colorPicker);
            colorDialog.pack();
            colorDialog.getRootPane().registerKeyboardAction(e -> hideColorPicker(),
                    KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        }
        colorPicker.setColor(current);
        positionColorDialog();
        colorNode = node;
        ImeGuard.disable(colorDialog);
        colorDialog.setVisible(true);
        swatch.setActive(true);
    }

    private void hideColorPicker() {
        if (colorDialog != null && colorDialog.isVisible()) colorDialog.setVisible(false);
        colorNode = null;
        swatch.setActive(false);
    }

    private void positionColorDialog() {
        Dimension size = colorDialog.getSize();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        try {
            Point at = swatch.getLocationOnScreen();
            int x = Math.max(screen.x, Math.min(at.x, screen.x + screen.width - size.width));
            int y = at.y + swatch.getHeight() + 4;
            if (y + size.height > screen.y + screen.height) y = Math.max(screen.y, at.y - size.height - 4);
            colorDialog.setLocation(x, y);
        } catch (java.awt.IllegalComponentStateException ex) {
            colorDialog.setLocationRelativeTo(swatch);
        }
    }

    /** 调色器确定颜色 → 写入 tint 输入框 → apply()（History 撤销 + GL 预览刷新）。 */
    private void applyPickedColor(String rgba) {
        if (node == null || board.blocked || !tint.isEditable() || rgba == null) return;
        tint.setText("#" + rgba);
        pending = true;
        apply();
    }

    /** 拖动只刷新几何值，不重排整块面板，不触发纹理和字体查询。 */
    public void refreshGeometry() {
        if (node == null || board.selected != node || board.scene == null || pending) return;
        Actor actor = board.scene.actors.get(node);
        if (actor == null) return;
        Pose p = new Pose(node, actor);
        boolean prev = updating;
        updating = true;
        try {
            float[] values = {p.x + p.ax * p.w, p.y + p.ay * p.h, p.w, p.h, p.sx, p.sy, p.rotation, p.ax, p.ay};
            for (int i = 0; i < numeric.length; i++) {
                String displayed = number(values[i]);
                if (!displayed.equals(numeric[i].getText())) numeric[i].setText(displayed);
            }
            refreshPivots(p, !board.blocked && node.parent != null);
        } finally {
            updating = prev;
        }
    }

    private void refreshPivots(Pose p, boolean editable) {
        for (int i = 0; i < 9; i++) {
            boolean active = Math.abs(p.ax - i % 3 * .5f) < .0001 && Math.abs(p.ay - (1 - i / 3 * .5f)) < .0001;
            pivots[i].setBackground(active ? GOLD : LINE.brighter());
            pivots[i].setEnabled(editable);
        }
    }

    // 用当前节点 JSON 重新填充所有属性控件，并同步代码生成标记按钮的高亮。
    public void refresh() {
        if (node != board.selected) {
            remainder = 0;
            wheelGesture = null;
        }
        node = board.selected;
        if (node == null || board.scene == null) return;
        Pose p = new Pose(node, board.scene.actors.get(node));
        if (p.font != (words.getParent() != null)) {
            if (p.font) lines.add(words, 1);
            else lines.remove(words);
            lines.revalidate();
        }
        // 仅 Label 显示字体选择行，并同步当前字体与项目内可用字体列表
        if (p.font != (fontLine.getParent() != null)) {
            if (p.font) lines.add(fontLine, 2);
            else lines.remove(fontLine);
            lines.revalidate();
        }
        if (p.font) refreshFonts(node);
        // 仅图片节点显示纹理选择行，并同步当前纹理与项目内可用纹理列表
        boolean textureNode = Artwork.replaceable(board.scene, node);
        if (textureNode != (textureLine.getParent() != null)) {
            if (textureNode) lines.add(textureLine, 1);
            else lines.remove(textureLine);
            lines.revalidate();
        }
        if (textureNode) refreshTextures(node);
        locate.setEnabled(textureNode && !board.blocked && node.parent != null);
        locate.setToolTipText("在资源面板展开并选中这张纹理所在的图片 / 合图子图");
        boolean root = node.parent == null;
        boolean editable = !root && !board.blocked;
        // 根节点只开放画布宽高：每个布局 JSON 单独保存自己的根节点 Size，其余几何属性仍锁定
        boolean rootEditable = root && !board.blocked;
        updating = true;
        setVisible(true);
        kind.setText(root ? "画布" : node.kind());
        restore.setVisible(editable && ("Image".equals(node.kind()) || "NinePatch".equals(node.kind())));
        source.setText(root ? "布局画布尺寸（保存到当前 JSON 根节点 Size）"
                : node.resource().isEmpty() ? node.type : node.resource());
        source.setToolTipText(" " + source.getText());
        // 位置栏显示锚点位置（x + ax*w, y + ay*h），与布局 JSON 的 Position 一致，
        // 而不是 scene2d 内部左下角坐标。锚点位置不受旋转影响，恒等于该值。
        String[] values = {p.name, number(p.x + p.ax * p.w), number(p.y + p.ay * p.h), number(p.w), number(p.h),
                number(p.sx), number(p.sy), number(p.rotation), number(p.ax), number(p.ay), "#" + p.rgba, p.text};
        for (int i = 0; i < inputs.length; i++) {
            boolean sizeField = inputs[i] == w || inputs[i] == h;
            boolean canEdit = editable || (rootEditable && sizeField);
            inputs[i].setEditable(canEdit);
            // setEditable(true) 会重新启用 IME。中文 Windows 上焦点在输入框与 LWJGL
            // 画布间切换时，WInputMethod.disableNativeIME 的 native 调用会挂起整个 EDT。
            // 程序入口已全局关闭 AWT 输入法；这里对所有字段统一禁用，避免漏网。
            inputs[i].enableInputMethods(false);
            if (!inputs[i].getText().equals(values[i])) inputs[i].setText(values[i]);
            inputs[i].setToolTipText(values[i]);
        }
        for (JTextField input : numeric) {
            boolean sizeField = input == w || input == h;
            String tip = input.getText();
            if (input == x || input == y) tip = "锚点位置（与布局 JSON 的 Position 一致），不是左下角坐标";
            if (rootEditable && sizeField) tip += "    ·    当前布局 JSON 的画布尺寸，滚轮 ↑ 增加 / ↓ 减少";
            else if (editable) tip += "    ·    滚轮 ↑ 增加 / ↓ 减少，Alt 微调";
            input.setToolTipText(tip);
        }
        refreshPivots(p, editable);
        visible.setSelected(p.visible);
        touch.setSelected(p.touch);
        visible.setEnabled(editable);
        touch.setEnabled(editable);
        // 代码生成标记：选中态高亮，仅对非根节点可切换；跟随节点 data 持久化
        boolean markedAnim = CodeGenMarks.animation(node), markedListen = CodeGenMarks.listener(node);
        genAnim.setEnabled(editable);
        genListen.setEnabled(editable);
        genAnim.setForeground(markedAnim ? GOLD : DIM);
        genListen.setForeground(markedListen ? GOLD : DIM);
        genAnim.setToolTipText((markedAnim ? "已标记 · " : "") + "生成代码时输出该节点动画的 addAction 调用（需在动画面板配置动画）");
        genListen.setToolTipText((markedListen ? "已标记 · " : "") + "生成代码时输出空的点击事件回调，业务在 TODO 处补充");
        String packed = ColorPicker.parseRgba("#" + p.rgba);
        swatch.setArgb(packed == null ? 0xFFFFFFFF : ColorPicker.argb(packed));
        swatch.setEnabled(editable);
        tint.setToolTipText("#" + p.rgba + (editable ? "    ·    可直接输入 rgba(r,g,b,a) / hex，或点击左侧色块选择" : ""));
        if ((!editable && !rootEditable) || node != colorNode) hideColorPicker();
        commit.setEnabled(editable || rootEditable);
        commit.setForeground(DIM);
        if ("PanelObjectData".equals(node.type) && node.children.isEmpty() && !node.data.getBoolean("ClipAble", false)
                && (p.rotation % 360 != 0 || p.sx != 1 || p.sy != 1)) {
            warn.accept("空 Panel 的旋转和缩放已在编辑器预览，游戏加载器可能忽略。可用 Group 包裹图片。");
        }
        pending = false;
        if (p.font) {
            com.badlogic.gdx.scenes.scene2d.ui.Label label = (com.badlogic.gdx.scenes.scene2d.ui.Label) board.scene.actors.get(node);
            java.util.Set<Character> missing = new java.util.LinkedHashSet<>();
            for (char c : p.text.toCharArray())
                if (!Character.isWhitespace(c) && label.getStyle().font.getData().getGlyph(c) == null)
                    missing.add(c);
            if (!missing.isEmpty()) {
                source.setText("缺字 " + missing);
                source.setToolTipText("缺字 " + missing + "   " + node.resource());
            }
            text.setToolTipText("在「字体」中选择，或把资源库 .fnt 拖到「字体」/ 画布上的文字即时更换；拖到空白处新建文字");
        }
        updating = false;
    }

    /**
     * 从场景树的 F2 / 右键菜单重命名当前节点。复用 apply() 的重名校验、
     * confirmRename 引用检查与 History 撤销链路，避免两处逻辑分叉。
     */
    public boolean rename(String value) {
        if (node == null || node.parent == null || board.blocked || value == null) return false;
        if (board.selected != node) return false;
        updating = true;
        name.setText(value.trim());
        updating = false;
        pending = true;
        boolean ok = apply();
        if (!ok) refresh(); // 校验失败时把输入框还原为当前真实名称
        return ok;
    }

    public boolean hasPendingInput() {
        return pending;
    }

    public boolean apply() {
        if (!pending || node == null) return true;
        if (board.blocked || board.selected != node) return false;
        if (node.parent == null) return applyRootSize(node);
        Actor a = board.scene.actors.get(node);
        Pose old = new Pose(node, a), p = new Pose(old);
        try {
            if (p.font) p.text = text.getText();
            p.name = name.getText().trim();
            if (!p.name.equals(old.name) && (p.name.isEmpty() || board.scene.root.findActor(p.name) != null))
                return invalid("请输入未使用的节点名称");
            // 位置栏显示锚点位置（x + ax*w, y + ay*h），与布局 JSON 的 Position 一致。
            // 改尺寸 / 缩放 / 锚点时保持锚点位置不动，只有位置框被显式改动才按输入值重新定位。
            float oldAnchorX = old.x + old.ax * old.w, oldAnchorY = old.y + old.ay * old.h;
            boolean moveX = !x.getText().trim().equals(number(oldAnchorX));
            boolean moveY = !y.getText().trim().equals(number(oldAnchorY));
            p.w = edited(w, old.w);
            p.h = edited(h, old.h);
            p.sx = edited(sx, old.sx);
            p.sy = edited(sy, old.sy);
            p.rotation = edited(angle, old.rotation);
            p.scaleFrom(old, board.linkedScale, driveY);
            if (p.rotation != old.rotation) p.transform = true;
            p.ax = edited(ax, old.ax);
            p.ay = edited(ay, old.ay);
            // 没有任何几何变化时不重算，避免浮点往返产生虚假的 Position 差异。
            if (moveX || moveY || p.w != old.w || p.h != old.h || p.sx != old.sx || p.sy != old.sy
                    || p.ax != old.ax || p.ay != old.ay) {
                float anchorX = moveX ? value(x) : oldAnchorX;
                float anchorY = moveY ? value(y) : oldAnchorY;
                p.x = anchorX - p.ax * p.w;
                p.y = anchorY - p.ay * p.h;
            }
            String parsedColor = ColorPicker.parseRgba(tint.getText());
            if (parsedColor == null)
                return invalid("颜色格式无效：请输入 rgba(r,g,b,a)、#RRGGBB 或 #RRGGBBAA");
            p.rgba = parsedColor;
            if (!p.rgba.equals(old.rgba) && p.rgba.endsWith("00"))
                return invalid("当前加载器会忽略 Alpha 0，请取消「可见」或使用 01 至 FF");
            if (!p.valid() || (p.sx == 0 && old.sx != 0) || (p.sy == 0 && old.sy != 0))
                return invalid("尺寸不能为负，缩放不能为零，请检查数值范围");
            p.touch = touch.isSelected();
            p.visible = visible.isSelected();
        } catch (NumberFormatException e) {
            return invalid("请填写有效的数字");
        }
        if (!old.name.equals(p.name) && !confirmRename.test(old.name)) {
            refresh();
            return false;
        }
        board.history.edit(node, a, old, p, editGesture);
        pending = false;
        board.committed.run();
        return true;
    }

    /** 根节点只改 Size X / Y：写入当前布局 JSON，撤销 / 重做同样通过 History 恢复。 */
    private boolean applyRootSize(Node root) {
        Actor a = board.scene.actors.get(root);
        Pose old = new Pose(root, a), p = new Pose(old);
        try {
            p.w = edited(w, old.w);
            p.h = edited(h, old.h);
        } catch (NumberFormatException e) {
            return invalid("请填写有效的数字");
        }
        if (p.w == old.w && p.h == old.h) {
            pending = false;
            commit.setForeground(DIM);
            return true;
        }
        if (!p.valid() || p.w < 1 || p.h < 1)
            return invalid("画布尺寸必须大于零，请输入 1 至 10000000 之间的宽高");
        board.history.edit(root, a, old, p, editGesture);
        pending = false;
        board.committed.run();
        return true;
    }

    private boolean invalid(String text) {
        warn.accept(text + "    ·    Esc 重置输入");
        return false;
    }




}

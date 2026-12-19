package com.kw.gdx.layout;

import static com.kw.gdx.layout.Style.BOLD;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.GOLD;
import static com.kw.gdx.layout.Style.LINE;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.combo;
import static com.kw.gdx.layout.Style.PANEL;
import static com.kw.gdx.layout.Style.SMALL;
import static com.kw.gdx.layout.Style.TEXT;
import static com.kw.gdx.layout.Style.button;
import static com.kw.gdx.layout.Style.compactField;
import static com.kw.gdx.layout.Style.label;
import static com.kw.gdx.layout.Style.panel;
import static com.kw.gdx.layout.Style.row;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseWheelEvent;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.border.EmptyBorder;

final class PropertiesPanel extends JPanel {
    private final Board board;
    private final Consumer<String> warn;

    final JButton restore = button("原始尺寸");
    final JButton commit = button("应用", this::apply);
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
    private final JButton[] pivots = new JButton[9];
    private final JTextField[] inputs = {name, x, y, w, h, sx, sy, angle, ax, ay, tint, text};
    private final JPanel words = line("文字", text);
    private final JComboBox<String> font = combo();
    private final JPanel fontLine = line("字体", font);
    private final JPanel lines = new JPanel(new GridLayout(0, 1, 0, 5));
    private final JTextField[] numeric = {x, y, w, h, sx, sy, angle, ax, ay};
    private final JButton[] steps = new JButton[3];
    java.util.function.Predicate<String> confirmRename = name -> true;
    /** 项目内可用字体的相对路径列表；由外部注入（AssetIndex），避免面板依赖资源扫描。 */
    java.util.function.Supplier<java.util.List<String>> fontSources = java.util.Collections::emptyList;
    /** 选中字体后的回调，参数为该字体相对 base 的路径；由外部注入以走撤销/GL 线程。 */
    java.util.function.Consumer<String> fontChange = path -> { };
    private BigDecimal step;
    private JTextField wheelTarget;
    private double remainder;
    private Node node;
    private boolean updating, pending;
    private boolean driveY;
    private String fontSignature;

    PropertiesPanel(Board board, Consumer<String> warn) {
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
            steps[i].setToolTipText("鼠标悬停在数值框上，向上滚动增加，向下滚动减少");
        }
        chooseStep(2);
        top.add(line("步长", steps));
        add(top, BorderLayout.NORTH);
        for (JTextField input : numeric) input.addMouseWheelListener(this::adjust);
        lines.setOpaque(false);
        lines.add(line("名称", name));
        lines.add(line("位置", x, y));
        lines.add(line("大小", w, h));
        JPanel scale = line("缩放", sx, sy);
        JCheckBox link = check("联动");
        link.setSelected(board.linkedScale);
        link.setToolTipText("按当前 X/Y 比例同步缩放，取消后分开调整。Shift 拖动手柄也使用此设置");
        link.addActionListener(e -> board.linkedScale = link.isSelected());
        scale.add(link, BorderLayout.EAST);
        lines.add(scale);
        lines.add(line("锚点", ax, ay));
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
        lines.add(line("旋转 °", angle, presets));
        tint.setToolTipText("RRGGBB 或 RRGGBBAA");
        lines.add(line("颜色", tint));
        JPanel actions = panel(PANEL, 2);
        actions.add(row(visible, touch));
        actions.add(commit, BorderLayout.EAST);
        lines.add(actions);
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
        // 仅显示字体文件名，完整相对路径仍作为选项值传给回调
        font.setRenderer((JList<? extends String> list, String value, int index, boolean selected, boolean focus) -> {
            String name = value == null ? "" : value;
            int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
            if (slash >= 0) name = name.substring(slash + 1);
            JLabel cell = Style.comboCell(name, SMALL, selected, font.isEnabled());
            cell.setToolTipText(value);
            return cell;
        });
        font.addActionListener(e -> {
            if (updating || node == null || board.blocked) return;
            String selected = (String) font.getSelectedItem();
            if (selected != null && !selected.isEmpty()) fontChange.accept(selected);
        });
        setVisible(false);
    }

    private static JCheckBox check(String text) {
        JCheckBox b = com.kw.gdx.layout.Style.check(text, false);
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

    private static String number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Pose.hundredths(value).stripTrailingZeros().toPlainString();
    }

    private static float edited(JTextField field, float original) {
        // A rounded display must not rewrite untouched fields when another property changes.
        return field.getText().trim().equals(number(original)) ? original : value(field);
    }

    private static float value(JTextField field) {
        float f = Float.parseFloat(field.getText().trim());
        if (!Float.isFinite(f)) throw new NumberFormatException();
        return f;
    }

    private void chooseStep(int index) {
        step = new BigDecimal(steps[index].getText());
        remainder = 0;
        for (int i = 0; i < steps.length; i++) {
            steps[i].setForeground(i == index ? MINT : DIM);
            steps[i].setBorder(i == index ? BorderFactory.createMatteBorder(0, 0, 2, 0, MINT) : new EmptyBorder(0, 0, 2, 0));
        }
    }

    private void adjust(MouseWheelEvent event) {
        JTextField input = (JTextField) event.getSource();
        if (!input.isEditable() || board.blocked || node == null || board.selected != node || node.parent == null)
            return;
        event.consume();
        if (wheelTarget != input) {
            wheelTarget = input;
            remainder = 0;
        }
        // High-resolution wheels can send several partial turns per notch.
        remainder -= event.getPreciseWheelRotation();
        int ticks = (int) Math.copySign(Math.floor(Math.abs(remainder) + 1e-7), remainder);
        if (ticks == 0) return;
        remainder -= ticks;
        String previous = input.getText();
        boolean wasPending = pending;
        try {
            BigDecimal current = new BigDecimal(Float.toString(value(input)));
            float next = current.add(step.multiply(BigDecimal.valueOf(ticks))).floatValue();
            if (input == w || input == h) next = Math.max(0, next);
            if (next == current.floatValue()) return;
            if ((input == sx || input == sy) && next == 0) {
                warn.accept("缩放不能为零，请切换步长或直接输入数值");
                return;
            }
            input.setText(number(next));
            if (!apply() && pending) {
                input.setText(previous);
                pending = wasPending;
                commit.setForeground(pending ? MINT : DIM);
            }
        } catch (NumberFormatException ex) {
            invalid("请先填写有效的数字");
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
            java.util.List<String> sources = fontSources.get();
            java.util.LinkedHashSet<String> items = new java.util.LinkedHashSet<>();
            if (current != null && !current.isEmpty()) items.add(current);
            if (sources != null) for (String s : sources) if (s != null && !s.isEmpty()) items.add(s.replace('\\', '/'));
            // 检测列表或当前字体变化才重建，避免拖动时刷新打断下拉框
            String signature = current + "\u0000" + String.join("\u0000", items);
            if (!signature.equals(fontSignature)) {
                fontSignature = signature;
                font.removeAllItems();
                for (String item : items) font.addItem(item);
            }
            String select = current != null && items.contains(current) ? current : null;
            if (select != null && !select.equals(font.getSelectedItem())) font.setSelectedItem(select);
            font.setEnabled(editableFont(labelNode));
            font.setToolTipText(" " + (current == null || current.isEmpty() ? "位图字体 .fnt" : current)
                    + "    ·    选择可即时切换");
        } finally {
            updating = wasUpdating;
        }
    }

    private boolean editableFont(Node labelNode) {
        return labelNode.parent != null && !board.blocked;
    }

    void refresh() {
        if (node != board.selected) remainder = 0;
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
        boolean editable = node.parent != null && !board.blocked;
        updating = true;
        setVisible(true);
        kind.setText(node.parent == null ? "画布" : node.kind());
        restore.setVisible(editable && ("Image".equals(node.kind()) || "NinePatch".equals(node.kind())));
        source.setText(node.resource().isEmpty() ? node.type : node.resource());
        source.setToolTipText(" " + source.getText());
        String[] values = {p.name, number(p.x), number(p.y), number(p.w), number(p.h), number(p.sx), number(p.sy),
                number(p.rotation), number(p.ax), number(p.ay), "#" + p.rgba, p.text};
        for (int i = 0; i < inputs.length; i++) {
            inputs[i].setEditable(editable);
            // setEditable(true) re-enables the IME. Windows candidate positioning can
            // block the EDT when focus moves from a numeric field to the LWJGL canvas.
            if (inputs[i] != name && inputs[i] != text) inputs[i].enableInputMethods(false);
            if (!inputs[i].getText().equals(values[i])) inputs[i].setText(values[i]);
            inputs[i].setToolTipText(values[i]);
        }
        for (JTextField input : numeric)
            input.setToolTipText(input.getText() + (editable ? "    ·    滚轮 ↑ 增加 / ↓ 减少" : ""));
        for (int i = 0; i < 9; i++) {
            pivots[i].setBackground(Math.abs(p.ax - i % 3 * .5f) < .0001 && Math.abs(p.ay - (1 - i / 3 * .5f)) < .0001 ? GOLD : LINE.brighter());
            pivots[i].setEnabled(editable);
        }
        visible.setSelected(p.visible);
        touch.setSelected(p.touch);
        visible.setEnabled(editable);
        touch.setEnabled(editable);
        commit.setEnabled(editable);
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
            text.setToolTipText("在「字体」中选择位图字体，或从资源库拖入 .fnt 新建文字");
        }
        updating = false;
    }

    /**
     * 从场景树的 F2 / 右键菜单重命名当前节点。复用 apply() 的重名校验、
     * confirmRename 引用检查与 History 撤销链路，避免两处逻辑分叉。
     */
    boolean rename(String value) {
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

    boolean apply() {
        if (!pending || node == null || node.parent == null) return true;
        if (board.blocked || board.selected != node) return false;
        Actor a = board.scene.actors.get(node);
        Pose old = new Pose(node, a), p = new Pose(old);
        try {
            if (p.font) p.text = text.getText();
            p.name = name.getText().trim();
            if (!p.name.equals(old.name) && (p.name.isEmpty() || board.scene.root.findActor(p.name) != null))
                return invalid("请输入未使用的节点名称");
            p.x = edited(x, old.x);
            p.y = edited(y, old.y);
            p.w = edited(w, old.w);
            p.h = edited(h, old.h);
            p.sx = edited(sx, old.sx);
            p.sy = edited(sy, old.sy);
            p.rotation = edited(angle, old.rotation);
            p.scaleFrom(old, board.linkedScale, driveY);
            if (p.rotation != old.rotation) p.transform = true;
            float u = edited(ax, old.ax), v = edited(ay, old.ay);
            if (u != p.ax || v != p.ay) p.pivot(u, v);
            p.rgba = tint.getText().trim().replaceFirst("^#", "").toUpperCase(Locale.ROOT);
            if (p.rgba.length() == 6) p.rgba += "FF";
            if (!p.rgba.matches("[0-9A-F]{8}"))
                return invalid("请输入 RRGGBB 或 RRGGBBAA 十六进制颜色");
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
        board.history.edit(node, a, old, p);
        pending = false;
        board.committed.run();
        return true;
    }

    private boolean invalid(String text) {
        warn.accept(text + "    ·    Esc 重置输入");
        return false;
    }




}

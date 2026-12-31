package com.kw.gdx.layout.codegen;

import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.CodeGenMarks.Action;
import com.kw.gdx.layout.core.CodeGenMarks.Event;
import com.kw.gdx.layout.core.CodeGenMarks.Settings;
import com.kw.gdx.layout.core.CodeGenMarks.Trigger;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.*;

/** 表单只操作临时值，点应用后由调用方统一登记一次撤销。 */
public final class EventDialog {
    private final Dialogs.Sheet sheet;
    private final Map<Trigger, Row> rows = new EnumMap<>(Trigger.class);
    private final Map<String, Node> targets = new TreeMap<>();
    private final Node source;
    private final JCheckBox field, animation;
    private Settings result;

    public EventDialog(Component parent, Node root, Node node) {
        source = node;
        Settings settings = CodeGenMarks.read(node);
        Prefab.walk(root, n -> {
            if (n.parent == null || n.name == null || n.name.trim().isEmpty()) return;
            targets.put(n.name, targets.containsKey(n.name) ? null : n);
        });
        sheet = new Dialogs.Sheet(parent, "事件绑定", node + "    ·    " + node.kind() + " ");
        field = Style.check("单独生成 Actor 引用", settings.field);
        animation = Style.check("初始化时播放本节点动画", settings.animation);
        for (Trigger trigger : Trigger.values()) rows.put(trigger, new Row(trigger, settings.events.get(trigger)));
        sheet.content(Dialogs.column(Style.row(field, animation),
                header(),
                rows.get(Trigger.CLICK).panel, rows.get(Trigger.DOWN).panel, rows.get(Trigger.UP).panel,
                Style.label("绑定事件后自动生成节点引用。回调只填写 Java 方法名，可让多个按钮共用。", Style.SMALL, Style.DIM),
                Style.label("「播放动画」使用目标节点在动画面板配置的动作。绑定在生成 Java 并接入后生效。", Style.SMALL, Style.DIM)));
        JButton apply = Style.primary("应用", this::apply);
        sheet.buttons(Style.button("清空配置", () -> {
            field.setSelected(false);
            animation.setSelected(false);
            for (Row row : rows.values()) row.action.setSelectedIndex(0);
            sheet.note("点击应用后移除本节点的引用、事件和初始化标记，动画数据保留", false);
        }), apply, Style.button("取消", sheet::close));
        sheet.defaultButton(apply);
    }

    public Settings show() {
        sheet.show();
        return result;
    }

    private static JPanel header() {
        JLabel when = Style.label("触发时机", Style.SMALL, Style.DIM);
        JLabel what = Style.label("执行动作", Style.SMALL, Style.DIM);
        when.setPreferredSize(new Dimension(60, 18));
        what.setPreferredSize(new Dimension(132, 18));
        return Style.row(when, what, Style.label("回调方法名 / 目标节点", Style.SMALL, Style.DIM));
    }

    private void apply() {
        Settings next = new Settings();
        next.field = field.isSelected();
        next.animation = animation.isSelected();
        try {
            for (Row row : rows.values()) {
                Action action = row.action();
                if (action == null) continue;
                String value;
                if (action == Action.CALLBACK) {
                    value = row.method.getText().trim();
                    if (!BindingCode.validIdentifier(value))
                        throw new IllegalArgumentException(row.trigger.label + "的回调需要合法方法名，例如 " + row.suggested);
                } else {
                    value = (String)row.target.getSelectedItem();
                    Node target = targets.get(value == null ? "" : value);
                    if (target == null) throw new IllegalArgumentException("请选择唯一且存在的目标节点");
                    if (action == Action.PLAY) validateAnimation(target);
                }
                next.events.put(row.trigger, new Event(action, value));
            }
            if ((next.field || next.animation || !next.events.isEmpty()) && targets.get(source.name) != source)
                throw new IllegalArgumentException("节点未命名或存在重名，请先按 F2 设置唯一名称");
            if (next.animation) validateAnimation(source);
            result = next;
            sheet.close();
        } catch (IllegalArgumentException ex) { sheet.note(ex.getMessage(), true); }
    }

    private static void validateAnimation(Node node) {
        for (LayoutAnim.Clip clip : LayoutAnim.read(node.data)) if (LayoutAnim.leaves(clip.root) > 0) return;
        throw new IllegalArgumentException("请先在「动画」中为 " + node + " 配置动作");
    }

    private final class Row {
        final Trigger trigger;
        final String suggested;
        final JComboBox<String> action = Style.combo(), target = Style.combo();
        final JTextField method = Style.field();
        final JPanel panel;
        final CardLayout cards = new CardLayout();
        final JPanel values = new JPanel(cards);

        Row(Trigger trigger, Event saved) {
            this.trigger = trigger;
            suggested = BindingCode.defaultMethod(source.name, trigger);
            action.addItem("未绑定");
            for (Action a : Action.values()) action.addItem(a.label);
            action.setPreferredSize(new Dimension(132, 30));
            filterTargets("");
            target.setMaximumRowCount(14);
            target.setSelectedItem(source.name);
            method.setText(suggested);
            if (saved != null) {
                action.setSelectedIndex(saved.action.ordinal() + 1);
                if (saved.action == Action.CALLBACK) {
                    if (!saved.value.isEmpty()) method.setText(saved.value);
                } else {
                    if (targets.get(saved.value) == null) target.addItem(saved.value);
                    target.setSelectedItem(saved.value);
                }
            }
            values.setOpaque(false);
            values.add(Style.label("—", Style.BODY, Style.DIM), "none");
            values.add(method, "method");
            if (targets.size() > 12) {
                JPanel picker = new JPanel(new java.awt.BorderLayout(5, 0));
                picker.setOpaque(false);
                JTextField search = Style.field();
                search.setPreferredSize(new Dimension(95, 30));
                search.setToolTipText("输入部分名称筛选目标节点");
                picker.add(Style.label("筛选", Style.SMALL, Style.DIM), java.awt.BorderLayout.WEST);
                picker.add(search);
                target.setPreferredSize(new Dimension(174, 30));
                picker.add(target, java.awt.BorderLayout.EAST);
                search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                    private void filter() { filterTargets(search.getText().trim().toLowerCase(Locale.ROOT)); }
                    public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
                    public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
                    public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
                });
                values.add(picker, "target");
            } else values.add(target, "target");
            values.setPreferredSize(new Dimension(310, 30));
            JLabel label = Style.label(trigger.label, Style.BOLD, Style.TEXT);
            label.setPreferredSize(new Dimension(60, 30));
            panel = Style.row(label, action, values);
            action.addActionListener(e -> refresh());
            refresh();
        }

        private void filterTargets(String query) {
            Object selected = target.getSelectedItem();
            DefaultComboBoxModel<String> matches = new DefaultComboBoxModel<>();
            targets.forEach((name, node) -> {
                if (node != null && name.toLowerCase(Locale.ROOT).contains(query)) matches.addElement(name);
            });
            if (matches.getIndexOf(selected) >= 0) matches.setSelectedItem(selected);
            else if (matches.getSize() != 1) matches.setSelectedItem(null);
            target.setModel(matches);
        }

        private Action action() {
            int index = action.getSelectedIndex();
            return index < 1 ? null : Action.values()[index - 1];
        }

        private void refresh() {
            cards.show(values, action() == null ? "none" : action() == Action.CALLBACK ? "method" : "target");
        }
    }
}

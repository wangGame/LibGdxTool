package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.SMALL;

import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;



import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * 「参考线位置」弹窗：用画布坐标（与标尺刻度一致）添加垂直 X / 水平 Y 参考线，
 * 修改已有参考线的位置或删除。所有改动先暂存在列表里，点「应用」后整体写回画布；
 * 取消不会改动现有参考线。
 */
public final class GuideDialog {
    private final Dialogs.Sheet sheet;
    private final List<Row> rows = new ArrayList<>();
    private final JPanel list = new JPanel();
    private final JTextField addX = Style.field();
    private final JTextField addY = Style.field();
    private final BiConsumer<List<Float>, List<Float>> apply;

    private final class Row {
        public final int axis; // 0 = 垂直参考线（X 固定），1 = 水平参考线（Y 固定）
        public final JTextField field = Style.field();
        public final JPanel panel;

        public Row(int axis, String value) {
            this.axis = axis;
            field.setText(value);
            field.setPreferredSize(new Dimension(100, 28));
            field.setToolTipText(axis == 0 ? "垂直参考线的 X 坐标（画布坐标）" : "水平参考线的 Y 坐标（画布坐标）");
            JButton remove = Style.button("删除", () -> {
                rows.remove(this);
                rebuild();
            });
            remove.setBorder(new EmptyBorder(3, 8, 3, 8));
            remove.setToolTipText("从列表中移除这条参考线（点「应用」后生效）");
            panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            panel.setOpaque(false);
            panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
            JLabel tag = Style.label(axis == 0 ? "垂直 X" : "水平 Y", SMALL, DIM);
            tag.setPreferredSize(new Dimension(46, 24));
            panel.add(tag);
            panel.add(field);
            panel.add(remove);
        }
    }

    private GuideDialog(Component parent, List<Float> vertical, List<Float> horizontal,
                        float defaultX, float defaultY, BiConsumer<List<Float>, List<Float>> apply) {
        this.apply = apply;
        this.sheet = new Dialogs.Sheet(parent, "参考线位置", "垂直 X / 水平 Y");
        if (vertical != null) for (Float value : vertical) rows.add(new Row(0, format(value)));
        if (horizontal != null) for (Float value : horizontal) rows.add(new Row(1, format(value)));

        addX.setText(format(defaultX));
        addY.setText(format(defaultY));
        addX.setPreferredSize(new Dimension(100, 28));
        addY.setPreferredSize(new Dimension(100, 28));
        addX.setToolTipText("新垂直参考线的 X 坐标（画布坐标，与标尺刻度一致）");
        addY.setToolTipText("新水平参考线的 Y 坐标（画布坐标，与标尺刻度一致）");
        JButton addV = Style.button("添加垂直", () -> addRow(0, addX));
        JButton addH = Style.button("添加水平", () -> addRow(1, addY));
        addV.setBorder(new EmptyBorder(4, 9, 4, 9));
        addH.setBorder(new EmptyBorder(4, 9, 4, 9));
        addV.setToolTipText("把输入的 X 坐标加入下方列表，点「应用」后出现在画布上");
        addH.setToolTipText("把输入的 Y 坐标加入下方列表，点「应用」后出现在画布上");
        addFieldAction(addX, addV);
        addFieldAction(addY, addH);

        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.setBorder(new EmptyBorder(4, 2, 4, 2));
        JScrollPane scroll = Style.scroll(list);
        scroll.setPreferredSize(new Dimension(400, 168));
        scroll.setBorder(Style.fieldBorder(6, 6, 6, 6));
        rebuild();

        JLabel hint = new JLabel("<html><body style='width: 380px'>"
                + Dialogs.html("坐标与标尺刻度一致：X 从画布左边缘起，Y 从画布下边缘起；也可继续从标尺拖入、Alt + 拖动或拖出画布删除。")
                + "</body></html>");
        hint.setFont(SMALL);
        hint.setForeground(DIM);
        JPanel content = Dialogs.column(
                Style.label("添加参考线（输入画布坐标，点按钮加入下方列表）", SMALL, DIM),
                Style.row(Style.label("垂直 X", SMALL, MINT), addX, addV),
                Style.row(Style.label("水平 Y", SMALL, MINT), addY, addH),
                Style.label("已有参考线（可直接改坐标或删除，点「应用」后生效）", SMALL, DIM),
                scroll,
                hint);
        sheet.content(content);

        JButton clear = Style.button("清除全部", () -> {
            rows.clear();
            rebuild();
            sheet.note("已清空列表，点「应用」后移除全部参考线", false);
        });
        clear.setToolTipText("清空下方参考线列表（点「应用」后生效）");
        JButton cancel = Style.button("取消", sheet::close);
        JButton ok = Style.primary("应用", this::commit);
        sheet.buttons(clear, cancel, ok);
        sheet.defaultButton(ok);
        sheet.note("修改仅在此弹窗内暂存，点「应用」才会更新画布", false);
        sheet.dialog().addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                addX.requestFocusInWindow();
                addX.selectAll();
            }
        });
    }

    public static void show(Component parent, List<Float> vertical, List<Float> horizontal, float defaultX, float defaultY,
                     BiConsumer<List<Float>, List<Float>> apply) {
        new GuideDialog(parent, vertical, horizontal, defaultX, defaultY, apply).sheet.show();
    }

    private static void addFieldAction(JTextField field, JButton button) {
        field.addActionListener(e -> button.doClick());
    }

    private void addRow(int axis, JTextField source) {
        float value;
        try {
            value = parse(source.getText());
        } catch (IllegalArgumentException ex) {
            sheet.note(ex.getMessage(), true);
            source.requestFocusInWindow();
            source.selectAll();
            return;
        }
        Row row = new Row(axis, format(value));
        rows.add(row);
        rebuild();
        sheet.note("已加入列表（" + (axis == 0 ? "垂直 X = " : "水平 Y = ") + format(value) + "），点「应用」后生效", false);
        source.selectAll();
        source.requestFocusInWindow();
    }

    private void rebuild() {
        list.removeAll();
        if (rows.isEmpty()) {
            JLabel none = Style.label("暂无参考线：可在上方输入坐标添加，或从标尺拖入画布", SMALL, DIM);
            none.setBorder(new EmptyBorder(8, 6, 8, 6));
            none.setAlignmentX(Component.LEFT_ALIGNMENT);
            list.add(none);
        } else {
            for (Row row : rows) {
                row.panel.setAlignmentX(Component.LEFT_ALIGNMENT);
                list.add(row.panel);
            }
        }
        list.revalidate();
        list.repaint();
    }

    private void commit() {
        List<Float> vertical = new ArrayList<>(), horizontal = new ArrayList<>();
        for (Row row : rows) {
            float value;
            try {
                value = parse(row.field.getText());
            } catch (IllegalArgumentException ex) {
                sheet.note(ex.getMessage(), true);
                row.field.requestFocusInWindow();
                row.field.selectAll();
                return;
            }
            (row.axis == 0 ? vertical : horizontal).add(value);
        }
        apply.accept(vertical, horizontal);
        sheet.close();
    }

    /** 解析坐标输入：只接受有限数字（允许小数与负数），否则给出中文提示。 */
    public static float parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) throw new IllegalArgumentException("请输入参考线坐标数字");
        float value;
        try {
            value = Float.parseFloat(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("请输入数字坐标（例如 120 或 12.5）：" + text);
        }
        if (Float.isNaN(value) || Float.isInfinite(value))
            throw new IllegalArgumentException("参考线坐标必须是有限数字：" + text);
        return value;
    }

    /** 整数值显示为 120，其余保留能精确还原原 float 的十进制写法。 */
    public static String format(float value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e7f) return Long.toString((long) value);
        return Float.toString(value);
    }
}

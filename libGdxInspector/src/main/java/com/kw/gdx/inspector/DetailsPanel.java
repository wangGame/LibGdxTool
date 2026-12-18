package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.ACTIVE;
import static com.kw.gdx.inspector.Theme.BLUE;
import static com.kw.gdx.inspector.Theme.BODY;
import static com.kw.gdx.inspector.Theme.DIM;
import static com.kw.gdx.inspector.Theme.FIELD;
import static com.kw.gdx.inspector.Theme.GOLD;
import static com.kw.gdx.inspector.Theme.Glyph;
import static com.kw.gdx.inspector.Theme.HEADING;
import static com.kw.gdx.inspector.Theme.LINE;
import static com.kw.gdx.inspector.Theme.MINT;
import static com.kw.gdx.inspector.Theme.MUTED;
import static com.kw.gdx.inspector.Theme.NUMBER;
import static com.kw.gdx.inspector.Theme.PANEL;
import static com.kw.gdx.inspector.Theme.SMALL;
import static com.kw.gdx.inspector.Theme.TEXT;
import static com.kw.gdx.inspector.Theme.label;
import static com.kw.gdx.inspector.Theme.panel;
import static com.kw.gdx.inspector.Theme.smooth;
import static com.kw.gdx.inspector.Theme.style;
import static javax.swing.BorderFactory.createCompoundBorder;
import static javax.swing.BorderFactory.createEmptyBorder;
import static javax.swing.BorderFactory.createMatteBorder;

import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;

/**
 * A single scrollable column. Empty action lists never push the listeners off screen.
 */
final class DetailsPanel extends JPanel implements Scrollable {
    private final DecimalFormat number = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private final JLabel title = label("", BODY.deriveFont(Font.BOLD, 18f), TEXT);
    private final JLabel type = label("", SMALL, DIM), id = label("", NUMBER, MINT);
    private final JLabel preset = label("", SMALL, GOLD);
    private final AnchorPreview preview = new AnchorPreview();
    private final Pair anchor = new Pair("比例", "X", "Y", GOLD);
    private final Pair origin = new Pair("原点", "X", "Y", MUTED);
    private final Pair pivot = new Pair("舞台", "X", "Y", MUTED);
    private final Pair position = new Pair("位置", "X", "Y", BLUE);
    private final Pair size = new Pair("尺寸", "W", "H", BLUE);
    private final Pair scale = new Pair("缩放", "X", "Y", BLUE);
    private final Pair rotation = new Pair("旋转 / 层级", "R", "Z", BLUE);
    private final Pair corner = new Pair("舞台 (0, 0)", "X", "Y", BLUE);
    private final JLabel color = label("", NUMBER, TEXT);
    private final JLabel visible = label("", BODY, TEXT), touch = label("", BODY, TEXT);
    private final JTextArea actions = textArea(), listeners = textArea();
    private final JPanel details = column();
    private final JLabel empty = label("等待 Stage 绘制…", BODY, MUTED);
    private final ActorEditor editor;
    private final JPanel live = column();
    private final JLabel feedback = label("", SMALL, GOLD);
    private final JButton undo = new JButton("撤销"), edit = new JButton("编辑属性");
    private int selected;
    private Snapshot latest;

    DetailsPanel(Commands command) {
        super(new BorderLayout());
        setBackground(PANEL);
        JPanel identity = panel(PANEL);
        identity.setBorder(createEmptyBorder(15, 17, 14, 16));
        JPanel heading = panel(PANEL);
        heading.add(title);
        id.setBorder(createEmptyBorder(0, 10, 0, 0));
        heading.add(id, BorderLayout.EAST);
        identity.add(heading, BorderLayout.NORTH);
        type.setBorder(createEmptyBorder(4, 0, 0, 0));
        identity.add(type);
        details.add(identity);
        JPanel edits = panel(PANEL);
        edits.setBorder(createEmptyBorder(0, 16, 10, 16));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.setOpaque(false);
        style(undo, null, GOLD);
        style(edit, null, MINT);
        edit.setForeground(MINT);
        undo.setToolTipText("撤销最近一次编辑，只恢复被修改的字段");
        undo.addActionListener(e -> command.send(Snapshot.UNDO, new Edit(selected)));
        editor = new ActorEditor(command, () -> editing(false));
        edit.addActionListener(e -> {
            editor.begin(latest);
            editing(true);
        });
        buttons.add(undo);
        buttons.add(edit);
        edits.add(feedback);
        edits.add(buttons, BorderLayout.EAST);
        live.add(edits);
        details.add(live);
        details.add(editor);
        editor.setVisible(false);

        JPanel anchors = section("锚点", preset);
        JPanel coordinates = panel(PANEL);
        JPanel ratios = column();
        ratios.add(anchor);
        ratios.add(origin);
        ratios.add(pivot);
        anchor.setToolTipText("原点除以尺寸。尺寸为 0 的轴显示 —");
        origin.setToolTipText("Actor.getOriginX() 和 getOriginY()，相对于自身左下角");
        pivot.setToolTipText("锚点经过自身和各级父节点变换后的舞台坐标");
        coordinates.add(preview, BorderLayout.WEST);
        coordinates.add(ratios);
        anchors.add(coordinates);
        live.add(anchors);

        JPanel transform = section("变换", null);
        JPanel values = column();
        position.setToolTipText("相对于父节点的位置");
        corner.setToolTipText("局部左下角 (0, 0) 变换后的舞台坐标");
        for (Pair pair : new Pair[]{position, size, scale, rotation, corner}) {
            pair.setLabelWidth(86);
            values.add(pair);
        }
        transform.add(values);
        live.add(transform);

        JPanel state = section("外观与交互", null);
        JPanel flags = column();
        flags.add(property("颜色 RGBA", color));
        flags.add(property("可见", visible));
        flags.add(property("触摸", touch));
        state.add(flags);
        live.add(state);

        live.add(list("当前动作", Glyph.PLAY, actions));
        live.add(list("事件监听器", Glyph.EVENT, listeners));
        add(details, BorderLayout.NORTH);
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        empty.setBorder(createEmptyBorder(48, 0, 0, 0));
        add(empty);
    }

    private static JPanel property(String name, JLabel value) {
        JPanel row = panel(PANEL);
        JLabel label = label(name, BODY, MUTED);
        label.setPreferredSize(new Dimension(86, 25));
        row.add(label, BorderLayout.WEST);
        row.add(value);
        return row;
    }

    private static JPanel column() {
        JPanel column = new JPanel();
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        column.setBackground(PANEL);
        return column;
    }

    private static JPanel section(String name, JLabel extra) {
        JPanel group = panel(PANEL);
        group.setBorder(createCompoundBorder(createMatteBorder(1, 0, 0, 0, LINE), createEmptyBorder(11, 17, 11, 16)));
        JPanel header = panel(PANEL);
        header.setBorder(createEmptyBorder(0, 0, 6, 0));
        header.add(label(name, HEADING, TEXT));
        if (extra != null) header.add(extra, BorderLayout.EAST);
        group.add(header, BorderLayout.NORTH);
        return group;
    }

    private static JPanel list(String name, Glyph glyph, JTextArea area) {
        JLabel icon = label("", SMALL, glyph == Glyph.PLAY ? MINT : BLUE);
        icon.setIcon(glyph);
        JPanel group = section(name, icon);
        group.add(area);
        return group;
    }

    private static JTextArea textArea() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(BODY);
        area.setBackground(PANEL);
        area.setSelectionColor(ACTIVE);
        area.setSelectedTextColor(TEXT);
        area.setBorder(createEmptyBorder());
        return area;
    }

    private static void update(JTextArea area, String text, String empty) {
        String content = text.isEmpty() ? empty : text.trim();
        if (area.getText().equals(content)) return;
        area.setForeground(text.isEmpty() ? DIM : MUTED);
        area.setText(content);
        area.setCaretPosition(0);
    }

    private void editing(boolean active) {
        live.setVisible(!active);
        editor.setVisible(active);
        revalidate();
        repaint();
        scrollRectToVisible(new Rectangle(0, 0, 1, 1));
    }

    void refresh(Snapshot data) {
        latest = data;
        if (selected != data.selected) editing(false);
        undo.setEnabled(data.undoActor == data.selected && data.selected > 0);
        if (editor.isVisible()) editor.followPosition(data);
        feedback.setText(data.dragging ? "拖动中" : data.editActor == data.selected ? data.feedback : "");
        feedback.setToolTipText(feedback.getText());
        selected = data.selected;
        details.setVisible(selected != 0);
        empty.setVisible(selected == 0);
        if (selected == 0) return;
        title.setText(data.title);
        title.setToolTipText(data.title);
        type.setText(data.type);
        type.setToolTipText(data.type);
        id.setText("#" + selected);
        Snapshot.Transform t = data.transform;
        float ax = t.anchorX(), ay = t.anchorY();
        preview.update(ax, ay);
        preset.setText(AnchorPreview.description(ax, ay) + (t.pivotOffscreen ? "   ·   画面外" : ""));
        anchor.values(ax, ay);
        origin.values(t.originX, t.originY);
        pivot.values(t.pivotX, t.pivotY);
        position.values(t.x, t.y);
        size.values(t.width, t.height);
        scale.values(t.scaleX, t.scaleY);
        rotation.values(format(t.rotation) + "°", String.valueOf(data.z));
        corner.values(t.stageX, t.stageY);
        if (data.rgba.length() == 9 && !data.rgba.equals(color.getText())) {
            color.setText(data.rgba);
            color.setIcon(new Swatch(data.rgba));
        }
        visible.setText((data.visible ? "是" : "否") + (data.parentHidden ? " · 父级隐藏" : ""));
        touch.setText(data.touchable + (data.parentBlocked ? " · 父级禁用" : ""));
        update(actions, data.actions, "暂无动作");
        update(listeners, data.listeners, "暂无监听器");
    }

    private String format(float value) {
        if (!Float.isFinite(value)) return "—";
        return value == 0 ? "0" : number.format(value);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle r, int axis, int direction) {
        return 26;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle r, int axis, int direction) {
        return r.height - 26;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }

    private static final class Swatch implements Icon {
        private final Color color;

        Swatch(String rgba) {
            int bits = (int) Long.parseLong(rgba.substring(1), 16);
            color = new Color(Integer.rotateRight(bits, 8), true);
        }

        @Override
        public int getIconWidth() {
            return 19;
        }

        @Override
        public int getIconHeight() {
            return 14;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(DIM);
            g.fillRoundRect(x, y, 14, 14, 4, 4);
            g.setColor(color);
            g.fillRoundRect(x + 1, y + 1, 12, 12, 3, 3);
        }
    }

    private final class Pair extends JPanel {
        private final JLabel label, first, second;

        Pair(String name, String key1, String key2, Color tint) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(createEmptyBorder(3, 0, 3, 0));
            label = label(name, BODY, MUTED);
            add(label, BorderLayout.WEST);
            setLabelWidth(41);
            JPanel fields = new JPanel(new GridLayout(1, 2, 7, 0));
            fields.setOpaque(false);
            first = label("", NUMBER, tint == GOLD ? GOLD : TEXT);
            second = label("", NUMBER, tint == GOLD ? GOLD : TEXT);
            fields.add(field(key1, tint, first));
            fields.add(field(key2, tint, second));
            add(fields);
        }

        void setLabelWidth(int width) {
            label.setPreferredSize(new Dimension(width, 26));
        }

        void values(float x, float y) {
            values(format(x), format(y));
        }

        void values(String x, String y) {
            first.setText(x);
            first.setToolTipText(x);
            second.setText(y);
            second.setToolTipText(y);
        }

        private JPanel field(String axis, Color tint, JLabel value) {
            JPanel box = new JPanel(new BorderLayout(6, 0)) {
                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D g = smooth(graphics);
                    g.setColor(FIELD);
                    g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                    g.dispose();
                }
            };
            box.setOpaque(false);
            box.setBorder(createEmptyBorder(0, 8, 0, 3));
            box.add(label(axis, NUMBER.deriveFont(12f), tint), BorderLayout.WEST);
            box.add(value);
            return box;
        }
    }
}

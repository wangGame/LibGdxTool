package com.kw.gdx.inspector;

import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Edit.Field;
import com.kw.gdx.inspector.protocol.Snapshot;
import java.awt.*;
import java.util.EnumMap;
import javax.swing.*;

import static com.kw.gdx.inspector.Theme.*;
import static javax.swing.BorderFactory.createEmptyBorder;

/** Draft values remain independent of live samples until Apply. */
final class ActorEditor extends JPanel {
    private final EnumMap<Field, JComponent> controls = new EnumMap<>(Field.class);
    private final JLabel message = label("", SMALL, GOLD);
    private final JButton apply = new JButton("应用修改");
    private Snapshot initial;

    ActorEditor(Commands command, Runnable close) {
        super(new BorderLayout(0, 12));
        setBackground(PANEL);
        setBorder(createEmptyBorder(0, 16, 15, 16));
        JPanel grid = new JPanel(new GridLayout(0, 2, 12, 9));
        grid.setOpaque(false);
        for (Field field : Field.values()) {
            JPanel cell = panel(PANEL);
            JLabel title = label(field.title, SMALL, MUTED);
            title.setBorder(createEmptyBorder(0, 0, 4, 0));
            cell.add(title, BorderLayout.NORTH);
            JComponent control;
            if (field == Field.VISIBLE || field == Field.TOUCH) {
                String[] choices = field == Field.VISIBLE ? new String[]{"是", "否"}
                    : new String[]{"enabled", "disabled", "childrenOnly"};
                JButton button = new JButton();
                style(button, null, MINT);
                button.setToolTipText("点击切换");
                button.addActionListener(e -> {
                    for (int i = 0; i < choices.length; i++) {
                        if (choices[i].equals(button.getText())) {
                            button.setText(choices[(i + 1) % choices.length]);
                            break;
                        }
                    }
                });
                control = button;
            } else {
                JTextField input = new JTextField();
                input.setFont(NUMBER);
                input.setBackground(FIELD);
                input.setForeground(TEXT);
                input.setCaretColor(MINT);
                input.setSelectionColor(ACTIVE);
                input.setSelectedTextColor(TEXT);
                input.setBorder(createEmptyBorder(6, 8, 6, 8));
                input.addActionListener(e -> apply.doClick());
                control = input;
            }
            controls.put(field, control);
            cell.add(control);
            grid.add(cell);
        }
        add(grid);
        JPanel bottom = panel(PANEL);
        JPanel buttons = new JPanel(new GridLayout(1, 2, 8, 0));
        buttons.setOpaque(false);
        JButton cancel = new JButton("取消");
        style(cancel, null, MUTED);
        style(apply, null, MINT);
        apply.setForeground(MINT);
        buttons.add(cancel);
        buttons.add(apply);
        cancel.addActionListener(e -> close.run());
        apply.addActionListener(e -> {
            try {
                Edit edit = new Edit(initial.selected);
                for (Field f : Field.values()) {
                    JComponent c = controls.get(f);
                    String v = c instanceof JButton ? ((JButton)c).getText() : ((JTextField)c).getText().trim();
                    if (!v.equals(f.value(initial))) edit.changes.put(f, v);
                }
                edit.validate();
                command.send(Snapshot.EDIT, edit);
                close.run();
            } catch (IllegalArgumentException ex) {
                message.setText(ex.getMessage());
            }
        });
        message.setBorder(createEmptyBorder(0, 0, 9, 0));
        bottom.add(message, BorderLayout.NORTH);
        bottom.add(buttons);
        add(bottom, BorderLayout.SOUTH);
    }

    void begin(Snapshot snapshot) {
        initial = snapshot;
        for (Field f : Field.values()) {
            JComponent c = controls.get(f);
            if (c instanceof JButton) ((JButton)c).setText(f.value(snapshot));
            else ((JTextField)c).setText(f.value(snapshot));
        }
        message.setText("原点和锚点每轴选填一个，修改仅在运行时生效");
        SwingUtilities.invokeLater(() -> {
            JTextField x = (JTextField)controls.get(Field.X);
            x.requestFocusInWindow();
            x.selectAll();
        });
    }
}

package com.kw.gdx.layout.ui;

import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.InteractionView;
import com.kw.gdx.layout.util.ImeGuard;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import static com.kw.gdx.layout.ui.Style.*;

public final class InteractionDialog {
    private final JTextArea events = new JTextArea();

    public void show(Window owner, Board board) {
        JDialog dialog = new JDialog(owner, "交互预览", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JPanel root = panel(BACK, 1);
        InteractionView view = new InteractionView(board.scene, this::append);
        root.add(view);
        JPanel side = panel(PANEL, 10);
        side.setPreferredSize(new Dimension(315, 0));
        side.setBorder(new EmptyBorder(14, 12, 12, 12));
        side.add(row(label("事件记录", BOLD, TEXT), button("清空", () -> events.setText(""))), BorderLayout.NORTH);
        events.setEditable(false);
        events.setLineWrap(true);
        events.setWrapStyleWord(true);
        events.setFont(BODY);
        events.setForeground(TEXT);
        events.setBackground(BACK);
        events.setBorder(new EmptyBorder(10, 10, 10, 10));
        JScrollPane scroll = new JScrollPane(events);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        side.add(scroll);
        side.add(label("方法回调只记录名称，不执行游戏代码", SMALL, DIM), BorderLayout.SOUTH);
        root.add(side, BorderLayout.EAST);
        JPanel toolbar = panel(PANEL, 6);
        toolbar.setBorder(new EmptyBorder(8, 10, 8, 10));
        JCheckBox outlines = check("标出交互区域", true);
        outlines.addActionListener(e -> view.outlines(outlines.isSelected()));
        toolbar.add(row(label("交互预览", BOLD, MINT),
                label((int)board.scene.doc.width + " × " + (int)board.scene.doc.height, SMALL, DIM), outlines),
                BorderLayout.WEST);
        toolbar.add(row(button("重新开始", () -> { events.setText(""); view.reset(); }),
                primary("返回编辑  Esc", dialog::dispose)), BorderLayout.EAST);
        root.add(toolbar, BorderLayout.NORTH);
        dialog.setContentPane(root);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.addWindowFocusListener(new WindowAdapter() {
            @Override public void windowLostFocus(WindowEvent e) { view.cancelPress(); }
        });
        dialog.setMinimumSize(new Dimension(680, 420));
        dialog.setSize(Math.min(1120, owner.getWidth()), Math.min(880, owner.getHeight() - 30));
        dialog.setLocationRelativeTo(owner);
        ImeGuard.disable(dialog);
        board.attachPreview(view);
        try { dialog.setVisible(true); }
        finally { board.detachPreview(view); }
    }

    private void append(String text) {
        if (events.getLineCount() > 400) {
            try { events.replaceRange("", 0, events.getLineStartOffset(100)); }
            catch (javax.swing.text.BadLocationException ignored) { events.setText(""); }
        }
        events.append(text + "\n\n");
        events.setCaretPosition(events.getDocument().getLength());
    }
}

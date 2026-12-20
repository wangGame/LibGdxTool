package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BLUE;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.field;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.panel;
import static com.kw.gdx.layout.ui.Style.row;

import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.RuntimeDiff;
import com.kw.gdx.layout.ui.Style;



import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Edit.Field;
import com.kw.gdx.inspector.protocol.LayoutLink;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

/**
 * Inspector 调试面板：连接运行中的游戏进程，交换场景树快照与属性修改请求，支持基线对比、属性回写和暂停 / 单帧调试。
 */
public final class RuntimePanel extends JDialog {
    private final Board board;
    private final BooleanSupplier ready;
    private final Consumer<Node> select;
    private final JTextField code = field();
    private final JLabel left = label("布局    请选择一个非根节点", BODY, BLUE);
    private final JLabel right = label("游戏    在 Inspector 场景树下方开启联动并复制连接码", BODY, MINT);
    private final JLabel status = label("粘贴连接码后点击对比。建议先在 Inspector 暂停动画。", SMALL, GOLD);
    private final JPanel grid = new JPanel(new GridLayout(0, 3, 6, 3));
    private final JCheckBox auto = Style.check("实时", false);
    private final Timer timer;
    private final EnumSet<Field> checked = EnumSet.noneOf(Field.class);
    private final JButton pull = button("游戏 → 布局", () -> sync(false));
    private final JButton push = button("布局 → 游戏", () -> sync(true));
    private Edit pending;
    private RuntimeDiff diff;
    private String session;
    private boolean busy;

    public RuntimePanel(JFrame owner, Board board, BooleanSupplier ready, Consumer<Node> select) {
        super(owner, "Inspector   /   运行时对比", false);
        this.board = board;
        this.ready = ready;
        this.select = select;
        JPanel content = panel(BACK, 9);
        content.setBorder(new EmptyBorder(12, 14, 12, 14));
        setContentPane(content);
        JPanel top = new JPanel(new GridLayout(4, 1, 0, 3));
        top.setOpaque(false);
        code.setColumns(26);
        code.setToolTipText("粘贴本机 Inspector 连接码");
        code.addActionListener(e -> read(Mode.READ));
        auto.setOpaque(false);
        auto.setForeground(MINT);
        auto.addActionListener(e -> {
            if (auto.isSelected()) read(Mode.READ);
        });
        top.add(row(code, button("对比 / 刷新", () -> read(Mode.READ)), auto));
        top.add(row(button("用布局定位游戏", () -> read(Mode.FIND_GAME)), button("用游戏定位布局", () -> read(Mode.FIND_LAYOUT)),
                label("按名称和父级路径匹配", SMALL, DIM)));
        top.add(left);
        top.add(right);
        content.add(top, BorderLayout.NORTH);
        grid.setBackground(PANEL);
        grid.setBorder(new EmptyBorder(6, 12, 6, 12));
        content.add(grid);
        JPanel bottom = panel(BACK, 5);
        bottom.add(status, BorderLayout.NORTH);
        bottom.add(row(pull, push, label("只同步勾选项    ·    勾选后冻结快照", SMALL, DIM)));
        content.add(bottom, BorderLayout.SOUTH);
        enabled();
        timer = new Timer(600, e -> {
            if (auto.isSelected() && !busy && !board.blocked) exchange(null, Mode.POLL);
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                timer.start();
            }

            @Override
            public void componentHidden(ComponentEvent e) {
                timer.stop();
                auto.setSelected(false);
                clearComparison();
            }
        });
        setSize(630, 620);
        setMinimumSize(new Dimension(580, 540));
        setLocationRelativeTo(owner);
    }

    private void clearComparison() {
        pending = null;
        diff = null;
        checked.clear();
        grid.removeAll();
        grid.revalidate();
        grid.repaint();
        enabled();
    }

    private void enabled() {
        boolean ok = !busy && diff != null && !checked.isEmpty();
        push.setEnabled(ok);
        pull.setEnabled(ok);
    }

    private void note(String text) {
        status.setText(text);
        status.setToolTipText(text);
    }

    // 从 Inspector 服务读取当前场景树 / 属性快照。
    private void read(Mode mode) {
        if (busy || !ready.getAsBoolean()) return;
        if (mode != Mode.READ) auto.setSelected(false);
        clearComparison();
        exchange(null, mode);
    }

    // 向运行中的游戏发送属性修改请求。
    private void exchange(Edit request, Mode mode) {
        String key = code.getText().trim();
        if (key.isEmpty()) {
            auto.setSelected(false);
            note("请先粘贴连接码");
            return;
        }
        Snapshot baseline = diff == null ? null : diff.live;
        Node node = board.selected;
        if (node == null || board.blocked) return;
        if (mode != Mode.POLL) note("正在连接 Inspector…");
        busy = true;
        enabled();
        new SwingWorker<Snapshot, Void>() {
            protected Snapshot doInBackground() throws Exception {
                return LayoutLink.exchange(key, request, baseline);
            }

            protected void done() {
                busy = false;
                enabled();
                if (!isShowing() || !key.equals(code.getText().trim())) return;
                try {
                    Snapshot live = get();
                    if (request != null) {
                        clearComparison();
                        pending = request;
                        note(mode == Mode.FIND_GAME ? "已请求定位游戏节点，请刷新对比" : "已发送修改，请刷新核对结果。可在 Inspector 撤销");
                        Timer once = new Timer(350, e -> {
                            if (isShowing() && !busy && checked.isEmpty() && key.equals(code.getText().trim()))
                                exchange(null, Mode.READ);
                        });
                        once.setRepeats(false);
                        once.start();
                        return;
                    }
                    if (node != board.selected || board.blocked || mode == Mode.POLL && !auto.isSelected())
                        return;
                    compare(live, mode);
                } catch (Exception ex) {
                    auto.setSelected(false);
                    clearComparison();
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    note("联动失败    " + cause.getMessage());
                }
            }
        }.execute();
    }

    // 把实时快照与基线快照对比，标出变化项。
    private void compare(Snapshot live, Mode mode) {
        Node n = board.selected;
        RuntimeDiff pair = new RuntimeDiff(n, board.scene.actors.get(n), live);
        if (mode == Mode.FIND_LAYOUT) {
            Node match = pair.layoutMatch();
            if (match == null) {
                note("没有唯一匹配，请手动选择布局节点并刷新");
                return;
            }
            select.accept(match);
            if (board.selected != match) return;
            pair = new RuntimeDiff(match, board.scene.actors.get(match), live);
        }
        if (mode == Mode.FIND_GAME) {
            int id = pair.runtimeMatch();
            if (id == 0) {
                note("没有唯一匹配，请手动选择游戏节点并刷新");
                return;
            }
            if (id != live.selected) {
                exchange(new Edit(id), Mode.FIND_GAME);
                return;
            }
        }
        session = code.getText().trim();
        diff = pair;
        checked.clear();
        enabled();
        left.setText("布局    " + RuntimeDiff.path(pair.node));
        left.setToolTipText(left.getText());
        right.setText("游戏    " + live.screen + "   #" + live.selected + "    " + pair.path(live.selected));
        right.setToolTipText(right.getText());
        grid.removeAll();
        grid.add(label("同步属性", BOLD, TEXT));
        grid.add(label("布局  ·  局部坐标", BOLD, BLUE));
        grid.add(label("游戏  ·  帧 " + live.frame + (live.paused ? "  已暂停" : ""), BOLD, MINT));
        int count = 0;
        for (Field f : pair.fields) {
            boolean changed = pair.differs(f);
            if (changed) count++;
            JCheckBox item = Style.check(f.title, false);
            item.setEnabled(changed && pair.node.parent != null && live.selected > 0 && !busy);
            item.setForeground(changed ? GOLD : DIM);
            item.addActionListener(e -> {
                auto.setSelected(false);
                if (item.isSelected()) checked.add(f);
                else checked.remove(f);
                enabled();
            });
            grid.add(item);
            grid.add(label(f.value(pair.local), BODY, changed ? BLUE : DIM));
            grid.add(label(f.value(live), BODY, changed ? MINT : DIM));
        }
        grid.revalidate();
        grid.repaint();
        if (pending != null) {
            Edit sent = pending;
            pending = null;
            if (live.selected != sent.actor) {
                note("游戏尚未选中目标，或选中节点已变化，请刷新");
                return;
            }
            if (!sent.changes.isEmpty()) {
                boolean applied = sent.changes.entrySet().stream().allMatch(entry ->
                        RuntimeDiff.equal(entry.getKey(), entry.getValue(), entry.getKey().value(live)));
                note(applied ? "运行时采样值与发送值一致，可在 Inspector 撤销" : "运行时采样值与发送值不同，请检查动画、布局或 Inspector 提示");
                return;
            }
        }
        note(pair.node.parent == null ? "请选择布局中的非根节点" : count + " 项差异    ·    请核对两个节点路径，数值使用父级局部坐标");
    }

    // 把面板里的属性改动同步回游戏进程。
    private void sync(boolean toGame) {
        if (busy || diff == null || checked.isEmpty() || !ready.getAsBoolean()) return;
        if (!session.equals(code.getText().trim()) || board.selected != diff.node || board.multi.size() > 1 ||
                !new Pose(diff.node, board.scene.actors.get(diff.node)).changes(diff.node.data, diff.before).isEmpty()) {
            note("选择、连接或布局已改变，请单选节点后刷新");
            return;
        }
        if (diff.runtimeMatch() != diff.live.selected || diff.layoutMatch() != diff.node || diff.score() < 2) {
            if (!Dialogs.confirm(this, "手动匹配", "父级路径不同或名称无法唯一匹配，确认同步当前两个节点？\n" +
                    left.getText() + "\n" + right.getText(), "同步", true))
                return;
        }
        try {
            if (toGame) exchange(diff.push(checked), Mode.PUSH);
            else {
                board.history.edit(diff.node, board.scene.actors.get(diff.node), diff.before, diff.pull(checked));
                board.committed.run();
                compare(diff.live, Mode.READ);
                note("已将所选快照属性应用到布局，可撤销。保存后才写入 JSON");
            }
        } catch (IllegalArgumentException ex) {
            note(ex.getMessage());
        }
    }

    private enum Mode {READ, POLL, FIND_GAME, FIND_LAYOUT, PUSH}

}

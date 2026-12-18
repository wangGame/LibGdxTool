package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.BACK;
import static com.kw.gdx.inspector.Theme.BLUE;
import static com.kw.gdx.inspector.Theme.BODY;
import static com.kw.gdx.inspector.Theme.DIM;
import static com.kw.gdx.inspector.Theme.FIELD;
import static com.kw.gdx.inspector.Theme.GOLD;
import static com.kw.gdx.inspector.Theme.HEADING;
import static com.kw.gdx.inspector.Theme.MINT;
import static com.kw.gdx.inspector.Theme.MUTED;
import static com.kw.gdx.inspector.Theme.PANEL;
import static com.kw.gdx.inspector.Theme.SMALL;
import static com.kw.gdx.inspector.Theme.TEXT;
import static com.kw.gdx.inspector.Theme.label;
import static com.kw.gdx.inspector.Theme.panel;
import static com.kw.gdx.inspector.Theme.scroll;
import static com.kw.gdx.inspector.Theme.smooth;
import static com.kw.gdx.inspector.Theme.style;
import static javax.swing.BorderFactory.createEmptyBorder;

import com.kw.gdx.inspector.protocol.Profile;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class DiagnosticsWindow extends JDialog {
    private final Commands commands;
    private final JLabel scene = label("正在采集…", HEADING, TEXT);
    private final JLabel delta = label("切换场景前设置基线，查看资源和内存变化", BODY, BLUE);
    private final JLabel hint = label("", SMALL, MUTED), status = label("", SMALL, GOLD);
    private final Chart heap = new Chart(MINT), textures = new Chart(BLUE), frames = new Chart(GOLD);
    private final DiagnosticTable assets = new DiagnosticTable(true), watches = new DiagnosticTable(false);
    private final JButton unload = button("卸载资源", this::unload);
    private final JToggleButton resources = new JToggleButton("资源管理", true);
    private final JToggleButton leaks = new JToggleButton("对象观察");
    private final CardLayout cards = new CardLayout();    private final JButton mark = button("设置基线", () -> baseline(true));
    private final JPanel body = new JPanel(cards);
    private Profile latest, base;    private final JButton reset = button("取消对比", () -> baseline(false));
    private int selected;
    private final JButton watch = button("观察选中对象", this::observe);
    DiagnosticsWindow(JFrame owner, Commands commands) {
        super(owner, "Scene2D 诊断", false);
        this.commands = commands;
        JPanel root = panel(BACK);
        root.setBorder(createEmptyBorder(10, 14, 10, 14));
        setContentPane(root);
        JPanel top = panel(BACK);
        JPanel header = panel(BACK);
        header.add(scene);
        header.add(line(mark, reset, button("请求 GC", () -> commands.accept(Profile.GC))), BorderLayout.EAST);
        header.setBorder(createEmptyBorder(0, 0, 8, 0));
        top.add(header, BorderLayout.NORTH);
        JPanel metrics = new JPanel(new GridLayout(1, 3, 10, 0));
        metrics.setOpaque(false);
        metrics.add(heap);
        metrics.add(textures);
        metrics.add(frames);
        top.add(metrics);
        delta.setBorder(createEmptyBorder(9, 2, 9, 2));
        top.add(delta, BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        style(resources, null, MINT);
        style(leaks, null, MINT);
        ButtonGroup tabs = new ButtonGroup();
        tabs.add(resources);
        tabs.add(leaks);
        resources.addActionListener(e -> showTab());
        leaks.addActionListener(e -> showTab());
        JPanel center = panel(BACK);
        JPanel tools = panel(BACK);
        tools.add(line(resources, leaks), BorderLayout.WEST);
        JTextField search = new JTextField(15);
        search.setFont(BODY);
        search.setBackground(FIELD);
        search.setForeground(TEXT);
        search.setCaretColor(MINT);
        search.setBorder(createEmptyBorder(6, 9, 6, 9));
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                filter();
            }

            public void removeUpdate(DocumentEvent e) {
                filter();
            }

            public void changedUpdate(DocumentEvent e) {
                filter();
            }

            private void filter() {
                assets.search(search.getText());
                watches.search(search.getText());
            }
        });
        tools.add(line(label("筛选", BODY, MUTED), search, unload, watch,
                button("清空观察", () -> commands.accept(Profile.CLEAR))), BorderLayout.EAST);
        tools.setBorder(createEmptyBorder(0, 0, 9, 0));
        center.add(tools, BorderLayout.NORTH);
        body.add(scroll(assets), "assets");
        body.add(scroll(watches), "watches");
        center.add(body);
        root.add(center);
        JPanel bottom = panel(BACK);
        hint.setBorder(createEmptyBorder(8, 0, 3, 0));
        bottom.add(hint, BorderLayout.NORTH);
        bottom.add(status);
        status.setPreferredSize(new Dimension(0, 19));
        root.add(bottom, BorderLayout.SOUTH);
        mark.setEnabled(false);
        watch.setToolTipText("添加到对象观察列表。请先在主窗口选择 Actor。");
        reset.setEnabled(false);
        watch.setEnabled(false);
        unload.setEnabled(false);
        assets.getSelectionModel().addListSelectionListener(e -> {
            String[] row = assets.selected();
            unload.setEnabled(row != null && !row[8].isEmpty() && "1".equals(row[4]));
        });
        unload.setToolTipText("仅支持引用数为 1 的 AssetManager 资源");
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                commands.accept(Profile.CLOSE);
            }
        });
        setMinimumSize(new Dimension(810, 495));
        showTab();
    }

    private static JButton button(String name, Runnable action) {
        JButton button = new JButton(name);
        style(button, null, MINT);
        button.addPropertyChangeListener("enabled", e -> button.setForeground(button.isEnabled() ? TEXT : DIM));
        button.addActionListener(e -> action.run());
        return button;
    }

    private static JPanel line(JComponent... items) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        p.setOpaque(false);
        for (JComponent item : items) p.add(item);
        return p;
    }

    private static String fmt(String pattern, Object... values) {
        return String.format(Locale.ROOT, pattern, values);
    }

    private static double mib(long bytes) {
        return bytes / 1048576d;
    }

    void open() {
        if (isVisible()) {
            toFront();
            return;
        }
        if (!isDisplayable()) {
            Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            setSize(Math.min(1050, bounds.width), Math.min(685, bounds.height));
            setLocationRelativeTo(getOwner());
        }
        commands.accept(Profile.OPEN);
        setVisible(true);
    }

    private void showTab() {
        cards.show(body, resources.isSelected() ? "assets" : "watches");
        unload.setVisible(resources.isSelected());
        hint.setText(resources.isSelected() ?
                "纹理按 RGBA8888 及 mip 层估算，非实际显存。点击表头排序，悬停查看完整内容。" :
                "★ 手动观察    ·    离场 ≥ 10 秒且经历 GC 后仍存活标为待排查，缓存和对象池也可能保留对象。");
    }

    private void observe() {
        if (selected <= 0) return;
        commands.diagnostic(Profile.WATCH, selected);
        leaks.setSelected(true);
        showTab();
    }

    private void unload() {
        String[] row = assets.selected();
        if (row == null || row[8].isEmpty() || !"1".equals(row[4])) return;
        String warning = "卸载 " + row[1] + " 中的 " + row[2] +
                "？\n可能同时释放依赖。Actor 或其他管理器仍持有的对象可能失效并导致游戏崩溃。\n操作不可撤销。";
        Object[] options = {"取消", "确认卸载"};
        if (JOptionPane.showOptionDialog(this, warning, "确认卸载资源", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[0]) == 1)
            commands.diagnostic(Profile.UNLOAD, Integer.parseInt(row[8]));
    }

    private void baseline(boolean enabled) {
        base = enabled ? latest : null;
        reset.setEnabled(base != null);
        updateTables();
    }

    private void updateTables() {
        Profile p = latest;
        assets.update(p, base);
        watches.update(p, null);
        resources.setText("资源管理  " + p.assets.size() + (p.assets.size() >= Profile.MAX_ASSETS ? "+" : ""));
        leaks.setText("对象观察  " + p.watches.size());
        delta.setText(base == null ? "切换场景前设置基线，查看资源和内存变化" :
                fmt("对比 %tT    Java 堆 %+.1f MiB    直接缓冲 %+.1f MiB    已加载 %+d    纹理 %+d  /  %+.1f MiB    GC %+d",
                        base.time, mib(p.heap - base.heap), mib(p.direct - base.direct), p.loaded - base.loaded,
                        p.textures - base.textures, mib(p.textureBytes - base.textureBytes), p.gcCount - base.gcCount));
        delta.setToolTipText(base == null ? null : "基线场景  " + base.screen);
    }

    void refresh(Snapshot data) {
        if (!isVisible()) return;
        if (selected != data.selected) {
            selected = data.selected;
            watch.setEnabled(selected > 0);
            watch.setText(selected > 0 ? "观察 #" + selected : "观察选中对象");
        }
        Profile p = data.profile;
        if (p == null || p == latest) return;
        latest = p;
        mark.setEnabled(true);
        scene.setText(fmt("%s    /    %s    ·    %d Actor    %d 动作    %d 监听", p.screen,
                data.paused ? "已暂停" : data.fps + " FPS", data.rows.size(), p.actions, p.listeners));
        heap.add(mib(p.heap), fmt("Java 堆    %.1f MiB", mib(p.heap)),
                fmt("已提交 %.0f   上限 %.0f   非堆 %.1f MiB", mib(p.committed), mib(p.maximum), mib(p.nonHeap)),
                fmt("直接缓冲 %.1f MiB   ·   %d 线程", mib(p.direct), p.threads),
                fmt("累计 GC   %d 次   /   %d ms", p.gcCount, p.gcMillis));
        textures.add(mib(p.textureBytes), fmt("纹理估算    %.1f MiB", mib(p.textureBytes)),
                fmt("%d 管理器   ·   加载 %d   排队 %d", p.managers, p.loaded, p.queued),
                fmt("纹理 %d   ·   累计释放 %d", p.textures, p.disposed),
                fmt("回收时未见 dispose   %d", p.lost));
        frames.add(p.p95, p.frames == 0 ? "帧间隔    暂无样本" : fmt("帧间隔 P95    %.2f ms", p.p95),
                fmt("平均 %.2f   峰值 %.2f ms", p.interval, p.worst),
                fmt("render 均值   %.2f ms", p.render),
                fmt("慢帧 > 33.3 ms    %d   /   %d 帧", p.slow, p.frames));
        status.setText(p.message.isEmpty() ? "请求 GC 可能造成游戏短暂停顿" : p.message);
        status.setToolTipText(" " + status.getText());
        updateTables();
    }

    private static final class Chart extends JPanel {
        private final double[] history = new double[60];
        private final Color accent;
        private String[] lines = {};

        Chart(Color accent) {
            this.accent = accent;
            setBackground(PANEL);
            setPreferredSize(new Dimension(0, 153));
            setToolTipText("最近 60 次采样，纵轴从 0 到区间最大值");
        }

        void add(double sample, String... lines) {
            System.arraycopy(history, 1, history, 0, history.length - 1);
            history[history.length - 1] = sample;
            this.lines = lines;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = smooth(graphics);
            g.setColor(accent);
            for (int i = 0; i < lines.length; i++) {
                g.setFont(i == 0 ? HEADING : SMALL);
                g.drawString(lines[i], 14, i == 0 ? 24 : 30 + i * 19);
                g.setColor(MUTED);
            }
            double max = 1;
            for (double sample : history) max = Math.max(max, sample);
            int x = 14, y = getHeight() - 13;
            g.setStroke(new BasicStroke(1.7f));
            for (int i = 0; i < history.length; i++) {
                int nx = 14 + (getWidth() - 28) * i / (history.length - 1);
                int ny = getHeight() - 13 - (int) (history[i] / max * 39);
                g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 32));
                g.fillPolygon(new int[]{x, nx, nx, x}, new int[]{y, ny, getHeight() - 12, getHeight() - 12}, 4);
                g.setColor(accent);
                g.drawLine(x, y, nx, ny);
                x = nx;
                y = ny;
            }
            g.dispose();
        }
    }




}

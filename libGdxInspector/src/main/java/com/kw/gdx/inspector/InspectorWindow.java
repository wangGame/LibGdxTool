package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.ACTIVE;
import static com.kw.gdx.inspector.Theme.BACK;
import static com.kw.gdx.inspector.Theme.BAR;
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
import static com.kw.gdx.inspector.Theme.scroll;
import static com.kw.gdx.inspector.Theme.smooth;
import static com.kw.gdx.inspector.Theme.style;
import static javax.swing.BorderFactory.createEmptyBorder;

import com.kw.gdx.inspector.protocol.LayoutLink;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.Timer;

final class InspectorWindow extends JFrame {
    private final Canvas canvas = new Canvas();
    private final JLabel hint = label("", SMALL, MINT), dimensions = label("", NUMBER, MUTED);
    private final JLabel separate = label("游戏正在独立窗口运行", BODY, MUTED);
    private final JToggleButton drag = new JToggleButton("拖动");
    private final JToggleButton outline = new JToggleButton("轮廓", true);
    private final JToggleButton anchor = new JToggleButton("锚点", true);
    private final JButton dock = new JButton();
    private final ActorTree tree;
    private final JLabel screenName = label("", BODY, TEXT);
    private final JLabel fps = label("", BODY, MINT), counts = label("", SMALL, DIM);
    private final TracePanel right;
    private final Timer timer;
    private final JButton pause = new JButton("暂停"), step = new JButton("单帧"), speed = new JButton("1× ▾");
    private final JLabel frame = label("", NUMBER, GOLD);
    private final DiagnosticsWindow diagnostics;
    private final Commands commands;
    private final JButton linkButton = new JButton("连接布局编辑器");
    private GameWindow game;
    private boolean embedded;
    private boolean paused;
    private volatile LayoutLink link;
    private Snapshot latestScene;

    InspectorWindow(Snapshot first, int pid, AtomicReference<Snapshot> latest, Commands command) {
        super("Scene2D Inspector  /  PID " + pid);
        commands = command;
        latestScene = first;
        diagnostics = new DiagnosticsWindow(this, command);
        tree = new ActorTree(command);
        pause.addActionListener(e -> command.accept(paused ? Snapshot.RESUME : Snapshot.PAUSE));
        step.addActionListener(e -> command.accept(Snapshot.STEP));
        step.setToolTipText("暂停时精确推进 1/60 秒");
        JPopupMenu menu = new JPopupMenu();
        menu.setBorder(BorderFactory.createLineBorder(LINE));
        for (int i = 0; i < Snapshot.SPEEDS.length; i++) {
            int index = i;
            JMenuItem item = new JMenuItem(speedLabel(i));
            item.setBackground(FIELD);
            item.setForeground(TEXT);
            item.setFont(BODY);
            item.setBorder(createEmptyBorder(6, 18, 6, 18));
            item.addActionListener(e -> command.accept(Snapshot.SPEED - index));
            menu.add(item);
        }
        speed.addActionListener(e -> menu.show(speed, 0, speed.getHeight()));
        BufferedImage icon = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        Glyph.LAYERS.paintIcon(this, g, 0, 0);
        g.dispose();
        setIconImage(icon);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int width = Math.min(screen.width, Math.max(1180, Math.min(1620, first.width + 748)));
        int height = Math.min(screen.height, Math.max(800, first.height + 160));
        setMinimumSize(new Dimension(Math.min(width, 950), Math.min(height, 590)));
        setSize(width, height);
        setLocation(screen.x + (screen.width - width) / 2, screen.y + (screen.height - height) / 2);
        add(toolbar(), BorderLayout.NORTH);
        add(hierarchy(Math.min(316, width / 4)), BorderLayout.WEST);
        right = new TracePanel(command);
        right.setPreferredSize(new Dimension(Math.min(370, Math.max(316, width / 3)), 0));
        right.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, LINE));
        add(right, BorderLayout.EAST);
        add(center((double) Math.max(1, first.width) / Math.max(1, first.height)), BorderLayout.CENTER);
        timer = new Timer(32, e -> {
            Snapshot data = latest.getAndSet(null);
            if (data != null) refresh(data);
        });
        outline.addActionListener(e -> command.accept(outline.isSelected() ? Snapshot.SHOW_OUTLINE : Snapshot.HIDE_OUTLINE));
        drag.addActionListener(e -> {
            if (drag.isSelected()) right.showProperties();
            command.accept(drag.isSelected() ? Snapshot.DRAG_ON : Snapshot.DRAG_OFF);
            updateHint();
        });
        anchor.addActionListener(e -> command.accept(anchor.isSelected() ? Snapshot.SHOW_ANCHOR : Snapshot.HIDE_ANCHOR));
        dock.addActionListener(e -> setEmbedded(!embedded));
        canvas.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (embedded) game.resize();
            }
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                dispose();
                command.accept(Snapshot.CLOSE);
            }
        });
    }

    private static String speedLabel(int index) {
        return Float.toString(Snapshot.SPEEDS[index]).replace(".0", "") + "×";
    }

    private void stopLink() {
        if (link != null) {
            try {
                link.close();
            } catch (java.io.IOException ignored) {
            }
            link = null;
        }
        linkButton.setText("连接布局编辑器");
    }

    private void showLink() {
        if (link == null) {
            try {
                link = new LayoutLink(latestScene, request -> {
                    LayoutLink session = link;
                    EventQueue.invokeLater(() -> {
                        if (session == null || link != session) return;
                        if (request.changes.isEmpty()) commands.accept(request.actor);
                        else if (latestScene.selected == request.actor)
                            commands.send(Snapshot.EDIT, request);
                    });
                });
            } catch (java.io.IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage());
                return;
            }
        }
        linkButton.setText("布局联动已开启  ·  管理");
        JTextField code = new JTextField(link.code());
        code.setEditable(false);
        Object[] options = {"复制连接码", "关闭联动", "返回"};
        int choice = JOptionPane.showOptionDialog(this, new Object[]{"在 Layout Studio 的「Inspector」窗口粘贴此码。",
                        "持码的本机程序可读取场景并修改选中节点，请勿分享。", code}, "布局联动",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (choice == 1) stopLink();
        else if (choice == 0 && link != null) {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                        new java.awt.datatransfer.StringSelection(code.getText()), null);
            } catch (IllegalStateException ex) {
                JOptionPane.showMessageDialog(this, "剪贴板忙，请重新复制");
            }
        }
    }

    void open(Snapshot first, int pid) {
        refresh(first);
        setVisible(true);
        if (first.window != 0 && pid > 0) {
            try {
                game = new GameWindow(canvas, pid, first.window);
            } catch (RuntimeException | LinkageError e) {
                System.err.println("[Inspector] Native embedding unavailable: " + e);
            }
        }
        setEmbedded(game != null);
        timer.start();
    }

    private void setEmbedded(boolean target) {
        if (target) {
            canvas.setVisible(true);
            try {
                game.attach();
                embedded = true;
            } catch (RuntimeException | LinkageError e) {
                System.err.println("[Inspector] Separate game window: " + e);
                embedded = false;
            }
        } else if (embedded) {
            game.detach();
            embedded = false;
        }
        dock.setEnabled(game != null);
        dock.setText(embedded ? "分离窗口" : "嵌入窗口");
        canvas.setVisible(embedded);
        separate.setVisible(!embedded);
        updateHint();
    }

    private void updateHint() {
        hint.setForeground(drag.isSelected() ? GOLD : MINT);
        hint.setText(drag.isSelected() ? "左键拖动 Actor" : embedded ? "已嵌入" : "独立窗口");
    }

    private JPanel toolbar() {
        JPanel bar = panel(BAR);
        bar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                createEmptyBorder(11, 17, 11, 14)));
        JLabel brand = label("Scene2D Inspector", new Font("Segoe UI", Font.BOLD, 16), TEXT);
        brand.setIcon(Glyph.LAYERS);
        brand.setIconTextGap(10);
        brand.setBorder(createEmptyBorder(0, 0, 0, 23));
        bar.add(brand, BorderLayout.WEST);
        JPanel info = panel(BAR);
        screenName.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, LINE),
                createEmptyBorder(0, 19, 0, 10)));
        info.add(screenName);
        fps.setBorder(createEmptyBorder(0, 10, 0, 18));
        info.add(fps, BorderLayout.EAST);
        bar.add(info);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        tools.setOpaque(false);
        style(drag, null, GOLD);
        drag.setToolTipText("左键拖动画面中的控件。先在树中选择可移动整个容器。关闭后恢复游戏输入。");
        style(outline, Glyph.OUTLINE, MINT);
        style(anchor, Glyph.TARGET, GOLD);
        style(dock, Glyph.WINDOW, BLUE);
        outline.setToolTipText("显示选中 Actor 的矩形轮廓");
        anchor.setToolTipText("显示选中 Actor 的变换原点");
        style(pause, null, GOLD);
        style(step, null, BLUE);
        style(speed, null, MINT);
        speed.setForeground(MINT);
        speed.setPreferredSize(new Dimension(80, pause.getPreferredSize().height));
        JButton health = new JButton("诊断");
        style(health, null, MINT);
        health.setForeground(MINT);
        health.addActionListener(e -> diagnostics.open());
        tools.add(health);
        tools.add(pause);
        tools.add(step);
        tools.add(speed);
        tools.add(Box.createHorizontalStrut(3));
        tools.add(drag);
        tools.add(outline);
        tools.add(anchor);
        tools.add(dock);
        bar.add(tools, BorderLayout.EAST);
        return bar;
    }

    private JPanel hierarchy(int width) {
        JPanel left = panel(PANEL);
        left.setPreferredSize(new Dimension(width, 0));
        left.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, LINE));
        JPanel header = panel(PANEL);
        header.setBorder(createEmptyBorder(13, 13, 7, 13));
        JPanel title = panel(PANEL);
        title.setBorder(createEmptyBorder(0, 3, 11, 3));
        title.add(label("场景树", HEADING, TEXT));
        title.add(counts, BorderLayout.EAST);
        header.add(title, BorderLayout.NORTH);
        JTextField search = new JTextField() {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (getText().isEmpty()) {
                    Graphics2D g = smooth(graphics);
                    g.setColor(DIM);
                    g.setFont(SMALL);
                    g.drawString("名称、类型或 #编号", 4, (getHeight() + 9) / 2);
                    g.dispose();
                }
            }
        };
        search.setFont(BODY);
        search.setForeground(TEXT);
        search.setBackground(FIELD);
        search.setCaretColor(MINT);
        search.setSelectionColor(ACTIVE);
        search.setSelectedTextColor(TEXT);
        search.setToolTipText("按 Enter 查找下一个");
        search.setBorder(createEmptyBorder(5, 4, 5, 4));
        JButton find = new JButton("查找");
        style(find, Glyph.SEARCH, MINT);
        find.setForeground(MINT);
        find.addActionListener(e -> {
            boolean ok = search.getText().trim().isEmpty() || tree.findNext(search.getText());
            search.setForeground(ok ? TEXT : new Color(0xFF907C));
        });
        search.addActionListener(e -> find.doClick());
        JPanel field = new JPanel(new BorderLayout(5, 0)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = smooth(graphics);
                g.setColor(FIELD);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 9, 9);
                g.dispose();
            }
        };
        field.setOpaque(false);
        field.setBorder(createEmptyBorder(0, 7, 0, 0));
        field.add(search);
        field.add(find, BorderLayout.EAST);
        header.add(field);
        left.add(header, BorderLayout.NORTH);
        left.add(scroll(tree));
        style(linkButton, null, MINT);
        linkButton.addActionListener(e -> showLink());
        left.add(linkButton, BorderLayout.SOUTH);
        return left;
    }

    private JPanel center(double aspect) {
        JPanel center = panel(BACK);
        JPanel status = panel(BACK);
        status.setBorder(createEmptyBorder(9, 15, 9, 15));
        JLabel view = label("游戏视图", BODY.deriveFont(Font.BOLD), TEXT);
        view.setBorder(createEmptyBorder(0, 0, 0, 12));
        status.add(view, BorderLayout.WEST);
        status.add(hint);
        frame.setBorder(createEmptyBorder(0, 6, 0, 12));
        JPanel metrics = panel(BACK);
        metrics.add(frame);
        metrics.add(dimensions, BorderLayout.EAST);
        status.add(metrics, BorderLayout.EAST);
        center.add(status, BorderLayout.NORTH);
        canvas.setIgnoreRepaint(true);
        canvas.setBackground(Color.BLACK);
        JPanel viewport = new JPanel(null) {
            @Override
            public void doLayout() {
                int w = Math.min(getWidth(), (int) (getHeight() * aspect));
                int h = Math.min(getHeight(), (int) (getWidth() / aspect));
                separate.setBounds(0, 0, getWidth(), getHeight());
                canvas.setBounds((getWidth() - w) / 2, (getHeight() - h) / 2, Math.max(1, w), Math.max(1, h));
            }

            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                graphics.setColor(new Color(0x28313F));
                for (int x = 10; x < getWidth(); x += 18) {
                    for (int y = 8; y < getHeight(); y += 18) graphics.fillRect(x, y, 1, 1);
                }
            }
        };
        viewport.setBackground(BACK);
        viewport.add(canvas);
        separate.setHorizontalAlignment(SwingConstants.CENTER);
        separate.setVisible(false);
        viewport.add(separate);
        center.add(viewport);
        return center;
    }

    private void refresh(Snapshot data) {
        latestScene = data;
        if (link != null) link.update(data);
        paused = data.paused;
        pause.setText(paused ? "继续" : "暂停");
        pause.setForeground(paused ? GOLD : TEXT);
        step.setEnabled(paused);
        speed.setText(speedLabel(data.speed) + " ▼");
        frame.setText(paused ? "PAUSED  #" + data.frame : "");
        dimensions.setText(data.width + " × " + data.height);
        screenName.setText(data.screen);
        fps.setText(paused ? "已暂停" : data.fps + " FPS");
        counts.setText(data.stageCount + " Stage    /    " + data.rows.size() + " Actor");
        tree.refresh(data);
        right.refresh(data);
        diagnostics.refresh(data);
    }

    @Override
    public void dispose() {
        stopLink();
        timer.stop();
        if (game != null) game.detach();
        super.dispose();
    }

}

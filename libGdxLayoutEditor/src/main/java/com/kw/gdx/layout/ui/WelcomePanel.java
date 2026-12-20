package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.MINT_DARK;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.SURFACE;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.row;
import static com.kw.gdx.layout.ui.Style.scroll;

import com.kw.gdx.layout.util.RecentProjects;
import com.kw.gdx.layout.util.SystemFiles;



import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.border.EmptyBorder;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * 启动首页：编辑器打开时不扫描任何目录，只展示创建项目 / 打开已有项目的入口与最近打开的项目。
 * 最近项目来自 {@link RecentProjects}（持久化在本机），右键可移除或定位到资源管理器。
 */
public final class WelcomePanel extends JPanel {
    public final JList<RecentProjects.Entry> list = new JList<>();
    public final JLabel hint = label(" ", SMALL, DIM);
    public final JLabel count = label("", SMALL, DIM);
    public final JButton create;
    public final JButton open;
    public final JScrollPane scroller;
    public final JPanel emptyBox;

    private final RecentProjects recent;
    private final Consumer<Path> openRecent;
    private final CardLayout bodyCards = new CardLayout();
    private final JPanel body = new JPanel(bodyCards);
    private int hoverRow = -1;

    public WelcomePanel(RecentProjects recent, Runnable createProject, Runnable openProject, Consumer<Path> openRecent) {
        super(new GridBagLayout());
        this.recent = recent;
        this.openRecent = openRecent;
        setBackground(BACK);

        JPanel column = new JPanel(new BorderLayout(0, 0));
        column.setOpaque(false);
        column.setPreferredSize(new Dimension(720, 580));

        JPanel hero = stack(8,
                label("◆  Layout Studio", BOLD, MINT),
                label("选择项目开始编辑", BOLD.deriveFont(24f), TEXT),
                label("启动时不会扫描任何目录：创建项目并选择存放位置，或打开最近的项目。", BODY, DIM));
        JButton create = this.create = primary("创建项目", createProject);
        create.setBorder(new EmptyBorder(9, 20, 9, 20));
        create.setToolTipText("输入项目名称并选择存放目录，在该目录下新建项目并打开");
        JButton open = this.open = button("打开已有项目…", openProject);
        open.setBorder(new EmptyBorder(9, 16, 9, 16));
        open.setToolTipText("选择已有项目目录：包含 assets 的目录或 assets 目录本身都可以");
        JPanel actions = row(create, open, label("项目目录或 assets 目录均可", SMALL, DIM));
        actions.setBorder(new EmptyBorder(2, 0, 0, 0));
        JPanel north = stack(18, hero, actions);
        north.setBorder(new EmptyBorder(0, 4, 0, 4));

        JPanel recentHead = new JPanel(new BorderLayout(8, 0));
        recentHead.setOpaque(false);
        recentHead.setBorder(new EmptyBorder(8, 4, 0, 4));
        recentHead.add(label("最近打开的项目", BOLD, TEXT), BorderLayout.WEST);
        recentHead.add(count, BorderLayout.EAST);

        list.setOpaque(false);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(68);
        list.setCellRenderer((l, entry, index, selected, focus) -> recentCard(entry, selected, index == hoverRow));
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    selectUnder(e.getPoint());
                    return;
                }
                if (SwingUtilities.isLeftMouseButton(e)) openEntry(entryAt(e.getPoint()));
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) selectUnder(e.getPoint());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) selectUnder(e.getPoint());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (hoverRow != -1) {
                    hoverRow = -1;
                    list.repaint();
                }
            }
        });
        list.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int row = entryAt(e.getPoint()) == null ? -1 : list.locationToIndex(e.getPoint());
                if (row != hoverRow) {
                    hoverRow = row;
                    list.repaint();
                }
            }
        });
        scroller = scroll(list);
        scroller.getViewport().setBackground(BACK);
        scroller.setPreferredSize(new Dimension(720, 300));

        emptyBox = new JPanel(new GridBagLayout());
        emptyBox.setBackground(SURFACE);
        emptyBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(24, 20, 24, 20)));
        JLabel emptyTitle = label("还没有最近打开的项目", BOLD, TEXT);
        emptyTitle.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel emptySub = label("点击「创建项目」选择存放目录，或用「打开已有项目…」打开已有目录", SMALL, DIM);
        emptySub.setHorizontalAlignment(SwingConstants.CENTER);
        emptyBox.add(stack(8, emptyTitle, emptySub));

        JPanel body = this.body;
        body.setOpaque(false);
        body.add(scroller, "list");
        body.add(emptyBox, "empty");

        JPanel recentPanel = new JPanel(new BorderLayout(0, 8));
        recentPanel.setOpaque(false);
        recentPanel.add(recentHead, BorderLayout.NORTH);
        recentPanel.add(body, BorderLayout.CENTER);

        hint.setBorder(new EmptyBorder(8, 4, 0, 4));
        column.add(north, BorderLayout.NORTH);
        column.add(recentPanel, BorderLayout.CENTER);
        column.add(hint, BorderLayout.SOUTH);
        add(column);

        bindPopup();
        ToolTipManager.sharedInstance().registerComponent(list);
        refresh();
    }

    /** 最近项目条目：未找到目录的条目标记出来，点击只提示，不会触发打开。 */
    public void openEntry(RecentProjects.Entry entry) {
        if (entry == null) return;
        if (!entry.exists()) {
            message("项目目录不存在    " + entry.directory + "    ·    右键可从最近列表移除", true);
            return;
        }
        message("正在打开  " + entry.name + " …", false);
        openRecent.accept(entry.directory);
    }

    /** 重新读取内存中的最近项目并刷新列表、计数与空状态。 */
    public void refresh() {
        List<RecentProjects.Entry> entries = recent.entries();
        hoverRow = -1;
        list.setListData(entries.toArray(new RecentProjects.Entry[0]));
        count.setText(entries.isEmpty() ? "" : entries.size() + " 个项目");
        boolean empty = entries.isEmpty();
        scroller.setVisible(!empty);
        emptyBox.setVisible(empty);
        bodyCards.show(body, empty ? "empty" : "list");
        revalidate();
        repaint();
    }

    /** 首页底部的提示 / 错误信息（GOLD 表示错误）。 */
    public void message(String text, boolean error) {
        boolean blank = text == null || text.trim().isEmpty();
        hint.setText(blank ? " " : text);
        hint.setForeground(error ? GOLD : DIM);
        hint.setToolTipText(blank ? null : text);
    }

    private void bindPopup() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        JMenuItem openItem = new JMenuItem("打开项目");
        JMenuItem revealItem = new JMenuItem("在资源管理器中显示");
        JMenuItem removeItem = new JMenuItem("从最近项目中移除");
        menu.add(openItem);
        menu.add(revealItem);
        menu.addSeparator();
        menu.add(removeItem);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                RecentProjects.Entry entry = list.getSelectedValue();
                boolean exists = entry != null && entry.exists();
                openItem.setEnabled(exists);
                revealItem.setEnabled(exists);
                removeItem.setEnabled(entry != null);
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        openItem.addActionListener(e -> openEntry(list.getSelectedValue()));
        revealItem.addActionListener(e -> {
            RecentProjects.Entry entry = list.getSelectedValue();
            if (entry != null) SystemFiles.reveal(entry.directory, text -> message(text, false));
        });
        removeItem.addActionListener(e -> {
            RecentProjects.Entry entry = list.getSelectedValue();
            if (entry == null) return;
            if (recent.remove(entry.directory)) {
                refresh();
                message("已从最近项目中移除  " + entry.name, false);
            }
        });
        list.setComponentPopupMenu(menu);
    }

    private void selectUnder(Point point) {
        RecentProjects.Entry entry = entryAt(point);
        if (entry != null) list.setSelectedValue(entry, false);
        else list.clearSelection();
    }

    // 把鼠标位置映射到最近项目列表中的条目。
    private RecentProjects.Entry entryAt(Point point) {
        if (point == null) return null;
        int row = list.locationToIndex(point);
        if (row < 0) return null;
        Rectangle bounds = list.getCellBounds(row, row);
        if (bounds == null || !bounds.contains(point)) return null;
        return list.getModel().getElementAt(row);
    }

    private static JPanel recentCard(RecentProjects.Entry entry, boolean selected, boolean hover) {
        boolean missing = !entry.exists();
        JPanel item = new JPanel(new BorderLayout(10, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int in = 3;
                int w = getWidth() - in * 2 - 1, h = getHeight() - in * 2 - 1;
                g2.setColor(selected ? ACTIVE : hover ? FIELD : SURFACE);
                g2.fillRoundRect(in, in, w, h, 10, 10);
                g2.setColor(selected ? MINT : hover ? MINT_DARK : LINE);
                g2.setStroke(new BasicStroke(selected || hover ? 1.3f : 1f));
                g2.drawRoundRect(in, in, w, h, 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        item.setOpaque(false);
        item.setBorder(new EmptyBorder(3, 12, 3, 14));

        item.add(tray(missing ? "缺失" : "项目", missing ? GOLD : MINT), BorderLayout.WEST);

        JPanel texts = new JPanel(new GridLayout(2, 1, 0, 2));
        texts.setOpaque(false);
        texts.add(label(entry.name, BOLD, selected ? MINT : missing ? DIM : TEXT));
        texts.add(label(entry.directory.toString(), SMALL, DIM));
        item.add(texts, BorderLayout.CENTER);

        JLabel side = label(missing ? "目录不存在" : RecentProjects.when(entry.openedAt, System.currentTimeMillis()),
                SMALL, missing ? GOLD : DIM);
        item.add(side, BorderLayout.EAST);

        item.setToolTipText(" " + entry.name + "    ·    " + entry.directory
                + (missing ? "    ·    目录不存在，右键可从最近列表移除" : "    ·    点击打开"));
        return item;
    }

    /** 项目卡片左侧的圆角图标托盘。 */
    private static JLabel tray(String text, java.awt.Color color) {
        JLabel tile = new JLabel(text, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(FIELD);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.setColor(LINE);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        tile.setPreferredSize(new Dimension(44, 42));
        tile.setFont(SMALL.deriveFont(Font.BOLD));
        tile.setForeground(color);
        return tile;
    }

    private static JPanel stack(int gap, Component... children) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        boolean first = true;
        for (Component child : children) {
            if (child == null) continue;
            if (!first) panel.add(Box.createVerticalStrut(gap));
            first = false;
            if (child instanceof JComponent) ((JComponent) child).setAlignmentX(Component.LEFT_ALIGNMENT);
            panel.add(child);
        }
        return panel;
    }
}

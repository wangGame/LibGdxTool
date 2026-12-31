package com.kw.gdx.layout.canvas;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;



import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultTreeSelectionModel;
import javax.swing.tree.TreePath;

/**
 * Let the entire row participate in selection, while keeping the disclosure arrow clickable.
 */
public final class SceneTree extends JTree {
    /** 行尾锁图标的可点击宽度（像素），渲染器与命中检测共用。 */
    public static final int LOCK_WIDTH = 28;
    private int hover = -1;
    private long selectionStart;
    private final javax.swing.Timer selectionTimer = new javax.swing.Timer(16, e -> {
        if (!isShowing() || System.nanoTime() - selectionStart >= 130_000_000L)
            ((javax.swing.Timer) e.getSource()).stop();
        repaintRow(getLeadSelectionRow());
    });
    private Predicate<TreePath> selectable = path -> true;
    private Predicate<TreePath> lockable = path -> false;
    private Predicate<TreePath> locked = path -> false;
    private Consumer<TreePath> lockAction;
    private Consumer<TreePath> visibilityAction;
    private Predicate<TreePath> visible;

    public void visibilitySupport(Predicate<TreePath> visible, Consumer<TreePath> action) {
        this.visible = visible;
        visibilityAction = action;
    }

    public SceneTree(boolean compact) {
        setOpaque(false);
        setToggleClickCount(2);
        setUI(new javax.swing.plaf.basic.BasicTreeUI() {
            @Override
            protected void installDefaults() {
                super.installDefaults();
                setLeftChildIndent(compact ? 6 : 10);
                setRightChildIndent(compact ? 7 : 10);
                setExpandedIcon(arrow(true));
                setCollapsedIcon(arrow(false));
            }

            @Override
            public Rectangle getPathBounds(JTree tree, TreePath path) {
                Rectangle r = super.getPathBounds(tree, path);
                if (r == null) return null;
                return new Rectangle(r.x, r.y, Math.max(r.width, tree.getWidth() - r.x), r.height);
            }

            @Override
            protected void paintHorizontalLine(Graphics g, JComponent c, int y, int left, int right) {
            }

            @Override
            protected void paintVerticalLine(Graphics g, JComponent c, int x, int top, int bottom) {
            }
        });
        setSelectionModel(new DefaultTreeSelectionModel() {
            @Override
            public void setSelectionPaths(TreePath[] paths) {
                TreePath[] kept = filter(paths);
                // 只点了锁定行时保持原选中不变，不清空选择
                if (paths != null && paths.length > 0 && kept.length == 0) return;
                super.setSelectionPaths(kept);
            }

            @Override
            public void addSelectionPaths(TreePath[] paths) {
                TreePath[] kept = filter(paths);
                if (kept.length > 0) super.addSelectionPaths(kept);
            }
        });
        addTreeSelectionListener(e -> {
            if (!isShowing() || e.getNewLeadSelectionPath() == null) return;
            selectionStart = System.nanoTime();
            selectionTimer.restart();
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int row = getRowForLocation(e.getX(), e.getY());
                if (row != hover) {
                    repaintRow(hover);
                    hover = row;
                    repaintRow(hover);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                repaintRow(hover);
                hover = -1;
            }
        };
        addMouseMotionListener(mouse);
        addMouseListener(mouse);
    }

    private void repaintRow(int row) {
        Rectangle bounds = row < 0 ? null : getRowBounds(row);
        if (bounds != null) repaint(0, bounds.y, getWidth(), bounds.height);
    }

    //双击节点数,居中显示
    public SceneTree(Runnable focus) {
        this(false);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) &&
                        !inLockZone(e) && getPathForLocation(e.getX(), e.getY()) != null) focus.run();
            }
        });
        setToolTipText("双击居中显示，拖到组上移入，拖到行间排序");
    }

    /** 锁定的节点不可被选中：所有选择入口（鼠标、键盘、代码）都经此过滤。 */
    private TreePath[] filter(TreePath[] paths) {
        if (paths == null) return null;
        java.util.List<TreePath> kept = new java.util.ArrayList<>(paths.length);
        for (TreePath path : paths) if (path != null && selectable.test(path)) kept.add(path);
        return kept.toArray(new TreePath[0]);
    }

    // 设置节点是否允许被选中；锁定节点由谓词判断。
    public void setSelectable(Predicate<TreePath> predicate) {
        selectable = predicate == null ? path -> true : predicate;
    }

    /** 行尾锁图标的命中与点击回调；lockable 决定哪些行显示 / 响应锁图标（根节点不锁）。 */
    public void lockSupport(Predicate<TreePath> lockable, Consumer<TreePath> action) {
        this.lockable = lockable == null ? path -> false : lockable;
        this.lockAction = action;
    }

    /** 锁图标的显示状态：true 为金色闭锁，false 为暗色开锁。 */
    public void setLocked(Predicate<TreePath> predicate) {
        this.locked = predicate == null ? path -> false : predicate;
        repaint();
    }

    /** 锁图标在行内固定占最右侧 LOCK_WIDTH 宽，绘制与点击命中共用同一区域。 */
    private Rectangle lockBounds(Rectangle rowBounds) {
        Rectangle viewport = getVisibleRect();
        int right = viewport.isEmpty() ? getWidth() : viewport.x + viewport.width;
        return new Rectangle(Math.max(0, right - LOCK_WIDTH), rowBounds.y, LOCK_WIDTH, rowBounds.height);
    }

    private TreePath lockAt(java.awt.Point point) {
        TreePath path = getPathForLocation(point.x, point.y);
        if (path == null || lockAction == null || !lockable.test(path)) return null;
        Rectangle bounds = getRowBounds(getRowForPath(path));
        if (bounds == null) return null;
        Rectangle actions = lockBounds(bounds);
        if (visibilityAction != null) {
            actions.x -= LOCK_WIDTH;
            actions.width += LOCK_WIDTH;
        }
        return actions.contains(point) ? path : null;
    }

    // 判断鼠标是否落在锁定节点的锁图标区域。
    public boolean inLockZone(MouseEvent e) {
        return lockAt(e.getPoint()) != null;
    }

    @Override
    protected void processMouseEvent(MouseEvent e) {
        if (e.getID() == MouseEvent.MOUSE_PRESSED && SwingUtilities.isLeftMouseButton(e)) {
            TreePath path = lockAt(e.getPoint());
            if (path != null) {
                if (visibilityAction != null && e.getX() < lockBounds(getPathBounds(path)).x)
                    visibilityAction.accept(path);
                else lockAction.accept(path);
                e.consume();
                return;
            }
        }
        super.processMouseEvent(e);
    }

    @Override
    // 为锁定 / 选中状态提供悬浮说明。
    public String getToolTipText(MouseEvent e) {
        TreePath path = e == null ? null : lockAt(e.getPoint());
        if (path != null) {
            if (visibilityAction != null && e.getX() < lockBounds(getPathBounds(path)).x)
                return "显示 / 隐藏节点，保存到布局，可撤销";
            return "点击锁定 / 解锁节点；锁定后画布与场景树中都不能点选它";
        }
        return super.getToolTipText(e);
    }

    private static Icon arrow(boolean expanded) {
        return new Icon() {
            public int getIconWidth() {
                return 16;
            }

            public int getIconHeight() {
                return 16;
            }

            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D pen = (Graphics2D) g.create();
                pen.translate(x + 8, y + 8);
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setColor(expanded ? MINT : DIM);
                pen.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (expanded) pen.rotate(Math.PI / 2);
                pen.drawPolyline(new int[]{-2, 2, -2}, new int[]{-4, 0, 4}, 3);
                pen.dispose();
            }
        };
    }

    @Override
    public void scrollPathToVisible(TreePath path) {
        if (isRootVisible() || path == null) {
            super.scrollPathToVisible(path);
            return;
        }
        // Long atlas names should not scroll the folder arrows out of view.
        makeVisible(path);
        Rectangle r = getPathBounds(path);
        if (r != null) scrollRectToVisible(new Rectangle(0, r.y, 1, r.height));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Rectangle clip = g.getClipBounds();
        g.setColor(PANEL);
        g.fillRect(clip.x, clip.y, clip.width, clip.height);
        for (int i = getClosestRowForLocation(0, clip.y); i >= 0 && i < getRowCount(); i++) {
            Rectangle r = getRowBounds(i);
            if (r == null || r.y >= clip.y + clip.height) break;
            if (!isRowSelected(i) && i != hover) continue;
            g.setColor(isRowSelected(i) ? ACTIVE : FIELD);
            g.fillRect(clip.x, r.y, clip.width, r.height);
            if (isRowSelected(i)) {
                g.setColor(MINT);
                float t = i == getLeadSelectionRow() && selectionTimer.isRunning()
                        ? Board.ease(System.nanoTime() - selectionStart, 130) : 1f;
                int h = Math.round((r.height - 6) * (.4f + .6f * t));
                g.fillRect(getVisibleRect().x, r.y + (r.height - h) / 2, 3, h);
            }
        }
        super.paintComponent(g);
        paintLocks(g, clip);
    }

    /** 锁图标固定画在行最右端，不再跟随节点名称长度移动。 */
    private void paintLocks(Graphics g, Rectangle clip) {
        Graphics2D pen = (Graphics2D) g.create();
        try {
            for (int i = getClosestRowForLocation(0, clip.y); i >= 0 && i < getRowCount(); i++) {
                Rectangle r = getRowBounds(i);
                if (r == null || r.y >= clip.y + clip.height) break;
                TreePath path = getPathForRow(i);
                if (path == null || lockAction == null || !lockable.test(path)) continue;
                Rectangle zone = lockBounds(r);
                // 锁区底色跟随行状态，并遮住可能延伸到这里的名称文字
                pen.setColor(isRowSelected(i) ? ACTIVE : i == hover ? FIELD : PANEL);
                pen.fillRect(zone.x, zone.y, zone.width, zone.height);
                if (visibilityAction != null) {
                    pen.fillRect(zone.x - LOCK_WIDTH, zone.y, LOCK_WIDTH, zone.height);
                    int x = zone.x - LOCK_WIDTH / 2, y = zone.y + zone.height / 2;
                    pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    boolean shown = visible.test(path);
                    pen.setColor(shown ? DIM : GOLD);
                    pen.setStroke(new BasicStroke(1.4f));
                    pen.drawOval(x - 7, y - 4, 14, 8);
                    if (shown) pen.fillOval(x - 2, y - 2, 5, 5);
                    else pen.drawLine(x - 6, y + 6, x + 6, y - 6);
                }
                paintLock(pen, zone.x + zone.width / 2, zone.y + zone.height / 2, locked.test(path));
            }
        } finally {
            pen.dispose();
        }
    }

    /** 细线挂锁：锁定时为金色闭合，未锁定时为暗色打开。 */
    private static void paintLock(Graphics2D pen, int cx, int cy, boolean isLocked) {
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setColor(isLocked ? GOLD : DIM);
        pen.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int bodyTop = cy - 1;
        // 锁梁：闭合时两侧都插入锁体；打开时右侧抬起
        pen.drawArc(cx - 4, cy - 9, 8, 9, 0, 180);
        if (isLocked) {
            pen.drawLine(cx - 4, cy - 4, cx - 4, bodyTop);
            pen.drawLine(cx + 4, cy - 4, cx + 4, bodyTop);
        } else {
            pen.drawLine(cx - 4, cy - 4, cx - 4, cy - 3);
            pen.drawLine(cx + 4, cy - 6, cx + 4, bodyTop - 1);
        }
        pen.drawRoundRect(cx - 6, bodyTop, 12, 9, 3, 3);
        if (isLocked) pen.fillOval(cx - 1, bodyTop + 3, 2, 2);
    }
}

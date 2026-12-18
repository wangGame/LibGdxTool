package com.kw.gdx.layout;

import static com.kw.gdx.layout.Style.ACTIVE;
import static com.kw.gdx.layout.Style.DIM;
import static com.kw.gdx.layout.Style.FIELD;
import static com.kw.gdx.layout.Style.MINT;
import static com.kw.gdx.layout.Style.PANEL;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.TreePath;

/**
 * Let the entire row participate in selection, while keeping the disclosure arrow clickable.
 */
final class SceneTree extends JTree {
    private int hover = -1;

    SceneTree(boolean compact) {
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
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int row = getClosestRowForLocation(e.getX(), e.getY());
                if (row != hover) {
                    hover = row;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }
        };
        addMouseMotionListener(mouse);
        addMouseListener(mouse);
    }

    //双击节点数,居中显示
    SceneTree(Runnable focus) {
        this(false);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) &&
                        getPathForLocation(e.getX(), e.getY()) != null) focus.run();
            }
        });
        setToolTipText("双击居中显示，拖到组上移入，拖到行间排序");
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
                g.fillRect(clip.x, r.y + 3, 3, r.height - 6);
            }
        }
        super.paintComponent(g);
    }
}

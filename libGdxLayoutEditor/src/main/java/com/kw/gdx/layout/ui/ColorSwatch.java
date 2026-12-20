package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.ui.Style;


import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * 颜色色块：棋盘格透明底上叠加当前颜色，外圈圆角描边。
 * 传入 click 回调即可作为按钮使用（悬停/打开高亮为 MINT），否则只做展示。
 */
public final class ColorSwatch extends JComponent {
    private int argb = 0xFFFFFFFF;
    private boolean hovered, active;
    private final Runnable click;

    public ColorSwatch(int width, int height, Runnable click) {
        this.click = click;
        setOpaque(false);
        setPreferredSize(new Dimension(width, height));
        setMinimumSize(new Dimension(width, height));
        if (click != null) {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("点击打开颜色选择器，可输入 rgba");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (isEnabled() && SwingUtilities.isLeftMouseButton(e)) click.run();
                }
            });
        }
    }

    public void setArgb(int argb) {
        if (this.argb != argb) {
            this.argb = argb;
            repaint();
        }
    }

    public int argb() {
        return argb;
    }

    public void setActive(boolean active) {
        if (this.active != active) {
            this.active = active;
            repaint();
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();
        if (w <= 1 || h <= 1) {
            g2.dispose();
            return;
        }
        Shape clip = new RoundRectangle2D.Float(.5f, .5f, w - 1f, h - 1f, 7, 7);
        Shape old = g2.getClip();
        g2.setClip(clip);
        // 棋盘格底，透出透明度
        int cell = Math.max(4, Math.min(w, h) / 4);
        g2.setColor(Style.SURFACE);
        g2.fillRect(0, 0, w, h);
        g2.setColor(Style.LINE);
        for (int y = 0; y < h; y += cell)
            for (int x = 0; x < w; x += cell)
                if (((x / cell) + (y / cell)) % 2 == 0) g2.fillRect(x, y, cell, cell);
        g2.setColor(new Color(argb, true));
        g2.fillRect(0, 0, w, h);
        if (!isEnabled()) {
            g2.setColor(new Color(Style.PANEL.getRed(), Style.PANEL.getGreen(), Style.PANEL.getBlue(), 160));
            g2.fillRect(0, 0, w, h);
        }
        g2.setClip(old);
        boolean on = isEnabled() && (hovered || active);
        g2.setColor(!isEnabled() ? Style.LINE : on ? Style.MINT : Style.LINE.brighter());
        g2.setStroke(new BasicStroke(on ? 1.6f : 1f));
        g2.draw(clip);
        g2.dispose();
    }
}

package com.kw.gdx.layout.animation;

import com.kw.gdx.besier.BseInterpolation;
import com.kw.gdx.layout.core.LayoutAnim;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

final class CurveEditor extends JComponent {
    private static final int PAD = 24;
    private final float[] points;
    private int handle = -1;

    private CurveEditor(float[] points) {
        this.points = points;
        setPreferredSize(new Dimension(360, 250));
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                double first = e.getPoint().distance(x(points[0]), y(points[1]));
                double second = e.getPoint().distance(x(points[2]), y(points[3]));
                if (Math.min(first, second) <= 14) handle = first <= second ? 0 : 2;
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (handle < 0) return;
                points[handle] = unit((e.getX() - PAD) / (float) (getWidth() - 2 * PAD));
                points[handle + 1] = unit((getHeight() - PAD - e.getY()) / (float) (getHeight() - 2 * PAD));
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) { handle = -1; }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    static String show(Component owner, String current) {
        float[] points = LayoutAnim.curvePoints(current);
        if (points == null) points = new float[]{.25f, .1f, .25f, 1};
        int result = JOptionPane.showConfirmDialog(owner, new Object[]{"拖动两个控制点调整缓动曲线", new CurveEditor(points)},
                "自定义缓动曲线", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return null;
        return "bezier:" + points[0] + "," + points[1] + "," + points[2] + "," + points[3];
    }

    private static float unit(float value) {
        return Math.round(Math.max(0, Math.min(1, value)) * 1000) / 1000f;
    }

    private int x(float value) { return PAD + Math.round(value * (getWidth() - 2 * PAD)); }
    private int y(float value) { return getHeight() - PAD - Math.round(value * (getHeight() - 2 * PAD)); }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D draw = (Graphics2D) g.create();
        draw.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        draw.setColor(new Color(35, 39, 47));
        draw.fillRect(0, 0, getWidth(), getHeight());
        draw.setColor(new Color(95, 103, 120));
        for (int i = 0; i <= 4; i++) {
            draw.drawLine(x(i / 4f), y(0), x(i / 4f), y(1));
            draw.drawLine(x(0), y(i / 4f), x(1), y(i / 4f));
        }
        draw.setColor(Color.LIGHT_GRAY);
        draw.drawLine(x(0), y(0), x(points[0]), y(points[1]));
        draw.drawLine(x(1), y(1), x(points[2]), y(points[3]));
        BseInterpolation curve = new BseInterpolation(points[0], points[1], points[2], points[3]);
        draw.setColor(new Color(119, 186, 255));
        int previousY = y(0);
        for (int i = 1; i <= 100; i++) {
            int nextY = y(i == 100 ? 1 : curve.apply(i / 100f));
            draw.drawLine(x((i - 1) / 100f), previousY, x(i / 100f), nextY);
            previousY = nextY;
        }
        for (int i = 0; i < 4; i += 2) draw.fillOval(x(points[i]) - 5, y(points[i + 1]) - 5, 10, 10);
        draw.dispose();
    }
}

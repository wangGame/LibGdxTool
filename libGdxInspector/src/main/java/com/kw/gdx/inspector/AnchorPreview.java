package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.BACK;
import static com.kw.gdx.inspector.Theme.DIM;
import static com.kw.gdx.inspector.Theme.FIELD;
import static com.kw.gdx.inspector.Theme.GOLD;
import static com.kw.gdx.inspector.Theme.smooth;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JComponent;

/**
 * Coordinates follow Scene2D, so the bottom-left corner is (0, 0).
 */
final class AnchorPreview extends JComponent {
    private static final String[][] PRESETS = {
            {"左下", "底部居中", "右下"}, {"左中", "中心", "右中"}, {"左上", "顶部居中", "右上"}
    };
    private float x, y;

    AnchorPreview() {
        setPreferredSize(new Dimension(84, 82));
        setToolTipText("左下角为 (0, 0)，右上角为 (1, 1)。金色标记表示运行时原点。");
    }

    static String description(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) return "比例未定义";
        if (x < 0 || x > 1 || y < 0 || y > 1) return "范围外";
        if (x * 2 == Math.round(x * 2) && y * 2 == Math.round(y * 2)) {
            return PRESETS[Math.round(y * 2)][Math.round(x * 2)];
        }
        return "自定义";
    }

    void update(float x, float y) {
        this.x = x;
        this.y = y;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = smooth(graphics);
        boolean valid = Float.isFinite(x) && Float.isFinite(y);
        // Fit both the actor and any external pivot, without snapping the marker to an edge.
        float left = valid ? Math.min(0, x) : 0, bottom = valid ? Math.min(0, y) : 0;
        float right = valid ? Math.max(1, x) : 1, top = valid ? Math.max(1, y) : 1;
        float scale = (Math.min(getWidth(), getHeight()) - 24f) / Math.max(right - left, top - bottom);
        int size = Math.round(scale);
        int x0 = Math.round(getWidth() / 2f - (right + left) * scale / 2);
        int y0 = Math.round(getHeight() / 2f + (top + bottom) * scale / 2);
        g.setColor(FIELD);
        g.fillRoundRect(x0, y0 - size, size, size, 5, 5);
        g.setColor(new Color(0x47556C));
        g.drawRoundRect(x0, y0 - size, size, size, 5, 5);
        g.drawLine(x0, y0 - size / 2, x0 + size, y0 - size / 2);
        g.drawLine(x0 + size / 2, y0 - size, x0 + size / 2, y0);
        g.setColor(DIM);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++)
                g.fillOval(x0 + i * size / 2 - 2, y0 - j * size / 2 - 2, 5, 5);
        }
        if (valid) {
            int px = x0 + Math.round(x * scale), py = y0 - Math.round(y * scale);
            g.setColor(BACK);
            g.fillOval(px - 8, py - 8, 16, 16);
            g.setColor(GOLD);
            g.setStroke(new BasicStroke(1.6f));
            g.drawOval(px - 7, py - 7, 14, 14);
            g.fillOval(px - 3, py - 3, 6, 6);
        }
        g.dispose();
    }
}

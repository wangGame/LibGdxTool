package com.kw.gdx.layout.canvas;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;

import com.kw.gdx.layout.canvas.Board;



import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.Polygon;
import java.util.List;

import javax.swing.JComponent;

/**
 * Photoshop 风格的标尺：水平方向画在画布上方，竖直方向画在画布左侧。
 * <p>
 * 刻度按当前缩放自适应（1/2/5 × 10ⁿ），标注世界坐标。指针处有小三角标记，
 * 参考线位置有金色手柄。从标尺按下并拖入画布可新建参考线，双击手柄删除。
 * <p>
 * 关键：刻度、手柄、指针全部使用<b>组件自身像素坐标</b>（getWidth/getHeight），
 * 与 GL 画布等长对齐，避免 HiDPI / 布局边距导致的错位。
 */
public final class Ruler extends JComponent {
    public static final int SIZE = 24;
    private static final int TARGET = 84; // 主刻度目标像素间距

    private final Board board;
    private final boolean horizontal;
    private int dragIndex = -1; // 正在从标尺拖出的参考线索引
    private boolean dragging;
    private int hover = -1; // 鼠标在本标尺上的组件像素位置，-1 表示不在标尺上

    public Ruler(Board board, boolean horizontal) {
        this.board = board;
        this.horizontal = horizontal;
        setOpaque(true);
        setBackground(PANEL);
        setFont(SMALL);
        board.addViewListener(this::repaint);
        setCursor(Cursor.getPredefinedCursor(horizontal ? Cursor.S_RESIZE_CURSOR : Cursor.E_RESIZE_CURSOR));
        installMouse();
    }

    /** 标尺必须有非零的 preferredSize，否则放在 BorderLayout 边缘会被压成 0 而看不见。 */
    @Override
    public Dimension getPreferredSize() {
        return horizontal ? new Dimension(0, SIZE) : new Dimension(SIZE, 0);
    }

    /** 组件自身长度，与画布显示尺寸一致（两者在 BorderLayout 中对称占位）。 */
    private int length() {
        return horizontal ? getWidth() : getHeight();
    }

    /** 每世界单位对应的本标尺 Swing 逻辑像素数。
     *  画布把世界映射到 GL 物理像素（board.scale），而标尺画在逻辑像素组件上。
     *  用「标尺逻辑宽度 / GL 物理宽度」换算，二者共用同一视口，任何 DPI 下都对齐。 */
    private float scale() {
        int gl = horizontal ? board.glWidth() : board.glHeight();
        int len = length();
        if (gl <= 0 || len <= 0) return board.scaleValue();
        return board.scaleValue() * len / gl;
    }

    /** 世界坐标 → 组件像素坐标。 */
    public float toPixel(float world) {
        float len = length();
        float scale = scale();
        return horizontal ? (world - board.centerX()) * scale + len / 2f
                : (board.centerY() - world) * scale + len / 2f;
    }

    /** 组件像素坐标 → 世界坐标。 */
    public float toWorld(float pixel) {
        float len = length();
        float scale = scale();
        return horizontal ? board.centerX() + (pixel - len / 2f) / scale
                : board.centerY() - (pixel - len / 2f) / scale;
    }

    /** 自适应主刻度步长。 */
    private float step() {
        float scale = scale();
        if (scale <= 0 || Float.isNaN(scale)) return 100;
        float targetWorld = TARGET / scale;
        float pow = 1;
        while (pow * 5 < targetWorld) pow *= 10;
        float[] candidates = {1f, 2f, 5f, 10f};
        for (float c : candidates) {
            if (c * pow >= targetWorld) return c * pow;
        }
        return 10f * pow;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();
        int len = length();
        float scale = scale();
        float step = step();
        float minor = step / 5f;

        g2.setClip(0, 0, w, h);
        g2.setColor(FIELD);
        g2.fillRect(0, 0, w, h);
        g2.setColor(LINE);
        if (horizontal) g2.drawLine(0, h - 1, w, h - 1);
        else g2.drawLine(w - 1, 0, w - 1, h);

        if (len > 0 && scale > 0 && !Float.isNaN(scale)) {
            float center = horizontal ? board.centerX() : board.centerY();
            float minW = center - (len / 2f) / scale;
            float maxW = center + (len / 2f) / scale;
            FontMetrics fm = g2.getFontMetrics();

            // 次刻度
            g2.setColor(LINE);
            g2.setStroke(new BasicStroke(1f));
            float firstMinor = (float) Math.ceil(minW / minor) * minor;
            for (float v = firstMinor; v <= maxW; v += minor) {
                if (Math.abs(v / step - Math.round(v / step)) < 1e-4f) continue;
                float p = Math.round(toPixel(v)) + 0.5f;
                drawTick(g2, p, w, h, 5);
            }

            // 主刻度与数字
            g2.setStroke(new BasicStroke(1f));
            float first = (float) Math.ceil(minW / step) * step;
            for (float v = first; v <= maxW; v += step) {
                float p = Math.round(toPixel(v)) + 0.5f;
                drawTick(g2, p, w, h, 11);
                g2.setColor(DIM);
                String text = format(v, step);
                if (horizontal) {
                    int tw = fm.stringWidth(text);
                    g2.drawString(text, clamp((int) p + 3, 2, w - tw - 2), fm.getAscent() + 2);
                } else {
                    // 竖排数字：沿标尺长度方向(p)居中，贴右侧绘制，文字向上读。
                    AffineTransform old = g2.getTransform();
                    int tw = fm.stringWidth(text);
                    g2.translate(w - 3, p + tw / 2f);
                    g2.rotate(-Math.PI / 2);
                    g2.drawString(text, 0, 0);
                    g2.setTransform(old);
                }
            }
        }

        drawGuideHandles(g2, w, h);
        drawPointer(g2, w, h, len);
        g2.dispose();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(Math.max(lo, hi), v));
    }

    private void drawTick(Graphics2D g2, float p, int w, int h, int size) {
        g2.setColor(LINE);
        if (horizontal) g2.drawLine((int) p, h - size, (int) p, h - 1);
        else g2.drawLine(w - size, (int) p, w - 1, (int) p);
    }

    /** 指针优先用鼠标在本标尺上的实时位置；否则把画布内 GL 鼠标位置换算到标尺逻辑坐标。 */
    private void drawPointer(Graphics2D g2, int w, int h, int len) {
        int ptr = hover;
        if (ptr < 0) {
            int mx = board.pointerX(), my = board.pointerY();
            int gl = horizontal ? board.glWidth() : board.glHeight();
            if (mx >= 0 && my >= 0 && gl > 0 && len > 0) {
                float k = len / (float) gl;
                // GL 的 y 从底部算，需翻转到 Swing 顶部原点
                ptr = Math.round(horizontal ? mx * k : (gl - my) * k);
            }
        }
        if (ptr < 0 || ptr > len) return;
        g2.setColor(MINT);
        int p = Math.round(ptr);
        if (horizontal) triangle(g2, p, h - 1, 0, -1);
        else triangle(g2, w - 1, p, -1, 0);
    }

    /** 三角指针：tip 为尖端，(dx,dy) 为朝外的展开方向。 */
    private void triangle(Graphics2D g2, int tipX, int tipY, int dx, int dy) {
        int bx = tipX + dx * 8, by = tipY + dy * 8;
        int px = -dy * 4, py = dx * 4;
        Polygon poly = new Polygon();
        poly.addPoint(tipX, tipY);
        poly.addPoint(bx + px, by + py);
        poly.addPoint(bx - px, by - py);
        g2.fillPolygon(poly);
    }

    private void drawGuideHandles(Graphics2D g2, int w, int h) {
        List<Float> guides = board.guides(horizontal ? 0 : 1);
        for (Float value : guides) {
            float p = toPixel(value);
            if (p < 0 || p > length()) continue;
            g2.setColor(GOLD);
            if (horizontal) triangle(g2, Math.round(p), h - 1, 0, -1);
            else triangle(g2, w - 1, Math.round(p), -1, 0);
        }
    }

    private static String format(float value, float step) {
        int decimals = step < 1 ? Math.min(3, (int) Math.ceil(-Math.log10(step))) : 0;
        if (decimals <= 0) return Integer.toString(Math.round(value));
        return String.format(java.util.Locale.ROOT, "%." + decimals + "f", value);
    }

    private void installMouse() {
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1) return;
                float pixel = horizontal ? e.getX() : e.getY();
                float world = toWorld(pixel);
                hover = (int) pixel;
                dragIndex = hitGuide(pixel);
                if (dragIndex < 0) {
                    board.addGuide(horizontal ? 0 : 1, world);
                    dragIndex = board.guides(horizontal ? 0 : 1).size() - 1;
                }
                dragging = true;
                repaint();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                hover = horizontal ? e.getX() : e.getY();
                if (dragging && dragIndex >= 0) {
                    board.setGuideForRuler(horizontal ? 0 : 1, dragIndex, toWorld(hover));
                }
                repaint();
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                hover = horizontal ? e.getX() : e.getY();
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragging = false;
                dragIndex = -1;
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) return;
                int idx = hitGuide(horizontal ? e.getX() : e.getY());
                if (idx >= 0) {
                    board.removeGuideForRuler(horizontal ? 0 : 1, idx);
                    repaint();
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    /** 返回点击位置命中的参考线索引，阈值 8 像素。 */
    private int hitGuide(float pixel) {
        List<Float> guides = board.guides(horizontal ? 0 : 1);
        int best = -1;
        float dist = 8f;
        for (int i = 0; i < guides.size(); i++) {
            float d = Math.abs(toPixel(guides.get(i)) - pixel);
            if (d < dist) {
                dist = d;
                best = i;
            }
        }
        return best;
    }
}

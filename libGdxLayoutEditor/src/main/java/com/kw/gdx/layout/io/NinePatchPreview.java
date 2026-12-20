package com.kw.gdx.layout.io;
import com.kw.gdx.layout.ui.Style;


import javax.swing.JComponent;
import javax.swing.JSpinner;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/**
 * 九宫格压缩的源图预览：四条辅助线标出要保留的四个角区，
 * 拖动辅助线即可调整 a / b / c / d，与编辑器九宫格对话框手感一致。
 * 直接基于 BufferedImage，不依赖 OpenGL 纹理。
 */
public final class NinePatchPreview extends JComponent {
    private final int w, h;
    private final int[] margins; // 0 左 a, 1 右 b, 2 上 c, 3 下 d
    private final BufferedImage picture;
    private final Runnable onChange;
    private int handle = -1;

    public NinePatchPreview(BufferedImage source, int[] margins, JSpinner[] inputs, Runnable onChange) {
        this.margins = margins;
        this.onChange = onChange;
        w = source.getWidth();
        h = source.getHeight();
        float zoom = Math.min(430f / w, 250f / h);
        int iw = Math.max(1, Math.round(w * zoom)), ih = Math.max(1, Math.round(h * zoom));
        picture = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, iw, ih, null);
        g.dispose();
        setPreferredSize(new Dimension(460, 280));

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int nearest = 12;
                for (int i = 0; i < 4; i++) {
                    int d = Math.abs(line(i) - (i < 2 ? e.getX() : e.getY()));
                    if (d < nearest) { nearest = d; handle = i; }
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                handle = -1;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (handle < 0) return;
                boolean horizontal = handle < 2;
                int length = horizontal ? w : h;
                int cursor = horizontal ? e.getX() - left() : e.getY() - top();
                int px = Math.round(cursor * (float) length / (horizontal ? picture.getWidth() : picture.getHeight()));
                if (handle % 2 == 1) px = length - px;
                inputs[handle].setValue(Math.max(0, Math.min(length - 1 - margins[handle ^ 1], px)));
                repaint();
                if (onChange != null) onChange.run();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
    }

    private int left() { return (getWidth() - picture.getWidth()) / 2; }
    private int top() { return (getHeight() - picture.getHeight()) / 2; }

    private int line(int i) {
        boolean horizontal = i < 2;
        int origin = horizontal ? left() : top();
        int length = horizontal ? picture.getWidth() : picture.getHeight();
        int px = Math.round(margins[i] * (float) length / (horizontal ? w : h));
        return origin + (i % 2 == 0 ? px : length - px);
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(Style.BACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.drawImage(picture, left(), top(), null);
        g.setColor(Style.DIM);
        g.drawRect(left(), top(), picture.getWidth(), picture.getHeight());

        // 半透明遮住将要丢掉的四条边与中心，只留四个角清晰可见
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(new java.awt.Color(0x10, 0x14, 0x1C, 150));
        int lx = left(), ty = top(), pw = picture.getWidth(), ph = picture.getHeight();
        int l = line(0), r = line(1), t = line(2), bm = line(3);
        g2.fillRect(l, ty, Math.max(0, r - l), Math.max(0, t - ty));
        g2.fillRect(l, bm, Math.max(0, r - l), Math.max(0, ty + ph - bm));
        g2.fillRect(lx, t, Math.max(0, l - lx), Math.max(0, bm - t));
        g2.fillRect(r, t, Math.max(0, lx + pw - r), Math.max(0, bm - t));
        g2.dispose();

        g.setColor(Style.MINT);
        g.drawLine(l, 0, l, getHeight());
        g.drawLine(r, 0, r, getHeight());
        g.setColor(Style.GOLD);
        g.drawLine(0, t, getWidth(), t);
        g.drawLine(0, bm, getWidth(), bm);

        // 四角描边，强调被保留的区域
        g.setColor(Style.MINT);
        g.drawRect(lx, ty, Math.max(0, l - lx), Math.max(0, t - ty));
        g.drawRect(r, ty, Math.max(0, lx + pw - r), Math.max(0, t - ty));
        g.drawRect(lx, bm, Math.max(0, l - lx), Math.max(0, ty + ph - bm));
        g.drawRect(r, bm, Math.max(0, lx + pw - r), Math.max(0, ty + ph - bm));
    }
}

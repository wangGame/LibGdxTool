package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.ui.Style;


import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FileTextureData;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

import javax.swing.JComponent;
import javax.swing.JSpinner;

/**
 * The four guides are expressed in texture pixels, independent of the preview zoom.
 * <p>
 * 9宫格编辑器
 */
public final class SlicePreview extends JComponent {
    private final int w, h;
    private final int[] margins;
    private final BufferedImage picture;
    //    handle	对应边距	辅助线
    //      0	    左边距	垂直线
    //      1	    右边距	垂直线
    //      2	    上边距	水平线
    //      3	    下边距	水平线
    private int handle = -1;

    public SlicePreview(TextureRegion region, int[] margins, JSpinner[] inputs) {
        this.margins = margins;
        w = region.getRegionWidth();
        h = region.getRegionHeight();
        //取最小的缩放比例,保证可以完全显示
        float zoom = Math.min(420f / w, 245f / h);
        int width = Math.max(1, Math.round(w * zoom)), height = Math.max(1, Math.round(h * zoom));
        //预览图片
        picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        setPreferredSize(new Dimension(450, 275));
        if (region.getTexture().getTextureData() instanceof FileTextureData) {
            //region
            FileTextureData file = (FileTextureData) region.getTexture().getTextureData();
            Pixmap page = new Pixmap(file.getFileHandle());
            try {
                int left = region.getRegionX(), top = region.getRegionY();
                for (int i = 0; i < width; i++)
                    for (int j = 0; j < height; j++) {
                        int x = i * w / width, y = j * h / height;
                        int rgba = page.getPixel(left + (region.isFlipX() ? -x - 1 : x), top + (region.isFlipY() ? -y - 1 : y));
                        picture.setRGB(i, j, Integer.rotateRight(rgba, 8));
                    }
            } finally {
                page.dispose();
            }
        }
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int distance = 10;
                for (int i = 0; i < 4; i++) {
                    int d = Math.abs(line(i) - (i < 2 ? e.getX() : e.getY()));
                    if (d < distance) {
                        distance = d;
                        handle = i;
                    }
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
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
    }

    private int left() {
        return (getWidth() - picture.getWidth()) / 2;
    }

    private int top() {
        return (getHeight() - picture.getHeight()) / 2;
    }

    private int line(int i) {
        boolean horizontal = i < 2;
        int origin = horizontal ? left() : top(), length = horizontal ? picture.getWidth() : picture.getHeight();
        int px = Math.round(margins[i] * (float) length / (horizontal ? w : h));
        return origin + (i % 2 == 0 ? px : length - px);
    }

    /**
     * 1.显示背景
     * 2.显示图片
     * 3.显示边框
     * 4.显示分隔线
     *
     * @param g the <code>Graphics</code> object to protect
     */
    @Override
    protected void paintComponent(Graphics g) {
        //绘制背景    显示image
        g.setColor(Style.BACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.drawImage(picture, left(), top(), null);
        g.setColor(Style.DIM);
        g.drawRect(left(), top(), picture.getWidth(), picture.getHeight());
        g.setColor(Style.MINT);
        for (int i = 0; i < 2; i++) {
            g.drawLine(line(i), 0, line(i), getHeight());
        }
        g.setColor(Style.GOLD);
        for (int i = 2; i < 4; i++) {
            g.drawLine(0, line(i), getWidth(), line(i));
        }
    }
}

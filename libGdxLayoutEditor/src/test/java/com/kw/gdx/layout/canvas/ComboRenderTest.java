package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.ui.Style;


import org.junit.Test;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

import static org.junit.Assert.*;

/** 深色主题下拉框在无 GL 环境下可正常构造与绘制。 */
public class ComboRenderTest {
    @Test public void comboPaintsWithItemsAndSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JComboBox<String> box = Style.combo();
            box.addItem("font/inter-regular.fnt");
            box.addItem("font/inter-bold.fnt");
            box.setSelectedIndex(1);
            box.setSize(220, 30);
            box.doLayout();

            // 走一遍自定义 UI 的 paintComponent / paintCurrentValueBackground / 箭头按钮绘制
            BufferedImage image = new BufferedImage(box.getWidth(), box.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            box.paint(g);
            g.dispose();

            assertTrue("下拉框应有可见像素", image.getWidth() > 0 && image.getHeight() > 0);
            assertTrue("应绘制选中项文字", hasForeground(image));
            assertEquals("font/inter-bold.fnt", box.getSelectedItem());
        });
    }

    private static boolean hasForeground(BufferedImage image) {
        int bright = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++) {
                Color c = new Color(image.getRGB(x, y), true);
                if (c.getAlpha() > 0 && c.getRed() + c.getGreen() + c.getBlue() > 360) bright++;
            }
        return bright > 0;
    }
}

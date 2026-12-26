package com.kw.gdx.layout.ui;

import org.junit.Test;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import static org.junit.Assert.*;

public class ToolRowTest {
    @Test public void shrinkingAndExpandingKeepsAllActionsReachable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JButton first = Style.button("分组"), last = Style.button("动画预览");
            ToolRow row = new ToolRow(first, Style.button("分辨率"), last);
            int full = row.getPreferredSize().width;
            for (int width : new int[]{full, full - 1, 120, 90, full + 10}) {
                row.setSize(width, 34);
                row.doLayout();
                int end = 0;
                for (Component c : row.getComponents()) {
                    if (!c.isVisible()) continue;
                    assertTrue(c.getX() >= end);
                    end = c.getX() + c.getWidth();
                    assertTrue(end <= width);
                }
                assertEquals(width >= full, last.isVisible());
                assertEquals(width < full, row.getComponent(3).isVisible());
            }
        });
    }
}

package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.ui.ColorPicker;
import com.kw.gdx.layout.ui.ColorSwatch;
import com.kw.gdx.layout.ui.PropertiesPanel;


import org.junit.Test;

import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** 颜色选择器：文本解析、面板状态、属性面板 rgba 应用与撤销（headless）。 */
public class ColorPickerTest {

    @Test
    public void parsesRgbaRgbAndHexFormats() {
        assertEquals("FF8000FF", ColorPicker.parseRgba("rgba(255, 128, 0, 255)"));
        assertEquals("FF8000FF", ColorPicker.parseRgba("RGBA(255,128,0,255)"));
        assertEquals("FF8000FF", ColorPicker.parseRgba("rgb(255, 128, 0)"));
        assertEquals("FF800080", ColorPicker.parseRgba("rgba(255,128,0,0.5)"));
        assertEquals("FF800080", ColorPicker.parseRgba("rgba(255,128,0,50%)"));
        assertEquals("FF8800FF", ColorPicker.parseRgba("#f80"));
        assertEquals("FF880088", ColorPicker.parseRgba("#f808"));
        assertEquals("FF800080", ColorPicker.parseRgba("#FF800080"));
        assertEquals("FF8000FF", ColorPicker.parseRgba("0xFF8000"));
        assertEquals("FF8000FF", ColorPicker.parseRgba("ff8000"));
        assertEquals("010203FF", ColorPicker.parseRgba("rgb(1,2,3)"));
        assertEquals("FF0000FF", ColorPicker.parseRgba("rgba(300, -5, 0, 255)"));
        assertEquals("FF8000FF", ColorPicker.parseRgba(" #FF8000 "));
    }

    @Test
    public void rejectsMalformedColorText() {
        assertNull(ColorPicker.parseRgba(null));
        assertNull(ColorPicker.parseRgba(""));
        assertNull(ColorPicker.parseRgba("   "));
        assertNull(ColorPicker.parseRgba("rgba(1,2,3)"));
        assertNull(ColorPicker.parseRgba("rgb(1,2,3,4)"));
        assertNull(ColorPicker.parseRgba("rgba(1,2,3,4,5)"));
        assertNull(ColorPicker.parseRgba("rgba(1,2,3,)"));
        assertNull(ColorPicker.parseRgba("rgba(1,2,3,4"));
        assertNull(ColorPicker.parseRgba("#12"));
        assertNull(ColorPicker.parseRgba("#12345"));
        assertNull(ColorPicker.parseRgba("abcg"));
        assertNull(ColorPicker.parseRgba("-1"));
    }

    @Test
    public void formatsRgbaAndHex() {
        int argb = 0x80FF8000;
        assertEquals("rgba(255, 128, 0, 128)", ColorPicker.formatRgba(argb));
        assertEquals("FF800080", ColorPicker.hex8(argb));
        assertEquals(argb, ColorPicker.argb("FF800080"));
    }

    @Test
    public void pickerAdoptsColorAndCommitsRgbaText() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<String> committed = new AtomicReference<>();
            ColorPicker picker = new ColorPicker("FF8000FF", committed::set);
            assertEquals(0xFFFF8000, picker.argb());

            picker.setColor("rgba(0, 128, 255, 0.5)");
            assertEquals(0x800080FF, picker.argb());

            JTextField text = textField(picker, "text");
            text.setText("rgba(10, 20, 30, 255)");
            text.postActionEvent();
            assertEquals("0A141EFF", committed.get());

            committed.set(null);
            text.setText("not-a-color");
            text.postActionEvent();
            assertNull("无效文本不应提交", committed.get());
            assertTrue("无效输入后应恢复为当前 rgba 文本", text.getText().startsWith("rgba("));
        });
    }

    @Test
    public void pickerPanelRendersWithoutError() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ColorPicker picker = new ColorPicker("FF800080", rgba -> { });
            picker.setSize(picker.getPreferredSize());
            picker.doLayout();
            BufferedImage img = new BufferedImage(picker.getWidth(), picker.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            picker.paint(g);
            g.dispose();
            int colorCount = 0;
            for (int y = 0; y < img.getHeight(); y += 7)
                for (int x = 0; x < img.getWidth(); x += 7)
                    if ((img.getRGB(x, y) >>> 24) == 0xFF && img.getRGB(x, y) != 0xFF191F2A) colorCount++;
            assertTrue("调色面板应绘制出可见控件", colorCount > 20);
        });
    }

    @Test
    public void swatchPaintsItsColor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ColorSwatch swatch = new ColorSwatch(28, 22, null);
            swatch.setArgb(0xFFFF8000);
            swatch.setSize(28, 22);
            BufferedImage img = new BufferedImage(28, 22, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            swatch.paint(g);
            g.dispose();
            assertEquals(0xFFFF8000, img.getRGB(14, 11));
        });
    }

    @Test
    public void propertiesPanelAppliesRgbaTextAndUndoRestoresColor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board = new Board(n -> {}, s -> fail(s), s -> { });
            board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
            board.scene.create();
            board.selected = board.scene.insert(board.scene.doc.root, null, null, null);
            AtomicReference<String> warning = new AtomicReference<>();
            PropertiesPanel panel = new PropertiesPanel(board, warning::set);
            board.committed = panel::refresh;
            panel.refresh();

            JTextField tint = textField(panel, "tint");
            ColorSwatch swatch = swatch(panel);
            assertEquals("#FFFFFFFF", tint.getText());

            tint.setText("rgba(255, 128, 0, 255)");
            tint.postActionEvent();
            assertEquals("FF8000FF", new Pose(board.selected, board.scene.actors.get(board.selected)).rgba);
            assertEquals(0xFFFF8000, swatch.argb());

            board.history.step(false);
            panel.refresh();
            assertEquals("FFFFFFFF", new Pose(board.selected, board.scene.actors.get(board.selected)).rgba);
            assertEquals("#FFFFFFFF", tint.getText());
            assertEquals(0xFFFFFFFF, swatch.argb());

            // 无效颜色应被拒绝且不改变节点
            tint.setText("nope");
            tint.postActionEvent();
            assertNotNull("无效颜色应给出提示", warning.get());
            assertEquals("FFFFFFFF", new Pose(board.selected, board.scene.actors.get(board.selected)).rgba);
        });
    }

    private static JTextField textField(Object owner, String name) {
        try {
            Field f = name.equals("tint")
                    ? PropertiesPanel.class.getDeclaredField(name) : ColorPicker.class.getDeclaredField(name);
            f.setAccessible(true);
            return (JTextField) f.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static ColorSwatch swatch(PropertiesPanel panel) {
        try {
            Field f = PropertiesPanel.class.getDeclaredField("swatch");
            f.setAccessible(true);
            return (ColorSwatch) f.get(panel);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}

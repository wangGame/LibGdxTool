package com.kw.gdx.layout.io;
import com.kw.gdx.layout.io.NinePatchShrink;


import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/** 九宫格压缩导出测试：四角像素拼合、透明保留、参数校验与描述 JSON。 */
public class NinePatchShrinkTest {

    /** 造一张每个像素颜色编码了坐标的图，便于精确核对取的是哪一块。 */
    private static BufferedImage coded(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                img.setRGB(x, y, (x + 1) | ((y + 1) << 8) | 0xFF000000);
        return img;
    }

    @Test
    public void assemblesFourCornersIntoCompactImage() {
        // 100×80 原图，a=10 b=20 c=15 d=5 -> 输出 30×20
        BufferedImage src = coded(100, 80);
        NinePatchShrink.Result r = NinePatchShrink.shrink(src, 10, 20, 15, 5);
        assertEquals(30, r.width());
        assertEquals(20, r.height());

        // 左上 [0,10)×[0,15)
        assertEquals(src.getRGB(0, 0), r.image.getRGB(0, 0));
        assertEquals(src.getRGB(9, 14), r.image.getRGB(9, 14));
        // 右上 [80,100)×[0,15) -> 输出 x=10..29
        assertEquals(src.getRGB(80, 0), r.image.getRGB(10, 0));
        assertEquals(src.getRGB(99, 14), r.image.getRGB(29, 14));
        // 左下 [0,10)×[75,80) -> 输出 y=15..19
        assertEquals(src.getRGB(0, 75), r.image.getRGB(0, 15));
        assertEquals(src.getRGB(9, 79), r.image.getRGB(9, 19));
        // 右下 [80,100)×[75,80)
        assertEquals(src.getRGB(80, 75), r.image.getRGB(10, 15));
        assertEquals(src.getRGB(99, 79), r.image.getRGB(29, 19));
        // 源图未被改动
        assertEquals(coded(100, 80).getRGB(50, 40), src.getRGB(50, 40));
    }

    @Test
    public void preservesAlphaChannel() {
        BufferedImage src = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        src.setRGB(0, 0, 0x00000000);                  // 左上全透明
        src.setRGB(39, 39, 0x80FF0000);                // 右下半透明红
        NinePatchShrink.Result r = NinePatchShrink.shrink(src, 4, 4, 4, 4);
        assertEquals(0x00000000, r.image.getRGB(0, 0));
        assertEquals(0x80FF0000, r.image.getRGB(7, 7));
    }

    @Test
    public void rejectsInvalidMargins() {
        BufferedImage src = coded(20, 20);
        assertThrows(IllegalArgumentException.class, () -> NinePatchShrink.shrink(src, -1, 2, 2, 2));
        // 左右之和 >= 宽
        assertThrows(IllegalArgumentException.class, () -> NinePatchShrink.shrink(src, 10, 10, 2, 2));
        // 上下之和 >= 高
        assertThrows(IllegalArgumentException.class, () -> NinePatchShrink.shrink(src, 2, 2, 10, 10));
    }

    @Test
    public void descriptorHasCocosScale9Fields() throws Exception {
        BufferedImage src = coded(100, 80);
        NinePatchShrink.Result r = NinePatchShrink.shrink(src, 10, 20, 15, 5);
        String json = r.descriptor("button_9.png");
        assertTrue(json.contains("\"Scale9Enable\": true"));
        assertTrue(json.contains("\"Scale9OriginX\": 10"));
        assertTrue(json.contains("\"Scale9OriginY\": 15"));
        assertTrue(json.contains("\"Scale9Width\": 20"));
        assertTrue(json.contains("\"Scale9Height\": 5"));
        assertTrue(json.contains("\"Image\": \"button_9.png\""));
        assertTrue(json.contains("\"X\": 100") && json.contains("\"Y\": 80"));
        com.badlogic.gdx.utils.JsonValue parsed = new com.badlogic.gdx.utils.JsonReader().parse(json);
        assertTrue(parsed.getBoolean("Scale9Enable"));
        assertEquals(10, parsed.getInt("Scale9OriginX"));
        assertEquals(80, parsed.get("Source").getInt("Y"));
    }

    @Test
    public void writeProducesPngAndJson() throws Exception {
        Path dir = Files.createTempDirectory("ninepatch-shrink-test");
        BufferedImage src = coded(100, 80);
        NinePatchShrink.Result r = NinePatchShrink.shrink(src, 10, 20, 15, 5);
        Path png = dir.resolve("button_9.png"), json = dir.resolve("button_9.json");
        NinePatchShrink.write(r, png, json);

        assertTrue(Files.isRegularFile(png));
        assertTrue(Files.isRegularFile(json));
        BufferedImage written = ImageIO.read(png.toFile());
        assertEquals(30, written.getWidth());
        assertEquals(20, written.getHeight());
        assertEquals(src.getRGB(99, 79), written.getRGB(29, 19));
        String text = new String(Files.readAllBytes(json), StandardCharsets.UTF_8);
        assertTrue(text.contains("Scale9Enable"));
    }

    @Test
    public void onePixelCornersWork() {
        BufferedImage src = coded(3, 3);
        NinePatchShrink.Result r = NinePatchShrink.shrink(src, 1, 1, 1, 1);
        assertEquals(2, r.width());
        assertEquals(2, r.height());
        assertEquals(src.getRGB(0, 0), r.image.getRGB(0, 0));
        assertEquals(src.getRGB(2, 2), r.image.getRGB(1, 1));
    }
}

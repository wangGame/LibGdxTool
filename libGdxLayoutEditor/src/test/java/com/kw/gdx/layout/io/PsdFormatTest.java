package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.io.PsdFormat;



import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.Assert.*;

/** PSD -> Cocos 布局转换测试。真实 PSD 用 Assume 跳过（可移植）。 */
public class PsdFormatTest {
    private static final Path PSD_DIR = Paths.get("D:/java/pssd");

    @Test
    public void detectsPsdExtension() {
        assertTrue(PsdFormat.isPsd(PSD_DIR.resolve("a.psd")));
        assertTrue(PsdFormat.isPsd(PSD_DIR.resolve("a.PSD")));
        assertFalse(PsdFormat.isPsd(PSD_DIR.resolve("a.png")));
        assertFalse(PsdFormat.isPsd(PSD_DIR.resolve("a.psd.json")));
    }

    /** 父容器左上角 (px,py)、高度 ph 下，画布图层边界 -> Cocos 锚点位置。 */
    @Test
    public void anchorPositionFlipsYAndAppliesAnchor() {
        // 图层在画布 (left=10, top=20, w=30, h=40)，画布高 100 锚点(0.5,0.5)
        // 左下 = (10, 100-20-40=40)，锚点 = (10+15, 40+20) = (25, 60)
        float[] p = PsdFormat.anchorPosition(10, 20, 30, 40, 0, 0, 100, .5f, .5f);
        assertEquals(25f, p[0], .001f);
        assertEquals(60f, p[1], .001f);

        // 锚点 (0,0) 时就是左下角
        float[] q = PsdFormat.anchorPosition(10, 20, 30, 40, 0, 0, 100, 0, 0);
        assertEquals(10f, q[0], .001f);
        assertEquals(40f, q[1], .001f);
    }

    /** 嵌套 Group：子图层坐标相对父容器左上角。 */
    @Test
    public void anchorPositionHandlesNestedParent() {
        // 父 Group 在画布 (100, 50) 高度 60；子图层画布 (120, 60, 20, 20)
        // 相对父左下 = (120-100=20, 60-(60+20-50)=30)，锚点(.5,.5) = (30, 40)
        float[] p = PsdFormat.anchorPosition(120, 60, 20, 20, 100, 50, 60, .5f, .5f);
        assertEquals(30f, p[0], .001f);
        assertEquals(40f, p[1], .001f);
    }

    @Test
    public void convertsRealPsdIntoReadableLayoutAndPngs() throws Exception {
        Path source = PSD_DIR.resolve("1_2_3_reset.psd");
        org.junit.Assume.assumeTrue(Files.isRegularFile(source));

        // 复制到隔离临时目录，避免污染用户的 PSD 目录
        Path sandbox = Files.createTempDirectory("psd-format-test");
        Path local = sandbox.resolve(source.getFileName());
        Files.copy(source, local);

        PsdFormat.Result result = PsdFormat.convert(local, true);
        assertTrue(Files.isRegularFile(result.json));
        assertTrue(Files.isDirectory(result.images));

        long pngs = Files.list(result.images).filter(p -> p.toString().toLowerCase().endsWith(".png")).count();
        assertEquals(result.imagesWritten, pngs);
        assertTrue("应导出多个图层", pngs >= 5);
        assertTrue("应包含文本图层导出的图片", pngs >= 8);

        LayoutDocument doc = LayoutDocument.read(result.json);
        assertEquals(1080f, doc.width, .01f);
        assertEquals(1920f, doc.height, .01f);
        assertFalse("根节点应有图层", doc.root.children.isEmpty());
        assertTrue("应保留顶层文件夹为 Group",
                doc.root.children.stream().anyMatch(n -> "Group".equals(n.kind())));

        // 锚点必须用 ScaleX/ScaleY（Cocos 约定）；Position/Size 用 X/Y
        LayoutDocument.Node group = doc.root.children.stream()
                .filter(n -> "Group".equals(n.kind())).findFirst().orElse(null);
        assertNotNull(group);
        assertNotNull("Group 锚点应有 ScaleX", group.data.get("AnchorPoint").get("ScaleX"));
        assertNotNull("Group 锚点应有 ScaleY", group.data.get("AnchorPoint").get("ScaleY"));
        assertNotNull("Group 位置应有 X", group.data.get("Position").get("X"));

        // 进入 Group 找一个图片节点，校验 FileData 路径与锚点字段
        LayoutDocument.Node sprite = group.children.stream()
                .filter(n -> "Image".equals(n.kind())).findFirst().orElse(null);
        assertNotNull("Group 内应有图片节点", sprite);
        assertNotNull(sprite.data.get("AnchorPoint").get("ScaleX"));
        String path = sprite.data.get("FileData").getString("Path", "");
        assertTrue("图片路径应在主名子目录下: " + path, path.startsWith("1_2_3_reset/"));
        assertTrue("图片路径应以 PNG 结尾: " + path, path.endsWith(".png"));
    }

    /** 图层不透明度必须烘焙进 PNG，半透明黑色遮罩不再变成全黑盖住下方图层。 */
    @Test
    public void bakesLayerOpacityIntoPng() throws Exception {
        Path source = PSD_DIR.resolve("1_2_3_reset.psd");
        org.junit.Assume.assumeTrue(Files.isRegularFile(source));
        Path sandbox = Files.createTempDirectory("psd-opacity-test");
        Path local = sandbox.resolve(source.getFileName());
        Files.copy(source, local);

        PsdFormat.Result result = PsdFormat.convert(local, true);
        Path maskPng = result.images.resolve("mask.png");
        assertTrue("应导出 mask 图层", Files.isRegularFile(maskPng));
        java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(maskPng.toFile());
        if (image.getType() != java.awt.image.BufferedImage.TYPE_INT_ARGB) {
            java.awt.image.BufferedImage argb = new java.awt.image.BufferedImage(
                    image.getWidth(), image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            argb.createGraphics().drawImage(image, 0, 0, null);
            image = argb;
        }
        int maxAlpha = 0;
        int[] pixels = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int p : pixels) maxAlpha = Math.max(maxAlpha, (p >>> 24) & 0xff);
        assertEquals("PSD 里 mask 图层不透明度为 191（75%），PNG 不应是 255",
                191, maxAlpha);
    }

    @Test
    public void applyOpacityScalesAlphaChannel() {
        java.awt.image.BufferedImage src = new java.awt.image.BufferedImage(
                2, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        src.setRGB(0, 0, 0xff336699);
        src.setRGB(1, 0, 0x00336699);
        java.awt.image.BufferedImage out = PsdFormat.applyOpacity(src, 0.5f);
        assertEquals(128, (out.getRGB(0, 0) >>> 24) & 0xff);
        assertEquals(0, (out.getRGB(1, 0) >>> 24) & 0xff);
        assertEquals(0x336699, out.getRGB(0, 0) & 0xffffff);
    }

    /** 批量导入：目录内所有 PSD 都能原地转换出可打开的布局。 */
    @Test
    public void convertsEveryPsdInDirectory() throws Exception {
        org.junit.Assume.assumeTrue(Files.isDirectory(PSD_DIR));
        List<Path> psds;
        try (java.util.stream.Stream<Path> s = Files.list(PSD_DIR)) {
            psds = s.filter(Files::isRegularFile).filter(PsdFormat::isPsd)
                    .sorted().collect(java.util.stream.Collectors.toList());
        }
        org.junit.Assume.assumeFalse(psds.isEmpty());

        Path sandbox = Files.createTempDirectory("psd-batch-test");
        int converted = 0;
        for (Path source : psds) {
            Path local = sandbox.resolve(source.getFileName());
            Files.copy(source, local);
            try {
                PsdFormat.Result r = PsdFormat.convert(local, true);
                LayoutDocument doc = LayoutDocument.read(r.json);
                assertEquals(1080f, doc.width, .01f);
                assertEquals(1920f, doc.height, .01f);
                assertTrue("图片目录应有 PNG: " + local, r.imagesWritten > 0);
                converted++;
            } catch (Exception e) {
                fail("转换失败 " + source.getFileName() + "：" + e.getMessage());
            }
        }
        assertEquals("应转换全部 PSD", psds.size(), converted);
    }

    @Test
    public void parsesLayerTreeWithTextAndPictures() throws Exception {
        Path source = PSD_DIR.resolve("9_3_1_allfives1.psd");
        org.junit.Assume.assumeTrue(Files.isRegularFile(source));
        List<String> names = PsdFormat.layerNames(source);
        assertFalse(names.isEmpty());
        assertTrue(names.stream().anyMatch(n -> n.startsWith("F/"))); // 文件夹
        assertTrue(names.stream().anyMatch(n -> n.startsWith("T/"))); // 文本
        assertTrue(names.stream().anyMatch(n -> n.startsWith("P/"))); // 图片
    }
}

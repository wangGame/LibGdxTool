package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.io.SlicedImportFormat;


import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/** Photoshop 切图产物 -> 编辑器布局 JSON 的转换测试。 */
public class SlicedImportFormatTest {

    private static void png(Path dir, String name, int w, int h) throws Exception {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        assertTrue(ImageIO.write(image, "png", dir.resolve(name + ".png").toFile()));
    }

    private static Path skeleton(Path dir, String json) throws Exception {
        return skeleton(dir, "page.json", json);
    }

    private static Path skeleton(Path dir, String name, String json) throws Exception {
        Path file = dir.resolve(name);
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static final String JSON =
        "{\"skeleton\":{\"images\":\"\",\"width\":1080,\"height\":1920},"
        + "\"slots\":[{\"name\":\"bg\",\"attachment\":\"bg\"},{\"name\":\"mask\",\"attachment\":\"mask\"}],"
        + "\"skins\":{\"default\":{"
        + "\"bg\":{\"bg\":{\"x\":540,\"y\":960,\"width\":1080,\"height\":1920}},"
        + "\"mask\":{\"mask\":{\"x\":123.5,\"y\":456.5,\"width\":64,\"height\":32}}}}}";

    @Test
    public void convertsSlicedPngsIntoReadableLayoutKeepingOrderAndCoordinates() throws Exception {
        Path dir = Files.createTempDirectory("sliced-format-test");
        png(dir, "bg", 1080, 1920);
        png(dir, "mask", 64, 32);
        Path source = skeleton(dir, JSON);

        assertTrue(SlicedImportFormat.isSlicedJson(source));
        SlicedImportFormat.Result result = SlicedImportFormat.convert(source);
        assertEquals(2, result.nodes);
        assertTrue(result.missing.isEmpty());
        assertEquals("page.layout.json", result.json.getFileName().toString());

        LayoutDocument doc = LayoutDocument.read(result.json);
        assertEquals(1080f, doc.width, .01f);
        assertEquals(1920f, doc.height, .01f);
        assertEquals(2, doc.root.children.size());
        assertEquals("bg", doc.root.children.get(0).name);
        assertEquals("mask", doc.root.children.get(1).name);

        JsonValue mask = doc.root.children.get(1).data;
        assertEquals("SpriteObjectData", mask.getString("ctype", ""));
        assertEquals(123.5f, mask.get("Position").getFloat("X", 0), .01f);
        assertEquals(456.5f, mask.get("Position").getFloat("Y", 0), .01f);
        assertEquals(64f, mask.get("Size").getFloat("X", 0), .01f);
        assertEquals(.5f, mask.get("AnchorPoint").getFloat("ScaleX", 0), .01f);
        assertEquals("mask.png", mask.get("FileData").getString("Path", ""));
        assertTrue("原始切图 JSON 不应被覆盖", Files.isRegularFile(source));
    }

    @Test
    public void derivesCanvasSizeFromImagesWhenScriptDidNotWriteIt() throws Exception {
        Path dir = Files.createTempDirectory("sliced-legacy-test");
        png(dir, "bg", 1080, 1920);
        Path source = skeleton(dir, JSON.replace("\"width\":1080,\"height\":1920,", ""));

        SlicedImportFormat.Result result = SlicedImportFormat.convert(source);
        LayoutDocument doc = LayoutDocument.read(result.json);
        assertEquals(1080f, doc.width, .01f);
        assertEquals(1920f, doc.height, .01f);
    }

    @Test
    public void skipsAttachmentsWithoutPngAndReportsThem() throws Exception {
        Path dir = Files.createTempDirectory("sliced-missing-test");
        png(dir, "bg", 1080, 1920);
        Path source = skeleton(dir, JSON);

        SlicedImportFormat.Result result = SlicedImportFormat.convert(source);
        assertEquals(1, result.nodes);
        assertEquals(1, result.missing.size());
        assertEquals("mask.png", result.missing.get(0));
        LayoutDocument doc = LayoutDocument.read(result.json);
        assertEquals(1, doc.root.children.size());
    }

    @Test
    public void readsPngsFromPsdNamedFolderBesideJson() throws Exception {
        // 新脚本结构：JSON 在 PSD 所在目录外层，PNG 放在与 PSD 同名的子目录。
        Path root = Files.createTempDirectory("sliced-outside-test");
        Path images = Files.createDirectory(root.resolve("1_2_3_reset"));
        png(images, "bg", 1080, 1920);
        png(images, "mask", 64, 32);
        Path source = skeleton(root, "1_2_3_reset.json",
            JSON.replace("\"images\":\"\"", "\"images\":\"1_2_3_reset/\""));

        SlicedImportFormat.Result result = SlicedImportFormat.convert(source);
        assertEquals(2, result.nodes);
        assertTrue(result.missing.isEmpty());
        assertEquals("1_2_3_reset.layout.json", result.json.getFileName().toString());
        assertEquals(root.resolve("1_2_3_reset.layout.json"), result.json);

        LayoutDocument doc = LayoutDocument.read(result.json);
        assertEquals(2, doc.root.children.size());
        assertEquals("1_2_3_reset/mask.png",
            doc.root.children.get(1).data.get("FileData").getString("Path", ""));
        assertTrue(Files.isRegularFile(result.json.resolveSibling("1_2_3_reset/mask.png")));
        assertTrue("原始切图 JSON 应留在外层", Files.isRegularFile(root.resolve("1_2_3_reset.json")));
    }

    @Test
    public void stillReadsLegacyImagesSubfolder() throws Exception {
        // 兼容老结构：JSON 在 <PSD 名>/ 内、PNG 在其 images/ 子目录。
        Path root = Files.createTempDirectory("sliced-legacy-folder-test");
        Path dir = Files.createDirectory(root.resolve("old_psd"));
        Path images = Files.createDirectory(dir.resolve("images"));
        png(images, "bg", 1080, 1920);
        Path source = skeleton(dir, "old_psd.json",
            JSON.replace("\"images\":\"\"", "\"images\":\"images/\""));

        SlicedImportFormat.Result result = SlicedImportFormat.convert(source);
        assertEquals(1, result.nodes);
        assertEquals("images/bg.png",
            LayoutDocument.read(result.json).root.children.get(0).data
                    .get("FileData").getString("Path", ""));
    }

    @Test
    public void ignoresNonSlicedJson() throws Exception {
        Path dir = Files.createTempDirectory("sliced-detect-test");
        Path other = dir.resolve("layout.json");
        Files.write(other, "{\"Content\":{\"Content\":{}}}".getBytes(StandardCharsets.UTF_8));
        assertFalse(SlicedImportFormat.isSlicedJson(other));
    }
}

package com.kw.gdx.layout.io;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.io.FinalExport;


import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 完成导出：只复制布局与布局实际用到的资源；合图整张带走。 */
public class FinalExportTest {

    private static void png(Path file) throws Exception {
        Files.createDirectories(file.getParent());
        assertTrue(ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", file.toFile()));
    }

    private static void layout(Path file, String extraChild) throws Exception {
        Files.createDirectories(file.getParent());
        String json = "{\"Name\":\"page\",\"Type\":\"Scene\",\"Version\":\"3.10.0.0\",\"Content\":{\"Content\":{"
                + "\"ctype\":\"GameFileData\",\"UsedResources\":[\"../images/bg.png\"],"
                + "\"Animation\":{\"Duration\":0,\"Speed\":1,\"Timelines\":[],\"ctype\":\"TimelineActionData\"},"
                + "\"AnimationList\":[],"
                + "\"ObjectData\":{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Root\",\"Size\":{\"X\":1080,\"Y\":1920},"
                + "\"Children\":[{\"ctype\":\"SpriteObjectData\",\"Name\":\"bg\","
                + "\"FileData\":{\"Type\":\"Normal\",\"Path\":\"../images/bg.png\",\"Plist\":\"\"},"
                + "\"Size\":{\"X\":16,\"Y\":16},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":8,\"Y\":8}}" + extraChild + "]}}}}";
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void previewReportsConflictsMissingPagesAndBrokenLayoutsWithoutWriting() throws Exception {
        Path root = Files.createTempDirectory("layout-preview");
        Path out = Files.createTempDirectory("layout-preview-out");
        Path good = root.resolve("cocos/page.json"), bad = root.resolve("broken.json");
        Path bg = root.resolve("images/bg.png");
        png(bg);
        Path manifest = Files.createDirectories(root.resolve("atlas")).resolve("ui.atlas.json");
        AtlasManifest.create(manifest);
        Files.delete(manifest.resolveSibling("ui.png"));
        layout(good, ",{\"Name\":\"icon\",\"FileData\":{\"Path\":\"icon\",\"Plist\":\"../atlas/ui.atlas.json\"}}");
        Files.write(bad, new byte[0]);
        Path existing = Files.createDirectories(out.resolve("images")).resolve("bg.png");
        Files.write(existing, new byte[]{42});
        Path external = out.resolve("external.json");
        layout(external, "");
        FinalExport.Plan plan = FinalExport.plan(java.util.Arrays.asList(good,bad,external), root, out);
        assertTrue(plan.overwrite.contains(root.relativize(bg).toString()));
        assertTrue(plan.missing.stream().anyMatch(s -> s.contains("ui.png")));
        assertTrue(plan.missing.stream().anyMatch(s -> s.contains("broken.json")));
        assertTrue(plan.missing.stream().anyMatch(s -> s.contains("external.json")));
        assertFalse(Files.exists(out.resolve("cocos")));
        assertTrue(Files.size(existing) == 1);
        FinalExport.Result result = plan.write();
        assertTrue(result.layouts == 1);
        assertTrue(Files.size(existing) == Files.size(bg));
        assertFalse(Files.exists(out.resolve("broken.json")));
    }

    @Test
    public void exportsLayoutsUsedImagesAndWholeAtlasButNotUnusedFiles() throws Exception {
        Path root = Files.createTempDirectory("final-export");
        Path images = Files.createDirectories(root.resolve("images"));
        png(images.resolve("bg.png"));
        png(images.resolve("icon.png"));
        png(images.resolve("unused.png"));

        Path manifest = root.resolve("atlas/ui.atlas.json");
        Files.createDirectories(manifest.getParent());
        AtlasManifest.create(manifest);
        AtlasManifest.add(manifest, images.resolve("icon.png"), root);

        String atlasChild = ",{\"ctype\":\"SpriteObjectData\",\"Name\":\"icon\","
                + "\"FileData\":{\"Type\":\"Normal\",\"Path\":\"icon\",\"Plist\":\"../atlas/ui.atlas.json\"},"
                + "\"Size\":{\"X\":16,\"Y\":16},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":24,\"Y\":24}}";
        layout(root.resolve("cocos/page.json"), atlasChild);
        layout(root.resolve("cocos/other.json"), "");

        Path out = Files.createTempDirectory("final-export-out");
        AssetIndex index = new AssetIndex(root);
        FinalExport.Result result = FinalExport.export(index, out);

        Path single = Files.createTempDirectory("single-json");
        FinalExport.Plan plan = FinalExport.plan(java.util.Collections.singletonList(
                root.resolve("cocos/other.json")), root, single);
        assertTrue(plan.write().layouts == 1);
        assertTrue(Files.exists(single.resolve("cocos/other.json")));
        assertTrue(Files.exists(single.resolve("images/bg.png")));
        assertFalse(Files.exists(single.resolve("cocos/page.json")));
        assertFalse(Files.exists(single.resolve("atlas/ui.png")));

        Path csd = Files.createTempDirectory("csd-assets");
        CsdFormat.ExportResult batch = CsdFormat.exportAll(root, index.layouts, csd, false);
        assertTrue(batch.errors.toString(), batch.errors.isEmpty());
        assertTrue(batch.resources == 3);
        String xml = new String(Files.readAllBytes(csd.resolve("cocos/page.csd")), StandardCharsets.UTF_8);
        assertTrue(xml.contains("images/bg.png") && !xml.contains("../images"));
        assertTrue(xml.contains("images/icon.png") && !xml.contains("ui.plist"));
        assertTrue(Files.isRegularFile(csd.resolve("images/icon.png")));
        assertTrue(Files.readString(csd.resolve("atlas/ui.csi")).contains("Path=\"images/icon.png\""));
        assertFalse(Files.exists(csd.resolve("atlas/ui.png")));
        assertFalse(Files.exists(csd.resolve("images/unused.png")));
        Files.delete(csd.resolve("images/bg.png"));
        CsdFormat.ExportResult retry = CsdFormat.exportAll(root, index.layouts, csd, false);
        assertTrue(retry.skipped == batch.written && retry.resources == 1);
        assertTrue(Files.isRegularFile(csd.resolve("images/bg.png")));

        assertTrue(result.layouts >= 2);
        assertTrue(result.missing.isEmpty());
        assertTrue(Files.isRegularFile(out.resolve("cocos/page.json")));
        assertTrue(Files.isRegularFile(out.resolve("cocos/other.json")));
        assertTrue(Files.isRegularFile(out.resolve("images/bg.png")));
        assertTrue(Files.isRegularFile(out.resolve("atlas/ui.atlas.json")));
        assertTrue(Files.isRegularFile(out.resolve("atlas/ui.plist")));
        assertTrue(Files.isRegularFile(out.resolve("atlas/ui.png")));
        assertFalse("未引用的图片不应导出", Files.exists(out.resolve("images/unused.png")));
        assertFalse("合图源单图不应单独导出", Files.exists(out.resolve("images/icon.png")));
    }
}

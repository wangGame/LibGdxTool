package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class TextureBatchTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void stageOfflinePageWithUndoAndExactAtlasIdentity() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path dir = Files.createDirectories(root.resolve("cocos/sub"));
        Path file = dir.resolve("panel.json");
        LayoutDocument doc = LayoutDocument.blank();
        for (String ref : Arrays.asList("../../a/a.png", "../../a/a.png", "../../b/a.png", "../../a/a.fnt"))
            doc.insert(doc.root, "item", ref, "", 12, 25, 60, 45);
        doc.insert(doc.root, "item", "a.png", "../../b/ui.plist", 21, 15, 44, 50);
        new LayoutFile(doc, dir).save(file, false);
        byte[] original = Files.readAllBytes(file);
        Art from = art(root.resolve("a/a.png"), null), to = art(root.resolve("a/ui.plist"), "a");
        TextureBatch batch = new TextureBatch(root, null, LayoutDocument.read(file), from);
        assertEquals(2, batch.nodes.size());
        Board board = new Board(n -> {}, s -> fail(s), s -> {});
        LayoutTab tab = batch.apply(to, board, s -> fail(s));
        try {
            assertTrue(tab.dirty());
            assertNull(tab.page.scene.root);
            assertArrayEquals(original, Files.readAllBytes(file));
            assertEquals(2, new TextureBatch(root, tab, null, to).nodes.size());
            Node first = batch.nodes.get(0);
            assertEquals("a/ui.plist", first.data.get("FileData").getString("Plist"));
            assertEquals(60, first.data.get("Size").getInt("X"));
            tab.page.history.step(false);
            assertFalse(tab.dirty());
            assertEquals(2, new TextureBatch(root, tab, null, from).nodes.size());
            tab.page.history.step(true);
            tab.locked.add(first);
            TextureBatch back = new TextureBatch(root, tab, null, to);
            assertEquals(1, back.nodes.size());
            assertEquals(1, back.locked);
            tab.file.save(file, true);
            JsonValue used = LayoutDocument.read(file).json.get("Content").get("Content").get("UsedResources");
            assertTrue(Arrays.asList(used.asStringArray()).contains("a/ui.plist"));
            assertFalse(Arrays.asList(used.asStringArray()).contains("a/a.png"));
        } finally { tab.drafts.shutdown(); }
    }

    @Test public void ninePatchBoundsAreCheckedBeforeAnyMutation() throws Exception {
        Path root = temp.newFolder().toPath(), file = root.resolve("test.json");
        LayoutDocument doc = LayoutDocument.blank();
        Node n = doc.insert(doc.root, "button", "a.png", "", 0, 0, 12, 12);
        n.data.addChild("Scale9Enable", new JsonValue(true));
        n.data.addChild("Scale9Width", new JsonValue(20));
        new LayoutFile(doc, root).save(file, false);
        TextureBatch batch = new TextureBatch(root, null, LayoutDocument.read(file), art(root.resolve("a.png"), null));
        try {
            batch.validate(10, 10);
            fail();
        } catch (IllegalArgumentException expected) { }
        assertEquals("a.png", batch.nodes.get(0).data.get("FileData").getString("Path"));
    }

    @Test public void atlasUsesExactPathsAndSwitchesMultipleFramesInOneUndo() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path dir = Files.createDirectories(root.resolve("cocos/sub"));
        Path art = Files.createDirectories(root.resolve("buttons"));
        Path png = art.resolve("yes.png"), jpg = art.resolve("yes.jpg");
        BufferedImage image = new BufferedImage(20, 14, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(image, "png", png.toFile());
        ImageIO.write(image, "jpg", jpg.toFile());
        Path manifest = AtlasManifest.destination(dir, "panel");
        AtlasManifest.create(manifest);
        List<AtlasManifest.AddResult> added = AtlasManifest.addAll(manifest, Arrays.asList(png, jpg, png), root);
        assertTrue(added.get(0).added && added.get(1).added);
        assertFalse(added.get(2).added);
        assertEquals(2, added.get(0).atlas.entries.size());
        assertFalse(AtlasManifest.add(manifest, jpg, root).added);
        Map<Path, Art> links = TextureBatch.atlasSources(root, manifest);
        assertEquals("buttons/yes", links.get(png).region);
        assertEquals("buttons/yes_2", links.get(jpg).region);
        Path file = dir.resolve("page.json");
        LayoutDocument doc = LayoutDocument.blank();
        Node nine = doc.insert(doc.root, "nine", "../../buttons/yes.png", "", 32, 40, 99, 54);
        nine.data.addChild("Scale9Enable", new JsonValue(true));
        nine.data.addChild("Scale9Width", new JsonValue(10));
        doc.insert(doc.root, "button", "../../buttons/yes.jpg", "", 10, 30, 70, 50);
        doc.insert(doc.root, "other", "../../icons/yes.png", "", 32, 40, 50, 50);
        doc.insert(doc.root, "old", "buttons/yes.png", "old.plist", 32, 40, 50, 50);
        // 模拟旧布局相对于 JSON 的路径格式。
        Files.write(file, doc.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        byte[] original = Files.readAllBytes(file);
        TextureBatch row = new TextureBatch(root, null, LayoutDocument.read(file), null, links);
        assertEquals(2, row.nodes.size());
        row.validateAtlas();
        Board board = new Board(n -> {}, s -> fail(s), s -> {});
        LayoutTab tab = row.apply(null, board, s -> fail(s));
        try {
            assertEquals(0, new TextureBatch(root, tab, null, null, links).nodes.size());
            assertArrayEquals(original, Files.readAllBytes(file));
            assertEquals("panel.plist", row.nodes.get(0).data.get("FileData").getString("Plist"));
            assertEquals("buttons/yes_2.png", row.nodes.get(1).data.get("FileData").getString("Path"));
            tab.page.history.step(false);
            assertFalse(tab.dirty());
            assertEquals(2, new TextureBatch(root, tab, null, null, links).nodes.size());
            tab.page.history.step(true);
            tab.file.save(file, true);
            LayoutDocument saved = LayoutDocument.read(file);
            JsonValue data = saved.root.children.get(0).data;
            assertEquals(10, data.getInt("Scale9Width"));
            assertEquals(99, data.get("Size").getInt("X"));
            assertEquals("PlistSubImage", data.get("FileData").getString("Type"));
            assertEquals("cocos/sub/panel.plist", data.get("FileData").getString("Plist"));
            assertEquals("icons/yes.png", saved.root.children.get(2).resource());
            assertTrue(Files.exists(jpg) && Files.exists(png));
            List<String> used = Arrays.asList(saved.json.get("Content").get("Content")
                    .get("UsedResources").asStringArray());
            assertTrue(used.contains("cocos/sub/panel.plist"));
            assertFalse(used.contains("buttons/yes.jpg"));
            assertFalse(used.contains("buttons/yes.png"));
        } finally { tab.drafts.shutdown(); }
    }

    @Test public void invalidBatchDoesNotPublishPartialAtlas() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path file = AtlasManifest.destination(root, "test");
        AtlasManifest.Atlas blank = AtlasManifest.create(file);
        Path ok = root.resolve("ok.png");
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", ok.toFile());
        byte[] page = Files.readAllBytes(blank.page), plist = Files.readAllBytes(blank.plist);
        assertThrows(java.io.IOException.class, () -> AtlasManifest.addAll(file,
                Arrays.asList(ok, root.resolve("missing.png")), root));
        assertTrue(AtlasManifest.read(file).entries.isEmpty());
        assertArrayEquals(page, Files.readAllBytes(blank.page));
        assertArrayEquals(plist, Files.readAllBytes(blank.plist));
    }

    static Art art(Path path, String name) {
        return new Art(path, path, name, 0, 0, 20, 20, false);
    }
}

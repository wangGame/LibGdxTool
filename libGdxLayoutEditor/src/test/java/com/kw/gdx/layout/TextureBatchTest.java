package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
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

    static Art art(Path path, String name) {
        return new Art(path, path, name, 0, 0, 20, 20, false);
    }
}

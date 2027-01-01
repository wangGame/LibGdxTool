package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.io.CsdFormat;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class ImageMoveTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private Path image(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(13, 9, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
        return file;
    }

    @Test public void movedOriginalKeepsRegionAndUpdatesLayoutsPrefabAndExport() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path play = image(root.resolve("src/play.png")), help = image(root.resolve("src/help.png"));
        Path pack = Files.createDirectories(root.resolve("cocos")).resolve("ui.atlas.json");
        AtlasManifest.create(pack);
        AtlasManifest.add(pack, play, root);
        Path layout = pack.resolveSibling("home.json");
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "play", "src/play.png", "", 0, 0, 13, 9);
        doc.insert(doc.root, "help", "src/help.png", "", 0, 0, 13, 9);
        doc.insert(doc.root, "packed", "src/play.png", "cocos/ui.plist", 0, 0, 13, 9);
        new LayoutFile(doc, root).save(layout, false);
        Path prefab = Files.createDirectories(root.resolve("prefabs")).resolve("a.prefab");
        Files.write(prefab, new LayoutFile(doc, root).encode(prefab.getParent()));
        LayoutDocument live = LayoutDocument.read(layout);
        LayoutFile open = new LayoutFile(live, root);
        live.root.data.get("Name").set("unsaved");
        Path folder = Files.createDirectories(root.resolve("menu/按钮"));
        AssetIndex index = new AssetIndex(root);
        ImageMove move = new ImageMove(index, Arrays.asList(play, help), folder);
        move.references.sync(open);
        AssetRename.remap(live, root, move.paths);
        assertFalse(open.externalChange());
        assertEquals("unsaved", live.root.data.getString("Name"));
        assertFalse(Files.readString(layout).contains("unsaved"));
        assertEquals(3, move.references.updatedFiles.size());
        assertFalse(Files.exists(play));
        assertFalse(Files.exists(help));
        assertTrue(Files.readString(prefab).contains("../menu/按钮/help.png"));
        assertTrue(Files.readString(layout).contains("menu/按钮/play.png"));
        assertEquals("src/play.png", live.root.children.get(2).data.get("FileData").getString("Path"));
        Path moved = folder.resolve("play.png");
        assertTrue(index.files.contains(root.relativize(moved)));
        assertFalse(index.files.contains(root.relativize(play)));
        AssetIndex.Art owner = index.prepareTextures().packedVersions(
                new AssetIndex.Art(moved, moved, null, 0, 0, 0, 0, false)).get(0);
        assertEquals("src/play", index.packedFrame(owner).region);
        Path out = temp.newFolder("export").toPath();
        CsdFormat.exportFile(layout, out.resolve("home.csd"), false, root);
        assertTrue(Files.isRegularFile(out.resolve("menu/按钮/play.png")));
        assertTrue(Files.readString(out.resolve("home.csd")).contains("menu/按钮/play.png"));
        new ImageMove(index, Collections.singletonList(moved), root);
        assertTrue(Files.isRegularFile(root.resolve("play.png")));
        assertTrue(Files.readString(prefab).contains("../play.png"));
    }

    @Test public void nameCollisionsAndInvalidDestinationsLeaveBatchUntouched() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path a = image(root.resolve("a/x.png")), b = image(root.resolve("b/x.png"));
        Path c = image(root.resolve("b/c.png")), folder = Files.createDirectory(root.resolve("out"));
        AssetIndex index = new AssetIndex(root);
        assertThrows(IOException.class, () -> new ImageMove(index, Arrays.asList(a,b), folder));
        assertThrows(IOException.class, () -> new ImageMove(index, Arrays.asList(a,c), root.getParent()));
        Files.writeString(folder.resolve("x.png"), "existing");
        assertThrows(IOException.class, () -> new ImageMove(index, Arrays.asList(c,a), folder));
        assertTrue(Files.exists(a) && Files.exists(b) && Files.exists(c));
        assertFalse(Files.exists(folder.resolve("c.png")));
        assertEquals("existing", Files.readString(folder.resolve("x.png")));
    }

    @Test public void rejectsAtlasPagesEvenWhenNoEditorManifestExists() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path file = image(root.resolve("icon.png"));
        Path folder = Files.createDirectory(root.resolve("other"));
        AtlasManifest.Atlas atlas = AtlasManifest.create(root.resolve("ui.atlas.json"));
        AtlasManifest.add(atlas.file, file, root);
        assertThrows(IOException.class, () -> new ImageMove(new AssetIndex(root), Collections.singletonList(atlas.page), folder));
        Files.delete(atlas.file);
        assertThrows(IOException.class, () -> new ImageMove(new AssetIndex(root), Collections.singletonList(atlas.page), folder));
        assertTrue(Files.isRegularFile(atlas.page));
    }
}

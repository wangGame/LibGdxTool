package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.io.CsdFormat;
import com.kw.gdx.layout.io.CsdProject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class AtlasMoveTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void movesWholePackKeepsSingleAndExportsEditableCsi() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path png = Files.createDirectories(root.resolve("images")).resolve("play.png");
        ImageIO.write(new BufferedImage(50, 25, BufferedImage.TYPE_INT_ARGB), "png", png.toFile());
        Path manifest = Files.createDirectories(root.resolve("cocos")).resolve("ui.atlas.json");
        AtlasManifest.create(manifest);
        AtlasManifest.add(manifest, png, root);
        Path destination = Files.createDirectories(root.resolve("packs/level"));
        Path layout = root.resolve("cocos/main.json");
        LayoutDocument doc = LayoutDocument.blank(550, 1144);
        doc.insert(doc.root, "play", "images/play.png", "cocos/ui.plist", 20, 40, 50, 25);
        new LayoutFile(doc, root).save(layout, false);
        LayoutDocument live = LayoutDocument.read(layout);
        LayoutFile open = new LayoutFile(live, root);
        live.root.data.get("Name").set("unsaved");
        AssetIndex index = new AssetIndex(root);
        AtlasMove move = AtlasMove.move(index, manifest, destination);
        move.updateIndex(index);
        move.sync(open);
        assertTrue(AtlasMove.remap(live, root, move.paths));
        assertEquals("unsaved", live.root.data.getString("Name"));
        assertFalse(open.externalChange());
        assertFalse(Files.exists(manifest));
        assertTrue(Files.exists(png));
        assertTrue(Files.exists(destination.resolve("ui.png")));
        assertTrue(Files.exists(destination.resolve("ui.plist")));
        assertEquals(1, move.layouts);
        assertTrue(Files.readString(layout).contains("packs/level/ui.plist"));
        assertFalse(Files.readString(layout).contains("cocos/ui.plist"));
        AtlasManifest.Atlas a = AtlasManifest.read(destination.resolve("ui.atlas.json"));
        assertEquals(png, AtlasManifest.sourceFor(a, a.entries.get(0)));
        assertTrue(index.files.contains(root.relativize(a.file)));
        assertTrue(index.generated.contains(root.relativize(a.page)));
        assertEquals(a.plist, index.packedVersions(new AssetIndex.Art(png, png, null, 0, 0, 0, 0, false)).get(0).file);
        History history = new History();
        history.record(live.root, false, () -> live.root.children.get(0).data.get("FileData").get("Plist").set("cocos/ui.plist"), () -> {});
        history.afterExistingSteps(() -> AtlasMove.remap(live, root, move.paths));
        history.step(false);
        assertEquals("packs/level/ui.plist", live.root.children.get(0).data.get("FileData").getString("Plist"));

        Path output = temp.newFolder("export").toPath();
        CsdProject.Result result = CsdProject.export(root, index.layouts, output);
        assertTrue(result.errors.toString(), result.errors.isEmpty());
        Path ccs = result.projects.get(0);
        assertTrue(Files.readString(ccs).contains("<PlistInfo Name=\"ui.csi\" Type=\"Plist\""));
        Path studio = ccs.getParent().resolve("cocosstudio");
        String xml = Files.readString(studio.resolve("cocos/main.csd"));
        assertTrue(xml.contains("Type=\"Normal\"") && xml.contains("Path=\"images/play.png\""));
        assertFalse(xml.contains(".plist"));
        assertTrue(Files.readString(studio.resolve("packs/level/ui.csi")).contains("images/play.png"));
        assertTrue(Files.exists(studio.resolve("images/play.png")));
        assertFalse(Files.exists(studio.resolve("packs/level/ui.png")));
        Path single = temp.newFolder("single").toPath();
        CsdFormat.exportFile(layout, single.resolve("renamed.csd"), false);
        assertEquals(xml, Files.readString(single.resolve("renamed.csd")));
        assertTrue(Files.isRegularFile(single.resolve("packs/level/ui.csi")));
        assertTrue(Files.isRegularFile(single.resolve("images/play.png")));
    }

    @Test public void externalPlistMovesAndUnpacksWithoutAFileManifest() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path original = root.resolve("icon.png");
        BufferedImage pixel = new BufferedImage(7, 13, BufferedImage.TYPE_INT_ARGB);
        pixel.setRGB(4, 7, 0x7f00ffee);
        ImageIO.write(pixel, "png", original.toFile());
        AtlasManifest.Atlas atlas = AtlasManifest.create(root.resolve("icons.atlas.json"));
        AtlasManifest.add(atlas.file, original, root);
        Files.delete(atlas.file);
        Files.delete(original);
        Path layout = Files.createDirectory(root.resolve("cocos")).resolve("Sample.json");
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "icon", "icon.png", "icons.plist", 0, 0, 7, 13);
        new LayoutFile(doc, root).save(layout, false);
        AssetIndex index = new AssetIndex(root);
        Path dest = Files.createDirectory(root.resolve("packed"));
        AtlasMove.move(index, atlas.plist, dest);
        assertTrue(Files.exists(dest.resolve("icons.png")));
        Path out = temp.newFolder("export").toPath();
        CsdFormat.ExportResult r = CsdFormat.exportAll(root, Collections.singletonList(root.relativize(layout)), out, false);
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        String xml = Files.readString(out.resolve("cocos/Sample.csd"));
        assertTrue(xml.contains("Path=\"packed/icons_images/icon.png\""));
        BufferedImage extracted = ImageIO.read(out.resolve("packed/icons_images/icon.png").toFile());
        assertEquals(0x7f00ffee, extracted.getRGB(4, 7));
        assertTrue(Files.exists(out.resolve("packed/icons.csi")));
        assertFalse(Files.exists(out.resolve("packed/icons.plist")));
        assertFalse(Files.exists(out.resolve("packed/icons.png")));
    }

    @Test public void moveAlsoUpdatesPrefabAndUsedResources() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path image = root.resolve("icon.png");
        ImageIO.write(new BufferedImage(12, 12, 2), "png", image.toFile());
        AtlasManifest.Atlas atlas = AtlasManifest.create(root.resolve("ui.atlas.json"));
        AtlasManifest.add(atlas.file, image, root);
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "icon", "icon.png", "ui.plist", 0, 0, 12, 12);
        Path prefab = Files.createDirectories(root.resolve("layout-prefabs")).resolve("sample.prefab");
        new LayoutFile(doc, root).save(prefab, false);
        Path dest = Files.createDirectory(root.resolve("x"));
        AtlasMove.move(new AssetIndex(root), atlas.file, dest);
        LayoutDocument moved = LayoutDocument.read(prefab);
        assertEquals("../x/ui.plist", moved.root.children.get(0).data.get("FileData").getString("Plist"));
        assertEquals("../x/ui.plist", moved.json.get("Content").get("Content").get("UsedResources").child.asString());
        new AtlasRemoval(new AssetIndex(root), dest.resolve("ui.atlas.json"), "icon").commit();
        assertFalse(Files.readString(prefab).contains("ui.plist"));
    }

    @Test public void conflictDoesNotMoveAnyFile() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        AtlasManifest.Atlas a = AtlasManifest.create(root.resolve("test.atlas.json"));
        Path folder = Files.createDirectory(root.resolve("menu"));
        Path existing = Files.writeString(folder.resolve("test.png"), "unchanged");
        AssetIndex index = new AssetIndex(root);
        assertThrows(IOException.class, () -> AtlasMove.move(index, a.file, folder));
        assertTrue(Files.exists(a.file) && Files.exists(a.plist) && Files.exists(a.page));
        assertEquals("unchanged", Files.readString(existing));
        assertFalse(Files.exists(folder.resolve("test.plist")));
        assertThrows(IOException.class, () -> AtlasMove.move(index, a.file, root.getParent()));
    }
}

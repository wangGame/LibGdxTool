package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.io.CsdFormat;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import javax.imageio.ImageIO;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ResourceConsistencyTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private Path root, icon, pack, layout;

    private void png(Path file, int color) throws IOException {
        BufferedImage image = new BufferedImage(12, 7, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        ImageIO.write(image, "png", file.toFile());
    }

    @Before public void setup() throws Exception {
        root = temp.newFolder("assets").toPath();
        icon = Files.createDirectories(root.resolve("images")).resolve("play.png");
        png(icon, 0xff33cc66);
        pack = root.resolve("ui.atlas.json");
        AtlasManifest.create(pack);
        AtlasManifest.add(pack, icon, root);
        layout = Files.createDirectories(root.resolve("cocos")).resolve("home.json");
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "play", "images/play.png", "ui.plist", 12, 19, 12, 7);
        new LayoutFile(doc, root).save(layout, false);
    }

    @Test public void removalRewritesRootedAndLegacyButKeepsDirtyEditsInMemory() throws Exception {
        Path other = layout.resolveSibling("legacy.json");
        LayoutDocument legacy = LayoutDocument.blank();
        legacy.insert(legacy.root, "icon", "images/play.png", "../ui.atlas.json", 0, 0, 12, 7);
        Files.write(other, new LayoutFile(legacy, other.getParent()).encode(other.getParent()));
        Files.writeString(layout.resolveSibling("config.json"), "{\"version\":2}");
        LayoutDocument live = LayoutDocument.read(layout);
        LayoutFile open = new LayoutFile(live, root);
        live.root.data.get("Name").set("unsaved");
        AssetIndex disk = new AssetIndex(root);
        AtlasRemoval change = new AtlasRemoval(disk, pack, "images/play");
        assertEquals(2, change.references);
        assertTrue(Files.readString(layout).contains("ui.plist"));
        change.commit();
        change.sync(open);
        assertEquals(1, change.link.restore(live, root));
        assertEquals(0, change.link.restore(live, root));
        assertEquals("unsaved", live.root.data.getString("Name"));
        assertFalse(open.externalChange());
        assertFalse(Files.readString(layout).contains("unsaved"));
        assertFalse(Files.readString(layout).contains("ui.plist"));
        assertFalse(Files.readString(other).contains("ui.atlas.json"));
        assertTrue(Files.readString(other).contains("../images/play.png"));
        assertTrue(AtlasManifest.read(pack).entries.isEmpty());
        assertTrue(Files.exists(icon));
        assertTrue(disk.prepareTextures().packedVersions(new AssetIndex.Art(icon,icon,null,0,0,0,0,false)).isEmpty());
    }

    @Test public void unrelatedRegionRetainsItsAtlasDependency() throws Exception {
        Path keep = icon.resolveSibling("keep.png");
        png(keep, 0xff123456);
        AtlasManifest.add(pack, keep, root);
        LayoutDocument doc = LayoutDocument.read(layout);
        doc.insert(doc.root, "keep", "images/keep.png", "ui.plist", 0, 0, 12, 7);
        new LayoutFile(doc, root).save(layout, true);
        new AtlasRemoval(new AssetIndex(root), pack, "images/play").commit();
        LayoutDocument changed = LayoutDocument.read(layout);
        String dependencies = changed.json.get("Content").get("Content").get("UsedResources").toString();
        assertTrue(dependencies.contains("ui.plist"));
        assertTrue(dependencies.contains("images/play.png"));
        AssetIndex index = new AssetIndex(root).prepareTextures();
        AssetIndex.Art owner = index.packedVersions(new AssetIndex.Art(keep,keep,null,0,0,0,0,false)).get(0);
        assertEquals("images/keep", index.packedFrame(owner).region);
    }

    @Test public void externalEditDuringConfirmationAbortsBeforeRepacking() throws Exception {
        AtlasRemoval plan = new AtlasRemoval(new AssetIndex(root), pack, "images/play");
        byte[] before = Files.readAllBytes(pack);
        Files.writeString(layout, "external");
        try { plan.commit(); fail(); } catch (IOException expected) { }
        assertEquals("external", Files.readString(layout));
        assertArrayEquals(before, Files.readAllBytes(pack));
        assertEquals(1, AssetIndex.regions(pack).size());
    }

    @Test public void missingOriginalDoesNotDropTheLastCopy() throws Exception {
        Files.delete(icon);
        try { new AtlasRemoval(new AssetIndex(root), pack, "images/play").commit(); fail(); }
        catch (IOException expected) { }
        assertEquals(1, AssetIndex.regions(pack).size());
        assertTrue(Files.readString(layout).contains("ui.plist"));
    }

    @Test public void failedMoveRollsBackManifestAndLayoutBytes() throws Exception {
        Path taken = Files.createDirectories(root.resolve("taken"));
        Files.writeString(taken.resolve("existing.txt"), "keep");
        LayoutDocument doc = LayoutDocument.read(layout);
        doc.insert(doc.root, "single", "images/play.png", "", 0, 0, 12, 7);
        new LayoutFile(doc, root).save(layout, true);
        byte[] original = Files.readAllBytes(layout), manifest = Files.readAllBytes(pack);
        try { AssetRename.rename(new AssetIndex(root), icon.getParent(), taken); fail(); }
        catch (IOException expected) { }
        assertArrayEquals(original, Files.readAllBytes(layout));
        assertArrayEquals(manifest, Files.readAllBytes(pack));
        assertTrue(Files.isRegularFile(icon));
    }

    @Test public void restoreRefusesPartialAtlasAndNewOwner() throws Exception {
        Path bin = temp.newFolder("trash").toPath();
        new ProjectDeletion(new AssetIndex(root), pack).archive(bin, null);
        TrashEntry item = TrashEntry.list(bin).get(0);
        assertEquals(root.relativize(pack), item.relative);
        Path page = root.resolve("ui.png");
        Files.writeString(page, "conflict");
        try { item.restore(new AssetIndex(root)); fail(); } catch (IOException expected) { }
        assertFalse(Files.exists(pack));
        assertFalse(Files.exists(root.resolve("ui.plist")));
        assertEquals("conflict", Files.readString(page));
        Files.delete(page);
        Path next = root.resolve("other.atlas.json");
        AtlasManifest.create(next);
        AtlasManifest.add(next, icon, root);
        try { item.restore(new AssetIndex(root)); fail(); } catch (IOException expected) { }
        assertFalse(Files.exists(pack));
        AtlasManifest.remove(next, "images/play");
        item.restore(new AssetIndex(root));
        assertEquals(1, AssetIndex.regions(pack).size());
    }

    @Test public void restoreDraftOrSingleWithoutReplacingNewerFiles() throws Exception {
        Path bin = temp.newFolder("trash").toPath();
        new ProjectDeletion(new AssetIndex(root), layout).archive(bin, "draft".getBytes("UTF-8"));
        assertEquals(2, TrashEntry.list(bin).size());
        TrashEntry.list(bin).get(0).restore(new AssetIndex(root));
        assertEquals("draft", Files.readString(layout));
        try { TrashEntry.list(bin).get(1).restore(new AssetIndex(root)); fail(); } catch (IOException expected) { }
        try { ProjectDeletion.resource(new AssetIndex(root), icon); fail(); } catch (IOException expected) { }
        Path single = root.resolve("loose.png");
        png(single, 0xff005500);
        Path images = temp.newFolder("images").toPath();
        ProjectDeletion.resource(new AssetIndex(root), single).archive(images, null);
        assertFalse(Files.exists(single));
        TrashEntry.list(images).get(0).restore(new AssetIndex(root));
        assertEquals(0xff005500, ImageIO.read(single.toFile()).getRGB(0, 0));
    }

    @Test public void failedSingleExportKeepsExistingCsd() throws Exception {
        Path out = temp.newFolder("out").toPath(), target = out.resolve("ui.csd");
        Files.writeString(target, "previous");
        Files.writeString(out.resolve("images"), "conflict");
        try { CsdFormat.exportFile(layout, target, true); fail(); } catch (IOException expected) { }
        assertEquals("previous", Files.readString(target));
        assertEquals("conflict", Files.readString(out.resolve("images")));
    }

    @Test public void overwritingCsdUpdatesChangedImagesAndCsiOnly() throws Exception {
        Path out = temp.newFolder("out").toPath(), target = out.resolve("ui.csd");
        Path exported = out.resolve("images/play.png"), csi = out.resolve("ui.csi");
        CsdFormat.exportFile(layout, target, false);
        png(icon, 0xff123abc);
        Path keep = icon.resolveSibling("keep.png");
        png(keep, 0xffabcdef);
        AtlasManifest.add(pack, keep, root);
        CsdFormat.exportFile(layout, target, true);
        assertArrayEquals(Files.readAllBytes(icon), Files.readAllBytes(exported));
        assertTrue(Files.readString(csi).contains("keep.png"));
        Files.setLastModifiedTime(exported, FileTime.fromMillis(1000000));
        FileTime stamp = Files.getLastModifiedTime(exported);
        CsdFormat.exportFile(layout, target, true);
        assertEquals(stamp, Files.getLastModifiedTime(exported));
    }
}

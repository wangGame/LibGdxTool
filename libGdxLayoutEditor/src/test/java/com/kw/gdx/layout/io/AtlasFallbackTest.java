package com.kw.gdx.layout.io;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class AtlasFallbackTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private Path image(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(18, 18, 2), "png", file.toFile());
        return file;
    }

    @Test public void missingOldAtlasUsesExactOriginalAndKeepsTheOtherAtlas() throws Exception {
        Path root = temp.newFolder("assets").toPath(), out = temp.newFolder("export").toPath();
        Path original = image(root.resolve("a.png"));
        Path packed = image(root.resolve("pic/b.png"));
        Path pack = Files.createDirectories(root.resolve("x")).resolve("Atlas11.atlas.json");
        AtlasManifest.create(pack);
        AtlasManifest.add(pack, packed, root);
        LayoutDocument doc = LayoutDocument.blank();
        LayoutDocument.Node group = doc.insert(doc.root, "group", null, "", 0, 0, 20, 20);
        doc.insert(group, "a", "a.png", "Atlas.plist", 0, 0, 18, 18);
        doc.insert(group, "b", "pic/b.png", "x/Atlas11.plist", 0, 0, 18, 18);
        Path layout = Files.createDirectories(root.resolve("cocos")).resolve("Layout.json");
        new LayoutFile(doc, root).save(layout, false);
        byte[] before = Files.readAllBytes(layout);
        AssetIndex index = new AssetIndex(root);
        FinalExport.Plan plan = FinalExport.plan(index, out);
        assertTrue(plan.missing.toString(), plan.missing.isEmpty());
        assertEquals(1, plan.repairs.size());
        assertTrue(plan.resources.containsKey(original));
        assertFalse(Files.exists(out.resolve("a.png")));
        assertArrayEquals(before, Files.readAllBytes(layout));
        plan.write();
        assertArrayEquals(before, Files.readAllBytes(layout));
        Path copy = out.resolve("cocos/Layout.json");
        LayoutDocument result = LayoutDocument.read(copy);
        assertEquals("assets", result.json.getString("ResourceRoot"));
        assertFalse(Files.readString(copy).contains("Atlas.plist"));
        assertTrue(Files.readString(copy).contains("x/Atlas11.plist"));
        assertEquals("Normal", result.root.children.get(0).children.get(0).data.get("FileData").getString("Type"));
        assertTrue(Files.isRegularFile(out.resolve("x/Atlas11.png")));
        assertTrue(Files.isRegularFile(out.resolve("a.png")));
        Path csd = temp.newFolder("csd").toPath().resolve("Layout.csd");
        CsdFormat.exportFile(layout, csd, false, root);
        assertTrue(Files.exists(csd.resolveSibling("a.png")));
        Files.writeString(layout, "external");
        assertThrows(IOException.class, plan::write);
    }

    @Test public void findsMovedAtlasButDoesNotChooseBetweenIdenticalCandidates() throws Exception {
        Path root = temp.newFolder("assets").toPath(), out = temp.newFolder("out").toPath();
        Path source = image(root.resolve("pic/a.png"));
        Path pack = Files.createDirectories(root.resolve("next")).resolve("ui.atlas.json");
        AtlasManifest.create(pack);
        AtlasManifest.add(pack, source, root);
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "a", "pic/a.png", "ui.plist", 0, 0, 18, 18);
        Path layout = root.resolve("page.json");
        new LayoutFile(doc, root).save(layout, false);
        FinalExport.Plan plan = FinalExport.plan(new AssetIndex(root), out);
        assertTrue(plan.missing.isEmpty());
        assertTrue(plan.resources.containsKey(root.resolve("next/ui.plist")));
        assertFalse(plan.resources.containsKey(source));
        plan.write();
        assertTrue(Files.readString(out.resolve("page.json")).contains("next/ui.plist"));
        Path second = Files.createDirectory(root.resolve("other"));
        Files.copy(root.resolve("next/ui.plist"), second.resolve("ui.plist"));
        Files.copy(root.resolve("next/ui.png"), second.resolve("ui.png"));
        assertTrue(FinalExport.plan(new AssetIndex(root), out).missing.contains("ui.plist"));
    }

    @Test public void unresolvedRegionStillReportsMissingEvenAfterPartialRecovery() throws Exception {
        Path root = temp.newFolder("assets").toPath(), out = temp.newFolder("out").toPath();
        image(root.resolve("a.png"));
        image(root.resolve("unrelated/missing.png"));
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "a", "a.png", "old.plist", 0, 0, 18, 18);
        doc.insert(doc.root, "b", "missing.png", "old.plist", 0, 0, 18, 18);
        new LayoutFile(doc, root).save(root.resolve("page.json"), false);
        FinalExport.Plan plan = FinalExport.plan(new AssetIndex(root), out);
        assertTrue(plan.missing.contains("old.plist"));
        assertEquals(1, plan.repairs.size());
        assertFalse(plan.resources.containsKey(root.resolve("unrelated/missing.png")));
    }
}

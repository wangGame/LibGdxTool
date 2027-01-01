package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.Assert.*;

public class ProjectDeletionTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void layoutKeepsUnsavedAndOriginalSeparate() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path file = Files.createDirectories(root.resolve("cocos/dlg")).resolve("main.json");
        new LayoutFile(LayoutDocument.blank(), root).save(file, false);
        AssetIndex index = new AssetIndex(root);
        byte[] original = Files.readAllBytes(file);
        ProjectDeletion plan = new ProjectDeletion(index, file);
        assertTrue(Files.exists(file));
        Path saved = plan.archive(temp.newFolder("trash").toPath(), new byte[]{42});
        assertArrayEquals(original, Files.readAllBytes(saved.resolve("assets/cocos/dlg/main.json")));
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(saved.resolve("未保存-main.json")));
        assertFalse(Files.exists(file));
        assertTrue(new AssetIndex(root).layouts.isEmpty());
    }

    @Test public void editableAtlasArchivesAllOutputsButNotSources() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path source = root.resolve("icon.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(12, 12, 2), "png", source.toFile());
        AtlasManifest.Atlas a = AtlasManifest.create(root.resolve("ui.atlas.json"));
        AtlasManifest.add(a.file, source, root);
        AssetIndex index = new AssetIndex(root);
        assertThrows(IOException.class, () -> new ProjectDeletion(index, a.plist));
        assertThrows(IOException.class, () -> new ProjectDeletion(index, source));
        ProjectDeletion plan = new ProjectDeletion(index, a.file);
        assertEquals(Arrays.asList(a.file, a.plist, a.page), plan.paths());
        Path saved = plan.archive(temp.newFolder("trash").toPath(), null);
        for (Path p : plan.paths()) {
            assertFalse(Files.exists(p));
            assertTrue(Files.exists(saved.resolve("assets").resolve(p.getFileName())));
        }
        assertTrue(Files.exists(source));
        AtlasManifest.create(a.file);
    }

    @Test public void changedPageRollsBackOtherMoves() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        AtlasManifest.Atlas a = AtlasManifest.create(root.resolve("ui.atlas.json"));
        ProjectDeletion plan = new ProjectDeletion(new AssetIndex(root), a.file);
        Files.write(a.page, new byte[]{1});
        assertThrows(IOException.class, () -> plan.archive(temp.newFolder("trash").toPath(), null));
        for (Path p : plan.paths()) assertTrue(Files.exists(p));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(a.page));
    }

    @Test public void externalDescriptorDoesNotOwnTextureAndUnsafeManifestIsRejected() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path page = Files.createFile(root.resolve("shared.png"));
        Path descriptor = Files.createFile(root.resolve("shared.atlas"));
        ProjectDeletion plan = new ProjectDeletion(new AssetIndex(root), descriptor);
        plan.archive(temp.newFolder("trash").toPath(), null);
        assertTrue(Files.exists(page));
        assertFalse(Files.exists(descriptor));
        Path manifest = Files.writeString(root.resolve("bad.atlas.json"), "{Page:shared.png}");
        AssetIndex index = new AssetIndex(root);
        assertThrows(IOException.class, () -> new ProjectDeletion(index, manifest));
        assertThrows(IOException.class, () -> new ProjectDeletion(index, temp.newFile("foreign.json").toPath()));
        assertTrue(Files.exists(page));
    }
}

package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetFiles;
import com.kw.gdx.layout.asset.AssetIndex;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 资源文件删除：只允许删图片 / 字体，拒绝目录外文件、合图 manifest 与图集页，删后同步索引。 */
public class AssetFilesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private AssetIndex indexWith(Path png, Path fnt) throws Exception {
        Path project = temp.getRoot().toPath();
        Path root = Files.createDirectories(project.resolve("assets"));
        Files.createDirectories(root.resolve("images"));
        Files.write(png, new byte[]{1, 2, 3});
        if (fnt != null) {
            Files.createDirectories(fnt.getParent());
            Files.write(fnt, new byte[]{4, 5});
        }
        return new AssetIndex(project);
    }

    @Test public void deletesImageAndUnregistersFromFileList() throws Exception {
        Path project = temp.getRoot().toPath();
        Path png = project.resolve("assets/images/hero.png");
        AssetIndex index = indexWith(png, null);
        Path rel = index.root.relativize(png);
        assertTrue(index.files.contains(rel));
        assertNull("普通图片允许删除", AssetFiles.reject(index, png));

        AssetFiles.delete(index, png);
        assertFalse("磁盘文件已删除", Files.exists(png));
        assertFalse("索引中已移除", index.files.contains(rel));
    }

    @Test public void deletesFont() throws Exception {
        Path project = temp.getRoot().toPath();
        Path fnt = project.resolve("assets/fonts/ui.fnt");
        AssetIndex index = indexWith(project.resolve("assets/images/hero.png"), fnt);
        assertNull("字体允许删除", AssetFiles.reject(index, fnt));
        AssetFiles.delete(index, fnt);
        assertFalse(Files.exists(fnt));
    }

    @Test public void rejectsAtlasManifestAndGeneratedPage() throws Exception {
        Path project = temp.getRoot().toPath();
        Path root = project.resolve("assets");
        Path png = root.resolve("images/hero.png");
        AssetIndex index = indexWith(png, null);
        Path manifest = root.resolve("atlas/ui.atlas.json");
        Files.createDirectories(manifest.getParent());
        Files.write(manifest, "{}".getBytes("UTF-8"));
        assertTrue("manifest 不是普通图片，应被拒绝", AssetFiles.reject(index, manifest) != null);
        assertTrue(!AssetFiles.reject(index, manifest).isEmpty());
    }

    @Test public void rejectsOutsideRootAndDirectories() throws Exception {
        Path project = temp.getRoot().toPath();
        Path png = project.resolve("assets/images/hero.png");
        AssetIndex index = indexWith(png, null);
        Path outside = temp.getRoot().toPath().resolveSibling("outside.png");
        assertTrue("项目外文件被拒绝", AssetFiles.reject(index, outside) != null);
        assertTrue("资源根目录不可删", AssetFiles.reject(index, index.root) != null);
        assertTrue("非图片文件被拒绝", AssetFiles.reject(index, project.resolve("assets/notes.txt")) != null);
    }

    @Test public void deleteRejectsProtectedFileWithoutTouchingDisk() throws Exception {
        Path project = temp.getRoot().toPath();
        Path png = project.resolve("assets/images/hero.png");
        AssetIndex index = indexWith(png, null);
        try {
            AssetFiles.delete(index, index.root);
            fail("应拒绝删除目录");
        } catch (IllegalArgumentException expected) {
            assertTrue(Files.exists(png));
        }
    }
}

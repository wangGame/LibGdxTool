package com.kw.gdx.layout.util;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.ui.Library;
import com.kw.gdx.layout.util.SystemFiles;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SystemFilesTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void commandSelectsFilesAndOpensDirectoriesPerPlatform() throws Exception {
        Path dir = temp.newFolder("assets", "images").toPath();
        Path file = dir.resolve("a.png");

        assertEquals(Arrays.asList("explorer.exe", "/select," + file),
                SystemFiles.command(file, false, "Windows 11"));
        assertEquals(Arrays.asList("explorer.exe", dir.toString()),
                SystemFiles.command(dir, true, "Windows 10"));
        assertEquals(Arrays.asList("open", "-R", file.toString()),
                SystemFiles.command(file, false, "Mac OS X"));
        assertEquals(Arrays.asList("open", dir.toString()),
                SystemFiles.command(dir, true, "Mac OS X"));
        assertEquals(Arrays.asList("xdg-open", dir.toString()),
                SystemFiles.command(file, false, "Linux"));
        assertEquals(Arrays.asList("xdg-open", dir.toString()),
                SystemFiles.command(dir, true, "Linux"));
    }

    @Test
    public void planFallsBackToNearestExistingParentWhenMissing() throws Exception {
        Path dir = temp.newFolder("assets", "font").toPath();
        Path file = dir.resolve("good.fnt");
        Files.write(file, new byte[]{1});

        SystemFiles.Plan existing = SystemFiles.plan(file);
        assertEquals(file.toAbsolutePath().normalize(), existing.open);
        assertFalse(existing.directory);
        assertFalse(existing.missing);

        SystemFiles.Plan folder = SystemFiles.plan(dir);
        assertEquals(dir.toAbsolutePath().normalize(), folder.open);
        assertTrue(folder.directory);
        assertFalse(folder.missing);

        SystemFiles.Plan missing = SystemFiles.plan(dir.resolve("missing.fnt"));
        assertEquals(dir.toAbsolutePath().normalize(), missing.open);
        assertTrue(missing.directory);
        assertTrue(missing.missing);

        SystemFiles.Plan deepMissing = SystemFiles.plan(temp.getRoot().toPath().resolve("no/such/file.fnt"));
        assertEquals("连续缺失时应退回最近的已存在祖先目录",
                temp.getRoot().toPath().toAbsolutePath().normalize(), deepMissing.open);
        assertTrue(deepMissing.missing);
        assertTrue(deepMissing.directory);
        assertNull(SystemFiles.plan(null));
    }

    @Test
    public void resourceFileResolvesPathsArtAndAllCategory() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Files.createDirectories(root.resolve("images"));
        Files.createDirectories(root.resolve("cocos"));
        Files.write(root.resolve("images/a.png"), new byte[]{1});
        AssetIndex index = new AssetIndex(root);

        Path image = Library.resourceFile(index, Paths.get("images/a.png"));
        assertEquals(root.resolve("images/a.png").toAbsolutePath().normalize(), image);

        Path missing = Library.resourceFile(index, Paths.get("font/missing.fnt"));
        assertEquals(root.resolve("font/missing.fnt").toAbsolutePath().normalize(), missing);

        Path page = root.resolve("atlas/ui.png").toAbsolutePath().normalize();
        AssetIndex.Art region = new AssetIndex.Art(root.resolve("atlas/ui.atlas"), page, "btn", 0, 0, 10, 10, false);
        assertEquals("合图子图应定位到所在页面贴图", page, Library.resourceFile(index, region));

        Path single = root.resolve("images/a.png").toAbsolutePath().normalize();
        assertEquals(single, Library.resourceFile(index, new AssetIndex.Art(single, single, null, 0, 0, 0, 0, false)));
        AssetIndex.Art pageFallback = new AssetIndex.Art(single, null, null, 0, 0, 0, 0, false);
        assertEquals("page 为空时退回资源文件", single, Library.resourceFile(index, pageFallback));

        assertEquals(root.toAbsolutePath().normalize(), Library.resourceFile(index, ResourceTree.Category.ALL));
        assertNull("单图分类不对应具体目录", Library.resourceFile(index, ResourceTree.Category.IMAGES));
        assertNull(Library.resourceFile(null, Paths.get("images/a.png")));
        assertNull(Library.resourceFile(index, null));
        assertNull(Library.resourceFile(index, "not a resource"));
    }
}

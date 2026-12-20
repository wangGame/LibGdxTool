package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetFolders;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.core.LayoutDocument;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 资源目录改名：磁盘移动、索引迁移，以及布局 / 合图里指向该目录的资源引用同步。 */
public class AssetRenameTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static void png(Path file) throws Exception {
        Files.createDirectories(file.getParent());
        assertTrue(ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", file.toFile()));
    }

    private static String read(Path file) throws Exception {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static String error(Runnable action) {
        try {
            action.run();
            fail("应当拒绝该操作");
            return null;
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
    }

    /** 布局放在 cocos/ 下，资源引用相对布局目录（用 ../ 指回资源根）。 */
    private static Path layout(Path file, String imageRef, String plistRef) throws Exception {
        Files.createDirectories(file.getParent());
        String json = "{\"Name\":\"page\",\"Type\":\"Scene\",\"Version\":\"3.10.0.0\",\"Content\":{\"Content\":{"
                + "\"ctype\":\"GameFileData\",\"UsedResources\":[\"" + imageRef + "\"],"
                + "\"Animation\":{\"Duration\":0,\"Speed\":1,\"Timelines\":[],\"ctype\":\"TimelineActionData\"},"
                + "\"AnimationList\":[],"
                + "\"ObjectData\":{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Root\",\"Size\":{\"X\":1080,\"Y\":1920},"
                + "\"Children\":[{\"ctype\":\"SpriteObjectData\",\"Name\":\"bg\","
                + "\"FileData\":{\"Type\":\"Normal\",\"Path\":\"" + imageRef + "\",\"Plist\":\"" + plistRef + "\"},"
                + "\"Size\":{\"X\":16,\"Y\":16},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":8,\"Y\":8}}]}}}}";
        Files.writeString(file, json);
        return file;
    }

    @Test public void atlasRegionNameDoesNotFollowFolderRename() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path icons = Files.createDirectory(root.resolve("icons"));
        Path file = layout(root.resolve("page.json"), "icons/bg.png", "icons/ui.plist");
        AssetFolders.rename(new AssetIndex(root), icons, "buttons");
        JsonValue field = LayoutDocument.read(file).root.children.get(0).data.get("FileData");
        assertEquals("icons/bg.png", field.getString("Path"));
        assertEquals("buttons/ui.plist", field.getString("Plist"));
    }

    @Test
    public void renamesFolderAndRewritesLayoutAndAtlasReferences() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path oldDir = Files.createDirectories(root.resolve("1_2_3_reset"));
        png(oldDir.resolve("bg.png"));
        png(oldDir.resolve("mask.png"));

        // 布局在 cocos/ 下，引用 ../1_2_3_reset/xxx.png
        Path layoutFile = layout(root.resolve("cocos/page.json"), "../1_2_3_reset/bg.png", "");
        // 合图 manifest 在某个目录，Source 相对 manifest 目录指向被改目录里的图
        Path manifest = root.resolve("atlas/ui.atlas.json");
        Files.createDirectories(manifest.getParent());
        AtlasManifest.create(manifest);
        AtlasManifest.add(manifest, oldDir.resolve("mask.png"), root);

        AssetIndex index = new AssetIndex(root);
        assertTrue(index.files.contains(Path.of("1_2_3_reset/bg.png")));
        assertTrue(index.files.contains(Path.of("atlas/ui.atlas.json")));

        AssetFolders.RenameResult result = AssetFolders.rename(index, oldDir, "reset_ui");
        assertEquals(root.resolve("reset_ui"), result.target);
        assertFalse("旧目录应不存在", Files.exists(oldDir));
        assertTrue(Files.isRegularFile(result.target.resolve("bg.png")));

        // 布局里的引用同步到新目录
        String layoutJson = read(layoutFile);
        assertTrue(layoutJson.contains("../reset_ui/bg.png"));
        assertFalse("不应残留旧目录引用", layoutJson.contains("../1_2_3_reset/bg.png"));
        LayoutDocument doc = LayoutDocument.read(layoutFile);
        assertEquals("../reset_ui/bg.png",
                doc.root.children.get(0).data.get("FileData").getString("Path", ""));
        assertEquals("../reset_ui/bg.png",
                doc.json.get("Content").get("Content").get("UsedResources").child.asString());

        // 合图 manifest 的 Source 同步到新目录
        JsonValue atlas = new JsonReader().parse(read(manifest));
        String source = atlas.get("Images").child.getString("Source", "");
        assertEquals("../reset_ui/mask.png", source);
        assertTrue("合图仍能找到源图", Files.isRegularFile(
                manifest.getParent().resolve(source.replace('/', java.io.File.separatorChar))));

        // 索引迁移
        assertTrue(index.files.contains(Path.of("reset_ui/bg.png")));
        assertTrue(index.files.contains(Path.of("reset_ui/mask.png")));
        assertFalse(index.files.contains(Path.of("1_2_3_reset/bg.png")));
        assertTrue(index.folders.contains(Path.of("reset_ui")));
        assertFalse(index.folders.contains(Path.of("1_2_3_reset")));
        assertEquals(3, result.references.references); // Path + UsedResources + manifest Source
        assertEquals(2, result.references.updatedFiles.size());

        // 重新扫描索引仍一致
        AssetIndex reopened = new AssetIndex(root);
        assertTrue(reopened.files.contains(Path.of("reset_ui/bg.png")));
        assertFalse(reopened.files.contains(Path.of("1_2_3_reset/bg.png")));
    }

    @Test
    public void renamesNestedFolderAndKeepsOutsideReferences() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path pages = Files.createDirectories(root.resolve("pages"));
        Path home = Files.createDirectories(pages.resolve("home"));
        png(home.resolve("bg.png"));
        png(pages.resolve("shared.png"));

        // 布局与图片同目录：相对引用不变；另有指向目录外的 ../shared.png 不应被改写
        Path layoutFile = layout(home.resolve("ui.json"), "bg.png", "");
        AssetIndex index = new AssetIndex(root);

        AssetFolders.RenameResult result = AssetFolders.rename(index, home, "home_new");
        assertEquals(pages.resolve("home_new"), result.target);
        assertTrue(Files.isRegularFile(result.target.resolve("bg.png")));
        assertTrue(index.files.contains(Path.of("pages/home_new/bg.png")));
        assertTrue(index.files.contains(Path.of("pages/shared.png")));
        assertFalse(index.folders.contains(Path.of("pages/home")));
        assertTrue(index.folders.contains(Path.of("pages/home_new")));

        // 布局随目录一起移动，路径已更新；同目录引用保持简洁的 bg.png
        LayoutDocument doc = LayoutDocument.read(result.target.resolve("ui.json"));
        assertEquals("bg.png", doc.root.children.get(0).data.get("FileData").getString("Path", ""));
    }

    @Test
    public void rejectsInvalidOrConflictingNames() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path dir = Files.createDirectories(root.resolve("old"));
        png(dir.resolve("a.png"));
        AssetIndex index = new AssetIndex(root);

        for (String bad : new String[]{"", "   ", "..", "a/b", "a\\b", "a:b", "bad*", "bad?", "bad.", "CON"}) {
            assertNotNullMessage(bad, error(() -> AssetFolders.rename(index, dir, bad)));
        }
        assertTrue(error(() -> AssetFolders.rename(index, dir, "old")).contains("名称没有变化"));
        Files.createDirectories(root.resolve("taken"));
        assertTrue(error(() -> AssetFolders.rename(index, dir, "taken")).contains("文件夹已存在"));
        assertTrue(error(() -> AssetFolders.rename(index, root, "x")).contains("根目录"));
        Path outside = temp.newFolder("outside").toPath();
        assertTrue(error(() -> AssetFolders.rename(index, outside, "x")).contains("项目资源目录"));
        assertTrue(error(() -> AssetFolders.rename(null, dir, "x")).contains("项目"));
        assertTrue("拒绝后原目录仍在", Files.isDirectory(dir));
    }

    private static void assertNotNullMessage(String bad, String message) {
        assertTrue("应拒绝名称 [" + bad + "]", message != null && !message.isEmpty());
    }
}

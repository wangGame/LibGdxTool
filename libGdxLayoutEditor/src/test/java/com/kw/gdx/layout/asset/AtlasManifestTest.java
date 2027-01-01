package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest.Atlas;
import com.kw.gdx.layout.asset.AtlasManifest.AddResult;
import com.kw.gdx.layout.asset.AtlasManifest.RemoveResult;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.ui.Library;




import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import static org.junit.Assert.*;

/** 可编辑合图文件：创建、拖入单图重新打包、生成 Cocos plist 兼容输出、索引与拖放目标识别。 */
public class AtlasManifestTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static Path image(Path file, int w, int h, Color color) throws IOException {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        // 用 PNG 字节写入 .jpg 文件，避免无图形环境的 JPEG 编码器差异；读取端按内容解码
        Files.write(file, out.toByteArray());
        return file;
    }

    private static Art region(List<Art> regions, String name) {
        for (Art art : regions) if (name.equals(art.region)) return art;
        return null;
    }

    @Test public void uniqueOwnershipAndIndexRefresh() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path a = AtlasManifest.destination(root, "first");
        Path b = AtlasManifest.destination(root, "second");
        AtlasManifest.create(a);
        AtlasManifest.create(b);
        Path png = image(root.resolve("icons/play.png"), 12, 12, Color.RED);
        Path other = image(root.resolve("other/play.png"), 12, 12, Color.BLUE);
        AssetIndex index = new AssetIndex(root);
        Art single = new Art(png, png, null, 0, 0, 0, 0, false);
        assertTrue(index.packedVersions(single).isEmpty());
        AtlasManifest.add(a, png, root);
        index.invalidateTextures();
        Art frame = index.packedVersions(single).get(0);
        assertEquals("icons/play", frame.region);
        assertEquals(root.resolve("first.plist"), frame.file);
        assertEquals(12, index.packedFrame(frame).w);
        assertSame(index.packedFrame(frame), index.packedFrame(frame));
        assertTrue(index.packedVersions(frame).isEmpty());
        AtlasManifest.Conflict ex = assertThrows(AtlasManifest.Conflict.class,
                () -> AtlasManifest.addAll(b, java.util.Arrays.asList(other, png), root));
        assertTrue(ex.getMessage().contains("first.atlas.json"));
        assertTrue(AtlasManifest.read(b).entries.isEmpty());
        assertTrue(AtlasManifest.add(b, other, root).added);
        assertFalse(AtlasManifest.add(a, png, root).added);
        AtlasManifest.remove(a, frame.region);
        index.invalidateTextures();
        assertTrue(index.packedVersions(single).isEmpty());
        assertTrue(AtlasManifest.add(b, png, root).added);
    }

    @Test
    public void createAndDragSingleImagesIntoAtlas() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path target = AtlasManifest.destination(dir, "ui");
        assertEquals(dir.resolve("ui.atlas.json"), target);

        Atlas blank = AtlasManifest.create(target);
        assertTrue(Files.isRegularFile(blank.plist));
        assertTrue(Files.isRegularFile(blank.page));
        assertEquals(2, ImageIO.read(blank.page.toFile()).getWidth());
        assertTrue("空白合图应生成合法空 frames plist", AssetIndex.regions(target).isEmpty());

        Path a = image(root.resolve("images/a.png"), 10, 8, Color.RED);
        Path b = image(root.resolve("images/sub/btn.jpg"), 14, 6, Color.BLUE);
        AddResult first = AtlasManifest.add(target, a, root);
        assertTrue(first.added);
        assertEquals("images/a", first.entry.region);
        AddResult second = AtlasManifest.add(target, b, root);
        assertTrue(second.added);
        assertEquals("images/sub/btn", second.entry.region);

        Atlas atlas = AtlasManifest.read(target);
        assertEquals(2, atlas.entries.size());
        List<Art> regions = AssetIndex.regions(target);
        assertEquals(2, regions.size());
        Art ra = region(regions, "images/a"), rb = region(regions, "images/sub/btn");
        assertNotNull("单图 a 应出现在合图子图中", ra);
        assertNotNull("单图 b 应出现在合图子图中", rb);
        assertEquals(10, ra.w);
        assertEquals(8, ra.h);
        assertEquals(14, rb.w);
        assertEquals(6, rb.h);
        assertEquals(second.atlas.plist, ra.file);
        assertEquals(second.atlas.page, ra.page);
        // 贴图像素保持原色，且按 plist 坐标能取到对应单图
        BufferedImage sheet = ImageIO.read(atlas.page.toFile());
        assertEquals(second.atlas.page, atlas.page);
        assertNotNull("PNG 贴图应写出", sheet);
        assertEquals(new Color(sheet.getRGB(ra.x + 1, ra.y + 1)).getRed(), Color.RED.getRed());
        assertEquals(new Color(sheet.getRGB(rb.x + 1, rb.y + 1)).getBlue(), Color.BLUE.getBlue());

        AddResult duplicate = AtlasManifest.add(target, a, root);
        assertFalse("重复拖入同一单图不应重复打包", duplicate.added);
        assertEquals(2, AtlasManifest.read(target).entries.size());

        AssetIndex index = new AssetIndex(root);
        Path manifestRel = root.relativize(target);
        assertTrue("manifest 应进入资源列表", index.files.contains(manifestRel));
        assertFalse("生成的 plist 不应重复显示为普通合图", index.files.contains(root.relativize(atlas.plist)));
        assertFalse("生成的 png 不应重复显示为单图", index.files.contains(root.relativize(atlas.page)));
        assertNotNull("纹理选择器应拿到 manifest 生成的子图",
                region(index.textures(), "images/a"));
        assertTrue(ResourceTree.pack(manifestRel));
        assertTrue(ResourceTree.includes(ResourceTree.Category.PACKS, manifestRel));
        assertFalse(ResourceTree.includes(ResourceTree.Category.IMAGES, manifestRel));
    }

    @Test
    public void regionNamesEscapeXmlAndStayUnique() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets2").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path target = AtlasManifest.destination(dir, "pack.atlas.json");
        AtlasManifest.create(target);
        Path png = image(root.resolve("pic/a&b.png"), 6, 6, Color.GREEN);
        Path jpg = image(root.resolve("pic/a&b.jpg"), 7, 5, Color.YELLOW);
        AddResult one = AtlasManifest.add(target, png, root);
        AddResult two = AtlasManifest.add(target, jpg, root);
        assertEquals("pic/a&b", one.entry.region);
        assertEquals("同名不同扩展的单图应自动编号避免覆盖", "pic/a&b_2", two.entry.region);
        List<Art> regions = AssetIndex.regions(target);
        assertEquals(2, regions.size());
        assertNotNull(region(regions, "pic/a&b"));
        assertNotNull(region(regions, "pic/a&b_2"));
    }

    @Test
    public void invalidNamesAndBrokenSourceDoNotCorruptAtlas() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets3").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        for (String bad : new String[]{"", "  ", "a/b", "bad*name"})
            try {
                AtlasManifest.destination(dir, bad);
                fail("非法合图名称应被拒绝: " + bad);
            } catch (IOException expected) {
                assertFalse(expected.getMessage().isEmpty());
            }
        Path target = AtlasManifest.destination(dir, "safe");
        AtlasManifest.create(target);
        try {
            AtlasManifest.destination(dir, "safe");
            fail("同名合图应被拒绝");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("已有同名"));
        }
        Path a = image(root.resolve("images/a.png"), 8, 8, Color.RED);
        AtlasManifest.add(target, a, root);
        byte[] plistBefore = Files.readAllBytes(AtlasManifest.read(target).plist);
        byte[] manifestBefore = Files.readAllBytes(target);
        Files.delete(a);
        Path b = image(root.resolve("images/b.png"), 8, 8, Color.BLUE);
        try {
            AtlasManifest.add(target, b, root);
            fail("源单图缺失时应报错");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("images/a.png"));
        }
        assertArrayEquals("失败时不应改写 plist", plistBefore, Files.readAllBytes(AtlasManifest.read(target).plist));
        assertArrayEquals("失败时不应改写 manifest", manifestBefore, Files.readAllBytes(target));
    }

    @Test
    public void libraryRecognisesAtlasDropTargetsAndSingleImagesOnly() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets4").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path manifest = AtlasManifest.destination(dir, "ui");
        AtlasManifest.create(manifest);
        image(root.resolve("images/a.png"), 4, 4, Color.RED);
        AssetIndex index = new AssetIndex(root);
        assertEquals(manifest, Library.atlasTarget(index, root.relativize(manifest)));
        assertNull("普通 png 不是合图目标", Library.atlasTarget(index, Path.of("images/a.png")));
        assertNull("普通 plist 合图保持现状，不作为拖入目标",
                Library.atlasTarget(index, Path.of("cocos/other.plist")));
        assertEquals("浏览可编辑合图时能定位到合图文件",
                manifest, Library.editableAtlas(index, root.relativize(manifest)));
        assertNull("普通 plist 合图只读，不可移除子图",
                Library.editableAtlas(index, Path.of("cocos/other.plist")));
        assertNull("资源分类不可移除子图", Library.editableAtlas(index, ResourceTree.Category.ALL));
        Path single = root.resolve("images/a.png").toAbsolutePath().normalize();
        Art png = new Art(single, single, null, 0, 0, 0, 0, false);
        assertSame(png, Library.singleArt(new Library.ArtTransfer(png)));
        Art atlasRegion = new Art(manifest, manifest.resolveSibling("ui.png"), "images/a", 0, 0, 4, 4, false);
        assertNull("合图子图不能再拖进合图目标", Library.singleArt(new Library.ArtTransfer(atlasRegion)));
        Art font = new Art(root.resolve("font/a.fnt"), root.resolve("font/a.fnt"), null, 0, 0, 0, 0, false);
        assertNull("字体不能被合入合图", Library.singleArt(new Library.ArtTransfer(font)));
        assertNull(Library.singleArt(null));
    }

    @Test
    public void removesRegionRepacksRemainingAndCanBecomeEmptyAgain() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets5").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path target = AtlasManifest.destination(dir, "ui");
        AtlasManifest.create(target);
        Path a = image(root.resolve("images/a.png"), 10, 8, Color.RED);
        Path b = image(root.resolve("images/b.jpg"), 14, 6, Color.BLUE);
        Path c = image(root.resolve("images/c.png"), 6, 6, Color.GREEN);
        AtlasManifest.add(target, a, root);
        AtlasManifest.add(target, b, root);
        AtlasManifest.add(target, c, root);

        RemoveResult removedB = AtlasManifest.remove(target, "images/b");
        assertEquals("images/b", removedB.removed.region);
        assertEquals(2, removedB.atlas.entries.size());
        assertTrue("移除子图不应删除来源单图", Files.isRegularFile(b));
        List<Art> regions = AssetIndex.regions(target);
        assertEquals(2, regions.size());
        assertNull("被移除的子图不应再出现在 plist", region(regions, "images/b"));
        Art ra = region(regions, "images/a"), rc = region(regions, "images/c");
        assertNotNull(ra);
        assertNotNull(rc);
        assertEquals(10, ra.w);
        assertEquals(8, ra.h);
        assertEquals(6, rc.w);
        assertEquals(6, rc.h);
        BufferedImage sheet = ImageIO.read(removedB.atlas.page.toFile());
        assertEquals(Color.RED.getRed(), new Color(sheet.getRGB(ra.x + 1, ra.y + 1)).getRed());
        assertEquals(Color.GREEN.getGreen(), new Color(sheet.getRGB(rc.x + 1, rc.y + 1)).getGreen());
        String manifestText = Files.readString(target);
        assertFalse("manifest 不应再包含被移除条目", manifestText.contains("b.jpg"));

        RemoveResult removedA = AtlasManifest.remove(target, "images/a");
        assertEquals(1, removedA.atlas.entries.size());
        assertEquals(6, AssetIndex.regions(target).get(0).w);

        RemoveResult last = AtlasManifest.remove(target, "images/c");
        assertTrue(last.atlas.entries.isEmpty());
        assertTrue("移除最后一张后合图回到空状态", AssetIndex.regions(target).isEmpty());
        BufferedImage empty = ImageIO.read(last.atlas.page.toFile());
        assertEquals(2, empty.getWidth());
        assertEquals(2, empty.getHeight());

        // 空合图仍可重新合入，移除后名字可以再次使用
        AddResult again = AtlasManifest.add(target, a, root);
        assertTrue(again.added);
        assertEquals("images/a", again.entry.region);
        assertNotNull(region(AssetIndex.regions(target), "images/a"));
    }

    @Test
    public void removeRejectsUnknownRegionAndLeavesFilesUntouchedOnFailure() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("assets6").toPath());
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path target = AtlasManifest.destination(dir, "ui");
        AtlasManifest.create(target);
        Path a = image(root.resolve("images/a.png"), 8, 8, Color.RED);
        Path b = image(root.resolve("images/b.png"), 8, 8, Color.BLUE);
        AtlasManifest.add(target, a, root);
        AtlasManifest.add(target, b, root);
        Atlas atlas = AtlasManifest.read(target);
        byte[] manifestBefore = Files.readAllBytes(target);
        byte[] plistBefore = Files.readAllBytes(atlas.plist);
        byte[] pageBefore = Files.readAllBytes(atlas.page);
        try {
            AtlasManifest.remove(target, "images/missing");
            fail("移除不存在的子图应报错");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("没有子图"));
        }
        assertArrayEquals(manifestBefore, Files.readAllBytes(target));
        assertArrayEquals(plistBefore, Files.readAllBytes(atlas.plist));
        assertArrayEquals(pageBefore, Files.readAllBytes(atlas.page));

        // 另一张来源单图缺失导致无法重新打包时，移除应整体失败且不改写任何文件
        Files.delete(a);
        try {
            AtlasManifest.remove(target, "images/b");
            fail("剩余子图来源缺失时应报错");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("images/a.png"));
        }
        assertArrayEquals("失败时 manifest 不应改写", manifestBefore, Files.readAllBytes(target));
        assertArrayEquals("失败时 plist 不应改写", plistBefore, Files.readAllBytes(atlas.plist));
        assertArrayEquals("失败时 png 不应改写", pageBefore, Files.readAllBytes(atlas.page));
    }
}

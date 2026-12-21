package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest.Atlas;

import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ImageImport;
import com.kw.gdx.layout.ui.Library;



import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import static org.junit.Assert.*;

/**
 * 合图拖放增强：整个目录递归展开为图片、资源列表多选一次合入、合图只收单图。
 */
public class AtlasDropMultiTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static Path image(Path file, int w, int h) throws Exception {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, w, h);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        Files.write(file, out.toByteArray());
        return file;
    }

    private static Art art(Path file, String region) {
        return new Art(file, file, region, 0, 0, 1, 1, false);
    }

    /** 目录递归展开为其中的图片（含子目录），非图片忽略，单文件原样保留。 */
    @Test
    public void expandsDirectoriesIntoImages() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path dir = Files.createDirectories(root.resolve("pack"));
        Path nested = Files.createDirectories(dir.resolve("sub"));
        Path a = image(dir.resolve("a.png"), 2, 2);
        Path b = image(nested.resolve("b.png"), 3, 3);
        Path c = image(nested.resolve("c.jpg"), 4, 4);
        Files.write(dir.resolve("readme.txt"), "x".getBytes());

        List<Path> expanded = ImageImport.expandDirectories(Arrays.asList(dir, root.resolve("loose.png")));
        assertEquals(4, expanded.size());
        assertTrue(expanded.contains(a));
        assertTrue(expanded.contains(b));
        assertTrue(expanded.contains(c));
        assertFalse("非图片不应展开", expanded.toString().contains("readme.txt"));
        assertTrue("单文件原样保留", expanded.contains(root.resolve("loose.png")));
        assertTrue("目录内按路径排序", expanded.indexOf(a) < expanded.indexOf(b));
    }

    /** 多选载荷携带全部单图，合图 drop 能一次取出多张，并过滤掉合图子图 / 字体。 */
    @Test
    public void multiArtTransferFeedsAtlasDrop() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Art a = art(root.resolve("a.png"), null);
        Art b = art(root.resolve("b.png"), null);
        Art region = art(root.resolve("ui.png"), "a");
        Art font = art(root.resolve("f.fnt"), null);

        Transferable transfer = new Library.ArtTransfer(Arrays.asList(a, b, region, font));
        assertTrue("应暴露多选 flavor", transfer.isDataFlavorSupported(Library.ARTS_FLAVOR));
        Object payload = transfer.getTransferData(Library.ARTS_FLAVOR);
        assertTrue(payload instanceof List);
        assertEquals(4, ((List<?>) payload).size());

        List<Art> atlasable = Library.droppedAtlassableArts(transfer);
        assertEquals(2, atlasable.size());
        assertSame(a, atlasable.get(0));
        assertSame(b, atlasable.get(1));
        assertSame("兼容旧单张读取", a, Library.singleArt(transfer));

        // 字体 / 合图子图单独存在时不接受
        assertTrue(Library.droppedAtlassableArts(new Library.ArtTransfer(font)).isEmpty());
        assertTrue(Library.droppedAtlassableArts(new Library.ArtTransfer(region)).isEmpty());
        assertTrue(Library.droppedAtlassableArts(null).isEmpty());
    }

    /** 单张 ArtTransfer 仍兼容旧 flavor 与字符串，不影响画布 / 属性面板拖放。 */
    @Test
    public void singleArtTransferStaysCompatible() throws Exception {
        Art a = art(java.nio.file.Paths.get("x.png"), null);
        Transferable transfer = new Library.ArtTransfer(a);
        assertSame(a, transfer.getTransferData(Library.ART_FLAVOR));
        assertEquals("x.png", transfer.getTransferData(DataFlavor.stringFlavor));
        assertEquals(1, ((List<?>) transfer.getTransferData(Library.ARTS_FLAVOR)).size());
    }

    /** 批量合入：多张单图一次写入同一个合图，全部生成子图。 */
    @Test
    public void batchAddsAllSelectedImagesToAtlas() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path dir = Files.createDirectories(root.resolve("cocos"));
        Path manifest = AtlasManifest.destination(dir, "ui");
        AtlasManifest.create(manifest);
        Path a = image(root.resolve("images/a.png"), 4, 4);
        Path b = image(root.resolve("images/b.png"), 5, 5);
        Path c = image(root.resolve("images/c.png"), 6, 6);

        for (Path src : Arrays.asList(a, b, c))
            assertTrue(AtlasManifest.add(manifest, src, root).added);

        Atlas atlas = AtlasManifest.read(manifest);
        assertEquals(3, atlas.entries.size());
        List<String> regions = new ArrayList<>();
        for (AtlasManifest.Entry e : atlas.entries) regions.add(e.region);
        assertTrue(regions.toString(), regions.containsAll(Arrays.asList("images/a", "images/b", "images/c")));
        assertTrue(Files.isRegularFile(atlas.plist));
        assertTrue(Files.isRegularFile(atlas.page));
    }
}

package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import com.badlogic.gdx.utils.JsonValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** 纹理选择器的数据来源：单图与合图子图收集、当前纹理匹配、显示名与九宫格边距校验。 */
public class TextureChoiceTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static Art find(List<Art> textures, String pathSuffix, String region) {
        for (Art art : textures) {
            String file = art.file.toString().replace('\\', '/');
            if (file.endsWith(pathSuffix) && (region == null ? art.region == null : region.equals(art.region)))
                return art;
        }
        return null;
    }

    @Test
    public void texturesCollectImagesAndAtlasRegionsSkippingInvalid() throws Exception {
        Path project = temp.newFolder("proj").toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        write(assets.resolve("images/a.png"), "");
        write(assets.resolve("images/sub/hero.jpg"), "");
        write(assets.resolve("atlas/ui.png"), "");
        write(assets.resolve("atlas/ui.atlas"),
                "ui.png\nsize:64,64\nfilter:Linear,Linear\nbtn\nbounds:0,0,16,16\nicon\nbounds:16,0,16,16\n");
        write(assets.resolve("broken/garbage.plist"), "not a plist");
        write(assets.resolve("font/ignore.fnt"), "not a font");

        AssetIndex index = new AssetIndex(assets);
        List<Art> textures = index.textures();
        assertNotNull("纹理列表应被缓存", index.textures());
        assertTrue("a.png 应在纹理列表中", find(textures, "images/a.png", null) != null);
        assertTrue("hero.jpg 应在纹理列表中", find(textures, "images/sub/hero.jpg", null) != null);
        assertNotNull("合图子图 btn 应被收集", find(textures, "atlas/ui.atlas", "btn"));
        assertNotNull("合图子图 icon 应被收集", find(textures, "atlas/ui.atlas", "icon"));
        for (Art art : textures) {
            assertFalse("字体不应进入纹理列表", art.font());
            assertTrue("列表只含可替换纹理", art.texture());
        }
        // 损坏的 plist 不应影响其他资源
        assertNull(find(textures, "broken/garbage.plist", null));

        assertEquals("a.png", AssetIndex.textureName(find(textures, "images/a.png", null), assets));
        Art btn = find(textures, "atlas/ui.atlas", "btn");
        assertEquals("btn  ·  ui.atlas", AssetIndex.textureName(btn, assets));
        assertEquals("atlas/ui.atlas  /  btn", AssetIndex.textureTooltip(btn, assets));
        assertEquals("images/a.png", AssetIndex.textureTooltip(find(textures, "images/a.png", null), assets));
    }

    @Test
    public void matchesCurrentFileDataForImageAndAtlasRegion() throws Exception {
        Path project = temp.newFolder("proj2").toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        write(assets.resolve("images/a.png"), "");
        write(assets.resolve("atlas/ui.png"), "");
        write(assets.resolve("atlas/ui.atlas"), "ui.png\nsize:64,64\nfilter:Linear,Linear\nbtn\nbounds:0,0,16,16\n");
        AssetIndex index = new AssetIndex(assets);
        Art image = find(index.textures(), "images/a.png", null);
        Art region = find(index.textures(), "atlas/ui.atlas", "btn");

        assertTrue(AssetIndex.matchesTexture(image, "images/a.png", "", assets));
        assertTrue(AssetIndex.matchesTexture(image, "./images\\a.png", null, assets));
        assertFalse("带 Plist 时不应匹配独立图片", AssetIndex.matchesTexture(image, "images/a.png", "atlas/ui.atlas", assets));
        assertFalse(AssetIndex.matchesTexture(image, "images/b.png", "", assets));

        assertTrue(AssetIndex.matchesTexture(region, "btn.png", "atlas/ui.atlas", assets));
        assertTrue("加载器按去掉 .png 后的名称查找区域", AssetIndex.matchesTexture(region, "btn", "atlas/ui.atlas", assets));
        assertFalse(AssetIndex.matchesTexture(region, "btn.png", "", assets));
        assertFalse(AssetIndex.matchesTexture(region, "icon.png", "atlas/ui.atlas", assets));
        assertFalse(AssetIndex.matchesTexture(region, "btn.png", "atlas/other.atlas", assets));

        // base 指向 cocos 子目录时路径按 ../ 换算，仍能匹配文档中的相对路径
        Path cocos = Files.createDirectories(assets.resolve("cocos"));
        assertTrue(AssetIndex.matchesTexture(image, "../images/a.png", "", cocos));
        assertEquals("images/a.png", AssetIndex.relative(assets, assets.resolve("images/a.png")));
    }

    @Test
    public void artTextureClassification() {
        Path png = temp.getRoot().toPath().resolve("a.png");
        assertTrue(new Art(png, png, null, 0, 0, 0, 0, false).texture());
        assertFalse(new Art(png, png, null, 0, 0, 0, 0, false).font());
        Path atlas = temp.getRoot().toPath().resolve("ui.atlas");
        assertTrue("合图子图可换纹理", new Art(atlas, png, "btn", 0, 0, 1, 1, false).texture());
        assertFalse("合图文件本身不是可换纹理", new Art(atlas, png, null, 0, 0, 0, 0, false).texture());
        Path fnt = temp.getRoot().toPath().resolve("a.fnt");
        assertFalse(new Art(fnt, fnt, null, 0, 0, 0, 0, false).texture());
    }

    @Test
    public void ninePatchMarginsValidateAgainstNewTextureSize() {
        LayoutDocument doc = LayoutDocument.blank();
        LayoutDocument.Node node = doc.insert(doc.root, "pic", "images/a.png", "", 0, 0, 100, 100);
        node.data.addChild("Scale9Enable", new JsonValue(true));
        node.data.addChild("Scale9OriginX", new JsonValue(10));
        node.data.addChild("Scale9OriginY", new JsonValue(12));
        node.data.addChild("Scale9Width", new JsonValue(80));
        node.data.addChild("Scale9Height", new JsonValue(70));
        int[] margins = Artwork.nineMargins(node, 100, 100);
        assertArrayEquals(new int[]{10, 10, 12, 18}, margins);
        try {
            Artwork.nineMargins(node, 60, 60);
            fail("新纹理小于边距时应拒绝");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("九宫格"));
        }
    }
}

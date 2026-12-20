package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AnimAssets.Sources;

import com.kw.gdx.layout.asset.AnimAssets;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class AnimAssetsTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void scansSpineAndParticleFiles() throws Exception {
        Path root = Files.createDirectories(tmp.getRoot().toPath().resolve("assets"));
        // 有效 Spine：同名 atlas + skeleton/animations 内容
        Path hero = root.resolve("spine/hero.json");
        write(hero, "{\"skeleton\":{\"spine\":\"4.1\"},\"animations\":{\"idle\":{}}}");
        write(root.resolve("spine/hero.atlas"), "");
        // 有效二进制骨骼 + 同目录唯一 atlas
        Path bone = root.resolve("single/bone.skel");
        Files.createDirectories(bone.getParent());
        Files.write(bone, new byte[]{1, 2, 3});
        write(root.resolve("single/ui.atlas"), "");
        // 无效：有 atlas 但不是 Spine JSON（普通布局文件）
        write(root.resolve("cocos/layout.json"), "{\"Content\":{}}");
        write(root.resolve("cocos/layout.atlas"), "");
        // 无效：Spine JSON 但没有 atlas
        write(root.resolve("spine/naked.json"), "{\"skeleton\":{},\"animations\":{}}");
        // 粒子：.p 与无扩展名 p1 文本；同目录图片与非粒文本不算
        Path fire = root.resolve("fx/fire.p");
        write(fire, "p1\nanything");
        Path spark = root.resolve("fx/spark");
        write(spark, "p1\n- Delay -");
        write(root.resolve("fx/readme.txt"), "hello\nworld");
        Files.write(root.resolve("fx/tex.png"), new byte[]{(byte) 0x89, 'P', 'N', 'G'});

        AnimAssets.Sources sources = AnimAssets.scan(root);
        assertEquals(2, sources.spines.size());
        assertTrue(sources.spines.contains(hero.toAbsolutePath().normalize()));
        assertTrue(sources.spines.contains(bone.toAbsolutePath().normalize()));
        assertEquals(2, sources.particles.size());
        assertTrue(sources.particles.contains(fire.toAbsolutePath().normalize()));
        assertTrue(sources.particles.contains(spark.toAbsolutePath().normalize()));
        assertEquals("spine/hero.json", AnimAssets.display(root, hero));
    }

    @Test
    public void atlasResolutionFallsBackToSingleAtlasInFolder() throws Exception {
        Path root = Files.createDirectories(tmp.getRoot().toPath().resolve("assets"));
        Path spineDir = Files.createDirectories(root.resolve("vfx"));
        Path skeleton = spineDir.resolve("dragon.json");
        write(skeleton, "{\"skeleton\":{},\"animations\":{}}");
        write(spineDir.resolve("dragon.atlas"), "");
        assertEquals(spineDir.resolve("dragon.atlas"), AnimAssets.atlasFor(skeleton));

        Path single = Files.createDirectories(root.resolve("single"));
        Path bone = single.resolve("bone.json");
        write(bone, "{\"skeleton\":{},\"animations\":{}}");
        assertNull("同名 atlas 不存在且目录无 atlas", AnimAssets.atlasFor(bone));
        Path ui = single.resolve("ui.atlas");
        write(ui, "");
        assertEquals(ui, AnimAssets.atlasFor(bone));

        // 同目录多个 atlas 时必须有同名 atlas
        write(single.resolve("other.atlas"), "");
        assertNull(AnimAssets.atlasFor(bone));
        Path same = single.resolve("bone.atlas");
        write(same, "");
        assertEquals(same, AnimAssets.atlasFor(bone));
        assertFalse(AnimAssets.isParticle(skeleton, "dragon.json"));
        assertNotNull(AnimAssets.scan(root));
    }
}

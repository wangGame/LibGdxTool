package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;


import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 目录刷新：外部新增 / 删除文件后，重新构造 AssetIndex 应立刻反映变化。 */
public class AssetIndexRefreshTest {

    private static void touch(Path file) throws Exception {
        Files.write(file, file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void rescanPicksUpExternalAdditionsAndDeletions() throws Exception {
        Path root = Files.createTempDirectory("asset-index-refresh");
        Path removed = root.resolve("old.png");
        touch(removed);

        AssetIndex before = new AssetIndex(root);
        assertTrue(before.files.contains(Path.of("old.png")));
        assertFalse(before.files.contains(Path.of("new.png")));
        assertTrue(before.layouts.isEmpty());

        Files.delete(removed);
        touch(root.resolve("new.png"));
        touch(root.resolve("page.json"));

        AssetIndex after = new AssetIndex(root);
        assertFalse(after.files.contains(Path.of("old.png")));
        assertTrue(after.files.contains(Path.of("new.png")));
        assertTrue(after.layouts.contains(Path.of("page.json")));
    }

    @Test
    public void slicedSourceJsonIsNotListedAsLayout() throws Exception {
        Path root = Files.createTempDirectory("asset-index-slice");
        String slice = "{\"skeleton\":{\"images\":\"images/\",\"width\":1080,\"height\":1920},"
                + "\"bones\":[{\"name\":\"root\"}],"
                + "\"slots\":[{\"name\":\"bg\",\"attachment\":\"bg\"}],"
                + "\"skins\":{\"default\":{\"bg\":{\"bg\":{\"x\":540,\"y\":960,"
                + "\"width\":1080,\"height\":1920}}}},\"animations\":{\"animation\":{}}}";
        Files.write(root.resolve("1_2_3_reset.json"), slice.getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("1_2_3_reset.layout.json"), "{}".getBytes(StandardCharsets.UTF_8));

        AssetIndex index = new AssetIndex(root);
        assertTrue(index.layouts.contains(Path.of("1_2_3_reset.layout.json")));
        assertFalse(index.layouts.contains(Path.of("1_2_3_reset.json")));
    }
}

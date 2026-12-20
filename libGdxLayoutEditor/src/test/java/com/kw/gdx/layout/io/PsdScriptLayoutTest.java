package com.kw.gdx.layout.io;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.io.SlicedImportFormat;


import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/**
 * 校验 Photoshop 脚本（tools/PsdSliceLayout.jsx）直接产出的 .layout.json：
 * 脚本不再输出中间的 Spine 描述 JSON，而是按本测试里的结构写出 Cocos 运行时 JSON，
 * 必须能被编辑器直接打开，且坐标 / 尺寸 / 图片路径正确。
 */
public class PsdScriptLayoutTest {

    private static Path write(Path dir, String name, String json) throws Exception {
        Path file = dir.resolve(name);
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    /** 与 JSX run() 里拼出的字符串结构一致（仅缩进不同）。 */
    private static String scriptOutput(String baseName, String pngDir, String children) {
        return "{\n"
            + "  \"Name\": \"" + baseName + "\",\n"
            + "  \"Type\": \"Scene\",\n"
            + "  \"Version\": \"3.10.0.0\",\n"
            + "  \"Content\": {\n"
            + "    \"Content\": {\n"
            + "      \"ctype\": \"GameFileData\",\n"
            + "      \"UsedResources\": [],\n"
            + "      \"AnimationList\": [],\n"
            + "      \"Animation\": {\"Duration\": 0, \"Speed\": 1, \"Timelines\": [], \"ctype\": \"TimelineActionData\"},\n"
            + "      \"ObjectData\": {\n"
            + "        \"Name\": \"Root\",\n"
            + "        \"ctype\": \"SingleNodeObjectData\",\n"
            + "        \"Size\": {\"X\": 1080, \"Y\": 1920},\n"
            + (children.isEmpty() ? "" : "        \"Children\": [\n" + children + "\n        ]\n")
            + "      }\n"
            + "    }\n"
            + "  }\n"
            + "}";
    }

    private static String sprite(String name, String path, int w, int h, double x, double y) {
        return "\t\t\t{\"Name\":\"" + name + "\",\"ctype\":\"SpriteObjectData\","
            + "\"FileData\":{\"Type\":\"Normal\",\"Path\":\"" + path + "\",\"Plist\":\"\"},"
            + "\"Size\":{\"X\":" + w + ",\"Y\":" + h + "},"
            + "\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
            + "\"Position\":{\"X\":" + x + ",\"Y\":" + y + "}}";
    }

    @Test
    public void scriptOutputIsDirectlyOpenableWithCorrectNodes() throws Exception {
        Path dir = Files.createTempDirectory("psd-script-layout-test");
        String children = sprite("bg", "1_2_3_reset/bg.png", 1080, 1920, 540, 960) + ",\n"
            + sprite("mask", "1_2_3_reset/mask.png", 64, 32, 123.5, 456.5);
        Path layout = write(dir, "1_2_3_reset.layout.json",
            scriptOutput("1_2_3_reset", "1_2_3_reset/", children));

        LayoutDocument doc = LayoutDocument.read(layout);
        assertEquals(1080f, doc.width, .01f);
        assertEquals(1920f, doc.height, .01f);
        assertEquals(2, doc.root.children.size());

        JsonValue bg = doc.root.children.get(0).data;
        assertEquals("SpriteObjectData", bg.getString("ctype", ""));
        assertEquals("1_2_3_reset/bg.png", bg.get("FileData").getString("Path", ""));
        assertEquals(1080f, bg.get("Size").getFloat("X", 0), .01f);
        assertEquals(540f, bg.get("Position").getFloat("X", 0), .01f);

        JsonValue mask = doc.root.children.get(1).data;
        assertEquals(123.5f, mask.get("Position").getFloat("X", 0), .01f);
        assertEquals(456.5f, mask.get("Position").getFloat("Y", 0), .01f);
        assertEquals(.5f, mask.get("AnchorPoint").getFloat("ScaleX", 0), .01f);
    }

    @Test
    public void scriptOutputWithoutLayersStillOpensAsEmptyCanvas() throws Exception {
        Path dir = Files.createTempDirectory("psd-script-empty-test");
        Path layout = write(dir, "empty.layout.json", scriptOutput("empty", "", ""));

        LayoutDocument doc = LayoutDocument.read(layout);
        assertEquals(1080f, doc.width, .01f);
        assertEquals(1920f, doc.height, .01f);
        assertTrue(doc.root.children.isEmpty());
    }

    @Test
    public void scriptOutputIsIndexedAsLayoutNotAsSlicedSource() throws Exception {
        Path dir = Files.createTempDirectory("psd-script-index-test");
        String children = sprite("bg", "1_2_3_reset/bg.png", 1080, 1920, 540, 960);
        write(dir, "1_2_3_reset.layout.json",
            scriptOutput("1_2_3_reset", "1_2_3_reset/", children));

        AssetIndex index = new AssetIndex(dir);
        assertTrue("脚本直接产出的布局必须出现在布局列表",
            index.layouts.stream().anyMatch(p -> p.toString().endsWith("1_2_3_reset.layout.json")));
        assertFalse("布局 JSON 不应被误判成切图描述",
            SlicedImportFormat.isSlicedJson(dir.resolve("1_2_3_reset.layout.json")));
    }
}

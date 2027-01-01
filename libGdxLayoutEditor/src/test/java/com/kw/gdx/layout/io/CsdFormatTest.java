package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.io.CsdFormat;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/** .csd (XML) 与 cocos 运行时 JSON 的双向转换测试。 */
public class CsdFormatTest {
    @Test public void studioUsesTexturePixelsForEdgesAndSpriteScale() throws Exception {
        Path root = Files.createTempDirectory("csd-pixels");
        Path image = root.resolve("panel.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(229, 99, 2), "png", image.toFile());
        Path manifest = root.resolve("ui.atlas.json");
        com.kw.gdx.layout.asset.AtlasManifest.create(manifest);
        com.kw.gdx.layout.asset.AtlasManifest.add(manifest, image, root);
        LayoutDocument doc = LayoutDocument.blank();
        for (String atlas : new String[]{"", "ui.plist"}) {
            JsonValue data = doc.insert(doc.root, "part", "panel.png", atlas, 0, 0, 230, 428.5f).data;
            data.addChild("Scale9Enable", new JsonValue(true));
            data.addChild("Scale9OriginX", new JsonValue(33));
            data.addChild("Scale9OriginY", new JsonValue(0));
            data.addChild("Scale9Width", new JsonValue(196));
            data.addChild("Scale9Height", new JsonValue(4));
            data.addChild("BottomEage", new JsonValue(0));
        }
        JsonValue sprite = doc.insert(doc.root, "icon", "panel.png", "", 0, 0, 114.5f, 198).data;
        sprite.addChild("Scale", new JsonReader().parse("{ScaleX:-1,ScaleY:0.75}"));
        Path file = root.resolve("test.json");
        new com.kw.gdx.layout.core.LayoutFile(doc, root).save(file, false);
        JsonValue nodes = CsdFormat.fromCsd(CsdFormat.jsonFileToCsd(file), root)
                .get("Content").get("Content").get("ObjectData").get("Children");
        for (int i = 0; i < 2; i++) {
            JsonValue patch = nodes.get(i);
            assertEquals(33, patch.getInt("LeftEage"));
            assertEquals(0, patch.getInt("RightEage"));
            assertEquals(0, patch.getInt("TopEage"));
            assertEquals(95, patch.getInt("BottomEage"));
            assertEquals(428.5, patch.get("Size").getDouble("Y"), 0.001);
        }
        assertEquals(229, nodes.get(2).get("Size").getInt("X"));
        assertEquals(-0.5, nodes.get(2).get("Scale").getDouble("ScaleX"), 0.001);
        assertEquals(1.5, nodes.get(2).get("Scale").getDouble("ScaleY"), 0.001);
    }

    @Test public void exportStudioSceneWithMetadataAndDistinctTags() throws Exception {
        LayoutDocument doc = LayoutDocument.blank();
        LayoutDocument.Node button = doc.insert(doc.root, "play", "btn.png", "", 12, 18, 20, 20);
        button.data.addChild("LabelText", new JsonValue("Line 1\nLine 2\t&继续"));
        button.data.addChild("Scale9Enable", new JsonValue(true));
        button.data.addChild("CodeGenMarks", new JsonReader().parse("{Listener:true}"));
        doc.insert(doc.root, "title", null, "", 0, 0, 64, 64);
        String before = doc.json.toJson(JsonWriter.OutputType.json);
        byte[] data = CsdFormat.toCsd(doc.json);
        String xml = new String(data, StandardCharsets.UTF_8);
        assertTrue(xml.startsWith("<GameFile>\n  <PropertyGroup "));
        assertFalse(xml.contains("CodeGenMarks"));
        assertTrue(xml.contains("ctype=\"GameNodeObjectData\""));
        assertTrue(xml.contains("ctype=\"ImageViewObjectData\""));
        JsonValue copy = CsdFormat.fromCsd(data);
        assertEquals("Scene", copy.getString("Type"));
        java.util.UUID.fromString(copy.getString("ID"));
        assertArrayEquals(data, CsdFormat.toCsd(doc.json));
        JsonValue root = copy.get("Content").get("Content").get("ObjectData");
        assertEquals("SingleNodeObjectData", root.getString("ctype"));
        assertNotEquals(root.get("Children").get(0).getInt("Tag"), root.get("Children").get(1).getInt("Tag"));
        assertEquals("Line 1\nLine 2\t&继续", root.get("Children").get(0).getString("LabelText"));
        assertEquals(before, doc.json.toJson(JsonWriter.OutputType.json));
    }

    @Test public void batchKeepsFoldersAndContinuesAfterFailure() throws Exception {
        Path root = Files.createTempDirectory("csd-layouts");
        Path out = Files.createTempDirectory("csd-output");
        java.util.List<Path> files = java.util.Arrays.asList(Paths.get("a/ui.json"),
                Paths.get("bad.json"), Paths.get("b/ui.json"));
        for (Path rel : files) {
            Files.createDirectories(root.resolve(rel).getParent());
            com.kw.gdx.layout.ui.LayoutBrowser.createScene(root.resolve(rel), 320, 480);
        }
        Files.write(root.resolve("bad.json"), new byte[0]);
        Path existing = Files.createDirectories(out.resolve("a")).resolve("ui.csd");
        Files.write(existing, new byte[]{42});
        CsdFormat.ExportResult first = CsdFormat.exportAll(root,files,out,false);
        assertEquals(1,first.written);
        assertEquals(1,first.skipped);
        assertEquals(1,first.errors.size());
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(existing));
        assertTrue(Files.exists(out.resolve("b/ui.csd")));
        Files.write(out.resolve("bad.csd"), new byte[]{7});
        assertEquals(2,CsdFormat.exportAll(root,files,out,true).written);
        assertArrayEquals(new byte[]{7},Files.readAllBytes(out.resolve("bad.csd")));
        assertNotNull(CsdFormat.fromCsd(Files.readAllBytes(existing)));
    }

    private static final Path PROJECT = Paths.get("D:/java/cocosstudio");

    private static byte[] csd(String name) throws IOException {
        return Files.readAllBytes(PROJECT.resolve(name));
    }

    @Test
    public void importsRealCsdIntoReadableLayout() throws Exception {
        org.junit.Assume.assumeTrue(Files.isRegularFile(PROJECT.resolve("AllFiveEnter.csd")));
        byte[] bytes = csd("AllFiveEnter.csd");
        assertTrue(CsdFormat.isCsd(PROJECT.resolve("AllFiveEnter.csd")));

        byte[] json = CsdFormat.csdToJsonBytes(bytes, PROJECT);
        Path tmp = Files.createTempFile("csd-import", ".json");
        try {
            Files.write(tmp, json);
            LayoutDocument doc = LayoutDocument.read(tmp);
            assertEquals(1080, doc.width, 0);
            assertEquals(1920, doc.height, 0);
            assertNotNull(doc.root);
            assertEquals("SingleNodeObjectData", doc.root.type);

            JsonValue root = new JsonReader().parse(new String(json, StandardCharsets.UTF_8));
            JsonValue obj = root.get("Content").get("Content").get("ObjectData");
            assertEquals("3.10.0.0", root.getString("Version", ""));
            assertEquals("AllFiveEnter", root.getString("Name", ""));
            JsonValue children = obj.get("Children");
            assertTrue("应有子节点", children != null && children.size > 0);

            // 找到图片节点：Plist(.csi) 应被去掉、Type 归正为 Normal，走单图路径
            final boolean[] fixed = {false};
            final int[] count = {0};
            walk(obj, node -> {
                JsonValue f = node.get("FileData");
                if (f == null) return;
                count[0]++;
                if ("MarkedSubImage".equals(f.getString("Type", "")))
                    fail("MarkedSubImage 未归正：" + f);
                if (f.has("Plist")) assertEquals("", f.getString("Plist", ""));
                assertFalse(f.getString("Path", "").isEmpty());
                fixed[0] = true;
            });
            assertTrue("应处理到图片节点", count[0] > 0);
            assertTrue(fixed[0]);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Test
    public void roundTripKeepsStructure() throws Exception {
        org.junit.Assume.assumeTrue(Files.isRegularFile(PROJECT.resolve("FRewardDialog.csd")));
        byte[] json = CsdFormat.csdToJsonBytes(csd("FRewardDialog.csd"), PROJECT);
        byte[] back = CsdFormat.toCsd(new JsonReader().parse(new String(json, StandardCharsets.UTF_8)));
        byte[] again = CsdFormat.csdToJsonBytes(back, PROJECT);

        JsonValue a = new JsonReader().parse(new String(json, StandardCharsets.UTF_8));
        JsonValue b = new JsonReader().parse(new String(again, StandardCharsets.UTF_8));
        JsonValue oa = a.get("Content").get("Content").get("ObjectData");
        JsonValue ob = b.get("Content").get("Content").get("ObjectData");
        assertEquals("名称往返一致", oa.getString("Name", ""), ob.getString("Name", ""));
        assertEquals("版本往返一致", a.getString("Version", ""), b.getString("Version", ""));
        assertEquals("子节点数量一致", oa.get("Children").size, ob.get("Children").size);
        assertEquals("换行后仍可被 read 识别", "FRewardDialog", b.getString("Name", ""));

        // 往返后关键字段（几何 / 资源 / 文字）逐节点保留
        final int[] nodes = {0};
        java.util.Iterator<JsonValue> ia = flatten(oa), ib = flatten(ob);
        while (ia.hasNext() && ib.hasNext()) {
            JsonValue a1 = ia.next(), b1 = ib.next();
            nodes[0]++;
            assertEquals("Name", a1.getString("Name", ""), b1.getString("Name", ""));
            assertEquals("ctype", a1.getString("ctype", ""), b1.getString("ctype", ""));
            assertSameJson("Size", a1.get("Size"), b1.get("Size"));
            assertSameJson("AnchorPoint", a1.get("AnchorPoint"), b1.get("AnchorPoint"));
            assertSameJson("Position", a1.get("Position"), b1.get("Position"));
            assertSameJson("FileData", a1.get("FileData"), b1.get("FileData"));
            assertSameJson("LabelBMFontFile_CNB", a1.get("LabelBMFontFile_CNB"), b1.get("LabelBMFontFile_CNB"));
        }
        assertFalse("往返节点数量应一致", ia.hasNext() || ib.hasNext());
        assertTrue("应比较到节点", nodes[0] > 0);
    }

    @Test
    public void handlesEmptyNodesAndText() throws Exception {
        org.junit.Assume.assumeTrue(Files.isRegularFile(PROJECT.resolve("FRewardDialog.csd")));
        JsonValue json = CsdFormat.fromCsd(csd("FRewardDialog.csd"));
        final int[] text = {0};
        walk(json.get("Content").get("Content").get("ObjectData"), node -> {
            if ("TextBMFontObjectData".equals(node.getString("ctype", ""))) {
                text[0]++;
                assertNotNull("文字节点应有字体文件字段", node.get("LabelBMFontFile_CNB"));
                assertNotNull("文字节点应有 LabelText", node.get("LabelText"));
            }
        });
        assertTrue("应有位图文字节点", text[0] > 0);
        // 空 AnchorPoint / Position 应补零，避免预览 NPE
        JsonValue obj = json.get("Content").get("Content").get("ObjectData");
        walk(obj, node -> {
            JsonValue anchor = node.get("AnchorPoint");
            if (anchor != null) {
                assertTrue(anchor.has("ScaleX"));
                assertTrue(anchor.has("ScaleY"));
            }
        });
    }

    private static void walk(JsonValue node, java.util.function.Consumer<JsonValue> visit) {
        if (node == null) return;
        visit.accept(node);
        JsonValue children = node.get("Children");
        if (children != null) for (JsonValue child : children) walk(child, visit);
    }

    private static java.util.Iterator<JsonValue> flatten(JsonValue node) {
        java.util.List<JsonValue> all = new java.util.ArrayList<>();
        walk(node, all::add);
        return all.iterator();
    }

    private static void assertSameJson(String field, JsonValue a, JsonValue b) {
        if (a == null || b == null) {
            assertNull(field + " 一方缺失", a == null ? b : a);
            return;
        }
        assertEquals(field, a.toJson(JsonWriter.OutputType.json), b.toJson(JsonWriter.OutputType.json));
    }
}

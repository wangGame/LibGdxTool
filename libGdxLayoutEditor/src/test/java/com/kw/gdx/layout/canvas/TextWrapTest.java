package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.edit.Arrange;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.viewport.FitViewport;

import org.junit.Assume;
import org.junit.Test;

import java.awt.GraphicsEnvironment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 文本节点（位图字体 / TTF 文本）也可以「包裹」：尺寸收紧到文字实际渲染大小、锚点不动，可与分组包裹合并为一步撤销。
 * 需要真实 OpenGL 上下文（headless 环境跳过）。
 */
public class TextWrapTest {
    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 40000)
    public void textNodesWrapToRenderedSizeAndUndoWithGroups() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        project = Files.createTempDirectory("layout-text-wrap");
        try {
            prepare();
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 320;
            config.height = 480;
            config.forceExit = false;
            config.title = "Text wrap test";
            // 同 JVM 内前一个 LwjglApplication 会留下静态 Gdx.gl，第二次 setupDisplay 会在建上下文前误调 glViewport
            Gdx.gl = null;
            Gdx.gl20 = null;
            Gdx.gl30 = null;
            new LwjglApplication(new ApplicationAdapter() {
                @Override
                public void create() {
                    appThread = Thread.currentThread();
                    try {
                        verify();
                    } catch (Throwable t) {
                        failure = t;
                        t.printStackTrace();
                    } finally {
                        done.countDown();
                        Gdx.app.exit();
                    }
                }
            }, config);
            assertTrue("文本包裹验证超时", done.await(30, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("文本包裹验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private void prepare() throws Exception {
        Path fontDir = Files.createDirectories(project.resolve("font"));
        for (String name : new String[]{"Din_Blod_30.fnt", "Din_Blod_30.png"})
            Files.copy(repoFile("assets/cocos/font/" + name), fontDir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        String json = "{\"Version\":\"3.10.0.0\",\"Name\":\"Probe\",\"Content\":{\"Content\":{"
                + "\"UsedResources\":[\"font/Din_Blod_30.fnt\"],"
                + "\"Animation\":{\"Duration\":0,\"Speed\":1.0,\"Timelines\":[],\"ctype\":\"TimelineActionData\"},"
                + "\"AnimationList\":[],"
                + "\"ObjectData\":{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Root\",\"Size\":{\"X\":720,\"Y\":1280},"
                + "\"Children\":["
                + "{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Card\",\"Size\":{\"X\":400,\"Y\":300},"
                + "\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},\"Position\":{\"X\":360,\"Y\":700},\"Children\":["
                + "{\"ctype\":\"TextBMFontObjectData\",\"Name\":\"Title\","
                + "\"LabelBMFontFile_CNB\":{\"Type\":\"Normal\",\"Path\":\"font/Din_Blod_30.fnt\",\"Plist\":\"\"},"
                + "\"LabelText\":\"Rate Us\",\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":180,\"Y\":150},\"Size\":{\"X\":300,\"Y\":200}}"
                + "]},"
                + "{\"ctype\":\"TextObjectData\",\"Name\":\"Caption\","
                + "\"FontResource\":{\"Type\":\"Normal\",\"Path\":\"fonts/not-there.ttf\",\"Plist\":\"\"},"
                + "\"FontSize\":40,\"LabelText\":\"Wrap Me\",\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":40,\"Y\":300},\"Size\":{\"X\":20,\"Y\":10}},"
                + "{\"ctype\":\"TextBMFontObjectData\",\"Name\":\"Blank\","
                + "\"LabelBMFontFile_CNB\":{\"Type\":\"Normal\",\"Path\":\"font/Din_Blod_30.fnt\",\"Plist\":\"\"},"
                + "\"LabelText\":\"\",\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":100,\"Y\":100},\"Size\":{\"X\":80,\"Y\":40}}"
                + "]}}}}";
        Files.write(project.resolve("Probe.json"), json.getBytes(StandardCharsets.UTF_8));
    }

    private static float rounded(float value) {
        return Pose.hundredths(value).floatValue();
    }

    private static float json(Node n, String key, String axis) {
        return n.data.get(key).getFloat(axis);
    }

    private void verify() throws Exception {
        Stage stage = new Stage(new FitViewport(720, 1280));
        LayoutDocument doc = LayoutDocument.read(project.resolve("Probe.json"));
        PreviewScene scene = new PreviewScene(doc, project);
        try {
            scene.create();
            stage.addActor(scene.root);
            stage.draw();

            Node card = child(scene, "Card");
            Node title = child(scene, "Title");
            Node caption = child(scene, "Caption");
            Node blank = child(scene, "Blank");
            Actor cardActor = scene.actors.get(card), titleActor = scene.actors.get(title);
            Actor captionActor = scene.actors.get(caption), blankActor = scene.actors.get(blank);
            assertTrue("位图文本预览应为 Label", titleActor instanceof Label);
            assertTrue("TTF 文本预览应为 Label", captionActor instanceof Label);

            float tw = rounded(((Label) titleActor).getPrefWidth());
            float th = rounded(((Label) titleActor).getPrefHeight());
            float cw = rounded(((Label) captionActor).getPrefWidth());
            float ch = rounded(((Label) captionActor).getPrefHeight());
            assertTrue("位图文字尺寸应小于原文本框: " + tw + "x" + th, tw > 0 && th > 0 && tw < 300 && th < 200);
            assertTrue("TTF 文字应有正的渲染尺寸: " + cw + "x" + ch, cw > 0 && ch > 0);

            // 1) 单独包裹分组里的文本：尺寸收紧，位置（锚点）不动，外层分组不受影响
            History h1 = new History();
            assertEquals(Collections.singletonList(title), Arrange.wrap(scene, h1, Collections.singleton(title), title));
            assertEquals(tw, titleActor.getWidth(), 0.001f);
            assertEquals(th, titleActor.getHeight(), 0.001f);
            assertEquals(tw, json(title, "Size", "X"), 0.001f);
            assertEquals(th, json(title, "Size", "Y"), 0.001f);
            assertEquals(180f, json(title, "Position", "X"), 0.011f);
            assertEquals(150f, json(title, "Position", "Y"), 0.011f);
            assertEquals(180f, titleActor.getX() + 0.5f * titleActor.getWidth(), 0.011f);
            assertEquals(150f, titleActor.getY() + 0.5f * titleActor.getHeight(), 0.011f);
            assertEquals(400f, cardActor.getWidth(), 0f);
            assertEquals(300f, cardActor.getHeight(), 0f);

            // 已紧贴：再次包裹不产生历史，也不改变任何字段
            History again = new History();
            assertTrue(Arrange.wrap(scene, again, Collections.singleton(title), title).isEmpty());
            assertFalse(again.canUndo());
            assertFalse(again.dirty());

            h1.step(false);
            assertEquals(300f, titleActor.getWidth(), 0f);
            assertEquals(200f, titleActor.getHeight(), 0f);
            assertEquals(30f, titleActor.getX(), 0f);
            assertEquals(50f, titleActor.getY(), 0f);

            // 2) 同时选中分组与其中的文本：文本先收紧，分组再包住收紧后的文本，合并为一步撤销
            float titleCenterX = cardActor.getX() + titleActor.getX() + 0.5f * titleActor.getWidth();
            float titleCenterY = cardActor.getY() + titleActor.getY() + 0.5f * titleActor.getHeight();
            History h2 = new History();
            assertEquals(Arrays.asList(title, card), Arrange.wrap(scene, h2, Arrays.asList(card, title), title));
            assertEquals(tw, cardActor.getWidth(), 0.011f);
            assertEquals(th, cardActor.getHeight(), 0.011f);
            assertEquals(tw, json(card, "Size", "X"), 0.011f);
            assertEquals(th, json(card, "Size", "Y"), 0.011f);
            assertEquals(0f, titleActor.getX(), 0.011f);
            assertEquals(0f, titleActor.getY(), 0.011f);
            assertEquals(tw, titleActor.getWidth(), 0.001f);
            assertEquals(th, titleActor.getHeight(), 0.001f);
            // 文本中心在画布上的位置保持不变（允许 0.01 保存精度舍入）
            assertEquals(titleCenterX, cardActor.getX() + titleActor.getX() + 0.5f * titleActor.getWidth(), 0.05f);
            assertEquals(titleCenterY, cardActor.getY() + titleActor.getY() + 0.5f * titleActor.getHeight(), 0.05f);

            // 一次撤销同时恢复文本与分组
            h2.step(false);
            assertEquals(300f, titleActor.getWidth(), 0f);
            assertEquals(200f, titleActor.getHeight(), 0f);
            assertEquals(30f, titleActor.getX(), 0f);
            assertEquals(50f, titleActor.getY(), 0f);
            assertEquals(400f, cardActor.getWidth(), 0f);
            assertEquals(300f, cardActor.getHeight(), 0f);
            assertEquals(160f, cardActor.getX(), 0f);
            assertEquals(550f, cardActor.getY(), 0f);
            assertEquals(360f, json(card, "Position", "X"), 0.011f);
            h2.step(true);
            assertEquals(tw, titleActor.getWidth(), 0.001f);
            assertEquals(tw, cardActor.getWidth(), 0.011f);
            h2.step(false);

            // 3) TTF 文本：按文字渲染大小收紧，锚点 (0, 0.5) 保持不动
            History h3 = new History();
            assertEquals(Collections.singletonList(caption), Arrange.wrap(scene, h3, Collections.singleton(caption), caption));
            assertEquals(cw, captionActor.getWidth(), 0.001f);
            assertEquals(ch, captionActor.getHeight(), 0.001f);
            assertEquals(cw, json(caption, "Size", "X"), 0.001f);
            assertEquals(ch, json(caption, "Size", "Y"), 0.001f);
            assertEquals(40f, json(caption, "Position", "X"), 0.011f);
            assertEquals(300f, json(caption, "Position", "Y"), 0.011f);
            assertEquals(40f, captionActor.getX(), 0.011f);
            assertEquals(300f, captionActor.getY() + 0.5f * captionActor.getHeight(), 0.011f);
            h3.step(false);
            assertEquals(20f, captionActor.getWidth(), 0f);
            assertEquals(10f, captionActor.getHeight(), 0f);
            assertEquals(40f, json(caption, "Position", "X"), 0.011f);
            assertEquals(300f, json(caption, "Position", "Y"), 0.011f);

            // 4) 空文本拒绝包裹且不产生历史
            History h4 = new History();
            try {
                Arrange.wrap(scene, h4, Collections.singleton(blank), blank);
                fail("空文本应被拒绝");
            } catch (IllegalArgumentException expected) {
                assertTrue("错误信息应说明文本为空: " + expected.getMessage(), expected.getMessage().contains("没有文字"));
            }
            assertEquals(80f, blankActor.getWidth(), 0f);
            assertEquals(40f, blankActor.getHeight(), 0f);
            assertFalse(h4.canUndo());
        } finally {
            stage.clear();
            scene.dispose();
            stage.dispose();
        }
    }

    private static Node child(PreviewScene scene, String name) {
        for (Node node : scene.doc.root.children) {
            if (name.equals(node.name)) return node;
            for (Node inner : node.children) if (name.equals(inner.name)) return inner;
        }
        throw new AssertionError("找不到节点 " + name);
    }

    private static Path repoFile(String relative) {
        Path dir = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve(relative);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        throw new IllegalStateException("找不到仓库资源 " + relative);
    }

    private static void deleteTree(Path root) {
        if (root == null) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }
}

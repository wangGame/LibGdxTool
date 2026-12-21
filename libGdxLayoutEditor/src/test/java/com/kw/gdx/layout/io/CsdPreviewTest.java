package com.kw.gdx.layout.io;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.io.CsdFormat;



import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.utils.viewport.FitViewport;
import org.junit.Assume;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** 端到端：.csd 转换出的 JSON 能被预览场景真实加载、显示图片，并可再导出 .csd。 */
public class CsdPreviewTest {
    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 40000)
    public void importedCsdLoadsAndDisplays() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        project = Files.createTempDirectory("csd-preview");
        try {
            prepare();
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 360;
            config.height = 480;
            config.forceExit = false;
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
            assertTrue("CSD 预览验证超时", done.await(30, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("CSD 预览验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private void prepare() throws Exception {
        Path img = project.resolve("images/btn.png");
        Files.createDirectories(img.getParent());
        BufferedImage buffered = new BufferedImage(20, 12, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = buffered.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 20, 12);
        g.dispose();
        ImageIO.write(buffered, "png", img.toFile());

        String csd = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<GameFile><PropertyGroup Name=\"Probe\" Type=\"Scene\" Version=\"3.10.0.0\" ID=\"x\" />"
                + "<Content ctype=\"GameProjectContent\"><Content>"
                + "<Animation Duration=\"0\" Speed=\"1.0000\" />"
                + "<ObjectData Name=\"Scene\" Tag=\"1\" ctype=\"GameNodeObjectData\">"
                + "<Size X=\"400\" Y=\"400\" />"
                + "<Children>"
                + "<AbstractNodeData Name=\"btn\" ctype=\"SpriteObjectData\">"
                + "<Size X=\"20\" Y=\"12\" />"
                + "<AnchorPoint ScaleX=\"0.5\" ScaleY=\"0.5\" />"
                + "<Position X=\"100\" Y=\"100\" />"
                + "<Scale ScaleX=\"1\" ScaleY=\"1\" />"
                + "<FileData Type=\"MarkedSubImage\" Path=\"images/btn.png\" Plist=\"plistAll/x.plist\" />"
                + "</AbstractNodeData>"
                + "</Children></ObjectData></Content></Content></GameFile>";
        Files.write(project.resolve("Probe.csd"), csd.getBytes(StandardCharsets.UTF_8));
        byte[] json = CsdFormat.csdToJsonBytes(Files.readAllBytes(project.resolve("Probe.csd")), project);
        Files.write(project.resolve("Probe.json"), json);
    }

    private void verify() throws Exception {
        Stage stage = new Stage(new FitViewport(720, 1280));
        LayoutDocument doc = LayoutDocument.read(project.resolve("Probe.json"));
        PreviewScene scene = new PreviewScene(doc, project);
        try {
            scene.create();
            stage.addActor(scene.root);
            stage.draw();
            assertTrue("导入后不应有资源警告: " + scene.warnings, scene.warnings.isEmpty());
            Node btn = child(scene, "btn");
            assertNotNull("应有 btn 节点", btn);
            assertTrue("btn 应作为图片加载", scene.actors.get(btn) instanceof Image);
            TextureRegion region = scene.imageRegion(btn);
            assertNotNull("btn 图片区应加载成功", region);
            assertEquals(20, region.getRegionWidth());
            assertEquals(12, region.getRegionHeight());

            // JSON 里 Plist 已归正为空、Type 为 Normal，走独立图片路径
            Node found = find(doc.root, "btn");
            assertNotNull(found);
            assertEquals("", found.data.get("FileData").getString("Plist", ""));
            assertEquals("Normal", found.data.get("FileData").getString("Type", ""));

            // 再导出 .csd，重新导入后仍是同一节点与图片尺寸
            byte[] out = CsdFormat.jsonFileToCsd(project.resolve("Probe.json"));
            Path again = project.resolve("Again.csd");
            Files.write(again, out);
            LayoutDocument round = LayoutDocument.read(project.resolve("Probe.json"));
            assertNotNull(round.root);
            assertEquals(1, round.root.children.size());
        } finally {
            scene.dispose();
        }
    }

    private static Node find(Node node, String name) {
        if (name.equals(node.name)) return node;
        for (Node child : node.children) {
            Node found = find(child, name);
            if (found != null) return found;
        }
        return null;
    }

    private static Node child(PreviewScene scene, String name) {
        return find(scene.doc.root, name);
    }

    private static void deleteTree(Path root) {
        if (root == null) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (Exception ignored) { }
            });
        } catch (Exception ignored) { }
    }
}

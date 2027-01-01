package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest.RemoveResult;

import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

/** 新合图文件生成的 plist / png 能被预览场景真实加载，并且合图重打包后可切换单图节点。 */
public class AtlasPreviewTest {
    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 40000)
    public void generatedAtlasLoadsInPreviewAndCanReplaceSingleNode() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        project = Files.createTempDirectory("layout-atlas-preview");
        try {
            prepare();
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 360;
            config.height = 480;
            config.forceExit = false;
            config.title = "Atlas preview test";
            // 同一 JVM 里前一个 LwjglApplication 会留下静态 Gdx.gl，第二次 setupDisplay 会在建上下文前误调 glViewport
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
            assertTrue("合图预览验证超时", done.await(30, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("合图预览验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private static void image(Path file, int w, int h, Color color) throws Exception {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }

    private void prepare() throws Exception {
        image(project.resolve("images/a.png"), 10, 8, Color.RED);
        image(project.resolve("images/b.png"), 14, 6, Color.BLUE);
        Path manifest = AtlasManifest.destination(project, "ui");
        AtlasManifest.create(manifest);
        AtlasManifest.add(manifest, project.resolve("images/a.png"), project);
        String json = "{\"Version\":\"3.10.0.0\",\"Name\":\"Probe\",\"Content\":{\"Content\":{"
                + "\"UsedResources\":[\"ui.plist\",\"images/b.png\"],"
                + "\"Animation\":{\"Duration\":0,\"Speed\":1.0,\"Timelines\":[],\"ctype\":\"TimelineActionData\"},"
                + "\"AnimationList\":[],"
                + "\"ObjectData\":{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Root\",\"Size\":{\"X\":400,\"Y\":400},"
                + "\"Children\":["
                + "{\"ctype\":\"SpriteObjectData\",\"Name\":\"AtlasImage\","
                + "\"FileData\":{\"Type\":\"PlistSubImage\",\"Path\":\"images/a.png\",\"Plist\":\"ui.plist\"},"
                + "\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},\"Position\":{\"X\":100,\"Y\":100},\"Size\":{\"X\":10,\"Y\":8}},"
                + "{\"ctype\":\"SpriteObjectData\",\"Name\":\"SingleImage\","
                + "\"FileData\":{\"Type\":\"Normal\",\"Path\":\"images/b.png\",\"Plist\":\"\"},"
                + "\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},\"Position\":{\"X\":200,\"Y\":200},\"Size\":{\"X\":14,\"Y\":6}}"
                + "]}}}}";
        Files.write(project.resolve("Probe.json"), json.getBytes(StandardCharsets.UTF_8));
    }

    private void verify() throws Exception {
        Stage stage = new Stage(new FitViewport(720, 1280));
        LayoutDocument doc = LayoutDocument.read(project.resolve("Probe.json"));
        PreviewScene scene = new PreviewScene(doc, project);
        try {
            scene.create();
            stage.addActor(scene.root);
            stage.draw();
            assertTrue("生成的合图不应有加载警告: " + scene.warnings, scene.warnings.isEmpty());
            Node atlasNode = child(scene, "AtlasImage");
            Node singleNode = child(scene, "SingleImage");
            assertTrue(scene.actors.get(atlasNode) instanceof Image);
            TextureRegion first = scene.imageRegion(atlasNode);
            assertEquals(10, first.getRegionWidth());
            assertEquals(8, first.getRegionHeight());

            // 再合入单图 b 与一张较大的单图 c，触发表内坐标重排，并验证旧场景缓存能被替换
            AtlasManifest.add(project.resolve("ui.atlas.json"), project.resolve("images/b.png"), project);
            image(project.resolve("images/c.png"), 60, 40, Color.GREEN);
            AtlasManifest.add(project.resolve("ui.atlas.json"), project.resolve("images/c.png"), project);
            Art regionB = null;
            for (Art art : AssetIndex.regions(project.resolve("ui.atlas.json")))
                if ("images/b".equals(art.region)) regionB = art;
            assertNotNull("重新打包后应包含新子图", regionB);
            Image existing = (Image) scene.actors.get(atlasNode);
            Object drawable = existing.getDrawable();
            float width = existing.getWidth();
            assertEquals(0, Artwork.refreshAtlas(scene, project.resolve("ui.atlas.json"),
                    project.resolve("ui.plist"), project.resolve("ui.png"), null));
            assertTrue(drawable != existing.getDrawable());
            assertTrue(first.getTexture() != scene.imageRegion(atlasNode).getTexture());
            assertEquals(width, existing.getWidth(), 0f);
            History history = new History();
            Artwork.replaceTexture(scene, history, singleNode, regionB);
            stage.draw();
            assertTrue("切换后场景不应出现警告: " + scene.warnings, scene.warnings.isEmpty());
            assertEquals("ui.plist", singleNode.data.get("FileData").getString("Plist"));
            assertEquals("images/b.png", singleNode.data.get("FileData").getString("Path"));
            assertEquals("PlistSubImage", singleNode.data.get("FileData").getString("Type"));
            Image image = (Image) scene.actors.get(singleNode);
            assertNotNull(image.getDrawable());
            assertEquals(14, scene.imageRegion(singleNode).getRegionWidth());
            assertEquals(6, scene.imageRegion(singleNode).getRegionHeight());
            assertTrue(history.canUndo());
            history.step(false);
            stage.draw();
            assertEquals("", singleNode.data.get("FileData").getString("Plist"));
            assertEquals("images/b.png", singleNode.data.get("FileData").getString("Path"));

            // 从合图移除 images/a：引用该子图的节点切回原单图，旧合图缓存被丢弃且不再显示警告
            Path manifest = project.resolve("ui.atlas.json");
            AtlasManifest.RemoveResult removal = AtlasManifest.remove(manifest, "images/a");
            assertEquals("images/a", removal.removed.region);
            for (Art art : AssetIndex.regions(manifest))
                assertTrue("移除后合图不应再包含 images/a", !"images/a".equals(art.region));
            int switched = LayoutStudio.rebindRemovedRegion(scene, removal.atlas.plist,
                    "images/a", project.resolve("images/a.png"));
            assertEquals(1, switched);
            assertEquals("同一次移除不应重复切换其他节点", 0,
                    LayoutStudio.rebindRemovedRegion(scene, removal.atlas.plist,
                            "images/a", project.resolve("images/a.png")));
            stage.draw();
            assertTrue("切回单图后场景不应出现警告: " + scene.warnings, scene.warnings.isEmpty());
            assertEquals("切回单图应清空 Plist", "", atlasNode.data.get("FileData").getString("Plist"));
            assertEquals("切回单图应指向原单图", "images/a.png", atlasNode.data.get("FileData").getString("Path"));
            assertEquals("切回单图类型应为 Normal", "Normal", atlasNode.data.get("FileData").getString("Type"));
            assertTrue(scene.actors.get(atlasNode) instanceof Image);
            assertNotNull(((Image) scene.actors.get(atlasNode)).getDrawable());
            TextureRegion restored = scene.imageRegion(atlasNode);
            assertEquals(10, restored.getRegionWidth());
            assertEquals(8, restored.getRegionHeight());
        } finally {
            stage.clear();
            scene.dispose();
            stage.dispose();
        }
    }

    private static Node child(PreviewScene scene, String name) {
        for (Node node : scene.doc.root.children) if (name.equals(node.name)) return node;
        throw new AssertionError("缺少节点 " + name);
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

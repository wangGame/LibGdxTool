package com.kw.gdx.layout.io;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.io.CsdFormat;



import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.viewport.FitViewport;
import org.junit.Assume;
import org.junit.Test;

import java.awt.GraphicsEnvironment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** 用真实 Cocos Studio 项目验证 .csd -> JSON 转换后能被预览场景加载（Panel / 文字 / 九宫格）。 */
public class RealCsdLoadTest {
    private static final Path PROJECT = Paths.get("D:/java/cocosstudio");
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 40000)
    public void realCsdLoadsInPreview() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Assume.assumeTrue(Files.isRegularFile(PROJECT.resolve("FRewardDialog.csd")));
        Path json = Files.createTempFile("real-csd-load", ".json");
        try {
            byte[] bytes = CsdFormat.csdToJsonBytes(Files.readAllBytes(PROJECT.resolve("FRewardDialog.csd")), PROJECT);
            Files.write(json, bytes);
            LayoutDocument doc = LayoutDocument.read(json);
            assertNotNull(doc.root);
            assertTrue("应解析出子节点", doc.root.children.size() > 0);

            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 360;
            config.height = 640;
            config.forceExit = false;
            Gdx.gl = null;
            Gdx.gl20 = null;
            Gdx.gl30 = null;
            new LwjglApplication(new ApplicationAdapter() {
                @Override
                public void create() {
                    appThread = Thread.currentThread();
                    try {
                        Stage stage = new Stage(new FitViewport(1080, 1920));
                        PreviewScene scene = new PreviewScene(doc, PROJECT);
                        scene.create();
                        stage.addActor(scene.root);
                        stage.draw();
                        // 关键：加载过程不能抛异常；资源缺失仅记录为 warnings 是可接受的（字体/图片修复场景）
                        assertNotNull("根演员应生成", scene.root);
                        assertEquals("节点与演员数量对应", count(doc.root), countActors(scene));
                        scene.dispose();
                    } catch (Throwable t) {
                        failure = t;
                        t.printStackTrace();
                    } finally {
                        done.countDown();
                        Gdx.app.exit();
                    }
                }
            }, config);
            assertTrue("真实 CSD 加载超时", done.await(30, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("真实 CSD 加载失败: " + failure, failure);
        } finally {
            Files.deleteIfExists(json);
        }
    }

    private static int count(LayoutDocument.Node node) {
        int n = 1;
        for (LayoutDocument.Node c : node.children) n += count(c);
        return n;
    }

    private static int countActors(PreviewScene scene) {
        return scene.actors.size();
    }
}

package com.kw.gdx.layout.animation;
import com.kw.gdx.layout.core.LayoutAnim.Mode;

import com.kw.gdx.layout.animation.AnimationPreview;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Color;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** 动画预览离屏渲染：Spine 元数据（动画 / 皮肤 / 附件）、皮肤与布局尺寸切换、粒子播放、错误提示与贴图替换。 */
public class AnimationPreviewTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    private static Path repoAsset(String relative) {
        for (String base : new String[]{".", ".."}) {
            Path candidate = Paths.get(base, relative);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    @Test(timeout = 60000)
    public void previewRendersSpineAndParticlesAtLayoutSize() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path spine = repoAsset("assets/spine/idle.json");
        Path lizi = repoAsset("assets/lizi/1");
        Assume.assumeTrue("仓库缺少示例 Spine 资源", spine != null && Files.isRegularFile(spine.resolveSibling("idle.atlas")));
        Assume.assumeTrue("仓库缺少示例粒子资源", lizi != null);
        project = Files.createTempDirectory("layout-anim-preview");
        try {
            Path spineDir = Files.createDirectories(project.resolve("assets/spine"));
            Files.copy(spine, spineDir.resolve("idle.json"));
            Files.copy(spine.resolveSibling("idle.atlas"), spineDir.resolve("idle.atlas"));
            Files.copy(spine.resolveSibling("idle.png"), spineDir.resolve("idle.png"));
            Path fxDir = Files.createDirectories(project.resolve("assets/fx"));
            Files.copy(lizi, fxDir.resolve("1"));
            // 示例工程里的纹理是自定义格式，这里为粒子示例生成标准 PNG 贴图
            BufferedImage dot = new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D dg = dot.createGraphics();
            dg.setColor(new Color(255, 190, 80));
            dg.fillOval(0, 0, 12, 12);
            dg.dispose();
            for (String name : new String[]{"blue1", "blue2", "blue3", "green1", "green2", "green3",
                    "purple1", "purple2", "red1", "red2", "yellow1", "yellow2"}) {
                javax.imageio.ImageIO.write(dot, "png", fxDir.resolve(name + ".png").toFile());
            }
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 360;
            config.height = 480;
            config.forceExit = false;
            config.title = "Animation preview test";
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
            assertTrue("动画预览验证超时", done.await(50, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("动画预览验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private void verify() throws Exception {
        List<String> animations = new ArrayList<>(), skins = new ArrayList<>(), attachments = new ArrayList<>();
        List<BufferedImage> frames = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        String[] picked = new String[2];
        AnimationPreview preview = new AnimationPreview();
        preview.setViewSize(180, 240);
        preview.setLayout(720, 1280);
        preview.setListener(new AnimationPreview.Listener() {
            @Override
            public void info(List<String> anims, List<String> skinList, List<String> attachmentList,
                             String animation, String skin) {
                animations.clear();
                animations.addAll(anims);
                skins.clear();
                skins.addAll(skinList);
                attachments.clear();
                attachments.addAll(attachmentList);
                picked[0] = animation;
                picked[1] = skin;
            }

            @Override
            public void error(String message) {
                errors.add(message);
            }

            @Override
            public void frame(BufferedImage image) {
                frames.add(image);
            }
        });

        preview.setSpine(project.resolve("assets/spine/idle.json"));
        preview.render(1 / 60f);
        assertTrue("Spine 应加载成功: " + errors, errors.isEmpty());
        assertTrue("应列出动画: " + animations, animations.contains("1"));
        assertTrue("应列出皮肤: " + skins, skins.contains("default"));
        assertFalse("应列出可替换附件", attachments.isEmpty());
        assertNotNull("应自动选中一个动画", picked[0]);
        assertNotNull("应自动选中一个皮肤", picked[1]);
        assertFalse("应输出预览帧", frames.isEmpty());
        BufferedImage first = frames.get(frames.size() - 1);
        assertEquals("16:9 布局按预览框等比缩放宽度", 135, first.getWidth());
        assertEquals(240, first.getHeight());
        assertTrue("Spine 画面应有可见内容，亮像素=" + brightPixels(first), brightPixels(first) > 80);

        // 切换动画：画面继续输出且无错误
        frames.clear();
        preview.setAnimation("2");
        Thread.sleep(45);
        preview.render(1 / 60f);
        assertTrue("切换动画不应报错: " + errors, errors.isEmpty());
        assertFalse("切换动画后应继续出帧", frames.isEmpty());

        // 切换皮肤（本素材只有 default）
        preview.setSkin("default");
        Thread.sleep(45);
        preview.render(1 / 60f);
        assertTrue("切换皮肤不应报错: " + errors, errors.isEmpty());

        // 修改布局尺寸为方形，预览画面宽高随比例变化
        frames.clear();
        preview.setLayout(400, 400);
        preview.render(1 / 60f);
        assertFalse(frames.isEmpty());
        assertEquals(180, frames.get(frames.size() - 1).getWidth());
        assertEquals(180, frames.get(frames.size() - 1).getHeight());

        // 播放粒子
        errors.clear();
        frames.clear();
        preview.setMode(AnimationPreview.Mode.PARTICLE);
        preview.setLayout(720, 1280);
        preview.setParticle(project.resolve("assets/fx/1"));
        preview.render(1 / 60f);
        for (int i = 0; i < 25; i++) {
            Thread.sleep(35);
            preview.render(0.03f);
        }
        assertTrue("粒子应加载成功: " + errors, errors.isEmpty());
        assertFalse("粒子应输出预览帧", frames.isEmpty());
        BufferedImage particleFrame = frames.get(frames.size() - 1);
        assertEquals(135, particleFrame.getWidth());
        assertEquals(240, particleFrame.getHeight());
        assertTrue("粒子画面应有可见粒子，亮像素=" + brightPixels(particleFrame), brightPixels(particleFrame) > 10);

        // 缺少资源时给出错误提示
        errors.clear();
        preview.setMode(AnimationPreview.Mode.SPINE);
        preview.setSpine(project.resolve("assets/spine/missing.json"));
        preview.render(1 / 60f);
        assertFalse("缺少资源应报错", errors.isEmpty());

        // 替换附件贴图（SpineActor.updateAttribute）：恢复加载后重新替换
        errors.clear();
        frames.clear();
        preview.setSpine(project.resolve("assets/spine/idle.json"));
        preview.render(1 / 60f);
        assertTrue(errors.toString(), errors.isEmpty());
        assertFalse(attachments.isEmpty());
        Path replacement = project.resolve("assets/replace.png");
        BufferedImage tex = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = tex.createGraphics();
        g.setColor(Color.MAGENTA);
        g.fillRect(0, 0, 32, 32);
        g.dispose();
        javax.imageio.ImageIO.write(tex, "png", replacement.toFile());
        Map<String, Path> overrides = new LinkedHashMap<>();
        overrides.put(attachments.get(0), replacement);
        preview.setOverrides(overrides);
        preview.render(1 / 60f);
        assertTrue("替换贴图不应报错: " + errors, errors.isEmpty());
        assertFalse("替换贴图后应出帧", frames.isEmpty());
        preview.dispose();
    }

    private static int brightPixels(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
                if (r + g + b > 200) count++;
            }
        return count;
    }

    private static void deleteTree(Path dir) throws Exception {
        if (dir == null || !Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        }
    }
}

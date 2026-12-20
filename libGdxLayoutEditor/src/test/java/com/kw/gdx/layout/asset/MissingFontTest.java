package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.ui.PropertiesPanel;
import com.kw.gdx.layout.ui.Style;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.viewport.FitViewport;

import org.junit.Assume;
import org.junit.Test;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;

/**
 * 位图字体缺失 / 损坏时布局仍应使用占位字体打开，保留文字节点并允许在属性面板更换字体。
 * 需要真实 OpenGL 上下文（headless 环境跳过）。
 */
public class MissingFontTest {

    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 30000)
    public void missingBitmapFontFallsBackAndCanBeFixed() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        project = Files.createTempDirectory("layout-missing-font");
        try {
            prepareProject();
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 320;
            config.height = 480;
            config.forceExit = false;
            config.title = "Missing font test";
            // 同 JVM 内可能已有其它 LwjglApplication 运行过并留下静态 Gdx.gl，先清空避免第二次建上下文前误调 glViewport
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
            assertTrue("字体缺失场景验证超时", done.await(25, TimeUnit.SECONDS));
            // 等 LWJGL 线程完整退出（销毁窗口）后再结束测试，避免测试 JVM 关闭时与 Display 清理竞争
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("字体缺失场景验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private void prepareProject() throws Exception {
        Path fontDir = Files.createDirectories(project.resolve("font"));
        Path fontSource = repoFile("assets/cocos/font/Din_Blod_30.fnt");
        Files.copy(fontSource, fontDir.resolve("good.fnt"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(fontSource.resolveSibling("Din_Blod_30.png"), fontDir.resolve("Din_Blod_30.png"),
                StandardCopyOption.REPLACE_EXISTING);
        Files.write(fontDir.resolve("broken.fnt"), "not a font".getBytes(StandardCharsets.UTF_8));
        String json = "{"
                + "\"Version\":\"3.10.0.0\",\"Name\":\"Probe\","
                + "\"Content\":{\"Content\":{"
                + "\"UsedResources\":[\"font/missing.fnt\",\"font/good.fnt\"],"
                + "\"Animation\":{\"Duration\":0,\"Speed\":1.0,\"Timelines\":[],\"ctype\":\"TimelineActionData\"},"
                + "\"AnimationList\":[],"
                + "\"ObjectData\":{\"ctype\":\"SingleNodeObjectData\",\"Name\":\"Root\",\"Size\":{\"X\":720,\"Y\":1280},"
                + "\"Children\":["
                + "{\"ctype\":\"TextBMFontObjectData\",\"Name\":\"MissingTitle\","
                + "\"LabelBMFontFile_CNB\":{\"Type\":\"Normal\",\"Path\":\"font/missing.fnt\",\"Plist\":\"\"},"
                + "\"LabelText\":\"MissingFont\",\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":200,\"Y\":400},\"Size\":{\"X\":200,\"Y\":40}},"
                + "{\"ctype\":\"TextBMFontObjectData\",\"Name\":\"BrokenTitle\","
                + "\"LabelBMFontFile_CNB\":{\"Type\":\"Normal\",\"Path\":\"font/broken.fnt\",\"Plist\":\"\"},"
                + "\"LabelText\":\"Broken\",\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":200,\"Y\":300},\"Size\":{\"X\":200,\"Y\":40}},"
                + "{\"ctype\":\"TextObjectData\",\"Name\":\"TtfText\",\"LabelText\":\"TTF\","
                + "\"FontResource\":{\"Type\":\"Normal\",\"Path\":\"fonts/not-there.ttf\",\"Plist\":\"\"},"
                + "\"FontSize\":40,\"CColor\":{},\"AnchorPoint\":{\"ScaleX\":0.5,\"ScaleY\":0.5},"
                + "\"Position\":{\"X\":200,\"Y\":200},\"Size\":{\"X\":120,\"Y\":40}}"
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

            Node missing = child(scene, "MissingTitle");
            Node broken = child(scene, "BrokenTitle");
            Node ttf = child(scene, "TtfText");
            assertTrue("缺失字体节点应保留为可编辑的文字 Label", scene.actors.get(missing) instanceof Label);
            assertTrue("损坏字体节点应保留为可编辑的文字 Label", scene.actors.get(broken) instanceof Label);
            assertTrue("TTF 文本节点应能正常创建", scene.actors.get(ttf) instanceof Label);
            assertNotNull("占位字体应提供 missingGlyph", scene.fallbackFont().getData().missingGlyph);
            assertTrue("missingFonts 应记录缺失字体", scene.missingFonts.contains("font/missing.fnt"));
            assertTrue("missingFonts 应记录损坏字体", scene.missingFonts.contains("font/broken.fnt"));
            String warnings = String.join("\n", scene.warnings);
            assertTrue("资源提示应包含缺失字体节点与原因: " + warnings,
                    warnings.contains("MissingTitle") && warnings.contains("font/missing.fnt")
                            && warnings.contains("字体文件不存在") && warnings.contains("属性面板「字体」"));
            assertTrue("资源提示应包含损坏字体原因: " + warnings,
                    warnings.contains("BrokenTitle") && warnings.contains("字体贴图缺失或无法解析"));

            Label label = (Label) scene.actors.get(missing);
            assertEquals("MissingFont", label.getText().toString());
            GlyphLayout layout = new GlyphLayout(scene.fallbackFont(), label.getText());
            assertTrue("占位字体应能排版出豆腐块字形", layout.width > 0 && layout.height > 0);
            assertTrue("缺失字体 Label 应有正的预览宽度", label.getPrefWidth() > 0);

            // 属性面板：缺失字体选中并标金色「缺失」，可切换；TTF 文本禁用字体行
            final PreviewScene current = scene;
            SwingUtilities.invokeAndWait(() -> {
                Board panelBoard = new Board(n -> { }, s -> { }, s -> { });
                panelBoard.scene = current;
                panelBoard.selected = missing;
                PropertiesPanel panel = new PropertiesPanel(panelBoard, s -> { });
                panel.fontSources = () -> Arrays.asList("font/good.fnt");
                panel.refresh();
                @SuppressWarnings("unchecked")
                JComboBox<String> combo = (JComboBox<String>) field(panel, "font");
                assertTrue("缺失字体的文字应仍可在「字体」中更换", combo.isEnabled());
                assertEquals("应选中当前缺失字体", "font/missing.fnt", combo.getSelectedItem());
                assertTrue("下拉应同时包含当前缺失字体与可用字体", combo.getItemCount() >= 2);
                JLabel missingCell = rendererCell(combo.getRenderer(), "font/missing.fnt", true);
                assertTrue("缺失字体应显示缺失标记: " + missingCell.getText(), missingCell.getText().endsWith("（缺失）"));
                assertEquals("缺失字体应以 GOLD 高亮", Style.GOLD, missingCell.getForeground());
                JLabel goodCell = rendererCell(combo.getRenderer(), "font/good.fnt", false);
                assertFalse("可用字体不应标记缺失", goodCell.getText().contains("缺失"));
                AtomicReference<String> picked = new AtomicReference<>();
                panel.fontChange = picked::set;
                combo.setSelectedItem("font/good.fnt");
                assertEquals("选择新字体应触发切换回调", "font/good.fnt", picked.get());
                panelBoard.selected = ttf;
                panel.refresh();
                assertFalse("TTF 文本不应用位图字体下拉误切换", combo.isEnabled());
                assertEquals("TTF 文本应显示默认字体占位", "", combo.getSelectedItem());
            });

            History history = new History();
            BitmapFont fallback = label.getStyle().font;
            assertSame(scene.fallbackFont(), fallback);
            Path good = project.resolve("font/good.fnt");
            Artwork.replaceFont(scene, history, missing, good);
            assertEquals("更换字体后 JSON 路径应更新", "font/good.fnt",
                    missing.data.get("LabelBMFontFile_CNB").getString("Path"));
            assertSame("更换字体后预览应使用新字体", scene.font(good), label.getStyle().font);
            history.step(false);
            assertEquals("撤销后路径应恢复为缺失字体", "font/missing.fnt",
                    missing.data.get("LabelBMFontFile_CNB").getString("Path"));
            assertSame("撤销后应恢复占位字体预览", fallback, label.getStyle().font);
            history.step(true);
            assertEquals("重做后路径应为新字体", "font/good.fnt",
                    missing.data.get("LabelBMFontFile_CNB").getString("Path"));
            assertSame("重做后预览字体应为新字体", scene.font(good), label.getStyle().font);

            // 切换到不存在的字体应明确报错且不改动节点
            try {
                Artwork.replaceFont(scene, history, broken, project.resolve("font/nope.fnt"));
                fail("不存在的字体应被拒绝");
            } catch (IllegalArgumentException expected) {
                assertTrue("错误信息应提示字体文件不存在: " + expected.getMessage(),
                        expected.getMessage().contains("存在"));
            }
            assertEquals("失败后不应改动原路径", "font/broken.fnt",
                    broken.data.get("LabelBMFontFile_CNB").getString("Path"));
            // TTF 文本给出清晰提示而不是空指针
            try {
                Artwork.replaceFont(scene, history, ttf, good);
                fail("TTF 文本不应被强制转换为位图字体");
            } catch (IllegalArgumentException expected) {
                assertTrue("TTF 文本提示应说明原因: " + expected.getMessage(),
                        expected.getMessage().contains("TTF"));
            }
        } finally {
            scene.dispose();
            stage.dispose();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JLabel rendererCell(ListCellRenderer renderer, String value, boolean selected) {
        Component cell = renderer.getListCellRendererComponent(
                new JList<>(), value, 0, selected, false);
        assertTrue("字体渲染器应返回标签", cell instanceof JLabel);
        return (JLabel) cell;
    }

    private static Node child(PreviewScene scene, String name) {
        for (Node node : scene.doc.root.children) if (name.equals(node.name)) return node;
        throw new AssertionError("找不到节点 " + name);
    }

    private static Object field(Object target, String name) {
        try {
            java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Path repoFile(String relative) {
        Path dir = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve(relative);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        throw new IllegalStateException("找不到仓库资源 " + relative);
    }

    private static void deleteTree(Path root) throws Exception {
        if (root == null || !Files.exists(root)) return;
        List<Path> paths = new ArrayList<>();
        Files.walk(root).forEach(paths::add);
        paths.sort((a, b) -> b.compareTo(a));
        for (Path p : paths) Files.deleteIfExists(p);
    }
}

package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import org.junit.Assume;
import org.junit.Test;

import java.awt.GraphicsEnvironment;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * 在场景树选中分组后，直接在画布分组区域（哪怕按在子节点上）拖动应移动整个分组；
 * 只点击不拖动仍可点选该位置的子节点，选中子节点后拖动照常移动子节点。
 */
public class GroupDragTest {
    private Path project;
    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);

    @Test(timeout = 40000)
    public void selectedGroupDragsFromChildAreaAndPlainClickStillSelectsChild() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        project = Files.createTempDirectory("layout-group-drag");
        try {
            prepare();
            LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
            config.width = 700;
            config.height = 520;
            config.forceExit = false;
            config.title = "Group drag test";
            // 同一 JVM 内前一个 LwjglApplication 会留下静态 Gdx.gl，这里先清空避免建上下文前误调 glViewport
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
            assertTrue("分组拖动验证超时", done.await(30, TimeUnit.SECONDS));
            if (appThread != null) appThread.join(5000);
            if (failure != null) throw new AssertionError("分组拖动验证失败: " + failure, failure);
        } finally {
            deleteTree(project);
        }
    }

    private void prepare() throws Exception {
        LayoutDocument doc = LayoutDocument.blank(600, 400);
        Node group = doc.insert(doc.root, "Panel", null, "", 300, 200, 320, 220);
        Node slot = doc.insert(group, "Slot", null, "", 90, 90, 140, 120);
        doc.insert(slot, "Leaf", null, "", 70, 60, 60, 40);
        Path file = project.resolve("Probe.json");
        Files.write(file, doc.json.toJson(JsonWriter.OutputType.json).getBytes(StandardCharsets.UTF_8));
    }

    private void verify() throws Exception {
        PreviewScene scene = new PreviewScene(LayoutDocument.read(project.resolve("Probe.json")), project);
        try {
            scene.create();
            Node root = scene.doc.root;
            Node group = root.children.get(0);
            Node slot = group.children.get(0);
            Node leaf = slot.children.get(0);
            assertEquals("Group", group.kind());
            Actor groupActor = scene.actors.get(group);
            Actor slotActor = scene.actors.get(slot);
            Actor leafActor = scene.actors.get(leaf);
            assertNotNull(groupActor);
            assertNotNull(slotActor);
            assertNotNull(leafActor);

            Board[] holder = new Board[1];
            List<Node> picks = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            Board board = new Board(n -> {
                holder[0].selected = n;
                picks.add(n);
            }, failures::add, zoom -> {
            });
            holder[0] = board;
            board.scene = scene;
            board.snapping = false;
            board.fit();
            Field field = Board.class.getDeclaredField("input");
            field.setAccessible(true);
            InputAdapter input = (InputAdapter) field.get(board);
            float scale = board.scaleValue();

            // 1) 在场景树选中分组后，按在叶子节点上直接拖动 → 移动整个分组，子节点保持组内位置
            board.selected = group;
            Vector2 leafCenter = leafActor.localToStageCoordinates(new Vector2(leafActor.getWidth() / 2, leafActor.getHeight() / 2));
            int[] down = screen(board, leafCenter.x, leafCenter.y);
            int[] up = {down[0] + 48, down[1] + 36};
            float gx = groupActor.getX(), gy = groupActor.getY();
            float sx = slotActor.getX(), sy = slotActor.getY();
            float lx = leafActor.getX(), ly = leafActor.getY();
            float nodeX = group.data.get("Position").getFloat("X");
            float slotNodeX = slot.data.get("Position").getFloat("X");
            assertTrue(input.touchDown(down[0], down[1], 0, 0));
            assertSame("按下时保持分组选中", group, board.selected);
            input.touchDragged(up[0], up[1], 0);
            input.touchUp(up[0], up[1], 0, 0);
            assertTrue("拖动过程不应报错: " + failures, failures.isEmpty());
            assertSame("拖动后仍选中分组", group, board.selected);
            assertTrue("拖动分组不应点选子节点: " + picks, picks.isEmpty());
            float dx = 48f / scale;
            float dy = -36f / scale;
            assertEquals("分组随拖动水平移动", gx + dx, groupActor.getX(), 1.5f);
            assertEquals("分组随拖动垂直移动", gy + dy, groupActor.getY(), 1.5f);
            assertEquals("一级子节点在分组内不动", sx, slotActor.getX(), 1e-3f);
            assertEquals("一级子节点在分组内不动", sy, slotActor.getY(), 1e-3f);
            assertEquals("深层子节点在分组内不动", lx, leafActor.getX(), 1e-3f);
            assertEquals("深层子节点在分组内不动", ly, leafActor.getY(), 1e-3f);
            assertEquals("分组 Position 已写入", nodeX + dx, group.data.get("Position").getFloat("X"), 1.5f);
            assertEquals("子节点 Position 不被改写", slotNodeX, slot.data.get("Position").getFloat("X"), 1e-3f);
            assertTrue("分组移动应可撤销", board.history.canUndo());
            board.history.step(false);
            assertEquals("撤销恢复分组位置", gx, groupActor.getX(), 1e-3f);
            assertEquals("撤销恢复分组位置", gy, groupActor.getY(), 1e-3f);
            assertFalse(board.history.canUndo());

            // 2) 分组选中时只点击不拖动 → 松开后仍能选中该位置的子节点，且不改动分组
            picks.clear();
            board.selected = group;
            leafCenter = leafActor.localToStageCoordinates(new Vector2(leafActor.getWidth() / 2, leafActor.getHeight() / 2));
            down = screen(board, leafCenter.x, leafCenter.y);
            input.touchDown(down[0], down[1], 0, 0);
            assertSame("按下时先保持分组选中", group, board.selected);
            input.touchUp(down[0], down[1], 0, 0);
            assertSame("纯点击后选中叶子节点", leaf, board.selected);
            assertEquals("只报告一次子节点选中", 1, picks.size());
            assertEquals("点击不改动分组位置", gx, groupActor.getX(), 1e-3f);
            assertEquals("点击不改动分组位置", gy, groupActor.getY(), 1e-3f);
            assertFalse("点击不产生撤销记录", board.history.canUndo());

            // 3) 选中子节点后拖动 → 仍按原来的方式移动子节点，不影响外层分组
            picks.clear();
            float leafStageX = leafCenter.x;
            float leafStageY = leafCenter.y;
            int[] childDown = screen(board, leafStageX, leafStageY);
            int[] childUp = {childDown[0] + 30, childDown[1] - 20};
            down = childDown;
            input.touchDown(childDown[0], childDown[1], 0, 0);
            input.touchDragged(childUp[0], childUp[1], 0);
            input.touchUp(childUp[0], childUp[1], 0, 0);
            assertSame("拖动子节点后选中保持为子节点", leaf, board.selected);
            assertEquals("外层分组位置不动", gx, groupActor.getX(), 1e-3f);
            assertEquals("外层分组位置不动", gy, groupActor.getY(), 1e-3f);
            assertEquals("子节点水平移动", lx + 30f / scale, leafActor.getX(), 1.5f);
            assertEquals("子节点垂直移动", ly + 20f / scale, leafActor.getY(), 1.5f);
            JsonValue leafData = leaf.data;
            assertTrue("子节点位置已写入", leafData.has("Position"));

            // 空格发起平移，即使先放开空格，当前手势也不能误拖动已选中的节点。
            com.badlogic.gdx.Input original = Gdx.input;
            float beforeX = board.centerX(), beforeY = board.centerY();
            float actorX = leafActor.getX(), actorY = leafActor.getY();
            long revision = board.history.revision();
            try {
                Gdx.input = (com.badlogic.gdx.Input) java.lang.reflect.Proxy.newProxyInstance(
                        getClass().getClassLoader(), new Class<?>[]{com.badlogic.gdx.Input.class},
                        (proxy, method, args) -> {
                            if ("isKeyPressed".equals(method.getName()) &&
                                    (int)args[0] == com.badlogic.gdx.Input.Keys.SPACE) return true;
                            return method.invoke(original, args);
                        });
                input.touchDown(230, 180, 0, 0);
            } finally {
                Gdx.input = original;
            }
            input.touchDragged(260, 200, 0);
            input.touchUp(263, 201, 0, 0);
            assertEquals(beforeX - 33 / scale, board.centerX(), .001f);
            assertEquals(beforeY + 21 / scale, board.centerY(), .001f);
            assertSame(leaf, board.selected);
            assertEquals(actorX, leafActor.getX(), 0f);
            assertEquals(actorY, leafActor.getY(), 0f);
            assertEquals(revision, board.history.revision());
        } finally {
            scene.dispose();
        }
    }

    private static int[] screen(Board board, float stageX, float stageY) {
        float scale = board.scaleValue();
        int x = Math.round((stageX - board.centerX()) * scale + Gdx.graphics.getWidth() / 2f);
        int y = Math.round(Gdx.graphics.getHeight() / 2f - (stageY - board.centerY()) * scale);
        return new int[]{x, y};
    }

    private static void deleteTree(Path directory) throws Exception {
        if (directory == null || !Files.exists(directory)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        }
    }
}

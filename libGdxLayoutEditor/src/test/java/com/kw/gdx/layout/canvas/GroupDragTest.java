package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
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
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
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

            // 右击列出顶层到父级，拖动平移则不弹菜单。
            List<Node> hits = new ArrayList<>();
            board.overlap = hits::addAll;
            Vector2 center = leafActor.localToStageCoordinates(new Vector2(30, 20));
            int[] here = screen(board, center.x, center.y);
            input.touchDown(here[0], here[1], 0, 1);
            input.touchUp(here[0], here[1], 0, 1);
            assertSame(leaf, hits.get(0));
            assertTrue(hits.contains(group));
            hits.clear();
            input.touchDown(here[0], here[1], 0, 1);
            input.touchDragged(here[0] + 15, here[1], 0);
            input.touchUp(here[0] + 15, here[1], 0, 1);
            assertTrue(hits.isEmpty());
            board.marquee = (nodes, additive) -> {
                assertFalse(additive);
                hits.addAll(nodes);
            };
            int[] corner = screen(board, groupActor.getX() - 15, groupActor.getY() - 15);
            int[] far = screen(board, groupActor.getRight() + 15, groupActor.getTop() + 15);
            input.touchDown(corner[0], corner[1], 0, 0);
            input.touchDragged(far[0], far[1], 0);
            input.touchUp(far[0], far[1], 0, 0);
            assertEquals(java.util.Collections.singletonList(group), hits);
            assertEquals(revision, board.history.revision());

            // Ctrl+Alt 拖动只预览副本，取消不提交，松手的偏移以父级坐标计算。
            int[] start = screen(board, center.x, center.y);
            List<Float> offsets = new ArrayList<>();
            board.duplicate = (x, y) -> { offsets.add(x); offsets.add(y); };
            try {
                Gdx.input = (com.badlogic.gdx.Input) java.lang.reflect.Proxy.newProxyInstance(
                        getClass().getClassLoader(), new Class<?>[]{com.badlogic.gdx.Input.class},
                        (proxy, method, args) -> {
                            if ("isKeyPressed".equals(method.getName()))
                                return (int)args[0] == com.badlogic.gdx.Input.Keys.CONTROL_LEFT ||
                                        (int)args[0] == com.badlogic.gdx.Input.Keys.ALT_LEFT;
                            return method.invoke(original, args);
                        });
                for (int i = 0; i < 2; i++) {
                    input.touchDown(start[0], start[1], 0, 0);
                    input.touchDragged(start[0] + 18, start[1] + 13, 0);
                    assertEquals(actorX, leafActor.getX(), 0);
                    if (i == 0) input.keyDown(com.badlogic.gdx.Input.Keys.ESCAPE);
                    input.touchUp(start[0] + 18, start[1] + 13, 0, 0);
                }
            } finally {
                Gdx.input = original;
            }
            assertEquals(2, offsets.size());
            assertEquals(18 / scale, offsets.get(0), .001f);
            assertEquals(-13 / scale, offsets.get(1), .001f);
            assertEquals(revision, board.history.revision());

            // 真正的 GL 加载器创建独立子树，父子同时选中只复制外层一次。
            List<Node> copies = board.history.duplicate(scene, new java.util.LinkedHashSet<>(
                    java.util.Arrays.asList(group, leaf)), 10, -10);
            assertEquals(1, copies.size());
            Node copy = copies.get(0), copySlot = copy.children.get(0);
            assertNotEquals(group.name, copy.name);
            assertNotEquals(slot.name, copySlot.name);
            assertNotSame(slot.data, copySlot.data);
            assertNotEquals(copy.data.getInt("ActionTag"), copySlot.data.getInt("ActionTag"));
            assertEquals(groupActor.getX() + 10, scene.actors.get(copy).getX(), .01f);
            assertEquals(groupActor.getY() - 10, scene.actors.get(copy).getY(), .01f);
            assertEquals(2, root.children.size());
            board.history.step(false);
            assertEquals(1, root.children.size());
            assertFalse(scene.actors.containsKey(copySlot));
            assertEquals(revision, board.history.revision());
            assertSame(copy, board.history.step(true));
            assertEquals(2, root.children.size());
            assertSame(scene.actors.get(copy), scene.actors.get(copySlot).getParent());
            board.history.step(false);
            verifyPageSwitching();
            verifyGroupScope();
            verifyPrecisionDrag();
        } finally {
            scene.dispose();
        }
    }

    private void verifyPrecisionDrag() throws Exception {
        Board board = new Board(n -> {}, s -> { throw new AssertionError(s); }, s -> {});
        Input original = Gdx.input;
        java.util.Set<Integer> keys = new java.util.HashSet<>();
        PreviewScene scene = new PreviewScene(LayoutDocument.blank(600, 400), project);
        try {
            scene.create();
            board.scene = scene;
            board.fit();
            board.zoom(1);
            Node a = scene.insert(scene.doc.root, null, 220f, 200f);
            Node b = scene.insert(scene.doc.root, null, 380f, 200f);
            Actor lead = scene.actors.get(a), other = scene.actors.get(b);
            lead.setBounds(216, 196, 8, 8);
            other.setBounds(376, 196, 8, 8);
            board.selected = a;
            board.multi.add(a);
            board.multi.add(b);
            Field field = Board.class.getDeclaredField("input");
            field.setAccessible(true);
            InputAdapter input = (InputAdapter) field.get(board);
            Gdx.input = (Input) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{Input.class}, (proxy, method, args) -> {
                        if ("isKeyPressed".equals(method.getName())) return keys.contains(args[0]);
                        if ("isButtonPressed".equals(method.getName())) return true;
                        return method.invoke(original, args);
                    });
            int[] down = screen(board, 220, 200);
            board.snapping = false;
            input.touchDown(down[0], down[1], 0, 0);
            input.touchDragged(down[0] + 24, down[1] - 10, 0);
            assertEquals(240, lead.getX(), .001);
            assertEquals(400, other.getX(), .001);
            assertEquals(8, lead.getWidth(), .001);
            assertEquals(206, lead.getY(), .001);
            keys.add(Input.Keys.SHIFT_LEFT);
            input.keyDown(Input.Keys.SHIFT_LEFT);
            assertEquals(196, lead.getY(), .001);
            input.touchDragged(down[0] + 24, down[1] - 50, 0);
            assertEquals(196, other.getY(), .001);
            keys.clear();
            input.keyUp(Input.Keys.SHIFT_LEFT);
            assertEquals(246, other.getY(), .001);
            float cx = board.centerX();
            input.touchDragged(board.glWidth() - 1, down[1], 0);
            board.advanceDrag(.02f);
            assertTrue(board.centerX() > cx);
            input.keyDown(Input.Keys.ESCAPE);
            assertEquals(cx, board.centerX(), .001);
            assertEquals(216, lead.getX(), .001);
            assertEquals(376, other.getX(), .001);
            assertFalse(board.history.canUndo());

            // 按着 Ctrl 起拖也要带上同级选区。松开 Ctrl 时立即按整体最右边吸附。
            board.snapping = true;
            board.addGuide(0, 412f);
            keys.add(Input.Keys.CONTROL_LEFT);
            input.touchDown(down[0], down[1], 0, 0);
            input.touchDragged(down[0] + 24, down[1], 0);
            assertEquals(400, other.getX(), .001);
            keys.clear();
            input.keyUp(Input.Keys.CONTROL_LEFT);
            assertEquals(404, other.getX(), .001);
            input.touchUp(down[0] + 24, down[1], 0, 0);
            board.history.step(false);
            assertEquals(216, lead.getX(), .001);
            assertEquals(376, other.getX(), .001);
            assertFalse(board.history.canUndo());

            int[] guide = screen(board, 412, 200);
            keys.add(Input.Keys.ALT_LEFT);
            input.touchDown(guide[0], guide[1], 0, 0);
            input.touchDragged(guide[0] + 30, guide[1], 0);
            assertEquals(442, board.guides(0).get(0), .001);
            input.keyDown(Input.Keys.ESCAPE);
            assertEquals(412, board.guides(0).get(0), .001);
        } finally {
            Gdx.input = original;
            scene.dispose();
        }
    }

    private void verifyGroupScope() throws Exception {
        Board editor = new Board(n -> {}, s -> { throw new AssertionError(s); }, s -> {});
        editor.create();
        try {
            LayoutDocument doc = LayoutDocument.read(project.resolve("Probe.json"));
            Node outer = doc.root.children.get(0);
            Node slot = outer.children.get(0);
            Node leaf = slot.children.get(0);
            Node outside = doc.insert(doc.root, "cover", null, "", 300, 200, 600, 400);
            Node other = doc.insert(outer, "other", null, "", 90, 90, 140, 120);
            editor.open(doc, project, () -> {});
            editor.render();
            Actor a = editor.scene.actors.get(leaf);
            Actor parent = editor.scene.actors.get(outer);
            Actor cover = editor.scene.actors.get(outside);
            Actor sibling = editor.scene.actors.get(other);
            parent.setRotation(13);
            parent.setScale(1.2f, .7f);
            Vector2 center = a.localToStageCoordinates(new Vector2(a.getWidth()/2, a.getHeight()/2));
            String before = doc.json.toJson(JsonWriter.OutputType.json);
            editor.zoom(1.75f);
            float x = editor.centerX(), y = editor.centerY();
            parent.setVisible(false);
            editor.isolate(slot);
            editor.render();
            assertSame(slot, editor.editRoot());
            assertSame(leaf, editor.pick(editor.scene.root, center));
            assertEquals(java.util.Collections.singletonList(leaf), editor.hits(center));
            assertEquals(java.util.Collections.singletonList(leaf),
                    editor.enclosed(new com.badlogic.gdx.math.Rectangle(-1000,-1000,3000,3000)));
            assertTrue(cover.isVisible());
            assertTrue(sibling.isVisible());
            assertFalse(parent.isVisible());
            GroupScope mask = new GroupScope(slot, (com.badlogic.gdx.scenes.scene2d.Group)editor.scene.actors.get(slot));
            try {
                mask.draw(editor.scene.root, () -> {
                    assertTrue(parent.isVisible());
                    assertFalse(cover.isVisible());
                    assertFalse(sibling.isVisible());
                    throw new IllegalStateException("test");
                });
                org.junit.Assert.fail();
            } catch (IllegalStateException expected) { assertEquals("test", expected.getMessage()); }
            assertTrue(cover.isVisible());
            assertTrue(sibling.isVisible());
            assertFalse(parent.isVisible());
            editor.leaveGroup();
            assertSame(outside, editor.pick(editor.scene.root, center));
            assertEquals(x, editor.centerX(), .001f);
            assertEquals(y, editor.centerY(), .001f);
            assertEquals(1.75f, editor.scaleValue(), .001f);
            assertEquals(before, doc.json.toJson(JsonWriter.OutputType.json));
            assertFalse(editor.history.dirty());

            // 切换多个布局导致原预览被回收，返回时按节点重新绑定组，退出后仍还原外层视图。
            editor.isolate(slot);
            editor.zoom(2.25f);
            editor.selected = leaf;
            Board.Page scoped = editor.snapshot();
            for (int i = 0; i < 5; i++) {
                editor.openPage(LayoutDocument.blank(), project, true, null, () -> {});
                editor.render();
                assertFalse(editor.isolated());
            }
            assertTrue(scoped.scene.root == null);
            editor.resumePage(scoped, () -> {});
            editor.render();
            assertSame(slot, editor.editRoot());
            assertSame(leaf, editor.selected);
            assertNotSame(a, editor.scene.actors.get(leaf));
            assertEquals(2.25f, editor.scaleValue(), .001f);
            assertEquals(1.75f, scoped.layoutView().scale, .001f);
            editor.leaveGroup();
            assertSame(doc.root, editor.editRoot());
            assertEquals(1.75f, editor.scaleValue(), .001f);
            assertEquals(x, editor.centerX(), .001f);
            assertEquals(y, editor.centerY(), .001f);
            assertFalse(editor.history.dirty());
        } finally { editor.dispose(); }
    }

    private void verifyPageSwitching() throws Exception {
        Board editor = new Board(n -> {}, s -> { throw new AssertionError(s); }, s -> {});
        editor.create();
        try {
            LayoutDocument doc = LayoutDocument.read(project.resolve("Probe.json"));
            editor.open(doc, project, () -> {});
            editor.render();
            Node group = doc.root.children.get(0);
            Actor actor = editor.scene.actors.get(group);
            float x = actor.getX();
            editor.selected = group;
            editor.multi.add(group);
            editor.nudge(13, 0);
            editor.addGuide(0, 99);
            editor.zoom(1.8f);
            Board.Page first = editor.snapshot();
            assertTrue(first.history.dirty());
            // 恢复草稿的文档路径为 null，仍需加载实际的节点和更改后的坐标。
            LayoutDocument draft = new com.kw.gdx.layout.util.RecoveryDraft.Snapshot(project, project, "draft", doc).document();
            editor.openPage(draft, project, true, null, () -> {});
            editor.render();
            assertTrue(editor.guides(0).isEmpty());
            assertFalse(editor.history.dirty());
            assertNotSame(first.scene, editor.scene);
            assertEquals(first.scene.actors.size(), editor.scene.actors.size());
            assertEquals(x + 13, editor.scene.actors.get(draft.root.children.get(0)).getX(), .01f);
            assertTrue(first.scene.root.getStage() == null);
            Board.Page second = editor.snapshot();
            editor.resumePage(first, () -> {});
            editor.render();
            assertSame(first.scene, editor.scene);
            assertSame(first.history, editor.history);
            assertSame(group, editor.selected);
            assertTrue(editor.multi.contains(group));
            assertEquals(1.8f, editor.scaleValue(), .0001f);
            assertEquals(99f, editor.guides(0).get(0), 0);
            editor.history.step(false);
            assertEquals(x, actor.getX(), .001f);
            assertFalse(second.history.canUndo());
            // 连续浏览多个布局应回收旧的只读预览，保留有重做记录的原 Actor。
            for (int i = 0; i < 5; i++) {
                editor.openPage(LayoutDocument.blank(), project, true, null, () -> {});
                editor.render();
            }
            assertTrue(second.scene.root == null);
            assertTrue(second.scene.actors.isEmpty());
            assertSame(actor, first.scene.actors.get(group));
            editor.resumePage(second, () -> {});
            editor.render();
            assertNotNull(second.scene.root);
            assertEquals(x + 13, second.scene.actors.get(draft.root.children.get(0)).getX(), .01f);
            editor.resumePage(first, () -> {});
            editor.releasePage(second);
            editor.render();
            assertSame(first.scene, editor.scene);
            editor.history.step(true);
            assertEquals(x + 13, actor.getX(), .001f);
        } finally {
            editor.dispose();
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

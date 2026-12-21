package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.edit.Arrange;



import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class WrapTest {
    public final LayoutDocument doc = LayoutDocument.blank();
    public final PreviewScene scene = new PreviewScene(doc, Paths.get("."));
    public final Node root = doc.root;

    public WrapTest() {
        scene.create();
    }

    private Node group(Node parent) {
        return scene.insert(parent, null, 0f, 0f);
    }

    private void place(History h, Node n, float x, float y, float w, float ht) {
        Actor a = scene.actors.get(n);
        Pose old = new Pose(n, a);
        Pose next = new Pose(old);
        next.x = x;
        next.y = y;
        next.w = w;
        next.h = ht;
        h.edit(n, a, old, next);
    }

    private void visible(History h, Node n, boolean value) {
        Actor a = scene.actors.get(n);
        Pose old = new Pose(n, a);
        Pose next = new Pose(old);
        next.visible = value;
        h.edit(n, a, old, next);
    }

    private float[] corners(Node n) {
        Actor a = scene.actors.get(n);
        float[] r = new float[8];
        Vector2[] pts = {new Vector2(0, 0), new Vector2(a.getWidth(), 0), new Vector2(0, a.getHeight()),
                new Vector2(a.getWidth(), a.getHeight())};
        for (int i = 0; i < 4; i++) {
            Vector2 p = a.localToStageCoordinates(pts[i].cpy());
            r[i * 2] = p.x;
            r[i * 2 + 1] = p.y;
        }
        return r;
    }

    private void assertCorners(float[] before, float[] after, float eps) {
        for (int i = 0; i < before.length; i += 2) {
            assertEquals("corner " + (i / 2) + " x", before[i], after[i], eps);
            assertEquals("corner " + (i / 2) + " y", before[i + 1], after[i + 1], eps);
        }
    }

    private static float json(JsonValue obj, String key, String axis) {
        return obj.get(key).getFloat(axis);
    }

    @Test
    public void wrapsMovedChildrenIsIdempotentAndUndoRedo() {
        Node g = group(root);
        Actor ga = scene.actors.get(g);
        History prep = new History();
        place(prep, g, 180f, 320f, 240f, 160f);
        Node c1 = group(g), c2 = group(g);
        History moves = new History();
        place(moves, c1, 20f, 30f, 60f, 40f);
        place(moves, c2, 200f, 120f, 60f, 50f); // 移出原分组范围

        float[] g0 = corners(g), c10 = corners(c1), c20 = corners(c2);
        assertEquals(240f, ga.getWidth(), 0f);
        assertEquals(160f, ga.getHeight(), 0f);

        History h = new History();
        List<Node> changed = Arrange.wrap(scene, h, Collections.singleton(g), g);
        assertEquals(Collections.singletonList(g), changed);
        assertTrue(h.canUndo());
        assertTrue(h.dirty());

        // 分组收紧到子节点并集：x 20..260, y 30..170，子节点相对分组的局部坐标归零基准
        assertEquals(200f, ga.getX(), 0f);
        assertEquals(350f, ga.getY(), 0f);
        assertEquals(240f, ga.getWidth(), 0f);
        assertEquals(140f, ga.getHeight(), 0f);
        assertEquals(320f, json(g.data, "Position", "X"), 0f);
        assertEquals(420f, json(g.data, "Position", "Y"), 0f);
        assertEquals(240f, json(g.data, "Size", "X"), 0f);
        assertEquals(140f, json(g.data, "Size", "Y"), 0f);
        assertEquals(0f, scene.actors.get(c1).getX(), 0f);
        assertEquals(0f, scene.actors.get(c1).getY(), 0f);
        assertEquals(180f, scene.actors.get(c2).getX(), 0f);
        assertEquals(90f, scene.actors.get(c2).getY(), 0f);
        assertEquals(30f, json(c1.data, "Position", "X"), 0f);
        assertEquals(20f, json(c1.data, "Position", "Y"), 0f);
        assertEquals(210f, json(c2.data, "Position", "X"), 0f);
        assertEquals(115f, json(c2.data, "Position", "Y"), 0f);

        // 子节点在画布上的位置完全不变
        assertCorners(c10, corners(c1), 0.001f);
        assertCorners(c20, corners(c2), 0.001f);

        // 再次包裹：已经紧贴，不产生新历史
        History again = new History();
        assertTrue(Arrange.wrap(scene, again, Collections.singleton(g), g).isEmpty());
        assertFalse(again.canUndo());
        assertFalse(again.dirty());

        // 撤销 / 重做
        h.step(false);
        assertEquals(180f, ga.getX(), 0f);
        assertEquals(320f, ga.getY(), 0f);
        assertEquals(240f, ga.getWidth(), 0f);
        assertEquals(160f, ga.getHeight(), 0f);
        assertEquals(20f, scene.actors.get(c1).getX(), 0f);
        assertEquals(30f, scene.actors.get(c1).getY(), 0f);
        assertEquals(200f, scene.actors.get(c2).getX(), 0f);
        assertEquals(120f, scene.actors.get(c2).getY(), 0f);
        assertEquals(300f, json(g.data, "Position", "X"), 0f);
        assertEquals(400f, json(g.data, "Position", "Y"), 0f);
        assertCorners(g0, corners(g), 0.001f);
        assertCorners(c10, corners(c1), 0.001f);
        assertCorners(c20, corners(c2), 0.001f);
        assertFalse(h.dirty());

        h.step(true);
        assertEquals(200f, ga.getX(), 0f);
        assertEquals(350f, ga.getY(), 0f);
        assertEquals(240f, ga.getWidth(), 0f);
        assertEquals(140f, ga.getHeight(), 0f);
        assertCorners(c10, corners(c1), 0.001f);
        assertCorners(c20, corners(c2), 0.001f);
    }

    @Test
    public void rotatedAndScaledGroupKeepsChildrenInPlace() {
        Node g = group(root);
        Actor ga = scene.actors.get(g);
        History prep = new History();
        // 旋转 90°、非等比缩放、锚点 0.5 的分组
        place(prep, g, 120f, 260f, 200f, 100f);
        Pose old = new Pose(g, ga);
        Pose turned = new Pose(old);
        turned.sx = 1.25f;
        turned.sy = 0.8f;
        turned.rotation = 90f;
        prep.edit(g, ga, old, turned);
        Node c1 = group(g), c2 = group(g);
        History moves = new History();
        place(moves, c1, 30f, 20f, 60f, 40f);
        place(moves, c2, 150f, 90f, 50f, 30f);
        // 子节点自转，分组包裹范围应包含旋转后的四角
        Actor c2a = scene.actors.get(c2);
        Pose c2old = new Pose(c2, c2a);
        Pose c2rot = new Pose(c2old);
        c2rot.rotation = 30f;
        moves.edit(c2, c2a, c2old, c2rot);

        float[] g0 = corners(g), c10 = corners(c1), c20 = corners(c2);
        float rotBefore = ga.getRotation(), sxBefore = ga.getScaleX(), syBefore = ga.getScaleY();
        float oxBefore = ga.getOriginX() / ga.getWidth(), oyBefore = ga.getOriginY() / ga.getHeight();

        History h = new History();
        List<Node> changed = Arrange.wrap(scene, h, Collections.singleton(g), g);
        assertTrue(h.canUndo());
        assertTrue(h.dirty());

        // 分组的旋转、缩放、锚点比例保持不变
        assertEquals(rotBefore, ga.getRotation(), 0f);
        assertEquals(sxBefore, ga.getScaleX(), 0f);
        assertEquals(syBefore, ga.getScaleY(), 0f);
        assertEquals(oxBefore, ga.getOriginX() / ga.getWidth(), 1e-4f);
        assertEquals(oyBefore, ga.getOriginY() / ga.getHeight(), 1e-4f);

        // 分组的局部坐标里，子节点并集紧贴 (0,0)-(w,h)
        Arrange.Box local = new Arrange.Box();
        for (Node child : g.children) {
            Pose p = new Pose(child, scene.actors.get(child));
            for (int i = 0; i < 4; i++) {
                Vector2 q = p.point(i % 2, i / 2);
                local.include(q.x, q.y);
            }
        }
        assertEquals(0f, local.l, 0.011f);
        assertEquals(0f, local.b, 0.011f);
        assertEquals(ga.getWidth(), local.r, 0.011f);
        assertEquals(ga.getHeight(), local.t, 0.011f);

        // 子节点在画布上的位置保持不变（99% 以上来自 0.01 保存精度的舍入）
        assertCorners(c10, corners(c1), 0.05f);
        assertCorners(c20, corners(c2), 0.05f);

        // 撤销后恢复原姿态，子节点仍在原位
        h.step(false);
        assertCorners(g0, corners(g), 0.001f);
        assertCorners(c10, corners(c1), 0.001f);
        assertCorners(c20, corners(c2), 0.001f);
        assertEquals(rotBefore, ga.getRotation(), 0f);
    }

    @Test
    public void hiddenChildrenDoNotAffectBoundsButStayInPlace() {
        Node g = group(root);
        History prep = new History();
        place(prep, g, 0f, 0f, 100f, 100f);
        Node shown = group(g), hidden = group(g);
        place(prep, shown, 10f, 20f, 40f, 30f);
        place(prep, hidden, 300f, 400f, 60f, 50f);
        visible(prep, hidden, false);

        float[] shown0 = corners(shown), hidden0 = corners(hidden);
        History h = new History();
        assertEquals(Collections.singletonList(g), Arrange.wrap(scene, h, Collections.singleton(g), g));
        assertEquals(40f, scene.actors.get(g).getWidth(), 0f);
        assertEquals(30f, scene.actors.get(g).getHeight(), 0f);
        assertCorners(shown0, corners(shown), 0.01f);
        assertCorners(hidden0, corners(hidden), 0.01f);
        assertFalse(scene.actors.get(hidden).isVisible());
    }

    @Test
    public void hiddenNodeOrAllHiddenChildrenCancelWrap() {
        Node g = group(root);
        History prep = new History();
        place(prep, g, 0f, 0f, 100f, 100f);
        Node child = group(g);
        place(prep, child, 10f, 20f, 40f, 30f);

        visible(prep, g, false);
        History hidden = new History();
        try {
            Arrange.wrap(scene, hidden, Collections.singleton(g), g);
            fail("隐藏节点不应作为包裹目标");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("请先选中"));
        }
        assertFalse(hidden.canUndo());

        visible(prep, g, true);
        visible(prep, child, false);
        History allHidden = new History();
        assertTrue(Arrange.wrap(scene, allHidden, Collections.singleton(g), g).isEmpty());
        assertFalse(allHidden.canUndo());
        assertEquals(100f, scene.actors.get(g).getWidth(), 0f);
        assertEquals(100f, scene.actors.get(g).getHeight(), 0f);
    }

    @Test
    public void rejectsNonGroupRootAndEmptyGroup() {
        Node g = group(root);
        Node image = group(g);
        History h = new History();
        try {
            Arrange.wrap(scene, h, Collections.singleton(image), image);
            fail("非分组节点应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("分组"));
        }
        try {
            Arrange.wrap(scene, h, Collections.singleton(root), root);
            fail("根节点应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("分组"));
        }
        Node empty = group(root);
        try {
            Arrange.wrap(scene, h, Collections.singleton(empty), empty);
            fail("空分组应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("没有子节点"));
        }
        assertFalse(h.canUndo());
        assertFalse(h.dirty());
    }

    @Test
    public void nestedSelectionWrapsInnerThenOuterAsOneStep() {
        Node outer = group(root);
        History prep = new History();
        place(prep, outer, 180f, 320f, 240f, 160f);
        Node inner = group(outer);
        History layout = new History();
        place(layout, inner, 10f, 10f, 100f, 80f);
        Node leaf = group(inner);
        History moves = new History();
        place(moves, leaf, 150f, 120f, 40f, 30f); // 移出内层与外层范围

        float[] leaf0 = corners(leaf), inner0 = corners(inner), outer0 = corners(outer);
        History h = new History();
        List<Node> changed = Arrange.wrap(scene, h, Arrays.asList(outer, inner), outer);
        assertEquals(Arrays.asList(inner, outer), changed);

        Actor oa = scene.actors.get(outer), ia = scene.actors.get(inner), la = scene.actors.get(leaf);
        // 内层先收紧：x 160 y 130 40×30（在外层局部坐标中）；外层再包住内层：x 340 y 450 40×30
        assertEquals(340f, oa.getX(), 0f);
        assertEquals(450f, oa.getY(), 0f);
        assertEquals(40f, oa.getWidth(), 0f);
        assertEquals(30f, oa.getHeight(), 0f);
        assertEquals(0f, ia.getX(), 0f);
        assertEquals(0f, ia.getY(), 0f);
        assertEquals(40f, ia.getWidth(), 0f);
        assertEquals(30f, ia.getHeight(), 0f);
        assertEquals(0f, la.getX(), 0f);
        assertEquals(0f, la.getY(), 0f);
        assertCorners(leaf0, corners(leaf), 0.001f);

        // 整次包裹只有一个撤销步骤
        h.step(false);
        assertEquals(180f, oa.getX(), 0f);
        assertEquals(320f, oa.getY(), 0f);
        assertEquals(240f, oa.getWidth(), 0f);
        assertEquals(160f, oa.getHeight(), 0f);
        assertEquals(10f, ia.getX(), 0f);
        assertEquals(10f, ia.getY(), 0f);
        assertEquals(100f, ia.getWidth(), 0f);
        assertEquals(80f, ia.getHeight(), 0f);
        assertEquals(150f, la.getX(), 0f);
        assertEquals(120f, la.getY(), 0f);
        assertFalse(h.canUndo());
        assertFalse(h.dirty());
        assertCorners(leaf0, corners(leaf), 0.001f);
        assertCorners(inner0, corners(inner), 0.001f);
        assertCorners(outer0, corners(outer), 0.001f);
    }
}

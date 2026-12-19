package com.kw.gdx.layout;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.layout.LayoutDocument.Node;
import org.junit.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class GuideSnapTest {
    final LayoutDocument doc = LayoutDocument.blank();
    final PreviewScene scene = new PreviewScene(doc, Paths.get("."));
    final Node root = doc.root;

    public GuideSnapTest() {
        scene.create();
    }

    private Pose pose(Node n) {
        return new Pose(n, scene.actors.get(n));
    }

    @Test
    public void snapValuePicksClosestWithinThreshold() {
        List<Float> values = Arrays.asList(0f, 540f, 1080f, 295f);
        assertEquals(540f, Arrange.Snap.snapValue(538f, values, 5f), 0f);
        assertEquals(295f, Arrange.Snap.snapValue(297f, values, 5f), 0f);
        assertEquals(300f, Arrange.Snap.snapValue(300f, values, 5f), 0f);
        assertEquals(102f, Arrange.Snap.snapValue(101f, Collections.singletonList(102f), 1.5f), 0f);
        // 阈值边界不吸附
        assertEquals(300f, Arrange.Snap.snapValue(300f, Collections.singletonList(295f), 5f), 0f);
    }

    @Test
    public void movesSnapToGuidesAndRecordWhichGuideHit() {
        Node a = scene.insert(root, null, 120f, 80f); // 舞台范围 x 0..240, y 0..160
        Pose p = pose(a);
        p.x = 97f;
        p.y = 48f;
        Arrange.Snap snap = new Arrange.Snap();
        snap.move(scene, a, p, 7f, Collections.singletonList(100f), Collections.singletonList(50f));
        assertEquals(100f, p.x, 0f);
        assertEquals(50f, p.y, 0f);
        assertEquals(100f, snap.x, 0f);
        assertEquals(50f, snap.y, 0f);
        assertEquals(0, snap.xGuide);
        assertEquals(0, snap.yGuide);

        snap.clear();
        assertTrue(Float.isNaN(snap.x) && Float.isNaN(snap.y));
        assertEquals(-1, snap.xGuide);
        assertEquals(-1, snap.yGuide);
    }

    @Test
    public void centerAndFarEdgesSnapToGuides() {
        Node a = scene.insert(root, null, 120f, 80f); // 0..240 × 0..160
        Pose p = pose(a);
        p.x = 320f; // 左 320 / 中 440 / 右 560
        p.y = 48f;  // 下 48 / 中 128 / 上 208
        Arrange.Snap snap = new Arrange.Snap();
        // 右边缘吸到 x=565（+5），顶部吸到 y=210（+2）
        snap.move(scene, a, p, 7f, Collections.singletonList(565f), Collections.singletonList(210f));
        assertEquals(325f, p.x, 0f);
        assertEquals(50f, p.y, 0f);
        assertEquals(565f, snap.x, 0f);
        assertEquals(210f, snap.y, 0f);
        assertEquals(0, snap.xGuide);
        assertEquals(0, snap.yGuide);

        // 中线吸附：中心 425 与参考线 425 重合 → 左 305 不动但记录命中参考线
        Pose q = pose(a);
        q.x = 305f;
        q.y = 900f;
        Arrange.Snap center = new Arrange.Snap();
        center.move(scene, a, q, 7f, Collections.singletonList(425f), Collections.emptyList());
        assertEquals(305f, q.x, 0f);
        assertEquals(425f, center.x, 0f);
        assertEquals(0, center.xGuide);
    }

    @Test
    public void nearestWinsBetweenSiblingAndGuide() {
        Node a = scene.insert(root, null, 120f, 80f); // 0..240
        Node b = scene.insert(root, null, 415f, 250f); // x 295..535
        // 左边缘 292 距 b 左边缘 295 为 3，距参考线 297 为 5 → 吸到同级节点，不算命中参考线
        Pose p = pose(a);
        p.x = 292f;
        p.y = 700f;
        Arrange.Snap sibling = new Arrange.Snap();
        sibling.move(scene, a, p, 7f, Collections.singletonList(297f), Collections.emptyList());
        assertEquals(295f, p.x, 0f);
        assertEquals(295f, sibling.x, 0f);
        assertEquals(-1, sibling.xGuide);

        // 参考线更近（293.5 距 292 为 1.5）→ 改吸参考线
        Pose q = pose(a);
        q.x = 292f;
        q.y = 700f;
        Arrange.Snap guide = new Arrange.Snap();
        guide.move(scene, a, q, 7f, Collections.singletonList(293.5f), Collections.emptyList());
        assertEquals(293.5f, q.x, 0f);
        assertEquals(293.5f, guide.x, 0f);
        assertEquals(0, guide.xGuide);
        assertNotNull(b);
    }

    @Test
    public void rotatedParentDoesNotSnapToWorldGuides() {
        Node g = scene.insert(root, null, 0f, 0f);
        History h = new History();
        Actor ga = scene.actors.get(g);
        Pose gp = new Pose(g, ga);
        Pose placed = new Pose(gp);
        placed.x = 100f;
        placed.y = 100f;
        placed.w = 300f;
        placed.h = 300f;
        h.edit(g, ga, gp, placed);
        Pose straight = new Pose(g, ga);
        Pose turned = new Pose(straight);
        turned.rotation = 30f;
        h.edit(g, ga, straight, turned);

        Node a = scene.insert(g, null, 0f, 0f);
        Actor aa = scene.actors.get(a);
        Pose old = new Pose(a, aa);
        Pose child = new Pose(old);
        child.x = 500f;
        child.y = 700f;
        child.w = 40f;
        child.h = 40f;
        h.edit(a, aa, old, child);

        Pose p = new Pose(a, aa);
        // 若错误地忽略父容器旋转，这个参考线会让左边缘移动 +2；正确做法应完全跳过世界参考线吸附
        Vector2 origin = ga.localToStageCoordinates(new Vector2());
        Vector2 ex = ga.localToStageCoordinates(new Vector2(1, 0)).sub(origin);
        float fakeGuide = origin.x + (500f + 2f) * ex.x;
        Arrange.Snap snap = new Arrange.Snap();
        snap.move(scene, a, p, 7f, Collections.singletonList(fakeGuide), Collections.emptyList());
        assertEquals(500f, p.x, 0f);
        assertEquals(-1, snap.xGuide);
        assertTrue(Float.isNaN(snap.x));
    }

    @Test
    public void rulerDragSnapsGuideToCanvasAndNodeEdges() {
        Node a = scene.insert(root, null, 120f, 80f); // 舞台 0..240 × 0..160
        Board board = new Board(n -> {
        }, s -> {
        }, s -> {
        });
        board.scene = scene;
        board.addGuide(0, 10f);
        board.setGuideForRuler(0, 0, 122f);
        assertEquals(120f, board.guides(0).get(0), 0.001f);
        board.setGuideForRuler(0, 0, 243f);
        assertEquals(240f, board.guides(0).get(0), 0.001f);
        board.addGuide(1, 10f);
        board.setGuideForRuler(1, 0, 77f);
        assertEquals(80f, board.guides(1).get(0), 0.001f);
        board.setGuideForRuler(0, 0, 538f);
        assertEquals(540f, board.guides(0).get(0), 0.001f); // 画布垂直中线
        // 阈值之外保持拖动值
        board.setGuideForRuler(0, 0, 500f);
        assertEquals(500f, board.guides(0).get(0), 0.001f);
    }
}

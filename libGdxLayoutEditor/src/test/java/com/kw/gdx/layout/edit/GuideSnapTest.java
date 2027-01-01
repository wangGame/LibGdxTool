package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.edit.Arrange.Snap;

import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.edit.Arrange;
import com.kw.gdx.layout.ui.GuideDialog;



import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import org.junit.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class GuideSnapTest {
    public final LayoutDocument doc = LayoutDocument.blank();
    public final PreviewScene scene = new PreviewScene(doc, Paths.get("."));
    public final Node root = doc.root;

    public GuideSnapTest() {
        scene.create();
    }

    private Pose pose(Node n) {
        return new Pose(n, scene.actors.get(n));
    }

    @Test public void groupSnapsAtOuterEdgeAndIgnoresMovingMembers() {
        Node a = scene.insert(root, null, 160f, 200f);
        Node b = scene.insert(root, null, 440f, 200f);
        Pose start = pose(a);
        Snap.Targets targets = new Snap.Targets(scene, a, start, Collections.singletonMap(b, pose(b)));
        Snap snap = new Snap();
        Pose p = pose(a);
        p.x += 38;
        snap.move(targets, p, 7, Collections.emptyList(), Collections.emptyList());
        assertEquals(start.x + 38, p.x, .001);
        assertTrue(Float.isNaN(snap.x));
        // 整体右边缘 560 + 38，贴齐 600。锁定 Y 时即使有参考线也不改 Y。
        snap.move(targets, p, 7, Collections.singletonList(600f), Collections.singletonList(start.y + 4), true, false);
        assertEquals(start.x + 40, p.x, .001);
        assertEquals(start.y, p.y, .001);
        assertEquals(0, snap.xGuide);
        assertEquals(-1, snap.yGuide);
        assertTrue(Float.isNaN(snap.y));
    }

    @Test public void closeGuidesDoNotSwitchOnTinyPointerJitter() {
        Node a = scene.insert(root, null, 200f, 200f);
        Snap.Targets targets = new Snap.Targets(scene, a);
        Snap snap = new Snap();
        Pose p = pose(a);
        List<Float> guides = Arrays.asList(100f, 106f);
        for (float x : new float[]{101, 103.4f, 102.8f, 103.6f}) {
            p.x = x;
            snap.move(targets, p, 7, guides, Collections.emptyList());
            assertEquals(100, p.x, .001);
        }
        p.x = 105;
        snap.move(targets, p, 7, guides, Collections.emptyList());
        assertEquals(106, p.x, .001);
        p.x = 114;
        snap.move(targets, p, 7, guides, Collections.emptyList());
        assertEquals(114, p.x, .001);
    }

    @Test public void centerAndExtendEqualGapsWithGuidePriority() {
        Node first = scene.insert(root, null, 160f, 200f);
        Node second = scene.insert(root, null, 720f, 200f);
        Node moving = scene.insert(root, null, 443f, 200f);
        Snap snap = new Snap();
        Pose p = pose(moving);
        snap.move(scene, moving, p, 7);
        assertEquals(320, p.x, .001f);
        assertEquals(40, snap.gapX.length, .001f);
        assertEquals(280, snap.gapX.first, .001f);
        assertEquals(560, snap.gapX.second, .001f);
        p.x = 323;
        snap.move(scene, moving, p, 7, Collections.singletonList(328f), Collections.emptyList());
        assertEquals(328, p.x, .001f);
        assertNull(snap.gapX);
        assertEquals(0, snap.xGuide);
        scene.actors.get(second).setX(320);
        p.x = 597;
        snap.move(scene, moving, p, 7);
        assertEquals(600, p.x, .001f);
        assertEquals(40, snap.gapX.length, .001f);
        scene.actors.get(first).setVisible(false);
        p.x = 597;
        snap.move(scene, moving, p, 7);
        assertEquals(597, p.x, .001f);
        assertNull(snap.gapX);
    }

    @Test public void extendVerticalGapsDownOnlyInSameColumn() {
        Node first = scene.insert(root, null, 200f, 600f);
        scene.insert(root, null, 200f, 400f);
        Node moving = scene.insert(root, null, 200f, 198f);
        Snap snap = new Snap();
        Pose p = pose(moving);
        snap.move(scene, moving, p, 7);
        assertEquals(120, p.y, .001f);
        assertEquals(40, snap.gapY.length, .001f);
        scene.actors.get(first).setX(700);
        p.y = 118;
        snap.move(scene, moving, p, 7);
        assertNull(snap.gapY);
        assertEquals(118, p.y, .001f);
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
    public void setGuidesReplacesAxisListsAndKeepsSnapping() {
        Board board = new Board(n -> {
        }, s -> {
        }, s -> {
        });
        board.setGuides(0, Arrays.asList(100f, 320.5f));
        board.setGuides(1, Collections.singletonList(50f));
        assertEquals(Arrays.asList(100f, 320.5f), board.guides(0));
        assertEquals(Collections.singletonList(50f), board.guides(1));

        // 只替换指定方向，另一方向保持不变
        board.setGuides(0, Collections.singletonList(-20f));
        assertEquals(Collections.singletonList(-20f), board.guides(0));
        assertEquals(Collections.singletonList(50f), board.guides(1));

        // 空列表 / null 清空；null、NaN、无穷等非法值被忽略
        board.setGuides(1, Arrays.asList(Float.NaN, Float.POSITIVE_INFINITY, null, 75f));
        assertEquals(Collections.singletonList(75f), board.guides(1));
        board.setGuides(0, Collections.emptyList());
        assertTrue(board.guides(0).isEmpty());
        board.setGuides(1, null);
        assertTrue(board.guides(1).isEmpty());

        // 通过弹窗设定后的参考线照常参与标尺拖动吸附
        scene.insert(root, null, 120f, 80f); // 舞台范围 x 0..240, y 0..160
        board.scene = scene;
        board.setGuides(0, Collections.singletonList(122f));
        board.setGuideForRuler(0, 0, 122f);
        assertEquals(120f, board.guides(0).get(0), 0.001f);
    }

    @Test
    public void guideDialogParsesFormatsAndRejectsInvalidCoordinates() {
        assertEquals(120f, GuideDialog.parse(" 120 "), 0f);
        assertEquals(-12.5f, GuideDialog.parse("-12.5"), 0f);
        assertEquals(1000f, GuideDialog.parse("1e3"), 0f);
        for (String bad : Arrays.asList("", "   ", "abc", "12px", "NaN", "Infinity", "-Infinity", "1,5")) {
            try {
                GuideDialog.parse(bad);
                fail("应拒绝坐标输入 [" + bad + "]");
            } catch (IllegalArgumentException ex) {
                assertFalse(ex.getMessage().isEmpty());
            }
        }
        assertEquals("120", GuideDialog.format(120f));
        assertEquals("0", GuideDialog.format(-0f));
        assertEquals("120.5", GuideDialog.format(120.5f));
        assertEquals("120.34", GuideDialog.format(120.34f));
        assertEquals(120.34f, GuideDialog.parse(GuideDialog.format(120.34f)), 0f);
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

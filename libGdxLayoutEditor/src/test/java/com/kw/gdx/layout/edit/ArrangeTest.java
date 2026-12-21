package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.edit.Arrange.Snap;

import com.kw.gdx.layout.canvas.Artwork;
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
import java.util.*;
import static org.junit.Assert.*;

public class ArrangeTest {
    public final PreviewScene scene=new PreviewScene(LayoutDocument.blank(),Paths.get("."));
    public final History h=new History();
    public final Node root=scene.doc.root;
    public final Node a,b,c;
    public Arrange prepare(Node... nodes) { return new Arrange(scene,Arrays.asList(nodes)); }

    public ArrangeTest() {
        scene.create();
        a=scene.insert(root,null,120f,80f);
        b=scene.insert(root,null,415f,250f);
        c=scene.insert(root,null,840f,430f);
    }

    public Vector2 world(Node n) { return scene.actors.get(n).localToStageCoordinates(new Vector2(23,46)); }

    @Test public void groupingPreservesTransformsSourceOrderAndUndo() {
        scene.actors.get(a).setRotation(36);
        scene.actors.get(c).setScale(-1,2);
        Vector2 av=world(a),cv=world(c);
        Node group=prepare(c,a).group(h);
        assertEquals(Arrays.asList(b,group),root.children);
        assertEquals(Arrays.asList(a,c),group.children);
        for(int i=0;i<3;i++) {
            assertTrue(av.epsilonEquals(world(a),.001f));
            assertTrue(cv.epsilonEquals(world(c),.001f));
            assertSame(group,a.parent);
            assertSame(group.data,root.data.get("Children").get(1));
            h.step(false);
            assertEquals(Arrays.asList(a,b,c),root.children);
            assertSame(scene.actors.get(b),scene.root.getChild(1));
            assertSame(root,a.parent);
            assertSame(c.data,root.data.get("Children").get(2));
            assertTrue(av.epsilonEquals(world(a),.001f));
            assertFalse(h.dirty());
            h.step(true);
        }
    }

    @Test public void singleNodeCanBeGroupedAndUndone() {
        Vector2 before = world(b);
        Node group = prepare(b).group(h);
        assertEquals(Arrays.asList(a, group, c), root.children);
        assertEquals(Collections.singletonList(b), group.children);
        assertTrue(before.epsilonEquals(world(b), .001f));
        Pose gp = new Pose(group, scene.actors.get(group));
        assertEquals(295f, gp.x, .01f);
        assertEquals(170f, gp.y, .01f);
        assertEquals(240f, gp.w, .01f);
        assertEquals(160f, gp.h, .01f);

        h.step(false);
        assertEquals(Arrays.asList(a, b, c), root.children);
        assertSame(root, b.parent);
        assertTrue(before.epsilonEquals(world(b), .001f));
        h.step(true);
        assertSame(group, b.parent);
        assertTrue(before.epsilonEquals(world(b), .001f));
    }

    @Test public void alignmentStillRequiresTwoNodes() {
        try {
            prepare(a).align(h, 0);
            fail("单个节点不应执行对齐");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("至少"));
        }
        assertFalse(h.canUndo());
    }

    @Test public void distributionAndAlignmentAreSingleSteps() {
        Vector2 before=world(b);
        prepare(a,b,c).align(h,6);
        assertEquals(360,scene.actors.get(b).getX(),.001);
        prepare(a,b,c).align(h,5);
        assertEquals(350,scene.actors.get(a).getY(),.001);
        assertEquals(350,scene.actors.get(b).getY(),.001);
        h.step(false);
        h.step(false);
        assertTrue(before.epsilonEquals(world(b),.001f));
        assertFalse(h.canUndo());
    }

    @Test public void snapHonoursToleranceAndHiddenSiblings() {
        Pose pose=new Pose(a,scene.actors.get(a));
        Arrange.Snap snap=new Arrange.Snap();
        pose.x=52;
        snap.move(scene,a,pose,5);
        assertEquals(55,pose.x,0);
        scene.actors.get(b).setVisible(false);
        pose.x=52;
        snap.move(scene,a,pose,5);
        assertEquals(52,pose.x,0);
        pose.x=3;
        snap.move(scene,a,pose,5);
        assertEquals(0,pose.x,0);
    }

    @Test(expected=IllegalArgumentException.class) public void rejectsMixedParents() {
        prepare(a,scene.insert(b,null,null,null)).align(h,0);
    }

    @Test public void sliceUsesSourcePixels() {
        Map<String,JsonValue> fields=Artwork.patch(true,80,50,4,11,7,13);
        assertEquals(65,fields.get("Scale9Width").asInt());
        assertEquals(30,fields.get("Scale9Height").asInt());
        assertEquals(7,fields.get("Scale9OriginY").asInt());
        assertFalse(Artwork.patch(false,80,50,4,11,7,13).get("Scale9Enable").asBoolean());
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsInvertedNinePatch() {
        Artwork.patch(true,80,50,70,15,0,0);
    }
}

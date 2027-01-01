package com.kw.gdx.layout.core;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.Gesture;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Pose;



import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.*;

import static org.junit.Assert.*;

public class EditingTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    private final LayoutDocument doc=LayoutDocument.blank();
    private final Node node=doc.insert(doc.root,"photo","avatar.png","atlas/ui.plist",50,25,100,50);
    private final Actor actor=new Actor();
    private final History history=new History();

    public EditingTest() {
        actor.setName(node.name);
        actor.setSize(100,50);
        actor.setOrigin(50,25);
    }

    @Test public void editedAndInsertedPositionsAreSavedAsDecimalHundredths() {
        Pose before=new Pose(node,actor),after=new Pose(before);
        after.x=201.75363f;
        after.y=-30.125f;
        history.edit(node,actor,before,after);
        assertEquals(251.75,node.data.get("Position").getDouble("X"),0);
        assertEquals(-5.13,node.data.get("Position").getDouble("Y"),0);
        Node dropped=doc.insert(doc.root,"new","one.png","",201.75363f,-2.555f,32,32);
        assertEquals(201.75,dropped.data.get("Position").getDouble("X"),0);
        assertEquals(-2.56,dropped.data.get("Position").getDouble("Y"),0);
        history.step(false);
        assertEquals(50,node.data.get("Position").getDouble("X"),0);
    }

    private static void near(Vector2 a,Vector2 b) {
        assertEquals(a.x,b.x,.002);
        assertEquals(a.y,b.y,.002);
    }

    @Test public void touchMarksDirtyAndClearsRedoWithoutAddingUndoStep() {
        history.edit(node, actor, new Pose(node, actor), moved(10));
        history.markSaved();
        history.edit(node, actor, new Pose(node, actor), moved(20));
        history.step(false);
        assertTrue(history.canRedo());
        assertFalse(history.dirty());

        history.touch();
        assertTrue("touch 应把布局标记为未保存", history.dirty());
        assertFalse("touch 后不应保留重做栈", history.canRedo());
        assertTrue("touch 不进入撤销栈，但已有撤销记录仍保留", history.canUndo());
        history.markSaved();
        assertFalse(history.dirty());

        Node undone = history.step(false);
        assertEquals(node, undone);
        assertTrue("撤销到旧记录后相对 touch 状态应为未保存", history.dirty());
        assertTrue(history.canRedo());
    }

    private Pose moved(float dx) {
        Pose after = new Pose(node, actor);
        after.x += dx;
        return after;
    }

    @Test public void nestedDragUsesParentSpaceAndDoesNotAccumulate() {
        Group parent=new Group();
        parent.setPosition(100,200);
        parent.setRotation(40);
        parent.setScale(2,.5f);
        parent.addActor(actor);
        Gesture g=new Gesture(node,actor,parent.localToStageCoordinates(new Vector2(10,20)),Gesture.MOVE,false);
        g.update(parent.localToStageCoordinates(new Vector2(24,36)),false).apply(node,actor);
        Pose end=g.update(parent.localToStageCoordinates(new Vector2(7,38)),false);
        near(new Vector2(-3,18),new Vector2(end.x,end.y));
    }

    @Test public void rotatedMirroredResizeAndPivotPreserveFixedCorner() {
        actor.setScale(-2,3);
        actor.setRotation(37);
        Pose before=new Pose(node,actor);
        Vector2 corner=before.point(0,0);
        Vector2 mouse=before.point(1,1);
        Vector2 end=mouse.cpy().add(new Vector2(-20,60).rotateDeg(37));
        Pose resized=new Gesture(node,actor,mouse,4,false).update(end,false);
        assertEquals(110,resized.w,.001);
        assertEquals(70,resized.h,.001);
        near(corner,resized.point(0,0));
        Pose scaled=new Gesture(node,actor,mouse,4,true).update(end,false);
        assertEquals(-2.2,scaled.sx,.001);
        assertEquals(4.2,scaled.sy,.001);
        near(corner,scaled.point(0,0));
        scaled.pivot(0,1);
        near(corner,scaled.point(0,0));
        scaled.apply(node,actor);
        near(corner,actor.localToParentCoordinates(new Vector2()));
    }

    @Test public void continuousRotationCrossesHalfTurnAndKeepsAngleAtPivot() {
        Gesture g = new Gesture(node, actor, new Vector2(100,25), Gesture.ROTATE, false);
        for (int degrees : new int[]{90, 179, 181, 270, 359, 360, 361}) {
            Vector2 point = new Vector2(50,0).rotateDeg(degrees).add(50,25);
            assertEquals(degrees, g.update(point, false).rotation, .01);
        }
        assertEquals(361, g.update(new Vector2(50,25), false).rotation, .01);
        assertEquals(360, g.update(new Vector2(50,25), true).rotation, .01);
    }

    @Test public void rotationAndAnchorGestureKeepPivotAndVisualRespectively() {
        Pose start=new Pose(node,actor);
        Pose turned=new Gesture(node,actor,new Vector2(50,75),Gesture.ROTATE,false).update(new Vector2(0,25),true);
        assertEquals(90,turned.rotation,.001);
        near(start.point(.5f,.5f),turned.point(.5f,.5f));
        Pose pivot=new Gesture(node,actor,new Vector2(50,25),Gesture.ANCHOR,false).update(new Vector2(100,0),false);
        assertEquals(1,pivot.ax,0);
        assertEquals(0,pivot.ay,0);
        near(start.point(0,0),pivot.point(0,0));
    }

    @Test public void fieldsUndoExactlyAndBranchAfterSaveRemainsDirty() {
        node.data.addChild("RotationSkewX",new JsonValue(30));
        node.data.addChild("RotationSkewY",new JsonValue(30));
        node.data.get("Position").addChild("extra",new JsonValue("untouched"));
        Pose before=new Pose(node,actor), after=new Pose(before);
        after.rotation=35;
        after.name="icon";
        after.rgba="33AABBCC";
        after.visible=false;
        after.touch=true;
        after.x=3;
        history.edit(node,actor,before,after);
        history.markSaved();
        assertFalse(history.dirty());
        assertEquals(325,node.data.getInt("RotationSkewY"));
        assertEquals(53,node.data.get("Position").getInt("X"));
        assertEquals("untouched",node.data.get("Position").getString("extra"));
        assertEquals(204,node.data.getInt("Alpha"));
        assertEquals(170,node.data.get("CColor").getInt("G"));
        assertFalse(actor.isVisible());
        history.step(false);
        assertEquals("photo",node.name);
        assertFalse(node.data.has("Alpha"));
        assertFalse(node.data.has("Rotation"));
        assertEquals(30,node.data.getInt("RotationSkewX"));
        assertTrue(history.dirty());
        history.step(true);
        assertFalse(history.dirty());
        history.step(false);
        Pose other=new Pose(before);
        other.y=5;
        history.edit(node,actor,before,other);
        assertFalse(history.canRedo());
        assertTrue(history.dirty());
    }

    @Test public void insertedGroupsUndoAndRedoInSceneAndSource() {
        LayoutDocument blank=LayoutDocument.blank();
        PreviewScene scene=new PreviewScene(blank,folder.getRoot().toPath());
        scene.create();
        Node group=scene.insert(blank.root,null,null,null);
        history.insert(scene,group);
        Node child=scene.insert(group,null,null,null);
        history.insert(scene,child);
        assertSame(group,history.step(false));
        assertTrue(group.children.isEmpty());
        history.step(false);
        assertFalse(history.dirty());
        assertEquals(0,scene.root.getChildren().size);
        history.step(true);
        history.step(true);
        assertSame(scene.actors.get(group),scene.actors.get(child).getParent());
        assertSame(child.data,group.data.get("Children").get(0));
    }

    @Test public void saveAsRebasesResourcesWithoutChangingLivePaths() throws IOException {
        Path base=folder.newFolder("cocos").toPath();
        Path destination=folder.newFolder("other").toPath().resolve("board.json");
        LayoutFile f=new LayoutFile(doc,base);
        f.save(destination,false);
        LayoutDocument out=LayoutDocument.read(destination);
        assertEquals("../cocos/atlas/ui.plist  /  avatar.png",out.root.children.get(0).resource());
        assertEquals("atlas/ui.plist  /  avatar.png",node.resource());
        JsonValue used=out.json.get("Content").get("Content").get("UsedResources");
        assertEquals(1,used.size);
        assertEquals("../cocos/atlas/ui.plist",used.getString(0));
        assertFalse(f.externalChange());
        Files.write(destination,new byte[]{1,2,3});
        assertTrue(f.externalChange());
        try { f.save(destination,false); fail("overwrote existing file"); }
        catch (FileAlreadyExistsException expected) { assertEquals(3,Files.size(destination)); }
    }
}

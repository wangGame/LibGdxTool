package com.kw.gdx.inspector.agent;

import com.kw.gdx.inspector.protocol.Snapshot;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;

import static com.badlogic.gdx.scenes.scene2d.actions.Actions.*;
import static org.junit.Assert.*;

public class SceneModelTest {
    private final SceneModel scene = new SceneModel();
    private final Graphics originalGraphics = Gdx.graphics;

    @Before public void setUp() {
        ClassLoader loader = getClass().getClassLoader();
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(loader, new Class[]{Graphics.class},
            (proxy, method, args) -> method.getName().startsWith("get") ? 200 : null);
    }

    @After public void restore() {
        Gdx.graphics = originalGraphics;
    }

    // Real Stage and hit testing, without native GL or a window.
    Stage stage() {
        Viewport viewport = new Viewport() {
            @Override public void update(int width, int height, boolean center) {
                setScreenBounds(25, 0, width - 50, height);
            }
        };
        viewport.setCamera(new Camera() {
            @Override public void update() {}
            @Override public void update(boolean frustum) {}
        });
        Batch batch = (Batch) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Batch.class},
            (proxy, method, args) -> null);
        Stage stage = new Stage(viewport, batch);
        stage.getRoot().setTransform(false);
        stage.setActionsRequestRendering(false);
        return stage;
    }

    private Snapshot capture() {
        return scene.capture("Test", 60);
    }

    @Test public void stableSelectionForDuplicateNamesAndScreenSwitch() {
        Stage first = stage();
        Actor a = new Actor(), b = new Actor();
        a.setName("same");
        b.setName("same");
        first.addActor(a);
        first.addActor(b);
        scene.stageDrawn(first);
        scene.stageDrawn(first);
        Snapshot snapshot = capture();
        assertEquals(3, snapshot.rows.size());
        scene.select(snapshot.rows.get(1).id);
        a.toFront();
        capture();
        assertSame(a, scene.selected());
        a.remove();
        assertEquals(2, capture().rows.size());
        assertSame(first.getRoot(), scene.selected());
        scene.beginFrame();
        Stage second = stage();
        scene.stageDrawn(second);
        assertEquals(1, capture().rows.size());
        assertSame(second.getRoot(), scene.selected());
        scene.beginFrame();
        assertTrue(capture().rows.isEmpty());
        assertNull(scene.selected());
    }

    @Test public void multipleStagesFollowDrawOrderAndEmptyFramesReleaseSelection() {
        Stage first = stage(), second = stage();
        first.getRoot().setName("first");
        second.getRoot().setName("second");
        scene.stageDrawn(first);
        scene.stageDrawn(second);
        scene.stageDrawn(first);
        Snapshot s = capture();
        assertEquals(2, s.rows.size());
        assertTrue(s.rows.get(0).name.contains("second"));
        assertTrue(s.rows.get(1).name.contains("first"));
        scene.beginFrame();
        scene.stageDrawn(first);
        assertEquals(1, capture().rows.size());
        assertSame(first.getRoot(), scene.selected());
    }

    @Test public void tracksTransformsActionsAndListenerPhasesWithoutAdvancingTime() {
        Stage stage = stage();
        Group parent = new Group();
        parent.setPosition(80, 50);
        parent.setRotation(90);
        parent.setTouchable(Touchable.disabled);
        parent.setVisible(false);
        Actor child = new Actor();
        child.setBounds(10, 20, 30, 40);
        parent.addActor(child);
        stage.addActor(parent);
        child.addAction(forever(sequence(delay(.5f), parallel(rotateBy(45, 1), moveTo(90, 100, 2)))));
        child.addListener(new InputListener());
        child.addCaptureListener(new ClickListener());
        scene.stageDrawn(stage);
        scene.select(capture().rows.get(2).id);
        Snapshot s = capture();
        assertTrue(s.rows.get(2).hidden);
        assertEquals(60f, s.transform.stageX, .001f);
        assertEquals(60f, s.transform.stageY, .001f);
        assertTrue(s.parentBlocked);
        assertTrue(s.parentHidden);
        assertTrue(s.visible);
        assertEquals("enabled", s.touchable);
        assertTrue(s.actions.contains("SequenceAction"));
        assertTrue(s.actions.contains("ParallelAction"));
        assertTrue(s.actions.contains("MoveToAction"));
        assertTrue(s.actions.contains("45°"));
        assertTrue(s.listeners.contains("普通   InputListener"));
        assertTrue(s.listeners.contains("捕获   ClickListener"));
        assertEquals(10f, child.getX(), 0);
        assertEquals(0f, child.getRotation(), 0);
    }

    @Test public void offscreenHintUsesProjectionRatherThanWorldBounds() {
        Stage stage = stage();
        Actor a = new Actor();
        a.setBounds(-1, -1, 2, 2);
        a.setOrigin(.5f, .5f);
        stage.addActor(a);
        scene.stageDrawn(stage);
        scene.select(capture().rows.get(1).id);
        // With the identity camera, (-0.5, -0.5) lies inside the visible frame.
        assertFalse(capture().transform.pivotOffscreen);
        a.setPosition(2, 0);
        assertTrue(capture().transform.pivotOffscreen);
    }

    @Test public void anchorUsesLocalSizeAndTracksParentTransform() {
        Stage stage = stage();
        Group parent = new Group();
        parent.setPosition(21, 1818);
        Actor button = new Actor();
        button.setName("homeBtn");
        button.setBounds(-1, -1, 102, 90);
        button.setOrigin(51, 45);
        parent.addActor(button);
        stage.addActor(parent);
        scene.stageDrawn(stage);
        scene.select(capture().rows.get(2).id);
        Snapshot.Transform t = capture().transform;
        assertEquals(.5f, t.anchorX(), 0);
        assertEquals(.5f, t.anchorY(), 0);
        assertEquals(20, t.stageX, 0);
        assertEquals(1817, t.stageY, 0);
        assertEquals(71, t.pivotX, 0);
        assertEquals(1862, t.pivotY, 0);
        parent.setRotation(90);
        button.setScale(2);
        button.setRotation(35);
        t = capture().transform;
        assertEquals(-23, t.pivotX, .001f);
        assertEquals(1868, t.pivotY, .001f);
        assertEquals(.5f, t.anchorX(), 0);
        button.setSize(0, 90);
        button.setOrigin(-4, 135);
        t = capture().transform;
        assertTrue(Float.isNaN(t.anchorX()));
        assertEquals(1.5f, t.anchorY(), 0);
        button.setSize(40, 0);
        t = capture().transform;
        assertEquals(-.1f, t.anchorX(), 0);
        assertTrue(Float.isNaN(t.anchorY()));
    }

    @Test public void snapshotsContainOnlyValuesAndDoNotFollowLaterMutations() {
        Stage stage = stage();
        Actor actor = new Actor();
        actor.setName("before");
        actor.setPosition(4, 7);
        stage.addActor(actor);
        scene.stageDrawn(stage);
        scene.select(capture().rows.get(1).id);
        Snapshot before = capture();
        actor.setName("after");
        actor.setPosition(5, 8);
        Snapshot after = capture();
        assertEquals(before.selected, after.selected);
        assertTrue(before.title.contains("before"));
        assertTrue(after.title.contains("after"));
        assertEquals(4, before.transform.x, 0);
        assertEquals(7, before.transform.y, 0);
        assertEquals(5, after.transform.x, 0);
        assertEquals(8, after.transform.y, 0);
    }
}

package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.scenes.scene2d.*;
import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Snapshot;
import org.junit.*;
import static com.kw.gdx.inspector.protocol.Edit.Field.*;
import static org.junit.Assert.*;

public class ActorEditsTest {
    private final SceneModelTest env = new SceneModelTest();
    private final SceneModel scene = new SceneModel();
    private final ActorEdits edits = new ActorEdits();
    private final Actor actor = new Actor();
    private int id;

    @Before public void setup() {
        env.setUp();
        Stage stage = env.stage();
        actor.setBounds(2, 7, 60, 40);
        actor.setOrigin(6, 8);
        actor.setColor(.25f, .5f, 1, .75f);
        stage.addActor(actor);
        stage.addActor(new Actor());
        scene.stageDrawn(stage);
        id = scene.capture("test", 60).rows.get(1).id;
        scene.select(id);
        scene.capture("test", 60);
    }

    @After public void restore() { env.restore(); }

    @Test public void runtimePatchAndUndoLeaveUneditedAnimationAlone() {
        Edit edit = new Edit(id);
        edit.changes.put(X, "-5.5");
        edit.changes.put(WIDTH, "120");
        edit.changes.put(ANCHOR_X, ".5");
        edit.changes.put(ORIGIN_Y, "14");
        edit.changes.put(SCALE_X, "-1");
        edit.changes.put(ROTATION, "90");
        edit.changes.put(COLOR, "#FF0000FF");
        edit.changes.put(VISIBLE, "否");
        edit.changes.put(TOUCH, "childrenOnly");
        edit.changes.put(Z, "1");
        edits.apply(scene, edit, false);
        assertEquals(-5.5, actor.getX(), 0);
        assertEquals(60, actor.getOriginX(), 0);
        assertEquals(14, actor.getOriginY(), 0);
        assertEquals(-1, actor.getScaleX(), 0);
        assertEquals(90, actor.getRotation(), 0);
        assertEquals("ff0000ff", actor.getColor().toString());
        assertFalse(actor.isVisible());
        assertEquals(Touchable.childrenOnly, actor.getTouchable());
        assertEquals(1, actor.getZIndex());
        actor.setY(55);
        edits.apply(scene, new Edit(id), true);
        assertEquals(2, actor.getX(), 0);
        assertEquals(55, actor.getY(), 0);
        assertEquals(60, actor.getWidth(), 0);
        assertEquals(6, actor.getOriginX(), 0);
        assertEquals(.75f, actor.getColor().a, 0);
        assertTrue(actor.isVisible());
        assertEquals(0, actor.getZIndex());
        Snapshot s = new Snapshot();
        edits.describe(s);
        assertEquals(0, s.undoActor);
    }

    @Test public void validationRejectsWholePatchBeforeFirstMutation() {
        for (String invalid : new String[]{"NaN", "Infinity", "-10", "0"}) {
            Edit edit = new Edit(id);
            edit.changes.put(X, "99");
            edit.changes.put(WIDTH, invalid);
            edit.changes.put(ANCHOR_X, "0.5");
            edits.apply(scene, edit, false);
            assertEquals(2, actor.getX(), 0);
            assertEquals(60, actor.getWidth(), 0);
        }
    }

    @Test public void neverWriteToAnotherSelectionOrDetachedActor() {
        Edit edit = new Edit(id);
        edit.changes.put(Y, "99");
        scene.select(id + 1);
        edits.apply(scene, edit, false);
        assertEquals(7, actor.getY(), 0);
        scene.select(id);
        actor.remove();
        edits.apply(scene, edit, false);
        assertEquals(7, actor.getY(), 0);
    }
}

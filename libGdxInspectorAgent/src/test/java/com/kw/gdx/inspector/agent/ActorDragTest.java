package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.scenes.scene2d.*;
import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Snapshot;
import org.junit.*;

import static org.junit.Assert.*;

public class ActorDragTest {
    private final SceneModelTest env = new SceneModelTest();
    private final SceneModel scene = new SceneModel();
    private final ActorEdits edits = new ActorEdits();
    private final ActorDrag drag = new ActorDrag(scene, edits, () -> {});
    private final Group panel = new Group();
    private final Actor button = new Actor();
    private int panelId, buttonId;

    @Before public void setup() {
        env.setUp();
        Stage stage = env.stage();
        stage.getViewport().setScreenBounds(0, 0, 200, 200);
        stage.getCamera().invProjectionView.setToScaling(100, 100, 1);
        panel.setBounds(0, 0, 40, 40);
        panel.setRotation(90);
        panel.setScale(2);
        button.setBounds(2, 4, 20, 20);
        button.setTouchable(Touchable.disabled);
        button.addListener(event -> { fail("drag must not dispatch clicks"); return false; });
        panel.addActor(button);
        stage.addActor(panel);
        scene.stageDrawn(stage);
        Snapshot s = capture();
        panelId = s.rows.get(1).id;
        buttonId = s.rows.get(2).id;
    }

    private Snapshot capture() {
        Snapshot s = scene.capture("test", 60);
        edits.describe(s);
        return s;
    }

    @After public void teardown() { env.restore(); }

    @Test public void moveIsLiveWithTransformedParentAndUndoUsesPressPosition() {
        drag.touchDown(80, 80, 0, 0);
        assertSame(button, scene.selected());
        assertEquals(2, button.getX(), .001);
        drag.touchDragged(60, 60, 0);
        Snapshot during = capture();
        assertEquals(12, during.transform.x, .001);
        assertEquals(14, during.transform.y, .001);
        assertEquals(0, during.undoActor);
        drag.touchDragged(60, 40, 0);
        assertEquals(22, button.getX(), .001);
        drag.touchUp(60, 40, 0, 0);
        Snapshot after = capture();
        assertEquals(buttonId, after.undoActor);
        assertEquals(1, after.moveSerial);
        edits.apply(scene, new Edit(buttonId), true);
        assertEquals(2, button.getX(), .001);
        assertEquals(4, button.getY(), .001);
    }

    @Test public void treeSelectionMovesContainerAndClickAloneDoesNotReplaceUndo() {
        scene.select(panelId);
        capture();
        drag.touchDown(80, 80, 0, 0);
        drag.touchUp(110, 60, 0, 0);
        assertEquals(30, panel.getX(), .001);
        assertEquals(20, panel.getY(), .001);
        assertEquals(2, button.getX(), 0);
        drag.touchDown(110, 60, 0, 0);
        drag.touchUp(110, 60, 0, 0);
        assertEquals(1, capture().moveSerial);
        assertEquals(panelId, capture().undoActor);
    }

    @Test public void cancellationAndRemovalDoNotLeaveDragRunning() {
        drag.touchDown(80, 80, 0, 0);
        drag.touchDragged(65, 55, 0);
        drag.touchCancelled(65, 55, 0, 0);
        assertEquals(2, button.getX(), 0);
        assertFalse(drag.active());
        drag.touchDown(80, 80, 0, 0);
        button.remove();
        drag.touchDragged(45, 40, 0);
        assertFalse(drag.active());
        assertEquals(2, button.getX(), 0);
        assertEquals(0, capture().undoActor);
    }
}

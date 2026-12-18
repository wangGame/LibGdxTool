package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;

/**
 * Receives the backend queue only while the user explicitly opts in to picking.
 */
final class ActorDrag extends InputAdapter {
    private final SceneModel scene;
    private final ActorEdits edits;
    private final Runnable refresh;
    private final Vector2 point = new Vector2();
    private Stage stage;
    private Actor actor;
    private Group parent;
    private int id, downX, downY, mouseX, mouseY;
    private float originalX, originalY, offsetX, offsetY;
    private boolean moved;

    ActorDrag(SceneModel scene, ActorEdits edits, Runnable refresh) {
        this.scene = scene;
        this.edits = edits;
        this.refresh = refresh;
    }

    boolean active() {
        return actor != null;
    }

    @Override
    public boolean touchDown(int x, int y, int pointer, int button) {
        if (pointer != 0 || button != Input.Buttons.LEFT) return true;
        finish();
        Actor hit = scene.pick(x, y, point);
        if (hit == null) return true;
        refresh.run();
        // Convert the press and all following samples to the same parent space.
        hit.getParent().stageToLocalCoordinates(point);
        if (!Float.isFinite(point.x) || !Float.isFinite(point.y)) return true;
        actor = hit;
        parent = hit.getParent();
        stage = hit.getStage();
        id = scene.selectedId();
        downX = mouseX = x;
        downY = mouseY = y;
        originalX = actor.getX();
        originalY = actor.getY();
        offsetX = point.x - originalX;
        offsetY = point.y - originalY;
        moved = false;
        return true;
    }

    private boolean attached() {
        return actor != null && actor.getStage() == stage && actor.getParent() == parent && scene.selectedId() == id;
    }

    private void position() {
        if (!attached()) {
            release();
            return;
        }
        stage.screenToStageCoordinates(point.set(mouseX, mouseY));
        parent.stageToLocalCoordinates(point);
        float x = point.x - offsetX, y = point.y - offsetY;
        if (Float.isFinite(x) && Float.isFinite(y)) {
            actor.setPosition(x, y);
            moved = true;
        }
    }

    void checkTarget() {
        if (actor != null && (!attached() || scene.target(id) != actor)) release();
    }

    void beforeDraw(Stage drawn) {
        if (moved && drawn == stage) position();
    }

    @Override
    public boolean touchDragged(int x, int y, int pointer) {
        if (pointer != 0 || actor == null) return true;
        if (!moved && x == downX && y == downY) return true;
        mouseX = x;
        mouseY = y;
        position();
        refresh.run();
        return true;
    }

    @Override
    public boolean touchUp(int x, int y, int pointer, int button) {
        if (pointer == 0 && button == Input.Buttons.LEFT && actor != null) {
            if (x != mouseX || y != mouseY) touchDragged(x, y, pointer);
            finish();
        }
        return true;
    }

    @Override
    public boolean touchCancelled(int x, int y, int pointer, int button) {
        if (pointer == 0 && actor != null) {
            if (attached() && moved) actor.setPosition(originalX, originalY);
            release();
            refresh.run();
        }
        return true;
    }

    void finish() {
        if (actor == null) return;
        if (attached() && moved && (actor.getX() != originalX || actor.getY() != originalY))
            edits.moved(id, originalX, originalY);
        release();
        refresh.run();
    }

    private void release() {
        actor = null;
        stage = null;
        parent = null;
        moved = false;
    }
}

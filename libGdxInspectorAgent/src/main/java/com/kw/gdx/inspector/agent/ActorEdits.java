package com.kw.gdx.inspector.agent;

import static com.kw.gdx.inspector.protocol.Edit.Field.ANCHOR_X;
import static com.kw.gdx.inspector.protocol.Edit.Field.ANCHOR_Y;
import static com.kw.gdx.inspector.protocol.Edit.Field.COLOR;
import static com.kw.gdx.inspector.protocol.Edit.Field.HEIGHT;
import static com.kw.gdx.inspector.protocol.Edit.Field.ORIGIN_X;
import static com.kw.gdx.inspector.protocol.Edit.Field.ORIGIN_Y;
import static com.kw.gdx.inspector.protocol.Edit.Field.WIDTH;
import static com.kw.gdx.inspector.protocol.Edit.Field.X;
import static com.kw.gdx.inspector.protocol.Edit.Field.Y;
import static com.kw.gdx.inspector.protocol.Edit.Field.Z;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Edit.Field;
import com.kw.gdx.inspector.protocol.Snapshot;

final class ActorEdits {
    private Edit undo;
    private Color undoColor;
    private int target, moveSerial;
    private String feedback = "";

    private static void resolve(Edit edit, Field ratio, Field origin, Field dimension, float size) {
        if (!edit.changes.containsKey(ratio)) return;
        if (edit.changes.containsKey(dimension))
            size = Float.parseFloat(edit.changes.get(dimension));
        float value = size * Float.parseFloat(edit.changes.get(ratio));
        if (size == 0 || !Float.isFinite(value))
            throw new IllegalArgumentException("请检查尺寸和锚点");
        edit.changes.remove(ratio);
        edit.changes.put(origin, Float.toString(value));
    }

    private static void set(Actor actor, Edit edit, Color original) {
        for (Field field : edit.changes.keySet()) {
            String v = edit.changes.get(field);
            switch (field) {
                case X:
                    actor.setX(Float.parseFloat(v));
                    break;
                case Y:
                    actor.setY(Float.parseFloat(v));
                    break;
                case WIDTH:
                    actor.setWidth(Float.parseFloat(v));
                    break;
                case HEIGHT:
                    actor.setHeight(Float.parseFloat(v));
                    break;
                case SCALE_X:
                    actor.setScaleX(Float.parseFloat(v));
                    break;
                case SCALE_Y:
                    actor.setScaleY(Float.parseFloat(v));
                    break;
                case ROTATION:
                    actor.setRotation(Float.parseFloat(v));
                    break;
                case ORIGIN_X:
                    actor.setOriginX(Float.parseFloat(v));
                    break;
                case ORIGIN_Y:
                    actor.setOriginY(Float.parseFloat(v));
                    break;
                case Z:
                    actor.setZIndex(Integer.parseInt(v));
                    break;
                case COLOR:
                    actor.setColor(original == null ? Color.valueOf(v) : original);
                    break;
                case VISIBLE:
                    actor.setVisible("是".equals(v));
                    break;
                case TOUCH:
                    actor.setTouchable(Touchable.valueOf(v));
                    break;
                default:
                    throw new IllegalArgumentException(field.title);
            }
        }
    }

    void apply(SceneModel scene, Edit edit, boolean revert) {
        if (revert) {
            if (undo == null || edit.actor != undo.actor) return;
            edit = undo;
        }
        target = edit.actor;
        Actor actor = scene.target(target);
        if (actor == null) {
            feedback = "节点已切换或离开舞台";
            return;
        }
        try {
            if (!revert) edit.validate();
            // Resolve normalized coordinates against the new dimensions before changing any field.
            resolve(edit, ANCHOR_X, ORIGIN_X, WIDTH, actor.getWidth());
            resolve(edit, ANCHOR_Y, ORIGIN_Y, HEIGHT, actor.getHeight());
            if (edit.changes.containsKey(Z) && (!actor.hasParent()
                    || Integer.parseInt(edit.changes.get(Z)) >= actor.getParent().getChildren().size))
                throw new IllegalArgumentException("层级超出父节点范围");
            Snapshot before = new Snapshot();
            new ActorInfo().properties(actor, before);
            Edit previous = new Edit(target);
            for (Field f : edit.changes.keySet()) previous.changes.put(f, f.value(before));
            Color previousColor = edit.changes.containsKey(COLOR) ? actor.getColor().cpy() : null;
            try {
                set(actor, edit, revert ? undoColor : null);
            } catch (RuntimeException failure) {
                set(actor, previous, previousColor);
                throw failure;
            }
            undoColor = revert ? null : previousColor;
            undo = revert ? null : previous;
            feedback = revert ? "已撤销" : "已应用";
        } catch (RuntimeException error) {
            feedback = "未应用 · " + error.getMessage();
        }
    }

    void moved(int actor, float x, float y) {
        moveSerial++;
        target = actor;
        undo = new Edit(actor);
        undo.changes.put(X, Float.toString(x));
        undo.changes.put(Y, Float.toString(y));
        undoColor = null;
        feedback = "已移动";
    }

    void describe(Snapshot s) {
        s.moveSerial = moveSerial;
        s.undoActor = undo == null ? 0 : undo.actor;
        s.editActor = target;
        s.feedback = feedback;
    }
}

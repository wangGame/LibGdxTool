package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.AddAction;
import com.badlogic.gdx.scenes.scene2d.actions.AlphaAction;
import com.badlogic.gdx.scenes.scene2d.actions.DelayAction;
import com.badlogic.gdx.scenes.scene2d.actions.DelegateAction;
import com.badlogic.gdx.scenes.scene2d.actions.MoveByAction;
import com.badlogic.gdx.scenes.scene2d.actions.MoveToAction;
import com.badlogic.gdx.scenes.scene2d.actions.ParallelAction;
import com.badlogic.gdx.scenes.scene2d.actions.RepeatAction;
import com.badlogic.gdx.scenes.scene2d.actions.RotateByAction;
import com.badlogic.gdx.scenes.scene2d.actions.RotateToAction;
import com.badlogic.gdx.scenes.scene2d.actions.ScaleToAction;
import com.badlogic.gdx.scenes.scene2d.actions.TemporalAction;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Formats values on the render thread. Never pass actors, pooled actions or listeners to Swing.
 */
final class ActorInfo {
    private final DecimalFormat number = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    static String type(Object object) {
        Class<?> type = object.getClass();
        if (!type.getSimpleName().isEmpty()) return type.getSimpleName();
        String name = type.getName();
        return type.getSuperclass().getSimpleName() + " (" + name.substring(name.lastIndexOf('.') + 1) + ")";
    }

    static String name(Actor actor) {
        String name = actor.getName();
        return name == null || name.isEmpty() ? type(actor) : name;
    }

    private static void clickState(StringBuilder out, int button, int taps, boolean pressed) {
        out.append("点击 · 按键 ").append(button).append(" · 连击 ").append(taps)
                .append(pressed ? " · 按下" : " · 松开").append('\n');
    }

    String pair(float x, float y) {
        return number.format(x) + "  /  " + number.format(y);
    }

    void properties(Actor actor, Snapshot s) {
        Snapshot.Transform t = s.transform;
        t.x = actor.getX();
        t.y = actor.getY();
        t.width = actor.getWidth();
        t.height = actor.getHeight();
        t.originX = actor.getOriginX();
        t.originY = actor.getOriginY();
        t.rotation = actor.getRotation();
        t.scaleX = actor.getScaleX();
        t.scaleY = actor.getScaleY();
        Vector2 point = actor.localToStageCoordinates(new Vector2());
        t.stageX = point.x;
        t.stageY = point.y;
        actor.localToStageCoordinates(point.set(t.originX, t.originY));
        t.pivotX = point.x;
        t.pivotY = point.y;
        // Project with the game's camera, including zoom and viewport offsets, just like GameOverlay.
        if (actor.hasParent()) {
            actor.getStage().getViewport().project(point);
            t.pivotOffscreen = point.x < 0 || point.y < 0
                    || point.x > Gdx.graphics.getWidth() || point.y > Gdx.graphics.getHeight();
        }
        boolean hidden = false, blocked = false;
        for (Group p = actor.getParent(); p != null; p = p.getParent()) {
            hidden |= !p.isVisible();
            blocked |= p.getTouchable() == Touchable.disabled;
        }
        s.z = actor.getZIndex();
        s.rgba = "#" + actor.getColor().toString().toUpperCase(Locale.ROOT);
        s.visible = actor.isVisible();
        s.parentHidden = hidden;
        s.parentBlocked = blocked;
        s.touchable = actor.getTouchable().name();
    }

    String actions(Actor actor) {
        StringBuilder out = new StringBuilder();
        Array<Action> actions = actor.getActions();
        for (int i = 0; i < actions.size; i++) {
            Action item = actions.get(i);
            appendAction(out, item, 0);
            String source = TraceLog.source(actor, item, "Action");
            if (!source.isEmpty()) out.append("添加  ").append(source).append('\n');
        }
        return out.toString();
    }

    private void appendAction(StringBuilder out, Action action, int depth) {
        if (action == null || depth > 32) return;
        for (int i = 0; i < depth; i++) out.append("   ");
        out.append(type(action));
        if (action instanceof TemporalAction) {
            TemporalAction a = (TemporalAction) action;
            out.append("   ").append(pair(a.getTime(), a.getDuration())).append(" s");
        }
        if (action instanceof MoveToAction) {
            MoveToAction a = (MoveToAction) action;
            out.append(" → ").append(pair(a.getX(), a.getY()));
        } else if (action instanceof MoveByAction) {
            MoveByAction a = (MoveByAction) action;
            out.append(" Δ ").append(pair(a.getAmountX(), a.getAmountY()));
        } else if (action instanceof ScaleToAction) {
            ScaleToAction a = (ScaleToAction) action;
            out.append(" → ").append(pair(a.getX(), a.getY()));
        } else if (action instanceof RotateByAction) {
            out.append(" Δ ").append(number.format(((RotateByAction) action).getAmount())).append("°");
        } else if (action instanceof RotateToAction) {
            out.append(" → ").append(number.format(((RotateToAction) action).getRotation())).append("°");
        } else if (action instanceof AlphaAction) {
            out.append(" → ").append(number.format(((AlphaAction) action).getAlpha()));
        } else if (action instanceof DelayAction) {
            DelayAction a = (DelayAction) action;
            out.append("   ").append(pair(a.getTime(), a.getDuration())).append(" s");
        } else if (action instanceof RepeatAction) {
            int count = ((RepeatAction) action).getCount();
            out.append(count == RepeatAction.FOREVER ? "   ∞" : "   × " + count);
        }
        out.append('\n');
        if (action instanceof ParallelAction) { // Includes SequenceAction.
            Array<Action> children = ((ParallelAction) action).getActions();
            for (int i = 0; i < children.size; i++) appendAction(out, children.get(i), depth + 1);
        } else if (action instanceof DelegateAction) {
            appendAction(out, ((DelegateAction) action).getAction(), depth + 1);
        } else if (action instanceof AddAction) {
            appendAction(out, ((AddAction) action).getAction(), depth + 1);
        }
    }

    String listeners(Actor actor) {
        StringBuilder out = new StringBuilder();
        appendListeners(out, actor, actor.getListeners(), "普通");
        appendListeners(out, actor, actor.getCaptureListeners(), "捕获");
        return out.toString();
    }

    private void appendListeners(StringBuilder out, Actor actor, Array<EventListener> listeners, String phase) {
        for (int i = 0; i < listeners.size; i++) {
            EventListener listener = listeners.get(i);
            out.append(phase).append("   ").append(type(listener)).append('\n');
            if (listener instanceof ClickListener) {
                ClickListener c = (ClickListener) listener;
                clickState(out, c.getButton(), c.getTapCount(), c.isPressed());
            }
            out.append(listener.getClass().getName()).append('\n');
            String source = TraceLog.source(actor, listener, phase + "监听");
            if (!source.isEmpty()) out.append("注册  ").append(source).append('\n');
            out.append('\n');
        }
    }
}

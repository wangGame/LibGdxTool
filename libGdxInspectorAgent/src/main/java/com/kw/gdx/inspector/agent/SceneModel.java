package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Confined to the render thread. Ids survive reordering, duplicate names and changes of parent. */
final class SceneModel {
    private final ActorInfo info = new ActorInfo();
    private final List<Stage> stages = new ArrayList<>();
    private Map<Actor, Integer> ids = new IdentityHashMap<>();
    private int nextId = 1;
    private int selection;
    private Actor selected;

    void beginFrame() {
        stages.clear();
    }

    void stageDrawn(Stage stage) {
        stages.remove(stage);
        stages.add(stage);
    }

    void select(int id) {
        selection = id;
    }

    Actor selected() {
        return selected != null && stages.contains(selected.getStage()) ? selected : null;
    }

    Actor target(int id) {
        Actor actor = selected();
        if (actor == null || selection != id || !Integer.valueOf(id).equals(ids.get(actor))) return null;
        return actor;
    }

    boolean redraw() {
        if (stages.isEmpty()) return false;
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT
            | GL20.GL_DEPTH_BUFFER_BIT | GL20.GL_STENCIL_BUFFER_BIT);
        for (Stage stage : stages) {
            stage.getViewport().apply();
            stage.draw();
        }
        return true;
    }

    Snapshot capture(String screen, int fps) {
        Snapshot s = new Snapshot();
        Map<Actor, Integer> live = new IdentityHashMap<>(ids.size());
        selected = null;
        for (int i = 0; i < stages.size(); i++) {
            Stage stage = stages.get(i);
            visit(stage.getRoot(), 0, "Stage " + (i + 1) + "  /  root", false, live, s);
        }
        ids = live; // Release detached actors and roots from the previous screen.
        if (selected == null && !stages.isEmpty()) selected = stages.get(0).getRoot();
        if (selected != null) {
            s.selected = selection = ids.get(selected);
            s.title = ActorInfo.name(selected);
            s.type = selected.getClass().getName();
            info.properties(selected, s);
            s.actions = info.actions(selected);
            s.listeners = info.listeners(selected);
        }
        TraceLog.snapshot(selected, s);
        s.screen = screen;
        s.stageCount = stages.size();
        s.fps = fps;
        return s;
    }

    private void visit(Actor actor, int parent, String prefix, boolean hidden, Map<Actor, Integer> live, Snapshot s) {
        if (s.rows.size() >= Snapshot.MAX_ROWS) return;
        Integer id = ids.get(actor);
        if (id == null) {
            id = nextId++;
            TraceLog.identify(actor, id);
        }
        live.put(actor, id);
        if (id == selection) selected = actor;
        hidden |= !actor.isVisible();
        String name = actor.getName() == null ? "" : actor.getName();
        if (!prefix.isEmpty()) name = name.isEmpty() ? prefix : prefix + "  ·  " + name;
        int count = actor.getListeners().size + actor.getCaptureListeners().size;
        s.rows.add(new Snapshot.Row(id, parent, name, ActorInfo.type(actor), hidden, actor.getActions().size, count));
        if (actor instanceof Group) {
            Array<Actor> children = ((Group) actor).getChildren();
            for (int i = 0; i < children.size; i++) visit(children.get(i), id, "", hidden, live, s);
        }
    }
}

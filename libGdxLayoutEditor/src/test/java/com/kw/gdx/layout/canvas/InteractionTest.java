package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.CodeGenMarks.Action;
import com.kw.gdx.layout.core.CodeGenMarks.Event;
import com.kw.gdx.layout.core.CodeGenMarks.Settings;
import com.kw.gdx.layout.core.CodeGenMarks.Trigger;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import org.junit.Test;

import java.nio.file.Paths;
import java.util.*;

import static org.junit.Assert.*;

public class InteractionTest {
    private final LayoutDocument doc = LayoutDocument.blank(480, 800);
    private final PreviewScene scene = new PreviewScene(doc, Paths.get("."));
    private final Actor button = new Actor(), panel = new Actor();
    private final List<String> log = new ArrayList<>();
    private final Settings config = new Settings();
    private final Node source, target;

    public InteractionTest() {
        scene.root = new Group();
        scene.actors.put(doc.root, scene.root);
        source = add(button, "open");
        target = add(panel, "panel");
        button.setTouchable(Touchable.disabled);
        panel.setVisible(false);
    }

    private Node add(Actor actor, String name) {
        Node node = doc.insert(doc.root, name, null, "", 0, 0, 100, 100);
        actor.setName(name);
        actor.setSize(100, 100);
        scene.actors.put(node, actor);
        scene.root.addActor(actor);
        return node;
    }

    private Interaction start() {
        CodeGenMarks.configure(source, null, config);
        return new Interaction(scene, log::add);
    }

    @Test public void dispatchAndResetDoNotRewriteDocument() {
        config.events.put(Trigger.DOWN, new Event(Action.SHOW, "panel"));
        config.events.put(Trigger.CLICK, new Event(Action.CALLBACK, "openShop"));
        config.events.put(Trigger.UP, new Event(Action.TOGGLE, "panel"));
        Interaction run = start();
        String original = doc.json.toString();
        assertEquals(Touchable.enabled, button.getTouchable());
        ClickListener listener = (ClickListener)button.getListeners().first();
        InputEvent event = new InputEvent();
        event.setListenerActor(button);
        assertTrue(listener.touchDown(event, 2, 3, 0, 0));
        assertTrue(panel.isVisible());
        listener.touchUp(event, 2, 3, 0, 0);
        assertTrue(log.get(2).contains("openShop()"));
        assertFalse(panel.isVisible());
        listener.touchDown(event, 2, 3, 0, 0);
        int before = log.size();
        event.setStageY(Integer.MIN_VALUE);
        listener.touchUp(event, 2, 3, 0, 0);
        assertEquals(before, log.size());
        run.reset();
        assertFalse(panel.isVisible());
        assertEquals(1, button.getListeners().size);
        assertEquals(original, doc.json.toString());
    }

    @Test public void initAndEventActionsCanReplayAndResetMidAnimation() {
        LayoutAnim.Clip clip = new LayoutAnim.Clip("spin");
        LayoutAnim.Step turn = new LayoutAnim.Step(LayoutAnim.Type.ROTATE);
        turn.mode = LayoutAnim.Mode.BY;
        turn.x = 90;
        turn.interpolation = "sineInOut";
        turn.durationX = 1;
        clip.root.children.add(LayoutAnim.AnimNode.leaf(turn));
        assertTrue(LayoutAnim.actionExpr(Collections.singletonList(clip), null, 0).contains("Interpolation.sine)"));
        LayoutAnim.apply(target, new History(), Collections.singletonList(clip));
        CodeGenMarks.set(target, null, true, false);
        config.events.put(Trigger.CLICK, new Event(Action.PLAY, "panel"));
        Interaction run = start();
        run.advance(.5f);
        assertEquals(45, panel.getRotation(), .05f);
        run.reset();
        assertEquals(0, panel.getRotation(), 0f);
        assertEquals(1, panel.getActions().size);
        run.advance(1);
        assertFalse(run.advance(.1f));
        ((ClickListener)button.getListeners().first()).clicked(new InputEvent(), 0, 0);
        run.advance(1);
        assertEquals(180, panel.getRotation(), .01f);
    }

    @Test public void brokenReferencesAreRejectedBeforeBinding() {
        config.events.put(Trigger.CLICK, new Event(Action.HIDE, "missing"));
        assertTrue(assertThrows(IllegalArgumentException.class, this::start).getMessage().contains("missing"));
        config.events.put(Trigger.CLICK, new Event(Action.PLAY, "panel"));
        assertThrows(IllegalArgumentException.class, this::start);
        add(new Actor(), "panel");
        config.events.put(Trigger.CLICK, new Event(Action.SHOW, "panel"));
        assertThrows(IllegalArgumentException.class, this::start);
        assertEquals(0, button.getListeners().size);
        assertEquals(Touchable.disabled, button.getTouchable());
    }
}

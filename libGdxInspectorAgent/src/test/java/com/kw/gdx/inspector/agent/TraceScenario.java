package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.kw.gdx.inspector.protocol.Snapshot;

import static com.badlogic.gdx.scenes.scene2d.actions.Actions.*;
import static org.junit.Assert.*;

public class TraceScenario implements Runnable {
    private final SceneModel scene = new SceneModel();
    private int clicks;

    private Snapshot snapshot() { return scene.capture("test", 60); }

    @Override public void run() {
        SceneModelTest env = new SceneModelTest();
        env.setUp();
        InspectorAgent.enabled = true;
        try {
            Stage stage = env.stage();
            stage.getRoot().setName("root");
            Group group = new Group();
            group.setName("panel");
            stage.addActor(group);
            Actor button = new Actor();
            button.setName("button");
            button.setBounds(-.5f, -.5f, 1, 1);
            group.addActor(button);
            ClickListener click = new ClickListener() {
                @Override public void clicked(InputEvent e, float x, float y) {
                    clicks++;
                    button.addAction(delay(0));
                }
            };
            button.addListener(click);
            assertFalse(button.addListener(click));
            scene.stageDrawn(stage);
            scene.select(snapshot().rows.get(2).id);
            Snapshot s = snapshot();
            assertTrue(s.listeners, s.listeners.contains("TraceScenario.java:"));
            assertEquals(s.history.indexOf("普通监听  +"), s.history.lastIndexOf("普通监听  +"));
            assertTrue(stage.touchDown(100, 100, 0, 0));
            assertTrue(stage.touchUp(100, 100, 0, 0));
            assertEquals(1, clicks);
            button.act(.02f);
            s = snapshot();
            assertTrue(s.actions.isEmpty());
            assertTrue(s.history, s.history.contains("Action  完成"));
            assertTrue(s.history, s.history.contains("clicked  (TraceScenario.java:"));
            int pos = -1;
            for (String step : new String[]{"捕获  root", "捕获  panel", "捕获  button", "目标  button",
                    "冒泡  panel", "冒泡  root", "touchUp  焦点", "clicked  button"}) {
                int next = s.paths.indexOf(step);
                assertTrue(step + "\n" + s.paths, next > pos);
                pos = next;
            }
            TraceLog.clear();
            assertTrue(snapshot().paths.isEmpty());
            assertTrue(snapshot().listeners.contains("TraceScenario.java:"));
            EventListener block = event -> { event.cancel(); return false; };
            group.addCaptureListener(block);
            group.addCaptureListener(block);
            assertTrue(stage.touchDown(100, 100, 0, 0));
            assertFalse(stage.touchUp(100, 100, 0, 0));
            s = snapshot();
            assertTrue(s.paths, s.paths.contains("cancel  stop"));
            assertFalse(s.paths.contains("目标  button"));
            assertTrue(group.removeCaptureListener(block));
            assertTrue(button.removeListener(click));
            assertFalse(button.removeListener(click));
            button.addListener(click);
            button.clearListeners();
            Action a = delay(4);
            button.addAction(a);
            button.removeAction(a);
            button.addAction(delay(5));
            button.clearActions();
            s = snapshot();
            assertTrue(s.recent.contains("捕获监听  移除"));
            assertTrue(s.history.contains("普通监听  移除"));
            assertTrue(s.history.contains("普通监听  清空"));
            assertTrue(s.history.contains("Action  移除"));
            assertTrue(s.history.contains("Action  清空"));
            for (int i = 0; i < 110; i++) {
                button.addAction(delay(0));
                button.act(.01f);
            }
            s = snapshot();
            assertFalse(s.recent.contains("普通监听"));
            assertTrue(s.listenerEvents.contains("普通监听  清空"));
            assertFalse(s.listenerEvents.contains("Action  完成"));
            TraceLog.clear();
            assertTrue(snapshot().listenerEvents.isEmpty());
            assertEquals(1, clicks);
        } finally {
            InspectorAgent.enabled = false;
            env.restore();
        }
    }
}

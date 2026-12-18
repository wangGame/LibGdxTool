package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.lang.reflect.Field;

/**
 * Playback and scene operations run on the LWJGL thread.
 */
public final class FrameHooks {
    private static final Playback clock = new Playback();
    private static final ActorEdits edits = new ActorEdits();
    private static boolean dirty, present = true;
    private static int width, height;
    private static SceneModel scene;
    private static ActorDrag drag;
    private static Thread renderer;
    private static boolean highlight = true, anchor = true;
    private static GameOverlay overlay;
    private static long refreshAt;
    private static long window = -1;
    private static boolean reported;

    private static void pointerChanged() {
        dirty = true;
        refreshAt = 0;
        Gdx.graphics.requestRendering();
    }

    static void diagnostic(int command, int arg) {
        if (Gdx.app == null) return;
        Gdx.app.postRunnable(() -> {
            if (scene == null || !InspectorAgent.enabled) return;
            scene.diagnostics.command(command, arg, scene);
            refreshAt = 0;
        });
    }

    static void edit(Edit patch, boolean undo) {
        if (Gdx.app == null) return;
        Gdx.app.postRunnable(() -> {
            if (scene == null || !InspectorAgent.enabled) return;
            if (drag != null) drag.finish();
            edits.apply(scene, patch, undo);
            dirty = true;
            refreshAt = 0;
        });
    }

    static void command(int command) {
        if (Gdx.app == null) return;
        if (command == Snapshot.CLOSE) {
            Gdx.app.exit();
            return;
        }
        Gdx.app.postRunnable(() -> {
            if (scene == null) return;
            if (drag != null && (command > 0 || command == Snapshot.DRAG_OFF)) drag.finish();
            if (command == Snapshot.DRAG_ON && drag == null)
                drag = new ActorDrag(scene, edits, FrameHooks::pointerChanged);
            if (command == Snapshot.DRAG_OFF) drag = null;
            clock.command(command);
            if (command > 0 || command <= Snapshot.HIDE_OUTLINE && command >= Snapshot.SHOW_ANCHOR)
                dirty = true;
            if (command == Snapshot.CLEAR_TRACE) TraceLog.clear();
            if (command > 0) scene.select(command);
            if (command == Snapshot.SHOW_OUTLINE || command == Snapshot.HIDE_OUTLINE) {
                highlight = command == Snapshot.SHOW_OUTLINE;
            }
            if (command == Snapshot.SHOW_ANCHOR || command == Snapshot.HIDE_ANCHOR) {
                anchor = command == Snapshot.SHOW_ANCHOR;
            }
            refreshAt = 0;
        });
    }

    public static float delta(float raw) {
        return InspectorAgent.enabled ? clock.delta(raw) : raw;
    }

    public static float limit(float cap) {
        return InspectorAgent.enabled ? clock.limit(cap) : cap;
    }

    public static boolean swap() {
        return !InspectorAgent.enabled || present;
    }

    public static InputProcessor input(InputProcessor current) {
        if (!InspectorAgent.enabled) return current;
        if (drag != null) return drag;
        return clock.paused ? null : current;
    }

    public static void render(ApplicationListener game) {
        present = true;
        if (!InspectorAgent.enabled) {
            if (scene != null) dispose();
            game.render();
            return;
        }
        if (scene == null) scene = new SceneModel();
        dirty |= width != Gdx.graphics.getWidth() || height != Gdx.graphics.getHeight();
        width = Gdx.graphics.getWidth();
        height = Gdx.graphics.getHeight();
        if (clock.advance()) {
            renderer = Thread.currentThread();
            scene.beginFrame();
            long start = System.nanoTime();
            try {
                game.render();
            } finally {
                scene.diagnostics.frame(start, System.nanoTime(), clock.paused);
                renderer = null;
                clock.finish();
            }
            if (clock.paused) refreshAt = 0;
            if (clock.pending()) Gdx.graphics.requestRendering();
        } else {
            scene.diagnostics.frame(0, 0, true);
            present = false;
            if (dirty) {
                try {
                    present = scene.redraw();
                } catch (RuntimeException | LinkageError e) {
                    System.err.println("[Inspector] Cannot redraw paused stages: " + e);
                }
            }
        }
        dirty = false;
        end();
    }

    public static void stage(Stage stage) {
        if (renderer == Thread.currentThread()) {
            scene.stageDrawn(stage);
            if (drag != null) drag.beforeDraw(stage);
        }
    }

    private static void end() {
        if (!InspectorAgent.enabled) return;
        try {
            long now = System.nanoTime();
            if (refreshAt == 0 || now - refreshAt >= 0) {
                refreshAt = now + 100_000_000L;
                ApplicationListener game = Gdx.app.getApplicationListener();
                Screen screen = game instanceof Game ? ((Game) game).getScreen() : null;
                Snapshot snapshot = scene.capture(ActorInfo.type(screen == null ? game : screen), Gdx.graphics.getFramesPerSecond());
                if (window == -1) window = gameWindow();
                snapshot.window = window;
                snapshot.width = Gdx.graphics.getWidth();
                snapshot.height = Gdx.graphics.getHeight();
                if (drag != null) drag.checkTarget();
                snapshot.dragging = drag != null && drag.active();
                clock.describe(snapshot);
                edits.describe(snapshot);
                snapshot.profile = scene.diagnostics.sample(snapshot, scene, screen, now);
                InspectorAgent.publish(snapshot);
            }
            Actor actor = scene.selected();
            if (present && (highlight || anchor) && actor != null && actor.hasParent()) {
                if (overlay == null) overlay = new GameOverlay();
                overlay.draw(actor, highlight, anchor);
            }
        } catch (RuntimeException | LinkageError e) {
            if (!reported) {
                System.err.println("[Inspector] Cannot inspect this frame: " + e);
                reported = true;
            }
            highlight = anchor = false;
        }
    }

    public static void dispose() {
        renderer = null;
        drag = null;
        scene = null;
        if (overlay != null) overlay.dispose();
        overlay = null;
    }

    // Get this display's own HWND. Never find a game by window title or enumerate unrelated windows.
    private static long gameWindow() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return 0;
        try {
            Class<?> display = Class.forName("org.lwjgl.opengl.Display");
            if ((Boolean) display.getMethod("isFullscreen").invoke(null)
                    || display.getMethod("getParent").invoke(null) != null) return 0;
            Field implementation = display.getDeclaredField("display_impl");
            implementation.setAccessible(true);
            Object windows = implementation.get(null);
            Field handle = windows.getClass().getDeclaredField("hwnd");
            handle.setAccessible(true);
            return handle.getLong(windows);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            System.err.println("[Inspector] Using separate game window: " + failure);
            return 0;
        }
    }
}

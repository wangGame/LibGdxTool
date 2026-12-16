package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.lang.reflect.Field;

/** Entry points for the two transformed classes. The game's render call itself is never wrapped or suppressed. */
public final class FrameHooks {
    private static SceneModel scene;
    private static Thread renderer;
    private static boolean highlight = true, anchor = true;
    private static GameOverlay overlay;
    private static long refreshAt;
    private static long window = -1;
    private static boolean reported;

    static void command(int command) {
        if (Gdx.app == null) return;
        if (command == Snapshot.CLOSE) {
            Gdx.app.exit();
            return;
        }
        Gdx.app.postRunnable(() -> {
            if (scene == null) return;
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

    public static void begin() {
        if (!InspectorAgent.enabled) {
            if (scene != null) dispose();
            return;
        }
        if (scene == null) scene = new SceneModel();
        renderer = Thread.currentThread();
        scene.beginFrame();
    }

    public static void stage(Stage stage) {
        if (renderer == Thread.currentThread()) scene.stageDrawn(stage);
    }

    public static void end() {
        renderer = null;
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
                InspectorAgent.publish(snapshot);
            }
            Actor actor = scene.selected();
            if ((highlight || anchor) && actor != null && actor.hasParent()) {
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

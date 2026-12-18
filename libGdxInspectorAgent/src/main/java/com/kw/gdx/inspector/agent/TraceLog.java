package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Event;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Hook entry points. Never hold the trace lock while executing game code or retain a pooled object.
 */
public final class TraceLog {
    private static final ReferenceQueue<Actor> detached = new ReferenceQueue<>();
    private static final Map<Key, History> histories = new HashMap<>();
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static final ArrayDeque<String> listenerEvents = new ArrayDeque<>();
    private static final ArrayDeque<Gesture> gestures = new ArrayDeque<>();
    private static final long start = System.nanoTime();
    private static int sequence;
    private static boolean reported;

    private static History history(Actor actor, boolean create) {
        Key stale;
        while ((stale = (Key) detached.poll()) != null) histories.remove(stale);
        History h = histories.get(new Key(actor, null));
        if (h == null && create) histories.put(new Key(actor, detached), h = new History());
        return h;
    }

    private static long now() {
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static String actorName(Actor actor) {
        if (actor == null) return "—";
        History h = history(actor, false);
        String name = ActorInfo.name(actor);
        return (name.length() > 80 ? name.substring(0, 80) + "…" : name) + (h == null || h.id == 0 ? "" : " #" + h.id);
    }

    private static void record(Actor actor, String message) {
        if (actor == null) return;
        History h = history(actor, true);
        String line = "+" + now() + " ms    " + actorName(actor) + "\n" + message;
        h.events.addFirst(line);
        if (h.events.size() > 48) h.events.removeLast();
        recent.addFirst(line);
        if (recent.size() > 96) recent.removeLast();
        if (!message.startsWith("Action  ")) {
            listenerEvents.addFirst(line);
            if (listenerEvents.size() > 96) listenerEvents.removeLast();
        }
    }

    private static void warn(Throwable e) {
        if (!reported) {
            reported = true;
            System.err.println("[Inspector] Trace unavailable: " + e);
        }
    }

    private static synchronized void add(Actor actor, Object object, String kind) {
        if (!InspectorAgent.enabled) return;
        try {
            Entry entry = new Entry(object, kind);
            History h = history(actor, true);
            h.find(object, kind, true);
            h.active.add(entry);
            record(actor, kind + "  +  " + entry.name + "\n" + entry.source);
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    public static void added(Actor actor, Action action) {
        add(actor, action, "Action");
    }

    public static void registered(Actor actor, EventListener listener, boolean capture) {
        add(actor, listener, capture ? "捕获监听" : "普通监听");
    }

    public static synchronized void ended(Action action, Actor actor, String method) {
        if (!InspectorAgent.enabled) return;
        try {
            Entry entry = history(actor, true).find(action, "Action", true);
            boolean complete = method.equals("act");
            String reason = complete ? "完成" : method.equals("clearActions") ? "清空" : "移除";
            record(actor, "Action  " + reason + "  " + ActorInfo.type(action)
                    + (entry == null ? "" : "   " + (now() - entry.time) + " ms\n添加  " + entry.source)
                    + (complete ? "" : "\n操作  " + Sources.caller()));
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    public static synchronized void removed(boolean success, Actor actor, EventListener listener, boolean capture) {
        if (!success || !InspectorAgent.enabled) return;
        try {
            String kind = capture ? "捕获监听" : "普通监听";
            history(actor, true).find(listener, kind, true);
            record(actor, kind + "  移除  " + ActorInfo.type(listener) + "\n" + Sources.caller());
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    public static synchronized void clearListeners(Actor actor) {
        if (!InspectorAgent.enabled) return;
        try {
            History h = history(actor, false);
            if (h == null) return;
            String source = null;
            for (Iterator<Entry> it = h.active.iterator(); it.hasNext(); ) {
                Entry entry = it.next();
                if (entry.kind.equals("Action")) continue;
                it.remove();
                if (source == null) source = Sources.caller();
                record(actor, entry.kind + "  清空  " + entry.name + "\n" + source);
            }
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    static synchronized String source(Actor actor, Object item, String kind) {
        History h = history(actor, false);
        Entry entry = h == null ? null : h.find(item, kind, false);
        return entry == null ? "" : entry.source;
    }

    private static boolean down(Event event) {
        return event instanceof InputEvent && ((InputEvent) event).getType() == InputEvent.Type.touchDown;
    }

    private static Gesture begin(Actor actor, InputEvent input, boolean pressed) {
        Gesture g = new Gesture(actor, input, pressed);
        gestures.addFirst(g);
        if (gestures.size() > 16) gestures.removeLast();
        return g;
    }

    private static Gesture route(Event event) {
        if (!(event instanceof InputEvent)) return null;
        InputEvent input = (InputEvent) event;
        boolean pressed = down(event);
        if (!pressed && input.getType() != InputEvent.Type.touchUp) return null;
        for (Gesture g : gestures) {
            if (pressed ? g.down.get() == event : g.pointer == input.getPointer() && g.button == input.getButton()
                                                  && g.stage.get() == input.getStage()) return g;
        }
        return input.getTarget() == null ? null : begin(input.getTarget(), input, pressed);
    }

    public static synchronized void fire(Actor actor, Event event) {
        if (!InspectorAgent.enabled) return;
        try {
            if (down(event)) begin(actor, (InputEvent) event, true);
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    public static synchronized void visit(Actor actor, Event event, boolean capture) {
        if (!InspectorAgent.enabled) return;
        try {
            Gesture g = route(event);
            if (g != null)
                g.line((capture ? "捕获" : actor == event.getTarget() ? "目标" : "冒泡") + "  " + actorName(actor));
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    public static boolean dispatch(EventListener listener, Event event) {
        return invoke(listener, event, false);
    }

    public static boolean focus(EventListener listener, Event event) {
        return invoke(listener, event, true);
    }

    private static boolean invoke(EventListener listener, Event event, boolean focus) {
        if (!InspectorAgent.enabled) return listener.handle(event);
        if (focus) {
            try {
                focusEntry(event);
            } catch (RuntimeException | LinkageError e) {
                warn(e);
            }
        }
        boolean result = false, returned = false;
        try {
            result = listener.handle(event);
            returned = true;
            return result;
        } finally {
            try {
                result(listener, event, focus, returned ? String.valueOf(result) : "异常");
            } catch (RuntimeException | LinkageError e) {
                warn(e);
            }
        }
    }

    private static synchronized void focusEntry(Event event) {
        Gesture g = route(event);
        if (g == null) return;
        InputEvent input = (InputEvent) event;
        String position = input.isTouchFocusCancel() ? "取消焦点" : "touchUp  焦点";
        g.line(position + "  " + actorName(event.getListenerActor()) + (input.isTouchFocusCancel() ? ""
                : "   (" + Math.round(input.getStageX()) + ", " + Math.round(input.getStageY()) + ")"));
    }

    private static synchronized void result(EventListener listener, Event event, boolean focus, String result) {
        Actor actor = event.getListenerActor();
        if (actor == null) return;
        String type = ActorInfo.type(event);
        if (event instanceof InputEvent) {
            InputEvent input = (InputEvent) event;
            InputEvent.Type t = input.getType();
            if (t == InputEvent.Type.mouseMoved || t == InputEvent.Type.touchDragged
                    || t == InputEvent.Type.enter || t == InputEvent.Type.exit) return;
            type = input.isTouchFocusCancel() ? "取消焦点" : String.valueOf(t);
        }
        String kind = focus ? "焦点" : event.isCapture() ? "捕获监听" : "普通监听";
        String source = source(actor, listener, focus ? null : kind);
        String line = ActorInfo.type(listener) + " → " + result + (event.isCancelled() ? "  cancel" : "")
                + (event.isStopped() ? "  stop" : "") + (event.isHandled() || result.equals("true") ? "  [handled]" : "");
        record(actor, kind + "  " + type + "  " + line + (source.isEmpty() ? "" : "\n" + source));
        Gesture g = route(event);
        if (g != null) {
            g.line("    · " + line);
            if (!source.isEmpty()) g.line("       " + source);
        }
    }

    public static synchronized void clicked(EventListener listener, InputEvent input) {
        if (!InspectorAgent.enabled) return;
        try {
            Actor actor = input.getListenerActor();
            String text = "clicked  " + actorName(actor) + "  ·  " + ActorInfo.type(listener)
                    + "\n    " + Sources.clicked(listener.getClass());
            record(actor, text);
            Gesture g = route(input);
            if (g != null) g.line(text);
        } catch (RuntimeException | LinkageError e) {
            warn(e);
        }
    }

    static synchronized void snapshot(Actor actor, Snapshot s) {
        History h = actor == null ? null : history(actor, false);
        if (h != null) s.history = join(h.events);
        s.recent = join(recent);
        s.listenerEvents = join(listenerEvents);
        StringBuilder paths = new StringBuilder();
        for (Gesture g : gestures) {
            paths.append(g.steps).append('\n');
            if (paths.length() >= 20000) break;
        }
        s.paths = paths.toString();
    }

    static synchronized void identify(Actor actor, int id) {
        history(actor, true).id = id;
    }

    static synchronized void clear() {
        recent.clear();
        listenerEvents.clear();
        gestures.clear();
        for (History h : histories.values()) h.events.clear();
    }

    private static String join(ArrayDeque<String> events) {
        StringBuilder text = new StringBuilder();
        for (String line : events) {
            text.append(line).append("\n\n");
            if (text.length() >= 20000) break;
        }
        return text.toString();
    }

    // Some game actors override equals/hashCode and may not be fully initialized when they register listeners.
    private static final class Key extends WeakReference<Actor> {
        final int hash;

        Key(Actor actor, ReferenceQueue<Actor> queue) {
            super(actor, queue);
            hash = System.identityHashCode(actor);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            return this == o || (o instanceof Key && get() != null && get() == ((Key) o).get());
        }
    }

    private static final class Entry extends WeakReference<Object> {
        final String kind, name, source;
        final long time = now();

        Entry(Object object, String kind) {
            super(object);
            this.kind = kind;
            name = ActorInfo.type(object);
            source = Sources.caller();
        }
    }

    private static final class History {
        final ArrayList<Entry> active = new ArrayList<>();
        final ArrayDeque<String> events = new ArrayDeque<>();
        int id;

        Entry find(Object object, String kind, boolean remove) {
            for (Iterator<Entry> it = active.iterator(); it.hasNext(); ) {
                Entry e = it.next();
                if (e.get() == null) it.remove();
                else if (e.get() == object && (kind == null || e.kind.equals(kind))) {
                    if (remove) it.remove();
                    return e;
                }
            }
            return null;
        }
    }

    private static final class Gesture {
        final WeakReference<Stage> stage;
        final WeakReference<Event> down;
        final int pointer, button;
        final StringBuilder steps = new StringBuilder();

        Gesture(Actor actor, InputEvent input, boolean pressed) {
            stage = new WeakReference<>(input.getStage() == null ? actor.getStage() : input.getStage());
            down = new WeakReference<>(pressed ? input : null);
            pointer = input.getPointer();
            button = input.getButton();
            line("第 " + (++sequence) + " 次    +" + now() + " ms    指针 " + pointer + "  按键 " + button);
            line((pressed ? "按下" : "抬起") + "  " + actorName(actor) + "   (" + Math.round(input.getStageX())
                    + ", " + Math.round(input.getStageY()) + ")");
            if (pressed && !input.getBubbles()) line("禁止冒泡");
        }

        void line(String text) {
            if (steps.length() >= 8000) return;
            steps.append(text).append('\n');
            if (steps.length() >= 8000) steps.append("… 路径过长，后续已省略\n");
        }
    }
}

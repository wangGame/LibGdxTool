package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.Screen;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.kw.gdx.inspector.protocol.Profile;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.Map;

final class Diagnostics {
    private final LinkedList<Watch> watches = new LinkedList<>();
    private final Timing timing = new Timing();
    private WeakReference<Screen> previous = new WeakReference<>(null);
    private String previousName = "", message = "";
    private long next, lastGC;
    private boolean open;
    private Profile latest;

    private static long cycles() {
        long total = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans())
            total += Math.max(0, gc.getCollectionCount());
        return total;
    }

    void frame(long start, long end, boolean paused) {
        if (open) timing.frame(start, end, paused);
    }

    void command(int command, int arg, SceneModel scene) {
        next = 0;
        if (command == Profile.OPEN || command == Profile.CLOSE) {
            open = command == Profile.OPEN;
            timing.sample(new Profile());
            timing.previous = 0;
            latest = null;
            previous.clear();
            for (Watch watch : watches) watch.departed = 0;
        } else if (command == Profile.CLEAR) {
            watches.clear();
            ResourceMonitor.clearMissing();
            message = "已清空对象观察记录";
        } else if (command == Profile.WATCH) {
            Actor actor = scene.target(arg);
            if (actor == null) message = "选中对象已变化";
            else {
                track(actor, ActorInfo.name(actor) + " #" + arg, previousName, true);
                message = "已观察  #" + arg;
            }
        } else if (command == Profile.GC) {
            long now = System.nanoTime();
            if (lastGC != 0 && now - lastGC < 5_000_000_000L) {
                message = "请间隔 5 秒再请求 GC";
                return;
            }
            lastGC = now;
            message = "已请求 GC，请核对实际 GC 次数";
            Thread request = new Thread(System::gc, "Inspector GC request");
            request.setDaemon(true);
            request.start();
        } else if (command == Profile.UNLOAD) {
            try {
                message = ResourceMonitor.unload(arg);
            } catch (RuntimeException | LinkageError e) {
                message = "卸载异常  " + e;
            }
        }
    }

    void track(Object object, String label, String screen, boolean manual) {
        for (Watch w : watches) {
            if (w.get() == object) {
                w.manual |= manual;
                return;
            }
        }
        if (watches.size() >= Profile.MAX_WATCHES - 16) {
            Watch victim = null;
            Iterator<Watch> it = watches.descendingIterator();
            while (it.hasNext()) {
                Watch w = it.next();
                if (w.get() == null) {
                    victim = w;
                    break;
                }
                if (!w.manual && victim == null) victim = w;
            }
            if (victim == null && !manual) return;
            if (victim == null) watches.removeLast();
            else watches.remove(victim);
        }
        watches.addFirst(new Watch(object, label, screen, manual));
    }

    void removed(Map<Actor, Integer> old, Map<Actor, Integer> live, String screen) {
        if (!open) return;
        for (Map.Entry<Actor, Integer> entry : old.entrySet()) {
            Actor actor = entry.getKey();
            if (live.containsKey(actor) || actor.hasParent()) continue;
            Stage stage = actor.getStage();
            if (stage != null && stage.getRoot() == actor)
                track(stage, ActorInfo.type(stage) + "  root #" + entry.getValue(), screen, false);
            else track(actor, ActorInfo.name(actor) + " #" + entry.getValue(), screen, false);
        }
    }

    void observe(Profile p, SceneModel scene, Screen screen, long now, long gc) {
        for (Watch w : watches) {
            Object value = w.get();
            boolean active = value != null && (value == screen || scene.contains(value));
            if (active) {
                w.departed = 0;
                w.screen = p.screen;
            } else if (w.departed == 0) {
                w.departed = now;
                w.cycles = gc;
            }
            long seconds = active ? 0 : (now - w.departed) / 1_000_000_000L;
            long runs = active ? 0 : Math.max(0, gc - w.cycles);
            String state = value == null ? "已回收" : active ? "场景中"
                                                      : seconds >= 10 && runs > 0 ? "待排查" : "等待复查";
            p.watches.add(new String[]{state, w.kind + (w.manual ? " ★" : ""), w.label, w.screen,
                    String.valueOf(seconds), String.valueOf(runs)});
        }
    }

    Profile sample(Snapshot s, SceneModel scene, Screen screen, long now) {
        if (!open) return null;
        Screen old = previous.get();
        if (old != null && old != screen) track(old, ActorInfo.type(old), previousName, false);
        if (old != screen) previous = new WeakReference<>(screen);
        previousName = s.screen;
        if (next != 0 && now < next) return latest;
        next = now + 1_000_000_000L;
        Profile p = new Profile();
        p.time = System.currentTimeMillis();
        p.screen = s.screen;
        p.message = message;
        timing.sample(p);
        for (Snapshot.Row r : s.rows) {
            p.actions += r.actions;
            p.listeners += r.listeners;
        }
        try {
            MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
            MemoryUsage heap = memory.getHeapMemoryUsage();
            p.heap = heap.getUsed();
            p.maximum = heap.getMax();
            p.committed = heap.getCommitted();
            p.nonHeap = memory.getNonHeapMemoryUsage().getUsed();
            p.threads = ManagementFactory.getThreadMXBean().getThreadCount();
            for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class))
                if ("direct".equals(pool.getName())) p.direct = pool.getMemoryUsed();
            p.gcCount = cycles();
            for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans())
                p.gcMillis += Math.max(0, gc.getCollectionTime());
            observe(p, scene, screen, now, p.gcCount);
            ResourceMonitor.sample(p);
        } catch (RuntimeException | LinkageError e) {
            p.message = "部分指标不可用  " + e;
        }
        latest = p;
        return p;
    }

    static final class Timing {
        private final long[] intervals = new long[4096];
        private long previous, cost;
        private int count, frames;

        void frame(long start, long end, boolean paused) {
            if (paused) {
                previous = 0;
                return;
            }
            if (previous != 0 && count < intervals.length) intervals[count++] = start - previous;
            previous = start;
            cost += end - start;
            frames++;
        }

        void sample(Profile p) {
            p.frames = frames;
            if (frames > 0) p.render = cost / (frames * 1e6);
            if (count > 0) {
                Arrays.sort(intervals, 0, count);
                double sum = 0;
                for (int i = 0; i < count; i++) {
                    if (intervals[i] > 33_333_333L) p.slow++;
                    sum += intervals[i];
                }
                p.interval = sum / count / 1e6;
                p.p95 = intervals[(int) Math.ceil(count * .95) - 1] / 1e6;
                p.worst = intervals[count - 1] / 1e6;
            }
            count = frames = 0;
            cost = 0;
        }
    }

    private static final class Watch extends WeakReference<Object> {
        final String kind, label;
        String screen;
        boolean manual;
        long departed, cycles;

        Watch(Object object, String label, String screen, boolean manual) {
            super(object);
            kind = object instanceof Actor ? "Actor" : object instanceof Stage ? "Stage" : "Screen";
            this.label = label;
            this.screen = screen;
            this.manual = manual;
        }
    }
}

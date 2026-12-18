package com.kw.gdx.inspector.protocol;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * One diagnostic sample, entirely detached from the game's objects.
 */
public final class Profile {
    public static final int OPEN = -30, CLOSE = -31, GC = -32, CLEAR = -33, UNLOAD = -34, WATCH = -35;
    public static final int MAX_ASSETS = 5000, MAX_WATCHES = 256;
    // token, owner, name, type, reference count, dimensions, KiB, dependencies
    public final List<String[]> assets = new ArrayList<>();
    // status, kind, object, last scene, seconds away, GC cycles
    public final List<String[]> watches = new ArrayList<>();
    public long time, heap, committed, maximum, nonHeap, direct, gcCount, gcMillis, textureBytes;
    public int threads, managers, loaded, queued, textures, disposed, lost, frames, slow, actions, listeners;
    public double interval, p95, worst, render;
    public String message = "", screen = "";

    public static Profile read(DataInput in) throws IOException {
        Profile p = new Profile();
        p.time = in.readLong();
        p.heap = in.readLong();
        p.committed = in.readLong();
        p.maximum = in.readLong();
        p.nonHeap = in.readLong();
        p.direct = in.readLong();
        p.gcCount = in.readLong();
        p.gcMillis = in.readLong();
        p.textureBytes = in.readLong();
        p.threads = in.readInt();
        p.managers = in.readInt();
        p.loaded = in.readInt();
        p.queued = in.readInt();
        p.textures = in.readInt();
        p.disposed = in.readInt();
        p.lost = in.readInt();
        p.frames = in.readInt();
        p.slow = in.readInt();
        p.actions = in.readInt();
        p.listeners = in.readInt();
        p.interval = in.readDouble();
        p.p95 = in.readDouble();
        p.worst = in.readDouble();
        p.render = in.readDouble();
        p.message = in.readUTF();
        p.screen = in.readUTF();
        rows(in, p.assets, 8, MAX_ASSETS);
        rows(in, p.watches, 6, MAX_WATCHES);
        return p;
    }

    private static void text(DataOutput out, String s) throws IOException {
        out.writeUTF(s.length() > 1024 ? s.substring(0, 1024) + "…" : s);
    }

    private static void rows(DataOutput out, List<String[]> rows, int width, int max) throws IOException {
        out.writeInt(Math.min(rows.size(), max));
        for (int i = 0; i < Math.min(rows.size(), max); i++) {
            for (int j = 0; j < width; j++) text(out, rows.get(i)[j]);
        }
    }

    private static void rows(DataInput in, List<String[]> rows, int width, int max) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > max) throw new IOException("Invalid diagnostics size " + n);
        for (int i = 0; i < n; i++) {
            String[] row = new String[width];
            for (int j = 0; j < width; j++) row[j] = in.readUTF();
            rows.add(row);
        }
    }

    public void write(DataOutput out) throws IOException {
        out.writeLong(time);
        out.writeLong(heap);
        out.writeLong(committed);
        out.writeLong(maximum);
        out.writeLong(nonHeap);
        out.writeLong(direct);
        out.writeLong(gcCount);
        out.writeLong(gcMillis);
        out.writeLong(textureBytes);
        out.writeInt(threads);
        out.writeInt(managers);
        out.writeInt(loaded);
        out.writeInt(queued);
        out.writeInt(textures);
        out.writeInt(disposed);
        out.writeInt(lost);
        out.writeInt(frames);
        out.writeInt(slow);
        out.writeInt(actions);
        out.writeInt(listeners);
        out.writeDouble(interval);
        out.writeDouble(p95);
        out.writeDouble(worst);
        out.writeDouble(render);
        text(out, message);
        text(out, screen);
        rows(out, assets, 8, MAX_ASSETS);
        rows(out, watches, 6, MAX_WATCHES);
    }
}

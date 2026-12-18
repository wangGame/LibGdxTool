package com.kw.gdx.inspector.protocol;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A render-thread sample. All coordinates are Scene2D units, with +Y pointing up.
 */
public final class Snapshot {
    public static final int VERSION = 6;
    public static final int DRAG_ON = -12, DRAG_OFF = -13;
    public static final int PAUSE = -7, RESUME = -8, STEP = -9, EDIT = -10, UNDO = -11, SPEED = -20;
    public static final float[] SPEEDS = {.1f, .25f, .5f, 1f, 1.5f, 2f, 4f};
    public static final int CLEAR_TRACE = -6;
    public static final int CLOSE = -1, HIDE_OUTLINE = -2, SHOW_OUTLINE = -3, HIDE_ANCHOR = -4, SHOW_ANCHOR = -5;
    public static final int MAX_ROWS = 100_000;
    public final List<Row> rows = new ArrayList<>();
    public final Transform transform = new Transform();
    public Profile profile;
    public long window, frame;
    public boolean paused, dragging;
    public int moveSerial;
    public int speed = 3, undoActor, editActor;
    public String feedback = "";
    public int width, height, selected, stageCount, fps, z;
    public String title = "未选中 Actor", type = "", actions = "", listeners = "", screen = "";
    public String history = "", recent = "", listenerEvents = "", paths = "";
    public String rgba = "", touchable = "";
    public boolean visible, parentHidden, parentBlocked;

    public static Snapshot read(DataInput in) throws IOException {
        Snapshot s = new Snapshot();
        if (in.readBoolean()) s.profile = Profile.read(in);
        s.window = in.readLong();
        s.frame = in.readLong();
        s.paused = in.readBoolean();
        s.dragging = in.readBoolean();
        s.moveSerial = in.readInt();
        s.speed = in.readInt();
        s.undoActor = in.readInt();
        s.editActor = in.readInt();
        s.feedback = in.readUTF();
        s.width = in.readInt();
        s.height = in.readInt();
        s.selected = in.readInt();
        s.stageCount = in.readInt();
        s.fps = in.readInt();
        s.z = in.readInt();
        s.history = in.readUTF();
        s.recent = in.readUTF();
        s.listenerEvents = in.readUTF();
        s.paths = in.readUTF();
        s.screen = in.readUTF();
        s.title = in.readUTF();
        s.type = in.readUTF();
        s.actions = in.readUTF();
        s.listeners = in.readUTF();
        s.rgba = in.readUTF();
        s.visible = in.readBoolean();
        s.parentHidden = in.readBoolean();
        s.parentBlocked = in.readBoolean();
        s.touchable = in.readUTF();
        Transform t = s.transform;
        t.x = in.readFloat();
        t.y = in.readFloat();
        t.width = in.readFloat();
        t.height = in.readFloat();
        t.scaleX = in.readFloat();
        t.scaleY = in.readFloat();
        t.rotation = in.readFloat();
        t.originX = in.readFloat();
        t.originY = in.readFloat();
        t.stageX = in.readFloat();
        t.stageY = in.readFloat();
        t.pivotX = in.readFloat();
        t.pivotY = in.readFloat();
        t.pivotOffscreen = in.readBoolean();
        int size = in.readInt();
        if (size < 0 || size > MAX_ROWS) throw new IOException("Invalid snapshot size " + size);
        for (int i = 0; i < size; i++) {
            s.rows.add(new Row(in.readInt(), in.readInt(), in.readUTF(), in.readUTF(),
                    in.readBoolean(), in.readInt(), in.readInt()));
        }
        return s;
    }

    // writeUTF uses a 16-bit byte length. A UTF-16 code unit needs at most three bytes.
    private static void text(DataOutput out, String value) throws IOException {
        out.writeUTF(value.length() > 20000 ? value.substring(0, 20000) + "…" : value);
    }

    public void write(DataOutput out) throws IOException {
        out.writeBoolean(profile != null);
        if (profile != null) profile.write(out);
        out.writeLong(window);
        out.writeLong(frame);
        out.writeBoolean(paused);
        out.writeBoolean(dragging);
        out.writeInt(moveSerial);
        out.writeInt(speed);
        out.writeInt(undoActor);
        out.writeInt(editActor);
        text(out, feedback);
        out.writeInt(width);
        out.writeInt(height);
        out.writeInt(selected);
        out.writeInt(stageCount);
        out.writeInt(fps);
        out.writeInt(z);
        text(out, history);
        text(out, recent);
        text(out, listenerEvents);
        text(out, paths);
        text(out, screen);
        text(out, title);
        text(out, type);
        text(out, actions);
        text(out, listeners);
        text(out, rgba);
        out.writeBoolean(visible);
        out.writeBoolean(parentHidden);
        out.writeBoolean(parentBlocked);
        text(out, touchable);
        Transform t = transform;
        out.writeFloat(t.x);
        out.writeFloat(t.y);
        out.writeFloat(t.width);
        out.writeFloat(t.height);
        out.writeFloat(t.scaleX);
        out.writeFloat(t.scaleY);
        out.writeFloat(t.rotation);
        out.writeFloat(t.originX);
        out.writeFloat(t.originY);
        out.writeFloat(t.stageX);
        out.writeFloat(t.stageY);
        out.writeFloat(t.pivotX);
        out.writeFloat(t.pivotY);
        out.writeBoolean(t.pivotOffscreen);
        out.writeInt(rows.size());
        for (Row row : rows) {
            out.writeInt(row.id);
            out.writeInt(row.parent);
            text(out, row.name);
            text(out, row.type);
            out.writeBoolean(row.hidden);
            out.writeInt(row.actions);
            out.writeInt(row.listeners);
        }
    }

    public static final class Row {
        public final int id, parent, actions, listeners;
        public final String name, type;
        public final boolean hidden;

        public Row(int id, int parent, String name, String type, boolean hidden, int actions, int listeners) {
            this.id = id;
            this.parent = parent;
            this.name = name;
            this.type = type;
            this.hidden = hidden;
            this.actions = actions;
            this.listeners = listeners;
        }

        @Override
        public String toString() {
            return (name.isEmpty() ? "" : name + "  ·  ") + type + "  #" + id;
        }
    }

    public static final class Transform {
        public float x, y, width, height, scaleX, scaleY, rotation, originX, originY;
        public boolean pivotOffscreen;
        public float stageX, stageY, pivotX, pivotY;

        /**
         * A zero-sized axis has no normalized anchor. Do not clamp origins outside the actor.
         */
        public float anchorX() {
            return width == 0 ? Float.NaN : originX / width;
        }

        public float anchorY() {
            return height == 0 ? Float.NaN : originY / height;
        }
    }
}

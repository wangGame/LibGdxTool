package com.kw.gdx.inspector.protocol;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * A patch contains only explicitly changed fields. Always address an Actor by its sampled ID.
 */
public final class Edit {
    public final int actor;
    public final EnumMap<Field, String> changes = new EnumMap<>(Field.class);

    public Edit(int actor) {
        this.actor = actor;
    }

    /**
     * 读取传递的数据
     *
     * @param in
     * @return
     * @throws IOException
     */
    public static Edit read(DataInput in) throws IOException {
        Edit edit = new Edit(in.readInt());
        int size = in.readInt();
        Field[] fields = Field.values();
        if (size < 1 || size > fields.length) {
            throw new IOException("Invalid edit size");
        }
        for (int i = 0; i < size; i++) {
            int key = in.readUnsignedByte();
            if (key >= fields.length) {
                throw new IOException("Invalid property");
            }
            edit.changes.put(fields[key], in.readUTF());
        }
        return edit;
    }

    /**
     * 校验
     *
     */
    public void validate() {
        if (actor <= 0 || changes.isEmpty()) {
            throw new IllegalArgumentException("没有修改");
        }
        for (Map.Entry<Field, String> e : changes.entrySet()) {
            Field f = e.getKey();
            String v = e.getValue();
            boolean ok;
            try {
                switch (f) {
                    case COLOR:
                        ok = v.matches("#?[0-9a-fA-F]{8}");
                        break;
                    case VISIBLE:
                        ok = v.equals("是") || v.equals("否");
                        break;
                    case TOUCH:
                        ok = v.equals("enabled") || v.equals("disabled") || v.equals("childrenOnly");
                        break;
                    case Z:
                        ok = Integer.parseInt(v) >= 0;
                        break;
                    default:
                        float n = Float.parseFloat(v);
                        ok = Float.isFinite(n) && (f != Field.WIDTH && f != Field.HEIGHT || n >= 0);
                }
            } catch (NumberFormatException invalid) {
                ok = false;
            }
            if (!ok) {
                throw new IllegalArgumentException(f.title + " 格式或范围错误");
            }
        }
        if (changes.containsKey(Field.ANCHOR_X)
                && changes.containsKey(Field.ORIGIN_X)
                || changes.containsKey(Field.ANCHOR_Y)
                && changes.containsKey(Field.ORIGIN_Y)) {
            throw new IllegalArgumentException("同一轴请只改锚点或原点");
        }
    }

    public void write(DataOutput out) throws IOException {
        out.writeInt(actor);
        out.writeInt(changes.size());
        for (Map.Entry<Field, String> entry : changes.entrySet()) {
            out.writeByte(entry.getKey().ordinal());
            out.writeUTF(entry.getValue());
        }
    }

    public enum Field {
        X("位置 X"), Y("位置 Y"), WIDTH("宽度"), HEIGHT("高度"), SCALE_X("缩放 X"), SCALE_Y("缩放 Y"),
        ROTATION("旋转 °"), Z("层级 Z"), ORIGIN_X("原点 X"), ORIGIN_Y("原点 Y"),
        ANCHOR_X("锚点 X"), ANCHOR_Y("锚点 Y"), COLOR("颜色 RGBA"), VISIBLE("可见"), TOUCH("触摸");

        public final String title;

        Field(String title) {
            this.title = title;
        }

        private static String number(float n) {
            if (!Float.isFinite(n)) return "";
            return n == (int) n ? Integer.toString((int) n) : Float.toString(n);
        }

        public String value(Snapshot s) {
            Snapshot.Transform t = s.transform;
            switch (this) {
                case X:
                    return number(t.x);
                case Y:
                    return number(t.y);
                case WIDTH:
                    return number(t.width);
                case HEIGHT:
                    return number(t.height);
                case SCALE_X:
                    return number(t.scaleX);
                case SCALE_Y:
                    return number(t.scaleY);
                case ROTATION:
                    return number(t.rotation);
                case Z:
                    return Integer.toString(s.z);
                case ORIGIN_X:
                    return number(t.originX);
                case ORIGIN_Y:
                    return number(t.originY);
                case ANCHOR_X:
                    return number(t.anchorX());
                case ANCHOR_Y:
                    return number(t.anchorY());
                case COLOR:
                    return s.rgba;
                case VISIBLE:
                    return s.visible ? "是" : "否";
                case TOUCH:
                    return s.touchable;
                default:
                    throw new AssertionError();
            }
        }
    }
}

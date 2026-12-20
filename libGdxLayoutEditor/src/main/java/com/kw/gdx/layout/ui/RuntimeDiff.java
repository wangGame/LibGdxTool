package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;


import static com.kw.gdx.inspector.protocol.Edit.Field.*;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Edit.Field;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compare Scene2D values on both sides. Pose handles conversion back to Cocos on commit.
 */
public final class RuntimeDiff {
    public final Node node;
    public final Snapshot live, local = new Snapshot();
    public final EnumSet<Field> fields = EnumSet.of(X, Y, WIDTH, HEIGHT, SCALE_X, SCALE_Y, ROTATION, ANCHOR_X, ANCHOR_Y, COLOR, VISIBLE);
    public final Pose before;
    public final Map<Integer, Snapshot.Row> rows = new LinkedHashMap<>();

    public RuntimeDiff(Node node, Actor actor, Snapshot live) {
        this.node = node;
        this.live = live;
        for (Snapshot.Row row : live.rows) rows.put(row.id, row);
        before = new Pose(node, actor);
        Snapshot.Transform t = local.transform;
        t.x = before.x;
        t.y = before.y;
        t.width = before.w;
        t.height = before.h;
        t.originX = actor.getOriginX();
        t.originY = actor.getOriginY();
        t.scaleX = before.sx;
        t.scaleY = before.sy;
        t.rotation = before.rotation;
        local.rgba = "#" + before.rgba;
        local.visible = before.visible;
        if (before.font || live.type.endsWith(".Label")) {
            fields.remove(SCALE_X);
            fields.remove(SCALE_Y);
        }
        if (actor instanceof Table && !"Group".equals(node.kind()) && ((Table) actor).hasChildren())
            fields.remove(COLOR);
        fields.removeIf(f -> f.value(local).isEmpty() || f.value(live).isEmpty());
    }

    public static String path(Node n) {
        Deque<String> names = new ArrayDeque<>();
        while (n != null) {
            names.push(n.name);
            n = n.parent;
        }
        return String.join(" / ", names);
    }

    public static boolean equal(Field f, String a, String b) {
        if (f == COLOR || f == VISIBLE) return a.equalsIgnoreCase(b);
        if (a.isEmpty() || b.isEmpty()) return false;
        float delta = Math.abs(Float.parseFloat(a) - Float.parseFloat(b));
        if (f == ROTATION) delta = Math.min(delta % 360, 360 - delta % 360);
        return delta <= 0.0001f;
    }

    public String path(int id) {
        Deque<String> names = new ArrayDeque<>();
        Snapshot.Row r = rows.get(id);
        while (r != null && names.size() < rows.size()) {
            names.push(r.name);
            r = rows.get(r.parent);
        }
        return String.join(" / ", names);
    }

    public int score() {
        return score(node, live.selected);
    }

    private int score(Node n, int id) {
        Snapshot.Row r = rows.get(id);
        int depth = 0;
        while (n != null && n.parent != null && r != null && !n.name.isEmpty() && n.name.equals(r.name)) {
            depth++;
            n = n.parent;
            r = rows.get(r.parent);
        }
        return depth;
    }

    // A tied longest suffix is ambiguous. Never silently choose the first findActor result.
    public int runtimeMatch() {
        int best = 0, id = 0;
        for (int candidate : rows.keySet()) {
            int depth = score(node, candidate);
            if (depth > best) {
                best = depth;
                id = candidate;
            } else if (depth == best) id = 0;
        }
        return id;
    }

    public Node layoutMatch() {
        Node root = node;
        while (root.parent != null) root = root.parent;
        int[] best = {0};
        Node[] match = {null};
        Prefab.walk(root, n -> {
            int depth = score(n, live.selected);
            if (depth > best[0]) {
                best[0] = depth;
                match[0] = n;
            } else if (depth == best[0]) match[0] = null;
        });
        return match[0];
    }

    public boolean differs(Field f) {
        return !equal(f, f.value(local), f.value(live));
    }

    public Edit push(Set<Field> selected) {
        Edit edit = new Edit(live.selected);
        for (Field f : selected)
            if (fields.contains(f) && differs(f)) edit.changes.put(f, f.value(local));
        // Scene2D setWidth/setHeight preserve absolute origin. Keep the unselected relative anchor.
        preserveAnchor(edit, WIDTH, ANCHOR_X);
        preserveAnchor(edit, HEIGHT, ANCHOR_Y);
        edit.validate();
        return edit;
    }

    private void preserveAnchor(Edit edit, Field size, Field anchor) {
        if (!edit.changes.containsKey(size) || edit.changes.containsKey(anchor)) return;
        String ratio = anchor.value(live);
        if (!ratio.isEmpty()) {
            if (Float.parseFloat(edit.changes.get(size)) == 0)
                edit.changes.put(anchor == ANCHOR_X ? ORIGIN_X : ORIGIN_Y, "0");
            else edit.changes.put(anchor, ratio);
        }
    }

    public Pose pull(Set<Field> selected) {
        Pose p = new Pose(before);
        Snapshot.Transform t = live.transform;
        for (Field f : selected)
            if (fields.contains(f) && differs(f)) {
                switch (f) {
                    case X:
                        p.x = t.x;
                        break;
                    case Y:
                        p.y = t.y;
                        break;
                    case WIDTH:
                        p.w = t.width;
                        break;
                    case HEIGHT:
                        p.h = t.height;
                        break;
                    case ANCHOR_X:
                        p.ax = t.anchorX();
                        break;
                    case ANCHOR_Y:
                        p.ay = t.anchorY();
                        break;
                    case SCALE_X:
                        p.sx = t.scaleX;
                        p.transform = true;
                        break;
                    case SCALE_Y:
                        p.sy = t.scaleY;
                        p.transform = true;
                        break;
                    case ROTATION:
                        p.rotation = t.rotation;
                        p.transform = true;
                        break;
                    case COLOR:
                        p.rgba = live.rgba.replaceFirst("^#", "").toUpperCase(Locale.ROOT);
                        break;
                    case VISIBLE:
                        p.visible = live.visible;
                        break;
                    default:
                        throw new IllegalArgumentException(f.title);
                }
            }
        if (!p.valid() || (p.sx == 0 && before.sx != 0) || (p.sy == 0 && before.sy != 0))
            throw new IllegalArgumentException("运行时数值超过布局范围或缩放为零");
        if (!p.rgba.equals(before.rgba) && (!p.rgba.matches("[0-9A-F]{8}") || p.rgba.endsWith("00")))
            throw new IllegalArgumentException("布局无法可靠保存此颜色，请检查透明度");
        return p;
    }
}

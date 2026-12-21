package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.LayoutDocument.Node;


import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Scene2D local coordinates. Cocos stores the position of the pivot and clockwise angles.
 */
public final class Pose {
    public float x, y, w, h, ax, ay, sx, sy, rotation;
    public String name, rgba, text;
    public boolean visible, touch, transform, font;

    public Pose(Node node, Actor a) {
        name = node.name;
        x = a.getX();
        y = a.getY();
        w = a.getWidth();
        h = a.getHeight();
        JsonValue anchor = node.data.get("AnchorPoint");
        ax = w == 0 ? (anchor == null ? 0 : anchor.getFloat("ScaleX", 0)) : a.getOriginX() / w;
        ay = h == 0 ? (anchor == null ? 0 : anchor.getFloat("ScaleY", 0)) : a.getOriginY() / h;
        font = a instanceof Label;
        text = node.data.getString("LabelText", "");
        sx = font ? ((Label) a).getFontScaleX() : a.getScaleX();
        sy = font ? ((Label) a).getFontScaleY() : a.getScaleY();
        rotation = a.getRotation();
        Actor visual = a instanceof Table && !"Group".equals(node.kind()) && ((Table) a).hasChildren() ? ((Table) a).getChild(0) : a;
        rgba = visual.getColor().toString().toUpperCase(java.util.Locale.ROOT);
        visible = a.isVisible();
        touch = node.data.getBoolean("TouchEnable", false);
        transform = !(a instanceof Group) || ((Group) a).isTransform();
    }

    public Pose(Pose p) {
        x = p.x;
        y = p.y;
        w = p.w;
        h = p.h;
        ax = p.ax;
        ay = p.ay;
        sx = p.sx;
        sy = p.sy;
        rotation = p.rotation;
        name = p.name;
        rgba = p.rgba;
        text = p.text;
        visible = p.visible;
        touch = p.touch;
        transform = p.transform;
        font = p.font;
    }

    public static BigDecimal hundredths(float value) {
        return new BigDecimal(Float.toString(value)).setScale(2, RoundingMode.HALF_UP);
    }

    public static JsonValue number(float f) {
        return new JsonValue(hundredths(f).doubleValue());
    }

    private static JsonValue object(JsonValue data, String key) {
        JsonValue old = data.get(key);
        return old == null || !old.isObject() ? new JsonValue(JsonValue.ValueType.object) : new JsonReader().parse(old.toJson(JsonWriter.OutputType.json));
    }

    private static void put(JsonValue obj, String key, JsonValue val) {
        JsonValue old = obj.get(key);
        if (old == null) obj.addChild(key, val);
        else if (val.isDouble()) old.set(val.asDouble(), null);
        else old.set(val.asLong(), null);
    }

    private static JsonValue pair(JsonValue data, String key, String prefix, float x, float y) {
        JsonValue obj = object(data, key);
        // Keep dimensionless ratios precise. Rounding a pivot can move a large image by several pixels.
        put(obj, prefix + "X", prefix.isEmpty() ? number(x) : new JsonValue(Double.parseDouble(Float.toString(x))));
        put(obj, prefix + "Y", prefix.isEmpty() ? number(y) : new JsonValue(Double.parseDouble(Float.toString(y))));
        return obj;
    }

    public float scaleX() {
        return font || !transform ? 1 : sx;
    }

    public float scaleY() {
        return font || !transform ? 1 : sy;
    }

    // A Label scales its glyphs, not its Actor. Keep the existing text box margins
    // proportional, using the previous scale so editing 2 -> 3 isn't a second 3x resize.
    public void scaleFrom(Pose old, boolean linked, boolean driveY) {
        if (sx == old.sx && sy == old.sy) return;
        if (linked) {
            if (driveY && old.sy != 0) sx = (float) (old.sx * ((double) sy / old.sy));
            else if (old.sx != 0) sy = (float) (old.sy * ((double) sx / old.sx));
        }
        transform = true;
        if (!font) return;
        if (sx != old.sx && old.sx != 0 && w == old.w) {
            w = (float) (old.w * Math.abs((double) sx / old.sx));
            if (x == old.x) x += (old.w - w) * old.ax;
        }
        if (sy != old.sy && old.sy != 0 && h == old.h) {
            h = (float) (old.h * Math.abs((double) sy / old.sy));
            if (y == old.y) y += (old.h - h) * old.ay;
        }
    }

    public Vector2 point(float u, float v) {
        if (!transform) return new Vector2(x + u * w, y + v * h);
        return new Vector2((u - ax) * w * scaleX(), (v - ay) * h * scaleY()).rotateDeg(rotation).add(x + ax * w, y + ay * h);
    }

    public void keepPoint(float u, float v, Vector2 target) {
        Vector2 current = point(u, v);
        x += target.x - current.x;
        y += target.y - current.y;
    }

    public void pivot(float u, float v) {
        Vector2 corner = point(0, 0);
        ax = u;
        ay = v;
        keepPoint(0, 0, corner);
    }

    public boolean valid() {
        for (float f : new float[]{x, y, w, h, ax, ay, sx, sy, rotation})
            if (!Float.isFinite(f) || Math.abs(f) > 1e7f) return false;
        return w >= 0 && h >= 0 && Math.abs(ax) <= 100 && Math.abs(ay) <= 100 && Math.abs(sx) <= 1000 && Math.abs(sy) <= 1000;
    }

    public void apply(Node n, Actor a) {
        n.name = name;
        a.setName(name);
        a.setBounds(x, y, w, h);
        a.setOrigin(ax * w, ay * h);
        if (font) {
            Label label = (Label) a;
            if (!text.contentEquals(label.getText())) label.setText(text);
            label.setFontScale(sx, sy);
            int horizontal = ax == 0 ? com.badlogic.gdx.utils.Align.left : ax == 1 ? com.badlogic.gdx.utils.Align.right : 0;
            int vertical = ay == 0 ? com.badlogic.gdx.utils.Align.bottom : ay == 1 ? com.badlogic.gdx.utils.Align.top : 0;
            label.setAlignment(horizontal | vertical);
        } else a.setScale(sx, sy);
        a.setRotation(rotation);
        if (a instanceof Group) ((Group) a).setTransform(transform);
        a.setVisible(visible);
        a.setTouchable(touch ? Touchable.enabled : a instanceof Group && !n.children.isEmpty() ? Touchable.childrenOnly : Touchable.disabled);
        // WidgetParser wraps widgets with children in a Table and keeps their visual as its first child.
        Actor visual = a;
        if (a instanceof Table && !"Group".equals(n.kind()) && ((Table) a).hasChildren()) {
            visual = ((Table) a).getChild(0);
            visual.setSize(w, h);
        }
        visual.setColor(Color.valueOf(rgba));
    }

    /**
     * Only replace changed fields. Preserve extension keys, action tags and the original child objects.
     */
    public java.util.Map<String, JsonValue> changes(JsonValue data, Pose old) {
        java.util.Map<String, JsonValue> diff = new java.util.LinkedHashMap<>();
        if (!text.equals(old.text)) diff.put("LabelText", new JsonValue(text));
        if (!name.equals(old.name)) diff.put("Name", new JsonValue(name));
        if (x != old.x || y != old.y || ax * w != old.ax * old.w || ay * h != old.ay * old.h)
            diff.put("Position", pair(data, "Position", "", x + ax * w, y + ay * h));
        if (w != old.w || h != old.h) diff.put("Size", pair(data, "Size", "", w, h));
        if (ax != old.ax || ay != old.ay)
            diff.put("AnchorPoint", pair(data, "AnchorPoint", "Scale", ax, ay));
        if (sx != old.sx || sy != old.sy) diff.put("Scale", pair(data, "Scale", "Scale", sx, sy));
        if (rotation != old.rotation) {
            float angle = (360 - rotation % 360) % 360;
            diff.put("Rotation", number(angle));
            if (data.has("RotationSkewX") || data.has("RotationSkewY")) {
                diff.put("RotationSkewX", number(angle));
                diff.put("RotationSkewY", number(angle));
            }
        }
        if (!rgba.equals(old.rgba)) {
            JsonValue color = object(data, "CColor");
            for (int i = 0; i < 3; i++)
                put(color, "RGB".substring(i, i + 1), new JsonValue(Integer.parseInt(rgba.substring(i * 2, i * 2 + 2), 16)));
            diff.put("CColor", color);
            diff.put("Alpha", new JsonValue(Integer.parseInt(rgba.substring(6), 16)));
        }
        if (visible != old.visible) diff.put("VisibleForFrame", new JsonValue(visible));
        if (touch != old.touch) diff.put("TouchEnable", new JsonValue(touch));
        return diff;
    }
}

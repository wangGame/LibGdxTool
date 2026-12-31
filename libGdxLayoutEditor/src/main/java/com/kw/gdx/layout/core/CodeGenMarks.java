package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument.Node;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.util.Objects;
import java.util.EnumMap;
import java.util.Map;

/**
 * 节点「代码生成标记」：决定生成 Java 代码时是否为该节点输出 findActor，以及输出哪类调用。
 *
 * <p>标记写入节点自身 JSON 的 {@code CodeGenMarks} 字段，跟随布局保存：
 * <pre>
 * "CodeGenMarks": {"Animation": true, "Listener": false}
 * </pre>
 * 保留旧版 Animation / Listener 标记，Field 表示只需要节点引用，Events 记录具体事件。</p>
 *
 * <p>写入走 {@link History#record} 撤销链路，和动画配置 {@link LayoutAnim} 一致。
 * 纯字符串 / JsonValue 处理，不依赖 Swing / GL，便于单测。</p>
 */
public final class CodeGenMarks {
    public static final String KEY = "CodeGenMarks";
    public static final String ANIMATION = "Animation";
    public static final String LISTENER = "Listener";
    public static final String FIELD = "Field";
    public static final String EVENTS = "Events";

    public enum Trigger {
        CLICK("点击", "Click"), DOWN("按下", "Down"), UP("松开", "Up");
        public final String label, suffix;
        Trigger(String label, String suffix) { this.label = label; this.suffix = suffix; }
    }

    public enum Action {
        CALLBACK("调用方法"), SHOW("显示节点"), HIDE("隐藏节点"), TOGGLE("切换显隐"), PLAY("播放动画");
        public final String label;
        Action(String label) { this.label = label; }
    }

    public static final class Event {
        public final Action action;
        public final String value;
        public Event(Action action, String value) {
            this.action = Objects.requireNonNull(action);
            this.value = value == null ? "" : value;
        }
    }

    public static final class Settings {
        public boolean field, animation;
        public final Map<Trigger, Event> events = new EnumMap<>(Trigger.class);
    }

    /** 旧版 Listener=true 对应一个使用默认方法名的点击事件。 */
    public static Settings read(Node node) {
        Settings settings = new Settings();
        settings.field = flag(node, FIELD);
        settings.animation = animation(node);
        JsonValue marks = node.data.get(KEY);
        JsonValue events = marks == null ? null : marks.get(EVENTS);
        if (events != null) for (Trigger trigger : Trigger.values()) {
            JsonValue item = events.get(trigger.name());
            if (item == null) continue;
            Action action = Action.valueOf(item.getString("Action", ""));
            settings.events.put(trigger, new Event(action, item.getString("Value", "")));
        }
        if (listener(node)) settings.events.putIfAbsent(Trigger.CLICK, new Event(Action.CALLBACK, ""));
        return settings;
    }

    public static boolean configure(Node node, History history, Settings settings) {
        String before = snapshot(node);
        if (before == null && !settings.animation && !settings.field && settings.events.isEmpty()) return false;
        JsonValue marks = before == null ? new JsonValue(JsonValue.ValueType.object) : new JsonReader().parse(before);
        for (String key : new String[]{FIELD, ANIMATION, LISTENER, EVENTS}) marks.remove(key);
        marks.addChild(ANIMATION, new JsonValue(settings.animation));
        marks.addChild(LISTENER, new JsonValue(settings.events.containsKey(Trigger.CLICK)));
        if (settings.field) marks.addChild(FIELD, new JsonValue(true));
        JsonValue events = new JsonValue(JsonValue.ValueType.object);
        settings.events.forEach((trigger, event) -> {
            if (trigger == Trigger.CLICK && event.action == Action.CALLBACK && event.value.isEmpty()) return;
            JsonValue item = new JsonValue(JsonValue.ValueType.object);
            item.addChild("Action", new JsonValue(event.action.name()));
            item.addChild("Value", new JsonValue(event.value));
            events.addChild(trigger.name(), item);
        });
        if (events.size > 0) marks.addChild(EVENTS, events);
        String after = marks.toJson(OutputType.json);
        if (after.equals(before)) return false;
        put(node, after);
        if (history != null) history.record(node, false, () -> put(node, before), () -> put(node, after));
        return true;
    }

    private CodeGenMarks() {
    }

    public static boolean animation(Node node) {
        return flag(node, ANIMATION);
    }

    public static boolean listener(Node node) {
        return flag(node, LISTENER);
    }

    /** 节点是否被标记了任意一种代码生成用途。 */
    public static boolean marked(Node node) {
        return animation(node) || listener(node) || flag(node, FIELD) || hasEvents(node);
    }

    public static boolean hasEvents(Node node) {
        JsonValue marks = node == null ? null : node.data.get(KEY);
        JsonValue events = marks == null ? null : marks.get(EVENTS);
        return listener(node) || events != null && events.size > 0;
    }

    private static boolean flag(Node node, String key) {
        JsonValue root = node == null ? null : node.data.get(KEY);
        return root != null && root.getBoolean(key, false);
    }

    public static String snapshot(Node node) {
        JsonValue value = node == null ? null : node.data.get(KEY);
        return value == null ? null : value.toJson(OutputType.json);
    }

    /** 切换某类标记；返回是否发生变化。变化写入节点并登记撤销。 */
    public static boolean toggle(Node node, History history, String kind) {
        if (node == null || (!ANIMATION.equals(kind) && !LISTENER.equals(kind))) return false;
        boolean anim = animation(node), list = listener(node);
        if (ANIMATION.equals(kind)) anim = !anim;
        else list = !list;
        return set(node, history, anim, list);
    }

    /** 显式设置两类标记，供批量 / 测试使用；仅在值变化时写入。 */
    public static boolean set(Node node, History history, boolean animation, boolean listener) {
        if (node == null) return false;
        boolean beforeAnim = animation(node), beforeList = listener(node);
        if (beforeAnim == animation && beforeList == listener) return false;
        Settings settings = read(node);
        settings.animation = animation;
        if (listener) settings.events.putIfAbsent(Trigger.CLICK, new Event(Action.CALLBACK, ""));
        else settings.events.remove(Trigger.CLICK);
        return configure(node, history, settings);
    }

    private static void put(Node node, String json) {
        node.data.remove(KEY);
        if (json != null) node.data.addChild(KEY, new JsonReader().parse(json));
    }
}

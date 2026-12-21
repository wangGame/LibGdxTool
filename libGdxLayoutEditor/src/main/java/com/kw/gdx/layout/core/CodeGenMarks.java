package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument.Node;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.util.Objects;

/**
 * 节点「代码生成标记」：决定生成 Java 代码时是否为该节点输出 findActor，以及输出哪类调用。
 *
 * <p>标记写入节点自身 JSON 的 {@code CodeGenMarks} 字段，跟随布局保存：
 * <pre>
 * "CodeGenMarks": {"Animation": true, "Listener": false}
 * </pre>
 * 两个布尔分别代表：{@code Animation} 生成该节点动画的 addAction 调用，
 * {@code Listener} 生成空的点击事件回调。两者都没标记的节点不会出现在生成代码里。</p>
 *
 * <p>写入走 {@link History#record} 撤销链路，和动画配置 {@link LayoutAnim} 一致。
 * 纯字符串 / JsonValue 处理，不依赖 Swing / GL，便于单测。</p>
 */
public final class CodeGenMarks {
    public static final String KEY = "CodeGenMarks";
    public static final String ANIMATION = "Animation";
    public static final String LISTENER = "Listener";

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
        return animation(node) || listener(node);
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
        String beforeJson = snapshot(node);
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild(ANIMATION, new JsonValue(animation));
        root.addChild(LISTENER, new JsonValue(listener));
        String afterJson = root.toJson(OutputType.json);
        put(node, afterJson);
        if (history != null) history.record(node, false, () -> put(node, beforeJson), () -> put(node, afterJson));
        return true;
    }

    private static void put(Node node, String json) {
        node.data.remove(KEY);
        if (json != null) node.data.addChild(KEY, new JsonReader().parse(json));
    }
}

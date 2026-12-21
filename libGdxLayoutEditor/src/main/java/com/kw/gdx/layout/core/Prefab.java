package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 预制体工具：把当前选中的节点连同子树保存为可复用的 JSON，或读取预制体插入一份独立副本到当前布局。
 */
public final class Prefab {
    public static void walk(Node node, Consumer<Node> visit) {
        visit.accept(node);
        for (Node child : node.children) walk(child, visit);
    }

    public static void save(Node selected, Path base, Path target, boolean replace) throws IOException {
        if (selected.parent == null) throw new IllegalArgumentException("请选择根画布下的组件");
        LayoutDocument shell = LayoutDocument.blank();
        JsonValue root = shell.root.data;
        JsonValue children = new JsonValue(JsonValue.ValueType.array);
        children.addChild(new JsonReader().parse(selected.data.toJson(OutputType.json)));
        root.addChild("Children", children);
        LayoutDocument copy = new LayoutDocument(null, shell.json);
        new LayoutFile(copy, base).save(target, replace);
    }

    public static LayoutDocument load(Path path, LayoutDocument scene, Path base, Node parent) throws IOException {
        LayoutDocument stored = LayoutDocument.read(path);
        if (stored.root.children.size() != 1) throw new IOException("预制体需要一个组件根节点");
        byte[] rebased = new LayoutFile(stored, stored.resourceBase()).encode(base);
        LayoutDocument copy = new LayoutDocument(null, new JsonReader().parse(new String(rebased, StandardCharsets.UTF_8)));
        Node node = copy.root.children.get(0);
        Set<String> names = new HashSet<>();
        Set<Integer> tags = new HashSet<>();
        walk(scene.root, n -> {
            names.add(n.name);
            tags.add(n.data.getInt("ActionTag", 0));
        });
        int[] next = {1};
        walk(node, n -> {
            while (tags.contains(next[0])) next[0]++;
            n.data.remove("ActionTag");
            n.data.addChild("ActionTag", new JsonValue(next[0]++));
        });
        String stem = node.name.isEmpty() ? "Component" : node.name;
        node.name = stem;
        for (int i = 2; names.contains(node.name); i++) node.name = stem + "_" + i;
        node.data.remove("Name");
        node.data.addChild("Name", new JsonValue(node.name));
        int z = 0;
        for (Node sibling : parent.children) z = Math.max(z, sibling.data.getInt("ZOrder", 0));
        node.data.remove("ZOrder");
        node.data.addChild("ZOrder", new JsonValue(z));
        return copy;
    }
}

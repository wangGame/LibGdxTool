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
        new LayoutFile(subtree(selected), base).save(target, replace);
    }

    private static LayoutDocument subtree(Node selected) {
        if (selected.parent == null) throw new IllegalArgumentException("请选择根画布下的组件");
        LayoutDocument shell = LayoutDocument.blank();
        JsonValue root = shell.root.data;
        JsonValue children = new JsonValue(JsonValue.ValueType.array);
        children.addChild(new JsonReader().parse(selected.data.toJson(OutputType.json)));
        root.addChild("Children", children);
        return new LayoutDocument(null, shell.json);
    }

    public static LayoutDocument duplicate(Node selected, LayoutDocument scene) {
        return prepare(subtree(selected), scene, selected.parent, true);
    }

    /** 剪贴板保存独立子树快照，切换或关闭源标签后不持有 Actor、纹理和历史栈。 */
    public static final class Clipboard {
        private final java.util.List<LayoutDocument> copies = new java.util.ArrayList<>();
        private Path base;

        public void clear() {
            copies.clear();
            base = null;
        }

        public int size() { return copies.size(); }

        public void visitCopies(java.util.function.BiConsumer<LayoutDocument, Path> visit) {
            for (LayoutDocument doc : copies) visit.accept(doc, base);
        }

        public void relocateBase(Path from, Path to) {
            if (base != null && base.startsWith(from)) base = to.resolve(from.relativize(base));
        }

        public void copy(com.kw.gdx.layout.canvas.PreviewScene scene, Set<Node> nodes) {
            java.util.List<Node> roots = new java.util.ArrayList<>(nodes);
            roots.removeIf(n -> {
                if (n.parent == null || !scene.actors.containsKey(n)) return true;
                for (Node p = n.parent; p.parent != null; p = p.parent)
                    if (nodes.contains(p)) return true;
                return false;
            });
            roots.sort(java.util.Comparator.comparingInt(n -> scene.actors.get(n).getZIndex()));
            clear();
            base = scene.base;
            for (Node n : roots) copies.add(subtree(n));
        }

        public LayoutDocument materialize(int at, LayoutDocument target, Path targetBase, Node parent) {
            byte[] json = new LayoutFile(copies.get(at), base).encode(targetBase);
            LayoutDocument doc = new LayoutDocument(null, new JsonReader().parse(new String(json, StandardCharsets.UTF_8)));
            return prepare(doc, target, parent, true);
        }
    }

    public static LayoutDocument load(Path path, LayoutDocument scene, Path base, Node parent) throws IOException {
        LayoutDocument stored = LayoutDocument.read(path);
        if (stored.root.children.size() != 1) throw new IOException("预制体需要一个组件根节点");
        byte[] rebased = new LayoutFile(stored, stored.resourceBase()).encode(base);
        LayoutDocument copy = new LayoutDocument(null, new JsonReader().parse(new String(rebased, StandardCharsets.UTF_8)));
        return prepare(copy, scene, parent, false);
    }

    private static LayoutDocument prepare(LayoutDocument copy, LayoutDocument scene, Node parent, boolean renameChildren) {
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
            if (n != node && (!renameChildren || n.name.isEmpty())) return;
            String stem = n.name.isEmpty() ? "Component" : n.name;
            String unique = stem;
            for (int i = 2; !names.add(unique); i++) unique = stem + "_" + i;
            n.data.remove("Name");
            n.data.addChild("Name", new JsonValue(unique));
        });
        int z = 0;
        for (Node sibling : parent.children) z = Math.max(z, sibling.data.getInt("ZOrder", 0));
        node.data.remove("ZOrder");
        node.data.addChild("ZOrder", new JsonValue(z));
        // 以新名称初始化 originalName，避免把复制误报为对源节点的改名。
        return new LayoutDocument(null, copy.json);
    }
}

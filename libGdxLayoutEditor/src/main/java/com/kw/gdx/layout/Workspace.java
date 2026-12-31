package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.util.EditorSettings;
import com.kw.gdx.layout.util.RecentProjects;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 仅持久化视图。磁盘布局是下次打开的基准，未保存的内容由 RecoveryDraft 管理。 */
final class Workspace {
    private static final Path LAST = RecentProjects.defaultStore().resolveSibling("last-workspace.json");
    final List<Entry> entries = new ArrayList<>();
    Entry active;
    int skipped;

    static void resumeOnLaunch(Path root) throws IOException {
        JsonValue value = new JsonValue(JsonValue.ValueType.object);
        if (root != null) value.addChild("root", new JsonValue(root.toString()));
        EditorSettings.write(LAST, value);
    }

    static Path lastProject() {
        try {
            String path = EditorSettings.read(LAST).getString("root", "");
            if (!path.isEmpty() && Files.isDirectory(Paths.get(path))) return Paths.get(path);
        } catch (RuntimeException ignored) { }
        return null;
    }

    static void save(Path root, List<LayoutTab> tabs, LayoutTab current) throws IOException {
        EditorSettings.write(EditorSettings.file(root, "workspace"), encode(root, tabs, current));
    }

    static JsonValue encode(Path root, List<LayoutTab> tabs, LayoutTab current) {
        JsonValue data = new JsonValue(JsonValue.ValueType.object);
        JsonValue pages = new JsonValue(JsonValue.ValueType.array);
        data.addChild("tabs", pages);
        for (LayoutTab tab : tabs) {
            if (tab.file.path == null || !tab.file.path.startsWith(root)) continue;
            JsonValue view = new JsonValue(JsonValue.ValueType.object);
            String path = root.relativize(tab.file.path).toString().replace('\\', '/');
            view.addChild("file", new JsonValue(path));
            if (tab == current) data.addChild("active", new JsonValue(path));
            Board.Page p = tab.page;
            Board.Page camera = p.layoutView();
            view.addChild("fit", new JsonValue(camera.fitted));
            view.addChild("scale", new JsonValue(camera.scale));
            view.addChild("x", new JsonValue(camera.x));
            view.addChild("y", new JsonValue(camera.y));
            view.addChild("treeY", new JsonValue(tab.layoutTreeY()));
            view.addChild("v", numbers(p.vertical));
            view.addChild("h", numbers(p.horizontal));
            view.addChild("selected", address(p.selected));
            view.addChild("multi", addresses(p.multi));
            view.addChild("locked", addresses(tab.locked));
            view.addChild("expanded", addresses(tab.layoutExpanded()));
            pages.addChild(view);
        }
        return data;
    }

    static Workspace load(Path root) {
        return decode(root, EditorSettings.read(EditorSettings.file(root, "workspace")));
    }

    static Workspace decode(Path root, JsonValue data) {
        Workspace result = new Workspace();
        JsonValue list = data.get("tabs");
        if (list == null || !list.isArray()) return result;
        Set<Path> seen = new HashSet<>();
        for (JsonValue item : list) {
            try {
                String name = item.getString("file");
                Path file = root.resolve(name).normalize();
                if (!file.startsWith(root) || !name.toLowerCase(Locale.ROOT).endsWith(".json") || !seen.add(file)) continue;
                Entry entry = new Entry(LayoutDocument.read(file), item);
                if (name.equals(data.getString("active", "")) || result.active == null) result.active = entry;
                result.entries.add(entry);
            } catch (IOException | RuntimeException ignored) { result.skipped++; }
        }
        return result;
    }

    private static JsonValue numbers(List<Float> values) {
        JsonValue result = new JsonValue(JsonValue.ValueType.array);
        for (float n : values) result.addChild(new JsonValue(n));
        return result;
    }

    private static List<Float> numbers(JsonValue array) {
        List<Float> values = new ArrayList<>();
        if (array != null) for (JsonValue value : array) if (Float.isFinite(value.asFloat())) values.add(value.asFloat());
        return values;
    }

    private static JsonValue addresses(Collection<Node> nodes) {
        JsonValue result = new JsonValue(JsonValue.ValueType.array);
        for (Node node : nodes) result.addChild(address(node));
        return result;
    }

    // 同名节点按兄弟顺序区分。外部调整顺序后优先匹配名字和类型。
    private static JsonValue address(Node node) {
        JsonValue path = new JsonValue(JsonValue.ValueType.array);
        for (Node n = node; n != null && n.parent != null; n = n.parent) {
            int ordinal = 0;
            for (Node sibling : n.parent.children) {
                if (sibling == n) break;
                if (n.name.equals(sibling.name) && n.type.equals(sibling.type)) ordinal++;
            }
            JsonValue part = new JsonValue(JsonValue.ValueType.object);
            part.addChild("name", new JsonValue(n.name));
            part.addChild("type", new JsonValue(n.type));
            part.addChild("ordinal", new JsonValue(ordinal));
            path.addChild(part);
        }
        return path;
    }

    static final class Entry {
        final LayoutDocument doc;
        final List<Node> locked, expanded, multi;
        final Node selected;
        final List<Float> vertical, horizontal;
        final float x, y, scale;
        final int treeY;
        final boolean fit;

        Entry(LayoutDocument doc, JsonValue view) {
            this.doc = doc;
            doc.resourceBase();
            locked = resolveAll(view.get("locked"));
            locked.remove(doc.root);
            expanded = resolveAll(view.get("expanded"));
            multi = resolveAll(view.get("multi"));
            multi.removeAll(locked);
            Node lead = resolve(view.get("selected"));
            selected = lead == null || locked.contains(lead) ? doc.root : lead;
            x = view.getFloat("x", 0);
            y = view.getFloat("y", 0);
            scale = view.getFloat("scale", 1);
            fit = view.getBoolean("fit", true) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(scale);
            treeY = Math.max(0, view.getInt("treeY", 0));
            vertical = numbers(view.get("v"));
            horizontal = numbers(view.get("h"));
        }

        Board.Page page(PreviewScene scene, History history) {
            return new Board.Page(scene, history, selected, multi, fit, scale, x, y, vertical, horizontal);
        }

        private List<Node> resolveAll(JsonValue array) {
            List<Node> nodes = new ArrayList<>();
            if (array != null) for (JsonValue path : array) {
                Node node = resolve(path);
                if (node != null) nodes.add(node);
            }
            return nodes;
        }

        private Node resolve(JsonValue path) {
            Node n = doc.root;
            for (int i = path == null ? -1 : path.size - 1; i >= 0; i--) {
                JsonValue part = path.get(i);
                int ordinal = part.getInt("ordinal");
                Node found = null;
                for (Node child : n.children)
                    if (child.name.equals(part.getString("name")) && child.type.equals(part.getString("type")) && ordinal-- == 0) {
                        found = child;
                        break;
                    }
                if (found == null) return null;
                n = found;
            }
            return n;
        }
    }
}

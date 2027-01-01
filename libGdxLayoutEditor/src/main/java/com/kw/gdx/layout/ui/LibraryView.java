package com.kw.gdx.layout.ui;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.util.EditorSettings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/** 只保存项目内相对路径，子图名与合图路径一起构成收藏项。 */
final class LibraryView {
    static final int[] SIZES = {44, 64, 88, 112};
    boolean grid;
    int level;
    final Set<String> stars = new LinkedHashSet<>();

    static String key(Path root, Object item) {
        if (item instanceof Path) return item.toString().replace('\\', '/');
        AssetIndex.Art art = (AssetIndex.Art)item;
        String file = AssetIndex.relative(root, art.file);
        return art.region == null ? file : file + "\n" + art.region;
    }

    static LibraryView read(JsonValue data) {
        LibraryView view = new LibraryView();
        try {
            view.grid = data.getBoolean("grid", false);
            view.level = Math.min(SIZES.length - 1, Math.max(0, data.getInt("level", 0)));
            JsonValue list = data.get("favorites");
            if (list != null && list.isArray())
                for (JsonValue item : list) if (item.isString()) view.stars.add(item.asString());
        } catch (RuntimeException ignored) { }
        return view;
    }

    JsonValue json() {
        JsonValue data = new JsonValue(JsonValue.ValueType.object);
        data.addChild("grid", new JsonValue(grid));
        data.addChild("level", new JsonValue(level));
        JsonValue list = new JsonValue(JsonValue.ValueType.array);
        for (String key : stars) list.addChild(new JsonValue(key));
        data.addChild("favorites", list);
        return data;
    }

    boolean relocate(Path root, java.util.Map<Path, Path> paths) {
        Set<String> next = new LinkedHashSet<>();
        for (String key : stars) {
            int end = key.indexOf('\n');
            String name = end < 0 ? key : key.substring(0, end);
            Path moved = paths.get(root.resolve(name).normalize());
            next.add(moved == null ? key : AssetIndex.relative(root, moved) + key.substring(name.length()));
        }
        if (stars.equals(next)) return false;
        stars.clear();
        stars.addAll(next);
        return true;
    }

    boolean renameFolder(Path from, Path to) {
        String prefix = from.toString().replace('\\', '/') + "/";
        String replacement = to.toString().replace('\\', '/') + "/";
        Set<String> updated = new LinkedHashSet<>();
        for (String key : stars)
            updated.add(key.startsWith(prefix) ? replacement + key.substring(prefix.length()) : key);
        if (stars.equals(updated)) return false;
        stars.clear();
        stars.addAll(updated);
        return true;
    }

    void save(Path root) throws IOException {
        EditorSettings.write(EditorSettings.file(root, "library"), json());
    }
}

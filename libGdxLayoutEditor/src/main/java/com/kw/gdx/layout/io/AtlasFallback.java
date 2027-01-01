package com.kw.gdx.layout.io;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.Prefab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** 仅修改本次导出的文档副本。丢失的合图可以按完整区域名找回，不能只按图片文件名猜测。 */
final class AtlasFallback {
    private final Path root;
    private final Map<String, Set<Path>> regions = new HashMap<>();
    private final Set<Path> pages = new HashSet<>();
    private final Map<Path, Boolean> validPages = new HashMap<>();
    private final Map<Path, Boolean> missing = new HashMap<>();
    private boolean scanned;

    AtlasFallback(Path root) { this.root = root.toAbsolutePath().normalize(); }

    private boolean inside(Path path) {
        if (!path.startsWith(root) || !Files.isRegularFile(path)) return false;
        try { return path.toRealPath().startsWith(root.toRealPath()); }
        catch (IOException ex) { return false; }
    }

    private void scan() {
        if (scanned) return;
        scanned = true;
        try {
            AssetIndex index = new AssetIndex(root);
            for (Path page : index.generated) pages.add(root.resolve(page));
            for (Path rel : index.files) {
                if (!ResourceTree.pack(rel)) continue;
                Path file = root.resolve(rel);
                Path descriptor = AtlasManifest.isManifest(file) ? AtlasManifest.atlasPath(file) : file;
                if (!inside(descriptor)) continue;
                try {
                    for (AssetIndex.Art art : AssetIndex.regions(descriptor)) {
                        if (art.page == null || art.region == null) continue;
                        Path page = art.page.toAbsolutePath().normalize();
                        pages.add(page);
                        if (validPages.computeIfAbsent(page, this::inside))
                            regions.computeIfAbsent(art.region, key -> new LinkedHashSet<>()).add(descriptor);
                    }
                } catch (RuntimeException ignored) { /* 其他 plist 也可能只是普通配置 */ }
            }
        } catch (IOException ignored) { /* 继续检查精确路径的原图 */ }
    }

    boolean repair(LayoutDocument doc, Collection<String> notices) {
        Path base = doc.resourceBase(root);
        Set<Path> replaced = new LinkedHashSet<>();
        Set<String> changes = new LinkedHashSet<>();
        Prefab.walk(doc.root, node -> {
            for (String key : LayoutDocument.RESOURCE_FIELDS) {
                JsonValue ref = node.data.get(key);
                if (ref == null || !ref.isObject()) continue;
                String plist = AssetIndex.normalizePath(ref.getString("Plist", ""));
                String path = AssetIndex.normalizePath(ref.getString("Path", ""));
                if (plist.isEmpty() || path.isEmpty()) continue;
                Path old = base.resolve(plist).normalize();
                if (!old.startsWith(root) || !ResourceTree.pack(old)
                        || !missing.computeIfAbsent(old, file -> Files.notExists(file))) continue;
                scan();
                String region = path.replaceFirst("(?i)[.]png$", "");
                Set<Path> candidates = regions.getOrDefault(region, Collections.emptySet());
                Path next = null;
                for (Path candidate : candidates) {
                    if (!candidate.getFileName().equals(old.getFileName())) continue;
                    if (next != null) { next = null; break; }
                    next = candidate;
                }
                if (next == null && candidates.size() == 1) next = candidates.iterator().next();
                if (next != null) {
                    ref.get("Plist").set(AssetIndex.relative(base, next));
                } else {
                    if (!candidates.isEmpty() || !path.toLowerCase(Locale.ROOT).matches(".*[.](png|jpe?g)")) continue;
                    Set<Path> singles = new LinkedHashSet<>();
                    for (Path source : Arrays.asList(base.resolve(path).normalize(), root.resolve(path).normalize()))
                        if (!pages.contains(source) && inside(source)) singles.add(source);
                    if (singles.size() != 1) continue;
                    next = singles.iterator().next();
                    ref.get("Path").set(AssetIndex.relative(base, next));
                    ref.get("Plist").set("");
                    if (ref.has("Type")) ref.get("Type").set("Normal");
                    else ref.addChild("Type", new JsonValue("Normal"));
                }
                replaced.add(old);
                changes.add(root.relativize(doc.file) + "    " + plist + " / " + path + " → " + root.relativize(next));
            }
        });
        if (replaced.isEmpty()) return false;
        // 同一张旧合图可能仅有部分子图可恢复。仍被节点使用的旧路径必须继续报缺失。
        Map<Path, String> current = new LinkedHashMap<>();
        LayoutDocument.resourcePaths(doc.root.data, field -> {
            String name = field.asString().replace('\\', '/');
            current.put(base.resolve(name).normalize(), name);
        });
        JsonValue content = doc.json.get("Content").get("Content");
        JsonValue used = content.remove("UsedResources");
        if (used != null) for (JsonValue item : used) {
            String name = item.asString().replace('\\', '/');
            Path file = base.resolve(name).normalize();
            if (!replaced.contains(file)) current.putIfAbsent(file, name);
        }
        JsonValue updated = new JsonValue(JsonValue.ValueType.array);
        for (String name : current.values()) updated.addChild(new JsonValue(name));
        content.addChild("UsedResources", updated);
        notices.addAll(changes);
        return true;
    }
}

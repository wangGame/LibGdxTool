package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;


import com.badlogic.gdx.utils.JsonValue;

import java.nio.file.Path;
import java.util.*;

/** 按完整文件路径与图集区域名匹配。查询结果不保留整个布局或 Actor。 */
public final class ResourceReferences {
    public final List<Hit> hits = new ArrayList<>();
    public final List<String> issues = new ArrayList<>();
    private final Path root, target;
    private final String region;
    private final Set<Path> aliases = new HashSet<>();
    private final Map<Path, Set<String>> packed = new HashMap<>();

    public ResourceReferences(Path root, Path target, String region, List<Path> files) {
        this.root = root;
        this.target = target.toAbsolutePath().normalize();
        this.region = region;
        aliases.add(this.target);
        for (Path file : files) {
            if (!AtlasManifest.isManifest(file)) continue;
            try {
                AtlasManifest.Atlas atlas = AtlasManifest.read(root.resolve(file));
                if (target.equals(atlas.file) || target.equals(atlas.plist) || target.equals(atlas.page)) {
                    aliases.add(atlas.file);
                    aliases.add(atlas.plist);
                }
                if (region == null) for (AtlasManifest.Entry entry : atlas.entries) {
                    if (!target.equals(AtlasManifest.sourceFor(atlas, entry))) continue;
                    packed.computeIfAbsent(atlas.plist, k -> new HashSet<>()).add(entry.region);
                    packed.put(atlas.file, packed.get(atlas.plist));
                }
            } catch (Exception ex) {
                issues.add(file + "    " + ex.getMessage());
            }
        }
    }

    public void scan(List<Path> layouts, Path current) {
        for (Path rel : layouts) {
            Path file = root.resolve(rel).normalize();
            if (file.equals(current)) continue;
            try {
                LayoutDocument doc = LayoutDocument.read(file);
                inspect(doc, doc.resourceBase(), file, false);
            } catch (Exception ex) {
                issues.add(rel + "    " + ex.getMessage());
            }
        }
    }

    public void inspect(LayoutDocument doc, Path base, Path file, boolean live) {
        String label = file == null ? "未命名布局" : file.startsWith(root)
                ? root.relativize(file).toString() : file.toString();
        if (live) label = "当前画布    " + label;
        inspect(doc, base, file, live, label);
    }

    public void inspect(LayoutDocument doc, Path base, Path file, boolean live, String label) {
        int before = hits.size();
        visit(doc.root, base, file, live, label, new ArrayList<>());
        if (before != hits.size() || region != null) return;
        JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
        if (used == null) return;
        for (JsonValue item : used) {
            String raw = item.asString().replace('\\', '/');
            if (live && doc.originalResources.contains(raw)) continue;
            if (!raw.isEmpty() && aliases.contains(base.resolve(raw).normalize())) {
                hits.add(new Hit(file, live, label + "    ·    仅资源清单", null, null, null));
                return;
            }
        }
    }

    private void visit(Node node, Path base, Path file, boolean live, String parent, List<Integer> address) {
        String label = parent + "  /  " + (node.name.isEmpty() ? node.kind() : node.name);
        for (String key : LayoutDocument.RESOURCE_FIELDS) {
            JsonValue data = node.data.get(key);
            if (data == null || !data.isObject()) continue;
            String path = AssetIndex.normalizePath(data.getString("Path", ""));
            String atlas = AssetIndex.normalizePath(data.getString("Plist", ""));
            if (path.isEmpty() && atlas.isEmpty()) continue;
            Path actual = base.resolve(atlas.isEmpty() ? path : atlas).normalize();
            String part = path.replaceFirst("(?i)\\.png$", "");
            boolean source = !atlas.isEmpty() && packed.containsKey(actual) && packed.get(actual).contains(part);
            if (!source && (!aliases.contains(actual) || (region != null &&
                    (atlas.isEmpty() || !region.equals(part))))) continue;
            String detail = atlas.isEmpty() ? key : (source ? "合图源文件 → " : "子图  ") + path;
            hits.add(new Hit(file, live, label + "    ·    " + detail, new ArrayList<>(address), key, signature(data)));
        }
        for (int i = 0; i < node.children.size(); i++) {
            address.add(i);
            visit(node.children.get(i), base, file, live, label, address);
            address.remove(address.size() - 1);
        }
    }

    private static String signature(JsonValue data) {
        return data.getString("Plist", "") + "\n" + data.getString("Path", "");
    }

    public static final class Hit {
        public final Path file;
        public final boolean live;
        public final String label, key, signature;
        public final List<Integer> address;

        public Hit(Path file, boolean live, String label, List<Integer> address, String key, String signature) {
            this.file = file;
            this.live = live;
            this.label = label;
            this.address = address;
            this.key = key;
            this.signature = signature;
        }

        public Node locate(LayoutDocument doc) {
            if (address == null) return null;
            Node node = doc.root;
            for (int i : address) {
                if (i >= node.children.size()) return null;
                node = node.children.get(i);
            }
            JsonValue data = node.data.get(key);
            return data != null && signature.equals(signature(data)) ? node : null;
        }

        public String toString() { return label; }
    }
}

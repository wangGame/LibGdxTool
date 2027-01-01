package com.kw.gdx.layout.asset;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Prefab;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** 移除子图前先准备全部磁盘改动，确认后一起提交。未保存的页面单独按相同规则改引用。 */
public final class AtlasRemoval {
    private final ResourceWrites writes = new ResourceWrites();
    public final Link link;
    public final List<Path> layouts = new ArrayList<>();
    public final int remaining;
    public int references;

    public AtlasRemoval(AssetIndex index, Path manifest, String region) throws IOException {
        if (!manifest.toRealPath().startsWith(index.root.toRealPath())) throw new IOException("合图位于项目外");
        AtlasManifest.Atlas atlas = AtlasManifest.forUpdate(manifest, writes);
        AtlasManifest.RemoveResult result = AtlasManifest.prepareRemoval(atlas, region, writes);
        link = new Link(atlas, result.removed);
        remaining = result.atlas.entries.size();
        if (!Files.isRegularFile(link.source) || !link.source.toRealPath().startsWith(index.root.toRealPath()))
            throw new IOException("找不到项目内的原单图，已保留合图    " + link.source);
        for (Path relative : index.resourceDocuments()) {
            Path file = index.root.resolve(relative);
            LayoutDocument doc = AssetRename.readLayout(file);
            if (doc == null) continue;
            int count = link.restore(doc, doc.resourceBase(index.root));
            if (count == 0) continue;
            if (!file.toRealPath().startsWith(index.root.toRealPath())) throw new IOException("布局位于项目外  " + relative);
            byte[] changed = (doc.json.prettyPrint(JsonWriter.OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
            writes.replace(file, doc.source, changed);
            layouts.add(relative);
            references += count;
        }
    }

    public void commit() throws IOException {
        if (!Files.isRegularFile(link.source)) throw new IOException("原单图不存在    " + link.source);
        writes.commit();
    }

    public void sync(LayoutFile file) { writes.sync(file); }

    // 撤销栈只保留路径，不持有打包缓存和文件备份。
    public static final class Link {
        public final Path manifest, plist, page, source;
        public final String region;

        Link(AtlasManifest.Atlas atlas, AtlasManifest.Entry entry) {
            manifest = atlas.file;
            plist = atlas.plist;
            page = atlas.page;
            source = AtlasManifest.sourceFor(atlas, entry);
            region = entry.region;
        }

        private boolean atlas(Path path) { return plist.equals(path) || manifest.equals(path); }

        public int restore(LayoutDocument doc, Path base) {
            String single = AssetIndex.relative(base, source);
            int[] count = {0};
            Prefab.walk(doc.root, node -> {
                for (String key : LayoutDocument.RESOURCE_FIELDS) {
                    JsonValue ref = node.data.get(key);
                    if (ref == null || !ref.isObject()) continue;
                    String pack = AssetIndex.normalizePath(ref.getString("Plist", ""));
                    if (pack.isEmpty() || !atlas(base.resolve(pack).normalize())) continue;
                    String path = AssetIndex.normalizePath(ref.getString("Path", ""));
                    if (!path.equals(region) && !path.replaceFirst("(?i)\\.png$", "").equals(region)) continue;
                    ref.get("Path").set(single);
                    ref.get("Plist").set("");
                    if (ref.has("Type")) ref.get("Type").set("Normal");
                    else ref.addChild("Type", new JsonValue("Normal"));
                    count[0]++;
                }
            });
            if (count[0] == 0) return 0;
            Set<Path> paths = new LinkedHashSet<>();
            LayoutDocument.resourcePaths(doc.root.data, v -> paths.add(base.resolve(v.asString().replace('\\', '/')).normalize()));
            boolean stillPacked = paths.contains(plist) || paths.contains(manifest);
            JsonValue content = doc.json.get("Content").get("Content");
            JsonValue used = content.get("UsedResources");
            if (used == null) {
                used = new JsonValue(JsonValue.ValueType.array);
                content.addChild("UsedResources", used);
                for (Path path : paths) used.addChild(new JsonValue(AssetIndex.relative(base, path)));
            }
            boolean present = false;
            for (JsonValue v = used.child, next; v != null; v = next) {
                next = v.next;
                Path item = base.resolve(v.asString().replace('\\', '/')).normalize();
                if (source.equals(item)) present = true;
                if (!stillPacked && (atlas(item) || (page.equals(item) && !paths.contains(page)))) v.remove();
            }
            if (!present) used.addChild(new JsonValue(single));
            doc.originalResources.add(single);
            return count[0];
        }
    }
}

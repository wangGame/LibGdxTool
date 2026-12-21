package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.Prefab;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 资源目录改名后的引用同步：把项目内所有布局 JSON、可编辑合图 manifest 中
 * 指向旧目录的资源路径改写到新目录，避免改名后图片 / 合图引用失效。
 *
 * <p>路径基准与编辑器保持一致：布局 JSON 的资源字段相对 {@link LayoutDocument#resourceBase()}，
 * 合图 manifest 的 Images[].Source 相对 manifest 自身所在目录。只有解析后落在旧目录内的
 * 引用才会被改写，其他资源（含 ../ 形式指向目录外的）原样保留。</p>
 */
public final class AssetRename {
    private AssetRename() { }

    /** 改写结果：updatedFiles 为内容发生变化的 JSON 文件，references 为改写处数。 */
    public static final class Result {
        public final List<Path> updatedFiles = new ArrayList<>();
        public int references;

        public boolean changed() {
            return !updatedFiles.isEmpty();
        }
    }

    /**
     * 把所有指向 {@code from} 目录内资源的引用改到 {@code to} 目录。
     * 会就地重写需要改动的 JSON 文件；解析失败的文件跳过，不中断其余文件。
     */
    public static Result rewrite(AssetIndex index, Path from, Path to) throws IOException {
        Result result = new Result();
        if (index == null) return result;
        Path oldDir = from.toAbsolutePath().normalize();
        Path newDir = to.toAbsolutePath().normalize();

        // 布局 JSON：资源字段与 UsedResources 都相对 resourceBase()。
        for (Path relative : new ArrayList<>(index.layouts)) {
            Path file = index.root.resolve(relative).normalize();
            try {
                LayoutDocument doc = LayoutDocument.read(file);
                Path base = doc.resourceBase();
                Path newBase = shiftedBase(base, oldDir, newDir);
                boolean[] changed = {false};
                Prefab.walk(doc.root, node -> {
                    for (String key : LayoutDocument.RESOURCE_FIELDS) {
                        JsonValue field = node.data.get(key);
                        if (field == null || !field.isObject()) continue;
                        // 图集子图名即使含有目录前缀，也不能跟随磁盘目录改名。
                        String pathKey = field.getString("Plist", "").isEmpty() ? "Path" : "Plist";
                        rewriteField(field, pathKey, base, newBase, oldDir, newDir, result, changed);
                    }
                });
                JsonValue content = doc.json.get("Content");
                JsonValue inner = content == null ? null : content.get("Content");
                JsonValue used = inner == null ? null : inner.get("UsedResources");
                if (used != null && used.isArray()) {
                    for (JsonValue item : used) {
                        String value = item.asString();
                        String next = remap(value, base, newBase, oldDir, newDir);
                        if (!next.equals(value)) {
                            item.set(next);
                            result.references++;
                            changed[0] = true;
                        }
                    }
                }
                if (changed[0]) {
                    writeJson(file, doc.json, false);
                    result.updatedFiles.add(file);
                }
            } catch (Exception ignored) {
                // 个别布局解析失败不应阻断目录改名；索引刷新时会在界面提示缺失资源。
            }
        }

        // 可编辑合图 manifest：Images[].Source 相对 manifest 所在目录。
        for (Path relative : new ArrayList<>(index.files)) {
            if (!AtlasManifest.isManifest(relative)) continue;
            Path file = index.root.resolve(relative).normalize();
            try {
                String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                JsonValue json = new JsonReader().parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
                if (json == null || !json.isObject()) continue;
                JsonValue images = json.get("Images");
                if (images == null || !images.isArray()) continue;
                Path base = file.getParent();
                Path newBase = shiftedBase(base, oldDir, newDir);
                boolean[] changed = {false};
                for (JsonValue item : images) {
                    if (item.isObject()) {
                        rewriteField(item, "Source", base, newBase, oldDir, newDir, result, changed);
                    } else if (item.isValue()) {
                        String value = item.asString();
                        String next = remap(value, base, newBase, oldDir, newDir);
                        if (!next.equals(value)) {
                            item.set(next);
                            result.references++;
                            changed[0] = true;
                        }
                    }
                }
                if (changed[0]) {
                    writeJson(file, json, true);
                    result.updatedFiles.add(file);
                }
            } catch (Exception ignored) {
                // 同上：合图文件损坏时跳过。
            }
        }
        if (result.changed()) index.invalidateTextures();
        return result;
    }

    private static void rewriteField(JsonValue field, String key, Path base, Path newBase,
                                     Path oldDir, Path newDir, Result result, boolean[] changed) {
        JsonValue child = field.get(key);
        if (child == null || !child.isValue()) return;
        String value = child.asString();
        if (value == null || value.isEmpty()) return;
        String next = remap(value, base, newBase, oldDir, newDir);
        if (!next.equals(value)) {
            child.set(next);
            result.references++;
            changed[0] = true;
        }
    }

    /** 若基准目录本身在被改目录内，改名后它的新位置。 */
    private static Path shiftedBase(Path base, Path oldDir, Path newDir) {
        Path abs = base == null ? null : base.toAbsolutePath().normalize();
        return abs != null && abs.startsWith(oldDir)
                ? newDir.resolve(oldDir.relativize(abs)) : base;
    }

    /**
     * 把相对 base 的资源路径重映射到新目录；未指向旧目录时原样返回。
     * 新路径相对 newBase（改名后的基准目录）计算，这样布局 / 合图随目录一起移动时，
     * 同目录内的引用仍是简单的文件名，不会变成 ../newdir/xxx。
     */
    private static String remap(String raw, Path base, Path newBase, Path oldDir, Path newDir) {
        String value = AssetIndex.normalizePath(raw);
        if (value.isEmpty()) return raw;
        Path absolute;
        try {
            absolute = base.resolve(value.replace('/', java.io.File.separatorChar)).normalize();
        } catch (RuntimeException ex) {
            return raw;
        }
        if (!absolute.startsWith(oldDir)) return raw;
        Path relative = oldDir.relativize(absolute);
        Path target = newDir.resolve(relative);
        String mapped = newBase.relativize(target).toString().replace('\\', '/');
        return raw.trim().startsWith("./") ? "./" + mapped : mapped;
    }

    private static void writeJson(Path file, JsonValue json, boolean plainJson) throws IOException {
        byte[] bytes = (json.prettyPrint(OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
        Path tmp = Files.createTempFile(file.getParent(), ".rename-", ".json.tmp");
        try {
            Files.write(tmp, bytes);
            // 写回前自检，避免把损坏的 JSON 落盘
            if (plainJson) {
                JsonValue check = new JsonReader().parse(
                        new String(Files.readAllBytes(tmp), StandardCharsets.UTF_8));
                if (check == null || !check.isObject()) throw new IOException("JSON 结构校验失败");
            } else {
                LayoutDocument.read(tmp);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /**
     * 索引路径迁移：目录改名后，files / layouts / folders / generated / invalidFonts
     * 中所有落在旧相对目录下的条目改到新相对目录。
     */
    public static void migrateIndex(AssetIndex index, Path from, Path to) {
        Path oldDir = from.toAbsolutePath().normalize();
        Path newDir = to.toAbsolutePath().normalize();
        Path oldRel = index.root.relativize(oldDir);
        Path newRel = index.root.relativize(newDir);

        List<Path> files = new ArrayList<>();
        for (Path p : index.files) files.add(move(p, oldRel, newRel));
        index.files.clear();
        index.files.addAll(files);
        java.util.Collections.sort(index.files);

        List<Path> layouts = new ArrayList<>();
        for (Path p : index.layouts) layouts.add(move(p, oldRel, newRel));
        index.layouts.clear();
        index.layouts.addAll(layouts);
        java.util.Collections.sort(index.layouts);

        Set<Path> folders = new LinkedHashSet<>();
        for (Path p : index.folders) folders.add(move(p, oldRel, newRel));
        index.folders.clear();
        index.folders.addAll(folders);

        Set<Path> generated = new LinkedHashSet<>();
        for (Path p : index.generated) generated.add(move(p, oldRel, newRel));
        index.generated.clear();
        index.generated.addAll(generated);

        Map<Path, String> invalidFonts = new LinkedHashMap<>();
        for (Map.Entry<Path, String> e : index.invalidFonts.entrySet())
            invalidFonts.put(move(e.getKey(), oldRel, newRel), e.getValue());
        index.invalidFonts.clear();
        index.invalidFonts.putAll(invalidFonts);

        List<Path> layoutFolders = new ArrayList<>();
        for (Path p : index.layoutFolders)
            layoutFolders.add(p.startsWith(oldDir) ? newDir.resolve(oldDir.relativize(p)) : p);
        index.layoutFolders.clear();
        index.layoutFolders.addAll(layoutFolders);

        index.invalidateTextures();
    }

    private static Path move(Path relative, Path oldRel, Path newRel) {
        if (relative.equals(oldRel)) return newRel;
        if (relative.startsWith(oldRel)) return newRel.resolve(oldRel.relativize(relative));
        return relative;
    }
}

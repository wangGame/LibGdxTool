package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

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

    public static final class Result {
        public final List<Path> updatedFiles = new ArrayList<>();
        public int references;
        private final ResourceWrites writes = new ResourceWrites();

        public boolean changed() { return !updatedFiles.isEmpty(); }
        public void sync(LayoutFile file) { writes.sync(file); }

        private void stage(Path file, byte[] original, JsonValue document) throws IOException {
            byte[] bytes = (document.prettyPrint(OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
            writes.replace(file, original, bytes);
            updatedFiles.add(file);
        }
    }

    /** 索引可能含普通配置 JSON。非布局跳过，无法读取或损坏的布局必须在写入前报错。 */
    static LayoutDocument readLayout(Path file) throws IOException {
        try {
            return LayoutDocument.read(file, true);
        } catch (RuntimeException ex) {
            throw new IOException("无法检查布局 " + file + "    " + ex.getMessage(), ex);
        }
    }

    public static Result rewrite(AssetIndex index, Path from, Path to) throws IOException {
        Result result = plan(index, from, to);
        result.writes.commit();
        if (result.changed()) index.invalidateTextures();
        return result;
    }

    static Result rename(AssetIndex index, Path from, Path to) throws IOException {
        Result result = plan(index, from, to);
        result.writes.commit(() -> Files.move(from, to));
        return result;
    }

    private static Result plan(AssetIndex index, Path from, Path to) throws IOException {
        return plan(index, path -> shifted(path, from, to));
    }

    static Result moveFiles(AssetIndex index, Map<Path, Path> paths, ResourceWrites.LastStep move) throws IOException {
        Result result = plan(index, path -> paths.getOrDefault(path, path));
        result.writes.commit(move);
        return result;
    }

    private static Result plan(AssetIndex index, UnaryOperator<Path> relocate) throws IOException {
        Result result = new Result();
        Path root = index.root.toRealPath();
        for (Path relative : index.resourceDocuments()) {
            Path file = index.root.resolve(relative);
            LayoutDocument doc = readLayout(file);
            if (doc == null) continue;
            int changes = remap(doc, doc.resourceBase(index.root), relocate);
            if (changes == 0) continue;
            if (!file.toRealPath().startsWith(root)) throw new IOException("布局位于项目外  " + file);
            result.stage(file, doc.source, doc.json);
            result.references += changes;
        }
        for (Path relative : index.files) {
            if (!AtlasManifest.isManifest(relative)) continue;
            Path file = index.root.resolve(relative);
            byte[] original = Files.readAllBytes(file);
            String text = new String(original, StandardCharsets.UTF_8);
            JsonValue json = new JsonReader().parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
            JsonValue images = json.get("Images");
            if (images == null) continue;
            int start = result.references;
            for (JsonValue entry : images) {
                JsonValue source = entry.isObject() ? entry.get("Source") : entry;
                if (rewriteValue(source, file.getParent(), relocate)) result.references++;
            }
            if (result.references != start) {
                if (!file.toRealPath().startsWith(root)) throw new IOException("合图位于项目外  " + file);
                result.stage(file, original, json);
            }
        }
        return result;
    }

    public static Path shifted(Path path, Path from, Path to) {
        return path != null && path.startsWith(from) ? to.resolve(from.relativize(path)) : path;
    }

    public static int remap(LayoutDocument doc, Path base, Path from, Path to) {
        return remap(doc, base, path -> shifted(path, from, to));
    }

    public static int remap(LayoutDocument doc, Path base, Map<Path, Path> paths) {
        return remap(doc, base, path -> paths.getOrDefault(path, path));
    }

    private static int remap(LayoutDocument doc, Path base, UnaryOperator<Path> relocate) {
        int[] changes = {0};
        java.util.function.Consumer<JsonValue> edit = field -> {
            String old = field.asString().replace('\\', '/');
            if (!rewriteValue(field, base, relocate)) return;
            if (doc.originalResources.remove(old)) doc.originalResources.add(field.asString());
            changes[0]++;
        };
        LayoutDocument.resourcePaths(doc.root.data, edit);
        JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
        if (used != null) for (JsonValue item : used) edit.accept(item);
        return changes[0];
    }

    private static boolean rewriteValue(JsonValue field, Path base, UnaryOperator<Path> relocate) {
        if (field == null || !field.isString() || field.asString().isEmpty()) return false;
        String raw = field.asString();
        Path current = base.resolve(AssetIndex.normalizePath(raw)).normalize();
        Path destination = relocate.apply(current);
        if (destination.equals(current)) return false;
        String next = AssetIndex.relative(relocate.apply(base), destination);
        if (raw.startsWith("./")) next = "./" + next;
        if (raw.equals(next)) return false;
        field.set(next);
        return true;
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
        index.prefabs.replaceAll(p -> move(p, oldRel, newRel));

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

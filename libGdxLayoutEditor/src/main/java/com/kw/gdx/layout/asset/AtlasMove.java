package com.kw.gdx.layout.asset;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** 同一项目内移动完整合图。文件路径参与迁移，子图名和原始单图保持不变。 */
public final class AtlasMove {
    public final Map<Path, Path> paths = new LinkedHashMap<>();
    private final Map<Path, byte[]> before = new LinkedHashMap<>(), after = new LinkedHashMap<>();
    private final Path source, folder;
    public int layouts;

    private AtlasMove(Path source, Path folder) {
        this.source = source;
        this.folder = folder;
    }

    public static AtlasMove move(AssetIndex index, Path source, Path destination) throws IOException {
        AtlasMove move = new AtlasMove(source.toAbsolutePath().normalize(), destination.toAbsolutePath().normalize());
        move.prepare(index);
        move.commit();
        return move;
    }

    private void include(Path path) throws IOException {
        if (!path.getParent().equals(source.getParent()) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("合图和贴图必须位于同一目录并且存在    " + path);
        Path next = folder.resolve(path.getFileName());
        if (Files.exists(next, LinkOption.NOFOLLOW_LINKS)) throw new IOException("目标已有同名文件    " + next);
        paths.put(path, next);
    }

    private void prepare(AssetIndex index) throws IOException {
        Path root = index.root;
        if (!source.startsWith(root) || !folder.startsWith(root) || !Files.isDirectory(folder)
                || !source.toRealPath().startsWith(root.toRealPath()) || !folder.toRealPath().startsWith(root.toRealPath())
                || !ResourceTree.pack(source) || !index.files.contains(root.relativize(source)))
            throw new IOException("请选择项目内的合图和目标文件夹");
        if (Files.isSameFile(folder, source.getParent())) throw new IOException("合图已在此目录");
        include(source);
        if (AtlasManifest.isManifest(source)) {
            AtlasManifest.Atlas a = AtlasManifest.read(source);
            String name = source.getFileName().toString();
            String stem = name.substring(0, name.length() - AtlasManifest.EXT.length());
            if (!source.resolveSibling(stem + ".plist").equals(a.plist) || !source.resolveSibling(stem + ".png").equals(a.page))
                throw new IOException("合图输出文件不是同名的 plist 和 png，请检查清单");
            include(a.plist);
            include(a.page);
            byte[] bytes = Files.readAllBytes(source);
            JsonValue json = new JsonReader().parse(new String(bytes, StandardCharsets.UTF_8).replaceFirst("^\uFEFF", ""));
            JsonValue images = json.get("Images");
            if (images != null) for (JsonValue entry : images) {
                Path single = source.getParent().resolve(entry.getString("Source").replace('\\', '/')).normalize();
                entry.get("Source").set(AssetIndex.relative(folder, single));
            }
            if (json.has("Atlas")) json.get("Atlas").set(a.plist.getFileName().toString());
            if (json.has("Page")) json.get("Page").set(a.page.getFileName().toString());
            rewrite(source, bytes, json);
        } else {
            for (AssetIndex.Art frame : AssetIndex.regions(source)) {
                Path page = frame.page.toAbsolutePath().normalize();
                if (!page.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*[.](png|jpe?g|bmp|webp)"))
                    throw new IOException("合图引用了非图片文件    " + page);
                if (!paths.containsKey(page)) include(page);
            }
            if (paths.size() == 1) throw new IOException("无法识别合图贴图    " + source);
        }

        // 避免带走其他合图仍然依赖的页或源图。
        for (Path rel : index.files) {
            Path other = root.resolve(rel);
            if (AtlasManifest.isManifest(other)) {
                AtlasManifest.Atlas a = AtlasManifest.read(other);
                if (!other.equals(source) && (paths.containsKey(a.page) || paths.containsKey(a.plist)
                        || paths.containsValue(a.plist) || paths.containsValue(a.page)))
                    throw new IOException("合图共享输出文件    " + rel);
                for (AtlasManifest.Entry entry : a.entries)
                    if (paths.containsKey(AtlasManifest.sourceFor(a, entry))) throw new IOException("贴图也是另一张合图的源图    " + rel);
            } else if (!paths.containsKey(other) && ResourceTree.pack(other) && other.getParent().equals(source.getParent())) {
                for (AssetIndex.Art frame : AssetIndex.regions(other))
                    if (paths.containsKey(frame.page.toAbsolutePath().normalize())) throw new IOException("贴图还被合图使用    " + rel);
            }
        }
        for (Path rel : index.resourceDocuments()) {
            Path file = root.resolve(rel);
            LayoutDocument doc = AssetRename.readLayout(file);
            if (doc == null) continue;
            if (remap(doc, doc.resourceBase(root), paths)) {
                if (Files.isSymbolicLink(file) || !file.toRealPath().startsWith(root.toRealPath()))
                    throw new IOException("无法安全更新布局    " + file);
                rewrite(file, doc.source, doc.json);
                layouts++;
            }
        }
    }

    private void rewrite(Path file, byte[] original, JsonValue json) {
        before.put(file, original);
        after.put(file, (json.prettyPrint(JsonWriter.OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    public static boolean remap(LayoutDocument doc, Path base, Map<Path, Path> paths) {
        boolean[] changed = {false};
        java.util.function.Consumer<JsonValue> change = item -> {
            if (item == null || !item.isString()) return;
            String raw = item.asString().replace('\\', '/');
            Path to = paths.get(base.resolve(raw).normalize());
            if (to == null) return;
            String next = AssetIndex.relative(base, to);
            if (doc.originalResources.remove(raw)) doc.originalResources.add(next);
            item.set(next);
            changed[0] = true;
        };
        LayoutDocument.resourcePaths(doc.root.data, change);
        JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
        if (used != null) for (JsonValue item : used) change.accept(item);
        return changed[0];
    }

    private void commit() throws IOException {
        List<Path> moved = new ArrayList<>(), written = new ArrayList<>();
        try {
            for (Path from : paths.keySet()) {
                Files.move(from, paths.get(from));
                moved.add(from);
            }
            for (Path file : before.keySet()) {
                Path target = paths.getOrDefault(file, file);
                if (!Arrays.equals(before.get(file), Files.readAllBytes(target)))
                    throw new IOException("移动期间文件已被修改    " + file);
                AtlasManifest.writeAtomic(target, after.get(file));
                written.add(file);
            }
        } catch (IOException | RuntimeException failure) {
            Collections.reverse(written);
            for (Path file : written) {
                try { AtlasManifest.writeAtomic(paths.getOrDefault(file, file), before.get(file)); }
                catch (IOException ex) { failure.addSuppressed(ex); }
            }
            Collections.reverse(moved);
            for (Path file : moved) {
                try { Files.move(paths.get(file), file); }
                catch (IOException ex) { failure.addSuppressed(ex); }
            }
            throw failure;
        }
    }

    public void sync(LayoutFile file) {
        if (after.containsKey(file.path)) file.acceptRewrite(before.get(file.path), after.get(file.path));
    }

    public void updateIndex(AssetIndex index) {
        paths.forEach((from, to) -> {
            Path old = index.root.relativize(from), next = index.root.relativize(to);
            index.files.remove(old);
            index.generated.remove(old);
            if (AtlasManifest.isManifest(source) && !from.equals(source)) index.generated.add(next);
            else if (!index.files.contains(next)) index.files.add(next);
        });
        Collections.sort(index.files);
        index.registerFolder(folder);
        index.invalidateTextures();
    }
}

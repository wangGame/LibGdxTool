package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.util.EditorSettings;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** 删除前确定完整的文件清单，确认后归档到项目外。只处理单个布局或一组合图。 */
public final class ProjectDeletion {
    private final Path root, target;
    private final Map<Path, BasicFileAttributes> files = new LinkedHashMap<>();
    public final boolean atlas;

    public static Path backups(Path root) {
        return EditorSettings.file(root, "library").resolveSibling("deleted");
    }

    public ProjectDeletion(AssetIndex index, Path file) throws IOException {
        this(index, file, false);
    }

    public static ProjectDeletion resource(AssetIndex index, Path file) throws IOException {
        return new ProjectDeletion(index, file, true);
    }

    private ProjectDeletion(AssetIndex index, Path file, boolean resource) throws IOException {
        root = index.root;
        target = file.toAbsolutePath().normalize();
        if (!target.startsWith(root)) throw new IOException("只能删除当前项目内的文件");
        Path rel = root.relativize(target);
        atlas = ResourceTree.pack(rel);
        if (resource) {
            String reason = AssetFiles.reject(index, target);
            if (reason != null) throw new IOException(reason);
            for (Path entry : index.files) {
                if (!AtlasManifest.isManifest(entry)) continue;
                AtlasManifest.Atlas owner = AtlasManifest.read(root.resolve(entry));
                for (AtlasManifest.Entry item : owner.entries)
                    if (target.equals(AtlasManifest.sourceFor(owner, item)))
                        throw new IOException("请先从合图 " + entry + " 移除这张单图");
            }
            include(target);
            return;
        }
        if (atlas) {
            if (!index.files.contains(rel) || index.generated.contains(rel))
                throw new IOException("请从合图列表选择合图文件");
        } else if (!target.startsWith(index.layoutRoot) || !index.layouts.contains(rel)
                || !target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")) {
            throw new IOException("请从布局树选择布局 JSON");
        }
        include(target);
        if (!AtlasManifest.isManifest(target)) return;
        AtlasManifest.Atlas pack = AtlasManifest.read(target);
        String name = target.getFileName().toString();
        String stem = name.substring(0, name.length() - AtlasManifest.EXT.length());
        // 不信任可手改的清单路径，只有编辑器生成的同目录、同名产物才能一起移走。
        if (!pack.plist.equals(target.resolveSibling(stem + ".plist"))
                || !pack.page.equals(target.resolveSibling(stem + ".png")))
            throw new IOException("合图输出不是同目录同名文件，请先检查清单");
        for (Path output : new Path[]{pack.plist, pack.page})
            if (!Files.notExists(output, LinkOption.NOFOLLOW_LINKS)) include(output);
        for (Path entry : index.files) {
            if (!AtlasManifest.isManifest(entry)) continue;
            AtlasManifest.Atlas other = AtlasManifest.read(root.resolve(entry));
            if (!other.file.equals(target) && (files.containsKey(other.plist) || files.containsKey(other.page)))
                throw new IOException("输出文件还属于另一张合图  " + entry);
            for (AtlasManifest.Entry item : other.entries)
                if (files.containsKey(AtlasManifest.sourceFor(other, item)))
                    throw new IOException("输出文件也是合图源图，已保留  " + item.source);
        }
    }

    private BasicFileAttributes attributes(Path path) throws IOException {
        BasicFileAttributes attr = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attr.isRegularFile() || !path.toRealPath().startsWith(root.toRealPath()))
            throw new IOException("只允许删除项目内的普通文件  " + path);
        return attr;
    }

    private void include(Path path) throws IOException {
        files.put(path, attributes(path));
    }

    public List<Path> paths() {
        return new ArrayList<>(files.keySet());
    }

    public Path archive(Path directory, byte[] unsaved) throws IOException {
        if (directory.toAbsolutePath().normalize().startsWith(root)) throw new IOException("备份位置不能在项目资源目录内");
        Files.createDirectories(directory);
        if (directory.toRealPath().startsWith(root.toRealPath())) throw new IOException("备份位置不能在项目资源目录内");
        Path backup = Files.createTempDirectory(directory, java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-")));
        if (unsaved != null) Files.write(backup.resolve("未保存-" + target.getFileName()), unsaved, StandardOpenOption.CREATE_NEW);
        List<Path> moved = new ArrayList<>();
        try {
            for (Map.Entry<Path, BasicFileAttributes> item : files.entrySet()) {
                Path source = item.getKey();
                BasicFileAttributes old = item.getValue(), now = attributes(source);
                if (!Objects.equals(old.fileKey(), now.fileKey()) || old.size() != now.size()
                        || !old.lastModifiedTime().equals(now.lastModifiedTime()))
                    throw new IOException("确认期间文件已变更，请刷新后重试  " + source);
                Path dest = backup.resolve("assets").resolve(root.relativize(source));
                Files.createDirectories(dest.getParent());
                Files.move(source, dest);
                moved.add(source);
            }
            return backup;
        } catch (IOException | RuntimeException failure) {
            Collections.reverse(moved);
            for (Path source : moved) {
                try { Files.move(backup.resolve("assets").resolve(root.relativize(source)), source); }
                catch (IOException | RuntimeException rollback) { failure.addSuppressed(rollback); }
            }
            throw new IOException(failure.getMessage() + "\n请检查备份  " + backup, failure);
        }
    }
}

package com.kw.gdx.layout.asset;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** 读取现有删除备份。按一次删除恢复整组文件，冲突时不覆盖，不改动备份。 */
public final class TrashEntry {
    private final Path backup;
    private final List<Path> files;
    private final boolean draft;
    public final Path relative;

    private TrashEntry(Path backup, List<Path> files, boolean draft) {
        this.backup = backup;
        this.files = files;
        this.draft = draft;
        relative = files.get(0);
    }

    public static List<TrashEntry> list(Path directory) throws IOException {
        List<TrashEntry> result = new ArrayList<>();
        if (!Files.isDirectory(directory)) return result;
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(directory)) {
            for (Path dir : dirs) {
                Path assets = dir.resolve("assets");
                if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)
                        || !Files.isDirectory(assets, LinkOption.NOFOLLOW_LINKS)) continue;
                List<Path> files = new ArrayList<>();
                try (Stream<Path> walk = Files.walk(assets)) {
                    walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                            .map(assets::relativize).forEach(files::add);
                }
                if (files.isEmpty()) continue;
                files.sort(Comparator.comparing(p -> !AtlasManifest.isManifest(p)));
                Path main = files.get(0);
                if (files.size() == 1 && Files.isRegularFile(dir.resolve("未保存-" + main.getFileName()),
                        LinkOption.NOFOLLOW_LINKS)) result.add(new TrashEntry(dir, files, true));
                result.add(new TrashEntry(dir, files, false));
            }
        }
        result.sort(Comparator.comparing((TrashEntry item) -> item.backup).reversed());
        return result;
    }

    public void restore(AssetIndex project) throws IOException {
        Path root = project.root, real = root.toRealPath(), assets = backup.resolve("assets");
        ResourceWrites writes = new ResourceWrites();
        for (Path path : files) {
            Path target = root.resolve(path).normalize();
            if (!target.startsWith(root) || !path.toString().toLowerCase(Locale.ROOT)
                    .matches(".*[.](json|png|jpe?g|fnt|plist|atlas)"))
                throw new IOException("备份路径无效    " + path);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("同名文件已存在，未覆盖    " + path);
            for (Path part = target.getParent(); !part.equals(root); part = part.getParent())
                if (Files.isSymbolicLink(part) || (Files.exists(part) && !part.toRealPath().startsWith(real)))
                    throw new IOException("无法恢复到链接目录    " + part);
            Path source = draft ? backup.resolve("未保存-" + path.getFileName()) : assets.resolve(path);
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)
                    || !source.toRealPath().startsWith(backup.toRealPath())) throw new IOException("备份已变化    " + path);
            if (AtlasManifest.isManifest(path)) {
                AtlasManifest.Atlas pack = AtlasManifest.read(source);
                for (AtlasManifest.Entry entry : pack.entries) {
                    Path image = target.getParent().resolve(entry.source.replace('\\', '/')).normalize();
                    if (!project.packedVersions(new AssetIndex.Art(image, image, null, 0, 0, 0, 0, false)).isEmpty())
                        throw new IOException("原单图已加入其他合图    " + image);
                }
            }
            writes.replace(target, null, Files.readAllBytes(source));
        }
        for (Path path : files) Files.createDirectories(root.resolve(path).getParent());
        writes.commit();
    }

    @Override public String toString() {
        String stamp = backup.getFileName().toString().replaceFirst(
                "^(\\d{4})(\\d{2})(\\d{2})-(\\d{2})(\\d{2})(\\d{2})-.*", "$1-$2-$3  $4:$5:$6");
        return stamp + "    " + relative + (draft ? "    [未保存版本]" : files.size() > 1 ? "    [整组合图]" : "");
    }
}

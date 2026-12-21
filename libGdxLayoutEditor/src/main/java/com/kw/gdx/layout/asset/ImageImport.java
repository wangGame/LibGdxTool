package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 把系统资源管理器拖进来的图片导入项目：项目外的图片复制到资源目录（重名自动编号，
 * 同内容文件复用），项目内的图片直接使用；合图生成的贴图不作为单图导入。
 */
public final class ImageImport {
    public static final class Item {
        public final Path source, target;
        /** 本次是否复制了新文件进项目。 */
        public final boolean copied;
        /** 目标文件是否在项目里已经存在（项目内图片或复用已有文件）。 */
        public final boolean existing;

        public Item(Path source, Path target, boolean copied, boolean existing) {
            this.source = source;
            this.target = target;
            this.copied = copied;
            this.existing = existing;
        }
    }

    public static final class Result {
        public final Path folder;
        public final List<Item> items = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();

        public Result(Path folder) {
            this.folder = folder;
        }
    }

    private ImageImport() {
    }

    public static boolean image(Path file) {
        if (file == null || file.getFileName() == null) return false;
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    /**
     * 把拖入路径里的目录递归展开为其中的图片文件（合图拖整个目录时使用）；
     * 非目录项原样保留。展开只发生在合图导入路径，不影响画布 / 文件夹拖放。
     */
    public static List<Path> expandDirectories(List<Path> sources) {
        List<Path> expanded = new ArrayList<>();
        if (sources == null) return expanded;
        for (Path raw : sources) {
            if (raw == null) continue;
            Path source = raw.toAbsolutePath().normalize();
            if (!Files.isDirectory(source)) {
                expanded.add(raw);
                continue;
            }
            try (java.util.stream.Stream<Path> walk = Files.walk(source)) {
                walk.filter(Files::isRegularFile).filter(ImageImport::image)
                        .sorted().forEach(expanded::add);
            } catch (IOException ignored) {
            }
        }
        return expanded;
    }

    public static Result importImages(AssetIndex index, List<Path> sources, Path folder) {
        if (index == null) throw new IllegalArgumentException("请先打开项目");
        Path dest = (folder == null ? index.root : folder.toAbsolutePath().normalize());
        if (!dest.startsWith(index.root)) throw new IllegalArgumentException("只能导入到项目资源目录内  " + dest);
        if (!Files.isDirectory(dest)) throw new IllegalArgumentException("目标目录不存在  " + dest);
        Result result = new Result(dest);
        if (sources == null || sources.isEmpty()) return result;
        Set<Path> seen = new HashSet<>();
        for (Path raw : sources) {
            if (raw == null) continue;
            Path source = raw.toAbsolutePath().normalize();
            if (!seen.add(source)) continue;
            String name = source.getFileName() == null ? source.toString() : source.getFileName().toString();
            if (Files.isDirectory(source)) {
                result.skipped.add("文件夹 " + name + "（仅支持图片文件）");
                continue;
            }
            if (!Files.isRegularFile(source)) {
                result.skipped.add("文件不存在 " + name);
                continue;
            }
            if (!image(source)) {
                result.skipped.add("非图片 " + name);
                continue;
            }
            try {
                if (source.startsWith(index.root)) {
                    Path rel = index.root.relativize(source);
                    if (index.generated.contains(rel)) {
                        result.skipped.add("合图生成贴图 " + name);
                        continue;
                    }
                    index.registerImage(source);
                    result.items.add(new Item(source, source, false, true));
                    continue;
                }
                Path target = dest.resolve(name).normalize();
                boolean reused = false;
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    Path relTarget = index.root.relativize(target.toAbsolutePath().normalize());
                    boolean generatedPage = index.generated.contains(relTarget);
                    if (!generatedPage && Files.isRegularFile(target) && sameContent(source, target)) {
                        reused = true;
                    } else {
                        target = uniqueTarget(dest, name);
                    }
                }
                boolean ok = reused || copy(source, target, name, result);
                if (ok) {
                    index.registerImage(target);
                    result.items.add(new Item(source, target, !reused, reused));
                }
            } catch (RuntimeException ex) {
                result.skipped.add(name + " " + ex.getMessage());
            }
        }
        return result;
    }

    private static boolean copy(Path source, Path target, String name, Result result) {
        try {
            Files.copy(source, target);
            return true;
        } catch (IOException ex) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
            }
            result.skipped.add(name + " 复制失败 " + ex.getMessage());
            return false;
        }
    }

    private static boolean sameContent(Path a, Path b) {
        try {
            return Files.mismatch(a, b) == -1L;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    private static Path uniqueTarget(Path folder, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; ; i++) {
            Path candidate = folder.resolve(base + "_" + i + ext);
            if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) return candidate;
        }
    }
}

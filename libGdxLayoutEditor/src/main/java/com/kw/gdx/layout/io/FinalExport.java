package com.kw.gdx.layout.io;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.core.LayoutDocument;


import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import java.nio.charset.StandardCharsets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 完成导出：把项目里的布局 JSON 与它们实际用到的资源复制到交付目录。
 * 普通图片按原相对路径复制；合图（plist / atlas / *.atlas.json）整张图集页一起带走；
 * 位图字体连贴图一起带走。没有被任何布局引用的文件不会出现在输出目录。
 */
public final class FinalExport {
    private FinalExport() { }

    public static final class Result {
        public final int layouts, resources;
        public final List<String> missing = new ArrayList<>();

        public Result(int layouts, int resources, Set<String> missing) {
            this.layouts = layouts;
            this.resources = resources;
            this.missing.addAll(missing);
        }
    }

    /** 预检只读，确认后按同一份清单复制。 */
    public static final class Plan {
        public final Path out;
        public final Map<Path, Path> layouts = new LinkedHashMap<>(), resources = new LinkedHashMap<>();
        public final Set<String> missing = new LinkedHashSet<>();
        public final List<String> repairs = new ArrayList<>();
        private final Map<Path, LayoutDocument> repaired = new LinkedHashMap<>();
        public final Set<String> overwrite = new LinkedHashSet<>();
        public long bytes;

        public Plan(Path out) { this.out = out; }

        LayoutDocument document(Path path) throws IOException {
            LayoutDocument doc = repaired.get(path.toAbsolutePath().normalize());
            return doc != null ? doc : LayoutDocument.read(path);
        }

        private static byte[] encoded(LayoutDocument doc) {
            return (doc.json.prettyPrint(JsonWriter.OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
        }

        private void inspect(Map<Path, Path> files) throws IOException {
            for (Map.Entry<Path, Path> entry : files.entrySet()) {
                Path relative = entry.getValue();
                Path target = target(relative);
                if (Files.exists(target)) overwrite.add(relative.toString());
                LayoutDocument doc = repaired.get(entry.getKey());
                bytes += doc == null ? Files.size(entry.getKey()) : encoded(doc).length;
            }
        }

        Path target(Path relative) throws IOException {
            Path target = out.resolve(relative);
            for (Path p = target; !p.equals(out); p = p.getParent()) {
                if (Files.isSymbolicLink(p) || (Files.exists(p) &&
                        !(p.equals(target) ? Files.isRegularFile(p) : Files.isDirectory(p))))
                    throw new IOException("输出路径冲突    " + p);
            }
            return target;
        }

        private void copy(Map<Path, Path> files) throws IOException {
            for (Map.Entry<Path, Path> entry : files.entrySet()) {
                Path target = target(entry.getValue());
                Files.createDirectories(target.getParent());
                LayoutDocument doc = repaired.get(entry.getKey());
                boolean replace = overwrite.contains(entry.getValue().toString());
                if (doc != null) CsdFormat.writeOutput(encoded(doc), target, replace);
                else if (replace)
                    Files.copy(entry.getKey(), target, StandardCopyOption.REPLACE_EXISTING);
                else Files.copy(entry.getKey(), target);
            }
        }

        public Result write() throws IOException {
            for (LayoutDocument doc : repaired.values())
                if (!java.util.Arrays.equals(doc.source, Files.readAllBytes(doc.file)))
                    throw new IOException("布局已更改，请重新检查后再导出    " + doc.file);
            copy(resources);
            copy(layouts);
            return new Result(layouts.size(), resources.size(), missing);
        }
    }

    public static Result export(AssetIndex index, Path destination) throws IOException {
        return plan(index, destination).write();
    }

    public static Plan plan(AssetIndex index, Path destination) throws IOException {
        List<Path> layouts = new ArrayList<>();
        for (Path relative : index.layouts) layouts.add(index.root.resolve(relative).normalize());
        return plan(layouts, index.root, destination);
    }

    public static Result export(Collection<Path> layouts, Path root, Path destination) throws IOException {
        return plan(layouts, root, destination).write();
    }

    public static Plan plan(Collection<Path> layouts, Path root, Path destination) throws IOException {
        Plan plan = dependencies(layouts, root, destination);
        plan.inspect(plan.resources);
        plan.inspect(plan.layouts);
        return plan;
    }

    static Plan dependencies(Collection<Path> layouts, Path root, Path destination) throws IOException {
        Path base = root.toAbsolutePath().normalize();
        Path out = destination.toAbsolutePath().normalize();
        Path ancestor = out;
        while (ancestor != null && !Files.exists(ancestor)) ancestor = ancestor.getParent();
        if (ancestor == null || !Files.isDirectory(ancestor)) throw new IOException("输出目录不可用    " + out);
        if (out.startsWith(base) || realPath(ancestor).startsWith(realPath(base)))
            throw new IOException("输出目录不能放在项目目录内部    " + out);

        Plan plan = new Plan(out);
        AtlasFallback fallback = new AtlasFallback(base);
        Set<Path> dependencies = new LinkedHashSet<>();
        for (Path layout : layouts) {
            Path rel = relative(base, layout, plan.missing);
            if (rel == null) continue;
            try {
                LayoutDocument doc = LayoutDocument.read(layout);
                Path resourceBase = doc.resourceBase(base);
                if (fallback.repair(doc, plan.repairs)) plan.repaired.put(doc.file, doc);
                Set<Path> refs = new LinkedHashSet<>();
                LayoutDocument.resourcePaths(doc.root.data,
                        item -> refs.add(resourceBase.resolve(item.asString().replace('\\', '/')).normalize()));
                JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
                if (used != null) for (JsonValue item : used)
                    if (!item.asString().isEmpty()) refs.add(resourceBase.resolve(item.asString().replace('\\', '/')).normalize());
                dependencies.addAll(refs);
                plan.layouts.put(layout.toAbsolutePath().normalize(), rel);
            } catch (Exception ex) {
                plan.missing.add(rel + "    读取失败    " + ex.getMessage());
            }
        }
        // 多个布局共享的合图和字体只解析一次。
        for (Path file : dependencies) collect(file, base, plan.resources, plan.missing);
        plan.resources.keySet().removeAll(plan.layouts.keySet());
        return plan;
    }


    private static Path realPath(Path path) throws IOException {
        try {
            return path.toRealPath();
        } catch (java.nio.file.AccessDeniedException denied) {
            // Windows 允许读写自己的临时目录，但可能不允许枚举其父目录。
            return path.toFile().getCanonicalFile().toPath();
        }
    }

    private static void collect(Path candidate, Path base, Map<Path, Path> resources, Set<String> missing) {
        Path file = candidate.toAbsolutePath().normalize();
        if (relative(base, file, missing) == null) return;
        if (!Files.isRegularFile(file)) {
            missing.add(display(base, candidate));
            return;
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (AtlasManifest.isManifest(file)) {
            addFile(file, base, resources, missing);
            try {
                AtlasManifest.Atlas atlas = AtlasManifest.read(file);
                addFile(atlas.plist, base, resources, missing);
                addFile(atlas.page, base, resources, missing);
            } catch (IOException | RuntimeException ex) {
                missing.add(display(base, file) + "    合图清单读取失败    " + ex.getMessage());
                return;
            }
            for (AssetIndex.Art art : regions(file, base, resources, missing)) addFile(art.page, base, resources, missing);
            return;
        }
        if (name.endsWith(".plist") || name.endsWith(".atlas")) {
            addFile(file, base, resources, missing);
            for (AssetIndex.Art art : regions(file, base, resources, missing)) addFile(art.page, base, resources, missing);
            return;
        }
        if (name.endsWith(".fnt")) {
            addFile(file, base, resources, missing);
            try {
                BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData(new FileHandle(file.toFile()), false);
                for (String page : data.getImagePaths()) addFile(resolvePage(file, page), base, resources, missing);
            } catch (RuntimeException ex) {
                missing.add(display(base, file) + "    字体贴图读取失败    " + ex.getMessage());
            }
            return;
        }
        addFile(file, base, resources, missing);
    }

    private static List<AssetIndex.Art> regions(Path file, Path base, Map<Path, Path> resources, Set<String> missing) {
        try {
            return AssetIndex.regions(file);
        } catch (RuntimeException ex) {
            missing.add(display(base, file) + "    合图读取失败    " + ex.getMessage());
            return Collections.emptyList();
        }
    }

    private static Path resolvePage(Path font, String page) {
        Path path = Paths.get(page.replace('\\', '/'));
        return (path.isAbsolute() ? path : font.getParent().resolve(path)).normalize();
    }

    private static void addFile(Path file, Path base, Map<Path, Path> resources, Set<String> missing) {
        Path rel = relative(base, file, missing);
        if (rel == null) return;
        if (!Files.isRegularFile(file)) missing.add(rel.toString());
        else resources.put(file.toAbsolutePath().normalize(), rel);
    }

    private static Path relative(Path base, Path file, Set<String> missing) {
        Path absolute = file.toAbsolutePath().normalize();
        if (!absolute.startsWith(base)) {
            missing.add("资源在项目目录外    " + absolute);
            return null;
        }
        return base.relativize(absolute);
    }

    private static String display(Path base, Path file) {
        try {
            return base.relativize(file.toAbsolutePath().normalize()).toString();
        } catch (Exception ignored) {
            return file.toString();
        }
    }
}

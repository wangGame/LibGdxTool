package com.kw.gdx.layout;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.JsonValue;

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
final class FinalExport {
    private FinalExport() { }

    static final class Result {
        public final int layouts, resources;
        public final List<String> missing = new ArrayList<>();

        Result(int layouts, int resources, Set<String> missing) {
            this.layouts = layouts;
            this.resources = resources;
            this.missing.addAll(missing);
        }
    }

    /** 导出 AssetIndex 中登记的所有布局。 */
    static Result export(AssetIndex index, Path destination) throws IOException {
        List<Path> layouts = new ArrayList<>();
        for (Path relative : index.layouts) layouts.add(index.root.resolve(relative).normalize());
        return export(layouts, index.root, destination);
    }

    /**
     * @param layouts 要导出的布局 JSON
     * @param root    资源根路径，输出目录里保持 Relative to root 的目录结构
     */
    static Result export(Collection<Path> layouts, Path root, Path destination) throws IOException {
        Path base = root.toAbsolutePath().normalize();
        Path out = destination.toAbsolutePath().normalize();
        if (out.startsWith(base))
            throw new IOException("输出目录不能放在项目目录内部    " + out);
        Files.createDirectories(out);

        Map<Path, Path> resources = new LinkedHashMap<>();
        Set<String> missing = new LinkedHashSet<>();
        for (Path layout : layouts) {
            try {
                LayoutDocument doc = LayoutDocument.read(layout);
                Path resourceBase = doc.resourceBase();
                Prefab.walk(doc.root, node -> {
                    for (String key : LayoutDocument.RESOURCE_FIELDS) {
                        JsonValue field = node.data.get(key);
                        if (field == null) continue;
                        String pack = field.getString("Plist", "");
                        String path = field.getString("Path", "");
                        if (!pack.isEmpty()) collect(resourceBase.resolve(pack), base, resources, missing);
                        else if (!path.isEmpty()) collect(resourceBase.resolve(path), base, resources, missing);
                    }
                });
                JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
                if (used != null) for (JsonValue item : used)
                    collect(resourceBase.resolve(item.asString()), base, resources, missing);
            } catch (Exception ex) {
                missing.add(layout.getFileName() + "    读取失败    " + ex.getMessage());
            }
        }

        int written = 0;
        for (Path layout : layouts) {
            Path target = out.resolve(relative(base, layout, missing));
            if (target == null) continue;
            Files.createDirectories(target.getParent());
            Files.copy(layout, target, StandardCopyOption.REPLACE_EXISTING);
            written++;
        }
        for (Map.Entry<Path, Path> item : resources.entrySet()) {
            Path target = out.resolve(item.getValue());
            Files.createDirectories(target.getParent());
            Files.copy(item.getKey(), target, StandardCopyOption.REPLACE_EXISTING);
        }
        return new Result(written, resources.size(), missing);
    }

    private static void collect(Path candidate, Path base, Map<Path, Path> resources, Set<String> missing) {
        Path file = candidate.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            missing.add(display(base, candidate));
            return;
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (AtlasManifest.isManifest(file)) {
            addFile(file, base, resources, missing);
            for (Path output : AtlasManifest.outputs(file)) addFile(output, base, resources, missing);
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
        if (rel != null) resources.put(file.toAbsolutePath().normalize(), rel);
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

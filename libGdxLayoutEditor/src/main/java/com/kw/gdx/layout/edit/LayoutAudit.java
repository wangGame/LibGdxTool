package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.Prefab;


import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 布局静态检查：读取布局 JSON 与 AssetIndex，找出缺失纹理 / 字体、路径非法、尺寸或锚点异常等问题，产出给 AuditReport 展示的报告数据。
 */
public final class LayoutAudit {
    public final Set<String> issues = new LinkedHashSet<>();
    public final Map<String, Integer> names = new LinkedHashMap<>();
    public final Map<Path, Map<String, AssetIndex.Art>> packs = new HashMap<>();
    public final Set<Path> visited = new HashSet<>();
    public final Path base;

    public LayoutAudit(Path base) {
        this.base = base;
    }

    public void check(LayoutDocument doc) {
        Prefab.walk(doc.root, n -> {
            if (!n.name.isEmpty()) names.merge(n.name, 1, Integer::sum);
            for (String key : LayoutDocument.RESOURCE_FIELDS) {
                JsonValue f = n.data.get(key);
                if (f == null) continue;
                String pack = f.getString("Plist", ""), path = f.getString("Path", "");
                if (!pack.isEmpty() || !path.isEmpty())
                    resource(n.toString(), pack.isEmpty() ? path : pack, pack.isEmpty() ? null : path);
            }
        });
        JsonValue used = doc.json.get("Content").get("Content").get("UsedResources");
        if (used != null) {
            for (JsonValue item : used) {
                resource("UsedResources", item.asString(), null);
            }
        }
    }

    private void resource(String node, String name, String region) {
        try {
            Path file = base.resolve(name).normalize();
            boolean fresh = visited.add(file);
            if (!Files.isRegularFile(file)) {
                issues.add(node + "    缺少文件    " + name);
                return;
            }
            String ext = name.toLowerCase(Locale.ROOT);
            if (ext.endsWith(".plist") || ext.endsWith(".atlas")) {
                Map<String, AssetIndex.Art> items = packs.computeIfAbsent(file, p -> {
                    Map<String, AssetIndex.Art> map = new HashMap<>();
                    for (AssetIndex.Art art : AssetIndex.regions(p)) {
                        map.put(art.region, art);
                        if (!Files.isRegularFile(art.page))
                            issues.add(name + "    缺少合图贴图    " + art.page);
                    }
                    return map;
                });
                if (region != null && !items.containsKey(region.replace(".png", "")))
                    issues.add(node + "    缺少子图    " + name + " / " + region);
            } else if (fresh && ext.endsWith(".fnt")) {
                BitmapFont.BitmapFontData font = new BitmapFont.BitmapFontData(new FileHandle(file.toFile()), false);
                for (String page : font.getImagePaths())
                    if (page == null || !Files.isRegularFile(Paths.get(page)))
                        issues.add(name + "    缺少字体贴图    " + page);
            }
        } catch (RuntimeException ex) {
            issues.add(node + "    读取失败    " + name + "    " + ex.getMessage());
        }
    }

    public static final class Sources {
        // Consume comments and strings before looking for a call. Variable names and concatenations are intentionally excluded.
        private static final Pattern TOKEN = Pattern.compile(
                "//[^\\r\\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*+\"|'(?:\\\\.|[^'\\\\])*+'|\\bfindActor\\s*\\(\\s*\"([^\"\\\\]*)\"\\s*\\)");
        public final Map<String, List<String>> hits = new HashMap<>();
        public int files, errors;

        public static Sources read(Path root) throws IOException {
            Sources result = new Sources();
            Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (dir.equals(root)) return FileVisitResult.CONTINUE;
                    String name = dir.getFileName().toString();
                    return name.startsWith(".") || Arrays.asList("build", "out", "target", "assets", "node_modules").contains(name)
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && file.toString().endsWith(".java")) {
                        try {
                            result.scan(root.relativize(file).toString(), new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
                        } catch (IOException e) {
                            result.errors++;
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException ex) {
                    result.errors++;
                    return FileVisitResult.CONTINUE;
                }
            });
            return result;
        }

        public void scan(String file, String code) {
            files++;
            Matcher m = TOKEN.matcher(code);
            int pos = 0, line = 1;
            while (m.find()) if (m.group(1) != null) {
                while (pos < m.start()) if (code.charAt(pos++) == '\n') line++;
                hits.computeIfAbsent(m.group(1), k -> new ArrayList<>()).add(file + "  ·  " + line);
            }
        }

        public List<String> references(String name) {
            return hits.getOrDefault(name, Collections.emptyList());
        }
    }
}

package com.kw.gdx.layout.asset;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 扫描项目资源目录里的 Spine 骨骼动画与 libGDX 粒子文件，供动画预览弹窗选择。
 * 不依赖游戏 Asset 单例，全部按真实文件路径访问。
 */
public final class AnimAssets {
    private AnimAssets() {
    }

    public static final class Sources {
        public final List<Path> spines = new ArrayList<>();
        public final List<Path> particles = new ArrayList<>();
    }

    public static Sources scan(Path root) {
        Sources out = new Sources();
        if (root == null || !Files.isDirectory(root)) return out;
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).forEach(file -> {
                String lower = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (lower.endsWith(".json")) {
                    if (atlasFor(file) != null && looksLikeSpineJson(file)) out.spines.add(file.toAbsolutePath().normalize());
                } else if (lower.endsWith(".skel")) {
                    if (atlasFor(file) != null) out.spines.add(file.toAbsolutePath().normalize());
                } else if (isParticle(file, lower)) {
                    out.particles.add(file.toAbsolutePath().normalize());
                }
            });
        } catch (IOException ignored) {
            // 遍历失败（权限 / 目录被移除）时保留已发现的结果
        }
        Collections.sort(out.spines);
        Collections.sort(out.particles);
        return out;
    }

    /** 骨骼文件对应的贴图集：优先同名 .atlas，其次同目录唯一 .atlas（且目录里只有一个骨骼文件）。 */
    public static Path atlasFor(Path skeleton) {
        if (skeleton == null || skeleton.getFileName() == null) return null;
        String file = skeleton.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        Path sibling = skeleton.resolveSibling(base + ".atlas");
        if (Files.isRegularFile(sibling)) return sibling;
        Path dir = skeleton.getParent();
        if (dir == null) return null;
        List<Path> atlases = new ArrayList<>();
        int skeletons = 0;
        try (Stream<Path> list = Files.list(dir)) {
            for (Path p : (Iterable<Path>) list::iterator) {
                if (!Files.isRegularFile(p) || p.getFileName() == null) continue;
                String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".atlas")) atlases.add(p);
                else if (name.endsWith(".json") || name.endsWith(".skel")) skeletons++;
            }
        } catch (IOException ex) {
            return null;
        }
        return atlases.size() == 1 && skeletons == 1 ? atlases.get(0) : null;
    }

    private static boolean looksLikeSpineJson(Path file) {
        try {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            return text.contains("\"skeleton\"") && text.contains("\"animations\"");
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    /**
     * 粒子文件：扩展名 .p，或即使没有扩展名（如 lizi/1）但首行是 p1 / 第二行是 "- Delay -" 的 libGDX 粒子文本。
     */
    public static boolean isParticle(Path file, String lowerName) {
        String name = lowerName == null ? file.getFileName().toString().toLowerCase(Locale.ROOT) : lowerName;
        for (String skip : new String[]{".png", ".jpg", ".jpeg", ".json", ".atlas", ".plist", ".fnt", ".ttf",
                ".otf", ".skel", ".ogg", ".mp3", ".wav", ".xml", ".html"}) {
            if (name.endsWith(skip)) return false;
        }
        try {
            long size = Files.size(file);
            if (size <= 0 || size > 8L * 1024 * 1024) return false;
            if (name.endsWith(".p")) return true;
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
                String first = reader.readLine();
                if (first != null && "p1".equals(first.trim())) return true;
                String second = reader.readLine();
                return second != null && "- Delay -".equals(second.trim());
            }
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    public static String display(Path root, Path file) {
        if (file == null) return "";
        try {
            if (root != null && file.startsWith(root)) return root.relativize(file).toString().replace('\\', '/');
        } catch (IllegalArgumentException ignored) {
            // 不同盘符时回退完整路径
        }
        return file.toString().replace('\\', '/');
    }
}

package com.kw.gdx.layout;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureAtlas.TextureAtlasData;
import com.ui.plist.PlistAtlas.PlistAtlasData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

final class AssetIndex {
    final Path root;
    final Path layoutRoot;
    final Set<Path> layoutFolders = new TreeSet<>();
    final Map<Path, String> invalidFonts = new HashMap<>();
    //布局
    final List<Path> layouts = new ArrayList<>(), files = new ArrayList<>();
    LayoutAudit.Sources sources;

    AssetIndex(Path directory) throws IOException {
        //normalize 规范化路径，消除 . 和可以消除的 ..
        Path path = directory.toAbsolutePath().normalize();
        root = Files.isDirectory(path.resolve("assets")) ? path.resolve("assets") : path;
        try {
            sources = LayoutAudit.Sources.read(projectRoot());
        } catch (IOException ex) {
            sources = new LayoutAudit.Sources();
            sources.errors++;
        }
        //石佛包含cocos文件夹
        boolean cocos = Files.isDirectory(root.resolve("cocos"));
        layoutRoot = cocos ? root.resolve("cocos") : root;
        //遍历
        try (Stream<Path> paths = Files.walk(root)) {
            paths.forEach(file -> {
                if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS) && file.startsWith(layoutRoot)) {
                    layoutFolders.add(file);
                    return;
                }
//                如果不是普通文件，直接跳过。
                if (!Files.isRegularFile(file)) return;
//                root = D:/MyGame/assets
//                file = D:/MyGame/assets/images/player.png
//                images/player.png
                Path rel = root.relativize(file);
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".fnt")) checkFont(file, rel);
                if (name.endsWith(".json") && (!cocos || rel.startsWith("cocos"))) layouts.add(rel);
                if (name.endsWith(".fnt") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".atlas") || name.endsWith(".plist"))
                    files.add(rel);
            });
        }
        Collections.sort(layouts);
        Collections.sort(files);
    }

    /**
     * 项目内全部可用位图字体，返回相对 base 的路径（'/' 分隔），已排除解析失败的字体。
     * 文档里的字体路径同样相对 base，故按 base 计算才能让"当前字体"与列表项精确匹配。
     */
    List<String> fonts(Path base) {
        List<String> result = new ArrayList<>();
        for (Path rel : files) {
            if (!rel.toString().toLowerCase(Locale.ROOT).endsWith(".fnt")) continue;
            if (invalidFonts.containsKey(rel)) continue;
            String path = (base == null ? rel : base.relativize(root.resolve(rel))).toString().replace('\\', '/');
            if (!result.contains(path)) result.add(path);
        }
        Collections.sort(result);
        return result;
    }

    static List<Art> regions(Path file) {
        List<Art> result = new ArrayList<>();
        FileHandle handle = new FileHandle(file.toFile());
        //获取拓展名
        String ext = handle.extension().toLowerCase(Locale.ROOT);
        if (ext.equals("plist")) {
            PlistAtlasData data = new PlistAtlasData(handle, handle.parent());
            for (PlistAtlasData.Region r : data.getRegions()) {
                result.add(new Art(file, r.page.textureFile.file().toPath(), r.name, r.left, r.top, r.width, r.height, r.rotate));
            }
        } else if (ext.equals("atlas")) {
            TextureAtlasData data = new TextureAtlasData(handle, handle.parent(), false);
            for (TextureAtlasData.Region r : data.getRegions()) {
                result.add(new Art(file, r.page.textureFile.file().toPath(), r.name, r.left, r.top, r.width, r.height, r.rotate));
            }
        } else {
            result.add(new Art(file, file, null, 0, 0, 0, 0, false));
        }
        return result;
    }

    Path projectRoot() {
        return root.endsWith("assets")
                &&
                root.getParent() != null ? root.getParent() : root;
    }

    private void checkFont(Path file, Path relative) {
        try {
            BitmapFont.BitmapFontData data =
                    new BitmapFont.BitmapFontData(new FileHandle(file.toFile()), false);
            for (String page : data.getImagePaths())
                if (page == null || !Files.isRegularFile(Paths.get(page))) {
                    invalidFonts.put(relative, "字体缺少贴图  " + page);
                    break;
                }
        } catch (RuntimeException e) {
            invalidFonts.put(relative, "无法解析字体  " + relative);
        }
    }

    static final class Art {
        final Path file, page;
        final String region;
        final int x, y, w, h;
        final boolean rotate;

        Art(Path file, Path page, String region, int x, int y, int w, int h, boolean rotate) {
            this.file = file;
            this.page = page;
            this.region = region;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.rotate = rotate;
        }

        boolean font() {
            return file.toString().toLowerCase(Locale.ROOT).endsWith(".fnt");
        }

        String title() {
            return region == null ? file.getFileName().toString() : region;
        }
    }
}

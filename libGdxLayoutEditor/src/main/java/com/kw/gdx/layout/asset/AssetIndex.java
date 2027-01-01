package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.edit.LayoutAudit;
import com.kw.gdx.layout.io.SlicedImportFormat;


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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * 项目资源索引：一次扫描项目根目录，登记布局、图片、合图页 / 子图、位图字体与字体失效信息，为资源面板、纹理下拉框和布局检查提供统一查询入口。
 */
public final class AssetIndex {
    public final Path root;
    public final Path layoutRoot;
    public final Set<Path> layoutFolders = new TreeSet<>();
    public final Map<Path, String> invalidFonts = new HashMap<>();
    /** 可编辑合图生成的 plist / png，不作为普通资源展示，也不能当单图再导入。 */
    public final Set<Path> generated = new HashSet<>();
    /** 资源根目录下的全部子目录（相对路径，按 TreeSet 排序），包含还没有图片的空文件夹。 */
    public final Set<Path> folders = new TreeSet<>();
    //布局
    public final List<Path> layouts = new ArrayList<>(), files = new ArrayList<>();
    // 预制体不显示在布局树中，但同样需要跟随项目资源移动。
    final List<Path> prefabs = new ArrayList<>();

    List<Path> resourceDocuments() {
        List<Path> documents = new ArrayList<>(layouts);
        documents.addAll(prefabs);
        return documents;
    }
    private List<Art> textures;
    private Map<Path, List<Art>> packed;
    private final Map<Path, Map<String, Art>> packedFrames = new HashMap<>();
    public LayoutAudit.Sources sources;

    public AssetIndex(Path directory) throws IOException {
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
                if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS) && file.startsWith(layoutRoot))
                    layoutFolders.add(file);
                if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) {
                    if (!file.equals(root)) {
                        Path relDir = root.relativize(file);
                        if (!relDir.startsWith("..")) folders.add(relDir);
                    }
                    return;
                }
//                如果不是普通文件，直接跳过。
                if (!Files.isRegularFile(file)) return;
//                root = D:/MyGame/assets
//                file = D:/MyGame/assets/images/player.png
//                images/player.png
                Path rel = root.relativize(file);
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                boolean manifest = AtlasManifest.isManifest(file);
                if (name.endsWith(".fnt")) checkFont(file, rel);
                if (name.endsWith(".prefab")) prefabs.add(rel);
                // Photoshop 切图脚本产出的 Spine 描述 JSON 只是中间产物，布局列表里只展示可打开的布局。
                boolean slicedSource = name.endsWith(".json") && !name.endsWith(".layout.json")
                        && SlicedImportFormat.isSlicedJson(file);
                if (name.endsWith(".json") && !manifest && !slicedSource
                        && (!cocos || rel.startsWith("cocos"))) layouts.add(rel);
                if (manifest || name.endsWith(".fnt") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".atlas") || name.endsWith(".plist"))
                    files.add(rel);
            });
        }
        // 新建合图文件的输出（.plist / .png）由 manifest 管理，不再重复显示成单图 / 普通合图
        for (Path rel : new ArrayList<>(files)) {
            if (!AtlasManifest.isManifest(rel)) continue;
            for (Path out : AtlasManifest.outputs(root.resolve(rel))) {
                try {
                    Path outRel = root.relativize(out.toAbsolutePath().normalize());
                    if (!outRel.startsWith("..")) generated.add(outRel);
                } catch (IllegalArgumentException ignored) { /* 输出在项目外时不参与过滤 */ }
            }
        }
        if (!generated.isEmpty()) files.removeIf(generated::contains);
        Collections.sort(layouts);
        Collections.sort(files);
    }

    /** 新建 / 修改 .atlas.json 后刷新索引：登记 manifest 本身并清掉纹理缓存。 */
    public void registerAtlas(Path manifest) {
        invalidateTextures();
        Path file = manifest.toAbsolutePath().normalize();
        if (!file.startsWith(root)) return;
        for (Path output : AtlasManifest.outputs(file)) {
            if (!output.startsWith(root)) continue;
            Path relative = root.relativize(output);
            generated.add(relative);
            files.remove(relative);
        }
        Path rel = root.relativize(file);
        if (!files.contains(rel)) {
            files.add(rel);
            Collections.sort(files);
        }
    }

    /** 登记从系统资源管理器导入 / 项目内新增的单图，并清掉纹理选择器缓存。 */
    public void registerImage(Path image) {
        Path file = image.toAbsolutePath().normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) return;
        Path rel = root.relativize(file);
        if (generated.contains(rel)) return;
        if (!files.contains(rel)) {
            files.add(rel);
            Collections.sort(files);
        }
        textures = null;
    }

    /** 新建文件夹后登记：把目录及其上级目录加入索引，让空文件夹也能显示在目录树中。 */
    public void registerFolder(Path folder) {
        if (folder == null) return;
        Path abs = folder.toAbsolutePath().normalize();
        if (!abs.startsWith(root) || abs.equals(root) || !Files.isDirectory(abs)) return;
        for (Path p = abs; p != null && p.startsWith(root) && !p.equals(root); p = p.getParent())
            folders.add(root.relativize(p));
    }

    /** 删除空文件夹后从索引移除该目录及其子目录。 */
    public void unregisterFolder(Path folder) {
        if (folder == null) return;
        Path abs = folder.toAbsolutePath().normalize();
        if (!abs.startsWith(root) || abs.equals(root)) return;
        Path rel = root.relativize(abs);
        folders.removeIf(item -> item.equals(rel) || item.startsWith(rel));
    }

    /** 删除图片 / 字体文件后从索引移除，并清掉纹理与字体缓存。 */
    public void unregisterFile(Path relative) {
        if (relative == null) return;
        files.remove(relative);
        generated.remove(relative);
        invalidFonts.remove(relative);
        textures = null;
    }

    /** 合图内容重新打包后清掉纹理缓存，让纹理选择器读到新的子图。 */
    public void invalidateTextures() {
        textures = null;
        packed = null;
        packedFrames.clear();
    }

    /** 在后台线程对独立索引预读，避免第一次拖入时在 Swing 线程解析整个项目。 */
    public AssetIndex prepareTextures() {
        packedFrames.clear();
        Set<Path> duplicates = new HashSet<>();
        for (Art art : textures()) {
            if (art.region == null) continue;
            Map<String, Art> frames = packedFrames.computeIfAbsent(art.file, key -> new HashMap<>());
            if (frames.put(art.region, art) != null)
                duplicates.add(art.file);
        }
        // 重名的合图交给 packedFrame 原有的严格检查，不能静默选中一张。
        duplicates.forEach(packedFrames::remove);
        try { indexOwners(); }
        catch (IOException | RuntimeException ignored) { /* 实际使用时保留原有的错误提示 */ }
        return this;
    }

    public void useTextures(AssetIndex prepared) {
        invalidateTextures();
        if (!root.equals(prepared.root) || !files.equals(prepared.files)) return;
        textures = prepared.textures;
        packed = prepared.packed;
        packedFrames.putAll(prepared.packedFrames);
    }

    private void indexOwners() throws IOException {
        if (packed == null) {
            Map<Path, List<Art>> next = new HashMap<>();
            for (Path path : files) {
                if (!AtlasManifest.isManifest(path)) continue;
                AtlasManifest.Atlas atlas = AtlasManifest.read(root.resolve(path));
                for (AtlasManifest.Entry item : atlas.entries) {
                    Path single = AtlasManifest.sourceFor(atlas, item);
                    next.computeIfAbsent(single, k -> new ArrayList<>()).add(
                            new Art(atlas.plist, atlas.page, item.region, 0, 0, 0, 0, false));
                }
            }
            packed = next;
        }
    }

    /** 仅信任编辑器清单中的源路径。旧工程可能有多个所有者，由 UI 让用户明确选择。 */
    public List<Art> packedVersions(Art source) throws IOException {
        if (source == null || source.region != null || !source.texture()) return Collections.emptyList();
        indexOwners();
        return packed.getOrDefault(source.file.toAbsolutePath().normalize(), Collections.emptyList());
    }

    /** 选定归属后再解析该合图。连续拖入同一合图里的图片时复用实际子图和尺寸。 */
    public Art packedFrame(Art owner) throws IOException {
        if (!owner.file.startsWith(root) || !owner.page.startsWith(root))
            throw new IOException("合图不在当前资源目录内  " + owner.file);
        if (!Files.isRegularFile(owner.page) || !Files.isRegularFile(owner.file))
            throw new IOException("缺少合图或贴图  " + owner.file);
        Map<String, Art> frames = packedFrames.get(owner.file);
        if (frames == null) {
            frames = new HashMap<>();
            for (Art frame : regions(owner.file)) {
                if (frames.put(frame.region, frame) != null) throw new IOException("重复子图  " + frame.region);
            }
            packedFrames.put(owner.file, frames);
        }
        Art frame = frames.get(owner.region);
        if (frame == null) throw new IOException("合图缺少子图  " + owner.region);
        if (!owner.page.equals(frame.page.toAbsolutePath().normalize()))
            throw new IOException("合图贴图与清单不一致  " + owner.file);
        return frame;
    }

    /**
     * 项目内全部可用位图字体，返回相对 base 的路径（'/' 分隔），已排除解析失败的字体。
     * 文档里的字体路径同样相对 base，故按 base 计算才能让"当前字体"与列表项精确匹配。
     */
    public List<String> fonts(Path base) {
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

    /**
     * 项目内全部可替换纹理：单图文件（png / jpg）与合图子图（atlas / plist 区域）。
     * 合图解析失败（例如非合图的 plist）时跳过该项，不影响其他资源。
     */
    public List<Art> textures() {
        if (textures != null) return textures;
        return textures = collectTextures(root, files);
    }

    public static List<Art> collectTextures(Path root, List<Path> files) {
        List<Art> result = new ArrayList<>();
        for (Path rel : files) {
            String lower = rel.toString().toLowerCase(Locale.ROOT);
            Path abs = root.resolve(rel);
            if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                result.add(new Art(abs, abs, null, 0, 0, 0, 0, false));
            } else if (lower.endsWith(".atlas") || lower.endsWith(".plist") || AtlasManifest.isManifest(rel)) {
                try {
                    for (Art art : regions(abs))
                        if (art.region != null && art.page != null) result.add(art);
                } catch (RuntimeException ignored) { /* 非合图 plist 或无法解析的合图跳过 */ }
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 资源相对 base 的路径（'/' 分隔）；不在 base 下时自然得到 ../ 或回退为绝对路径。 */
    public static String relative(Path base, Path file) {
        if (file == null) return "";
        Path abs = file.toAbsolutePath().normalize();
        if (base == null) return abs.toString().replace('\\', '/');
        try {
            return base.toAbsolutePath().normalize().relativize(abs).toString().replace('\\', '/');
        } catch (IllegalArgumentException ex) {
            return abs.toString().replace('\\', '/');
        }
    }

    /** 把文档里的相对路径规范成 '/' 分隔并去掉前导 ./ 。 */
    public static String normalizePath(String raw) {
        if (raw == null) return "";
        String path = raw.trim().replace('\\', '/');
        while (path.startsWith("./")) path = path.substring(2);
        return path;
    }

    /**
     * 判断资源是否与图片节点的 FileData 当前纹理一致。
     * 单图比对 Path；合图子图比对 Plist 与去掉 .png 的 Path（与加载器取区域名的规则一致）。
     */
    public static boolean matchesTexture(Art art, String path, String plist, Path base) {
        if (art == null) return false;
        String currentPath = normalizePath(path);
        String currentPlist = normalizePath(plist);
        if (art.region == null) {
            return currentPlist.isEmpty() && currentPath.equals(relative(base, art.file));
        }
        return relative(base, art.file).equals(currentPlist)
                && currentPath.replaceFirst("(?i)\\.png$", "").equals(art.region);
    }

    /** 下拉列表中的简短显示名，例如 bg.png 或 btn_ok · ui.atlas。 */
    public static String textureName(Art art, Path base) {
        if (art == null) return "";
        String rel = relative(base, art.file);
        String name = rel.substring(Math.max(rel.lastIndexOf('/'), rel.lastIndexOf('\\')) + 1);
        return art.region == null ? name : art.region + "  ·  " + name;
    }

    /** 悬停提示：完整相对路径或 合图 / 子图。 */
    public static String textureTooltip(Art art, Path base) {
        if (art == null) return "";
        String rel = relative(base, art.file);
        return art.region == null ? rel : rel + "  /  " + art.region;
    }

    public static List<Art> regions(Path file) {
        if (AtlasManifest.isManifest(file)) {
            Path plist = AtlasManifest.atlasPath(file);
            return Files.isRegularFile(plist) ? regions(plist) : new ArrayList<>();
        }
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

    public Path projectRoot() {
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

    public static final class Art {
        public final Path file, page;
        public final String region;
        public final int x, y, w, h;
        public final boolean rotate;

        public Art(Path file, Path page, String region, int x, int y, int w, int h, boolean rotate) {
            this.file = file;
            this.page = page;
            this.region = region;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.rotate = rotate;
        }

        public boolean font() {
            return file.toString().toLowerCase(Locale.ROOT).endsWith(".fnt");
        }

        /** 可替换纹理：合图子图，或独立的 png / jpg 图片。 */
        public boolean texture() {
            if (font()) return false;
            if (region != null) return true;
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
        }

        public String title() {
            return region == null ? file.getFileName().toString() : region;
        }
    }
}

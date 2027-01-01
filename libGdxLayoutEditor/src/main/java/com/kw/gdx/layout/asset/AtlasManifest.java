package com.kw.gdx.layout.asset;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;

/**
 * 可编辑合图文件（*.atlas.json）：记录参与合图的单图与子图名，负责生成 CocosStudio 兼容的
 * .plist + .png。已有 .plist / .atlas 合图保持只读，不会被这里修改。
 */
public final class AtlasManifest {
    public static final String EXT = ".atlas.json";
    public static final int PADDING = 2;
    public static final int MAX_SIZE = 4096;

    private AtlasManifest() {
    }

    public static final class Entry {
        public final String source, region;

        public Entry(String source, String region) {
            this.source = source;
            this.region = region;
        }
    }

    public static final class Atlas {
        public final Path file, plist, page;
        public final List<Entry> entries;

        public Atlas(Path file, Path plist, Path page, List<Entry> entries) {
            this.file = file;
            this.plist = plist;
            this.page = page;
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        }
    }

    public static final class AddResult {
        public final Atlas atlas;
        public final Entry entry;
        public final boolean added;
        public final int width, height;

        public AddResult(Atlas atlas, Entry entry, boolean added, int width, int height) {
            this.atlas = atlas;
            this.entry = entry;
            this.added = added;
            this.width = width;
            this.height = height;
        }
    }

    /** 从合图移除子图的结果：removed 为被移除的条目，atlas 为重新打包后的合图。 */
    public static final class RemoveResult {
        public final Atlas atlas;
        public final Entry removed;
        public final int width, height;

        public RemoveResult(Atlas atlas, Entry removed, int width, int height) {
            this.atlas = atlas;
            this.removed = removed;
            this.width = width;
            this.height = height;
        }
    }

    private static final class Packed {
        public final byte[] page, plist;
        public final int width, height;

        public Packed(byte[] page, byte[] plist, int width, int height) {
            this.page = page;
            this.plist = plist;
            this.width = width;
            this.height = height;
        }
    }

    private static final class Placed {
        public final Entry entry;
        public final BufferedImage image;
        public int x = -1, y = -1;

        public Placed(Entry entry, BufferedImage image) {
            this.entry = entry;
            this.image = image;
        }
    }

    private static final class Frame {
        public final String region;
        public final int x, y, w, h;

        public Frame(String region, int x, int y, int w, int h) {
            this.region = region;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    public static boolean isManifest(Path path) {
        return path != null && path.getFileName() != null
                && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(EXT);
    }

    private static Path abs(Path path) {
        return path.toAbsolutePath().normalize();
    }

    private static String baseName(Path manifest) {
        String name = manifest.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(EXT))
            return name.substring(0, name.length() - EXT.length());
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String relative(Path directory, Path file) {
        return directory.toAbsolutePath().normalize().relativize(abs(file)).toString().replace('\\', '/');
    }

    private static Path resolve(Path directory, String name) {
        return directory.resolve(name.replace('/', java.io.File.separatorChar)).normalize();
    }

    /** 合图名称校验：返回新建的 .atlas.json 路径；同名 manifest / plist / png 已存在时拒绝。 */
    public static Path destination(Path folder, String input) throws IOException {
        Path dir = abs(folder);
        String name = input == null ? "" : input.trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(EXT))
            name = name.substring(0, name.length() - EXT.length()).trim();
        if (name.isEmpty() || name.endsWith(".") || name.matches(".*[\\\\/:*?\"<>|].*"))
            throw new IOException("请输入有效合图名称，不要包含路径或特殊字符");
        Path target = dir.resolve(name + EXT).normalize();
        if (!dir.equals(target.getParent()))
            throw new IOException("请选择当前目录下的合图名称");
        Path plist = target.resolveSibling(name + ".plist");
        Path page = target.resolveSibling(name + ".png");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                || Files.exists(plist, LinkOption.NOFOLLOW_LINKS)
                || Files.exists(page, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("已有同名合图文件、plist 或 png，请换一个名称");
        return target;
    }

    public static Atlas read(Path file) throws IOException {
        Path manifest = abs(file);
        if (!Files.isRegularFile(manifest)) throw new IOException("合图文件不存在  " + manifest);
        return parse(manifest, Files.readAllBytes(manifest));
    }

    static Atlas forUpdate(Path file, ResourceWrites writes) throws IOException {
        Path manifest = abs(file);
        byte[] bytes = writes.watch(manifest);
        if (bytes == null) throw new IOException("合图文件不存在  " + file);
        Atlas atlas = parse(manifest, bytes);
        String stem = baseName(manifest);
        if (!isManifest(manifest) || !atlas.plist.equals(manifest.resolveSibling(stem + ".plist"))
                || !atlas.page.equals(manifest.resolveSibling(stem + ".png")))
            throw new IOException("合图输出必须是同目录下的同名 plist 和 png  " + manifest);
        writes.watch(atlas.page);
        writes.watch(atlas.plist);
        return atlas;
    }

    private static Atlas parse(Path manifest, byte[] bytes) throws IOException {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        JsonValue json;
        try {
            json = new JsonReader().parse(text);
        } catch (RuntimeException ex) {
            throw new IOException("合图文件格式错误  " + ex.getMessage(), ex);
        }
        if (json == null || !json.isObject()) throw new IOException("合图文件格式错误  " + manifest.getFileName());
        Path dir = manifest.getParent();
        String base = baseName(manifest);
        String atlasName = json.getString("Atlas", base + ".plist");
        String pageName = json.getString("Page", base + ".png");
        if (atlasName == null || atlasName.trim().isEmpty()) atlasName = base + ".plist";
        if (pageName == null || pageName.trim().isEmpty()) pageName = base + ".png";
        Path plist = resolve(dir, atlasName);
        Path page = resolve(dir, pageName);
        List<Entry> entries = new ArrayList<>();
        JsonValue images = json.get("Images");
        if (images != null) {
            if (!images.isArray()) throw new IOException("合图文件 Images 应为数组");
            for (JsonValue item : images) {
                String source, region;
                if (item.isObject()) {
                    source = item.getString("Source", "");
                    region = item.getString("Region", "");
                } else {
                    source = item.asString();
                    region = "";
                }
                if (source == null || source.trim().isEmpty() || region == null || region.trim().isEmpty())
                    throw new IOException("合图条目缺少 Source 或 Region");
                entries.add(new Entry(source.replace('\\', '/'), region));
            }
        }
        return new Atlas(manifest, plist, page, entries);
    }

    /** 兼容 AssetIndex 等只需要输出路径的调用；解析失败时按同名规则回退。 */
    public static Path[] outputs(Path file) {
        Path manifest = abs(file);
        String base = baseName(manifest);
        try {
            Atlas atlas = read(manifest);
            return new Path[]{atlas.plist, atlas.page};
        } catch (IOException | RuntimeException ex) {
            return new Path[]{manifest.resolveSibling(base + ".plist"), manifest.resolveSibling(base + ".png")};
        }
    }

    public static Path atlasPath(Path file) {
        return outputs(file)[0];
    }

    public static Path sourceFor(Atlas atlas, Entry entry) {
        return resolve(atlas.file.getParent(), entry.source);
    }

    /** 新建空白合图：data 文件 + 空 frames 的 plist + 透明 2×2 贴图。 */
    public static Atlas create(Path file) throws IOException {
        Path manifest = abs(file);
        if (!isManifest(manifest)) throw new IOException("合图文件必须以 " + EXT + " 结尾");
        Path dir = manifest.getParent();
        if (dir == null || !Files.isDirectory(dir)) throw new IOException("合图目录不存在  " + dir);
        String base = baseName(manifest);
        Path plist = manifest.resolveSibling(base + ".plist");
        Path page = manifest.resolveSibling(base + ".png");
        if (Files.exists(manifest, LinkOption.NOFOLLOW_LINKS)
                || Files.exists(plist, LinkOption.NOFOLLOW_LINKS)
                || Files.exists(page, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("已有同名合图文件、plist 或 png，请换一个名称");
        byte[] pageBytes = png(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB));
        byte[] plistBytes = plistXml(plist.getParent(), page, 2, 2, Collections.emptyList())
                .getBytes(StandardCharsets.UTF_8);
        List<Entry> none = Collections.emptyList();
        byte[] manifestBytes = manifestBytes(base + ".plist", base + ".png", none);
        boolean pageWritten = false, plistWritten = false;
        try {
            writeAtomic(page, pageBytes);
            pageWritten = true;
            writeAtomic(plist, plistBytes);
            plistWritten = true;
            writeAtomic(manifest, manifestBytes);
            return new Atlas(manifest, plist, page, none);
        } catch (IOException ex) {
            if (plistWritten) Files.deleteIfExists(plist);
            if (pageWritten) Files.deleteIfExists(page);
            throw ex;
        }
    }

    /**
     * 把一张单图加入合图并重新打包。已在合图中时不改写文件（added=false）。
     * 单图原文件保留，便于撤销 / 其他布局继续使用。
     */
    public static AddResult add(Path manifestFile, Path sourceFile, Path assetRoot) throws IOException {
        return addAll(manifestFile, Collections.singletonList(sourceFile), assetRoot).get(0);
    }

    public static final class Conflict extends IOException {
        Conflict(Path source, Path owner) {
            super("图片 " + source + " 已加入 " + owner + "。如需放入另一张合图，请先复制原图并改名，或先从原合图移除。本批未写入。");
        }
    }

    /** 单次拖入的图片先全部检查，再统一打包；已有条目保留原子图名。 */
    public static List<AddResult> addAll(Path manifestFile, List<Path> sources, Path assetRoot) throws IOException {
        ResourceWrites writes = new ResourceWrites();
        Atlas atlas = forUpdate(manifestFile, writes);
        Path manifest = atlas.file;
        Path root = assetRoot == null ? manifest.getParent() : abs(assetRoot);
        List<Entry> next = new ArrayList<>(atlas.entries);
        Map<Path, Entry> known = new HashMap<>();
        Set<String> used = new HashSet<>();
        for (Entry entry : atlas.entries) {
            known.put(sourceFor(atlas, entry), entry);
            used.add(entry.region);
        }
        List<Entry> requested = new ArrayList<>();
        Set<Entry> added = new HashSet<>();
        for (Path file : sources) {
            Path source = abs(file);
            if (!Files.isRegularFile(source)) throw new IOException("单图不存在  " + source);
            String lower = source.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")))
                throw new IOException("只能把单图（png / jpg）合入合图  " + source.getFileName());
            if (source.equals(atlas.page)) throw new IOException("不能把合图贴图加入自身");
            Entry entry = known.get(source);
            if (entry == null) {
                String stem = regionName(root, source), region = stem;
                for (int n = 2; !used.add(region); n++) region = stem + "_" + n;
                entry = new Entry(relative(manifest.getParent(), source), region);
                next.add(entry);
                added.add(entry);
                known.put(source, entry);
            }
            requested.add(entry);
        }
        int width = 0, height = 0;
        if (!added.isEmpty()) {
            // 写入前以磁盘清单为准，避免旧索引或异步刷新漏检。旧项目已有的重复仅提示，不修改归属。
            Set<Path> incoming = new HashSet<>();
            for (Entry entry : added) incoming.add(sourceFor(atlas, entry));
            try (java.util.stream.Stream<Path> files = Files.walk(root)) {
                java.util.Iterator<Path> manifests = files.filter(AtlasManifest::isManifest)
                        .filter(Files::isRegularFile).iterator();
                while (manifests.hasNext()) {
                    Path other = manifests.next();
                    if (other.equals(manifest)) continue;
                    Atlas owner = read(other);
                    for (Entry item : owner.entries) {
                        Path file = sourceFor(owner, item);
                        if (incoming.contains(file)) throw new Conflict(root.relativize(file), root.relativize(other));
                    }
                }
            }
            Packed packed = pack(manifest, atlas, next);
            byte[] manifestBytes = manifestBytes(relative(manifest.getParent(), atlas.plist),
                    relative(manifest.getParent(), atlas.page), next);
            writes.replace(atlas.page, packed.page);
            writes.replace(atlas.plist, packed.plist);
            writes.replace(manifest, manifestBytes);
            writes.commit();
            atlas = new Atlas(manifest, atlas.plist, atlas.page, next);
            width = packed.width;
            height = packed.height;
        }
        List<AddResult> result = new ArrayList<>();
        for (Entry entry : requested) result.add(new AddResult(atlas, entry, added.remove(entry), width, height));
        return result;
    }

    /**
     * 从可编辑合图移除一个子图并重新打包其它子图。来源单图文件保留不删；
     * 移除最后一张后合图回到空白状态（2×2 透明贴图、空 frames），之后仍可继续合入单图。
     * 移除失败（例如剩余条目的来源单图缺失）时不改写任何文件。
     */
    public static RemoveResult remove(Path manifestFile, String region) throws IOException {
        ResourceWrites writes = new ResourceWrites();
        RemoveResult result = prepareRemoval(forUpdate(manifestFile, writes), region, writes);
        writes.commit();
        return result;
    }

    static RemoveResult prepareRemoval(Atlas atlas, String region, ResourceWrites writes) throws IOException {
        if (region == null || region.isEmpty()) throw new IOException("请指定要移除的子图");
        Entry target = null;
        List<Entry> next = new ArrayList<>();
        for (Entry entry : atlas.entries) {
            if (entry.region.equals(region)) {
                if (target == null) {
                    target = entry;
                    continue;
                }
            }
            next.add(entry);
        }
        if (target == null) throw new IOException("合图中没有子图  " + region);
        Path manifest = atlas.file;
        Packed packed = pack(manifest, atlas, next);
        byte[] manifestBytes = manifestBytes(relative(manifest.getParent(), atlas.plist),
                relative(manifest.getParent(), atlas.page), next);
        writes.replace(atlas.page, packed.page);
        writes.replace(atlas.plist, packed.plist);
        writes.replace(manifest, manifestBytes);
        return new RemoveResult(new Atlas(manifest, atlas.plist, atlas.page, next), target,
                packed.width, packed.height);
    }

    private static String regionName(Path root, Path source) {
        Path base = source.startsWith(root) ? root : source.getParent();
        String name = base.relativize(source).toString().replace('\\', '/');
        int slash = name.lastIndexOf('/');
        int dot = name.lastIndexOf('.');
        if (dot > slash) name = name.substring(0, dot);
        if (name.isEmpty()) name = source.getFileName().toString();
        return name;
    }

    private static byte[] manifestBytes(String atlasName, String pageName, List<Entry> entries) {
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Version", new JsonValue(1));
        root.addChild("Atlas", new JsonValue(atlasName));
        root.addChild("Page", new JsonValue(pageName));
        JsonValue images = new JsonValue(JsonValue.ValueType.array);
        for (Entry entry : entries) {
            JsonValue item = new JsonValue(JsonValue.ValueType.object);
            item.addChild("Source", new JsonValue(entry.source));
            item.addChild("Region", new JsonValue(entry.region));
            images.addChild(item);
        }
        root.addChild("Images", images);
        return (root.prettyPrint(OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    static void writeAtomic(Path target, byte[] bytes) throws IOException {
        Path dir = target.getParent();
        if (dir == null || !Files.isDirectory(dir)) throw new IOException("输出目录不存在  " + dir);
        Path tmp = Files.createTempFile(dir, ".atlas-", ".tmp");
        try {
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) throw new IOException("当前环境无法写出 PNG");
        return out.toByteArray();
    }

    private static Packed pack(Path manifest, Atlas atlas, List<Entry> entries) throws IOException {
        if (entries.isEmpty()) {
            byte[] page = png(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB));
            byte[] plist = plistXml(atlas.plist.getParent(), atlas.page, 2, 2, Collections.emptyList())
                    .getBytes(StandardCharsets.UTF_8);
            return new Packed(page, plist, 2, 2);
        }
        List<Placed> placed = new ArrayList<>();
        for (Entry entry : entries) {
            Path source = sourceFor(atlas, entry);
            if (!Files.isRegularFile(source)) throw new IOException("合图缺少单图  " + entry.source);
            BufferedImage image;
            try {
                image = ImageIO.read(source.toFile());
            } catch (IOException ex) {
                throw new IOException("无法读取单图  " + source.getFileName() + "：" + ex.getMessage(), ex);
            }
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0)
                throw new IOException("无法解析单图  " + source.getFileName());
            if (image.getWidth() + PADDING * 2 > MAX_SIZE || image.getHeight() + PADDING * 2 > MAX_SIZE)
                throw new IOException("单图超过合图最大尺寸 " + MAX_SIZE + "  " + source.getFileName());
            placed.add(new Placed(entry, image));
        }
        placed.sort((a, b) -> {
            int c = Integer.compare(b.image.getHeight(), a.image.getHeight());
            return c != 0 ? c : Integer.compare(b.image.getWidth(), a.image.getWidth());
        });
        int size = 32;
        boolean fit = false;
        while (size <= MAX_SIZE) {
            for (Placed p : placed) {
                p.x = -1;
                p.y = -1;
            }
            if (layout(placed, size)) {
                fit = true;
                break;
            }
            size *= 2;
        }
        if (!fit)
            throw new IOException("单图太多或太大，无法放入 " + MAX_SIZE + " × " + MAX_SIZE + " 合图，可减少单图后再试");
        BufferedImage sheet = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        try {
            // 合图区域不重叠，直接复制像素，避免 SrcOver 对半透明边缘做乘除取整。
            g.setComposite(java.awt.AlphaComposite.Src);
            for (Placed p : placed) g.drawImage(p.image, p.x, p.y, null);
        } finally {
            g.dispose();
        }
        List<Frame> frames = new ArrayList<>();
        for (Placed p : placed)
            frames.add(new Frame(p.entry.region, p.x, p.y, p.image.getWidth(), p.image.getHeight()));
        byte[] plist = plistXml(atlas.plist.getParent(), atlas.page, size, size, frames)
                .getBytes(StandardCharsets.UTF_8);
        return new Packed(png(sheet), plist, size, size);
    }

    private static boolean layout(List<Placed> images, int size) {
        int x = PADDING, y = PADDING, rowHeight = 0;
        for (Placed p : images) {
            int w = p.image.getWidth(), h = p.image.getHeight();
            if (w + PADDING * 2 > size || h + PADDING * 2 > size) return false;
            if (x + w + PADDING > size) {
                x = PADDING;
                y += rowHeight + PADDING;
                rowHeight = 0;
            }
            if (y + h + PADDING > size) return false;
            p.x = x;
            p.y = y;
            x += w + PADDING;
            rowHeight = Math.max(rowHeight, h);
        }
        return true;
    }

    /** CocosStudio / PlistAtlas 解析器要求的固定字段顺序，不要调整。 */
    private static String plistXml(Path plistDirectory, Path page, int width, int height, List<Frame> frames) {
        String pageName = relative(plistDirectory, page);
        StringBuilder out = new StringBuilder(512 + frames.size() * 300);
        out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        out.append("<!DOCTYPE plist PUBLIC \"-//Apple Computer//DTD PLIST 1.0//EN\" ")
                .append("\"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n");
        out.append("<plist version=\"1.0\">\n<dict>\n");
        out.append("\t<key>frames</key>\n\t<dict>\n");
        for (Frame f : frames) {
            out.append("\t\t<key>").append(xml(f.region + ".png")).append("</key>\n");
            out.append("\t\t<dict>\n");
            out.append("\t\t\t<key>frame</key>\n");
            out.append("\t\t\t<string>{{").append(f.x).append(',').append(f.y).append("},{")
                    .append(f.w).append(',').append(f.h).append("}}</string>\n");
            out.append("\t\t\t<key>offset</key>\n\t\t\t<string>{0,0}</string>\n");
            out.append("\t\t\t<key>rotated</key>\n\t\t\t<false />\n");
            out.append("\t\t\t<key>sourceSize</key>\n\t\t\t<string>{").append(f.w).append(',').append(f.h)
                    .append("}</string>\n");
            out.append("\t\t</dict>\n");
        }
        out.append("\t</dict>\n");
        out.append("\t<key>metadata</key>\n\t<dict>\n");
        out.append("\t\t<key>format</key>\n\t\t<integer>2</integer>\n");
        out.append("\t\t<key>textureFileName</key>\n\t\t<string>").append(xml(pageName)).append("</string>\n");
        out.append("\t\t<key>realTextureFileName</key>\n\t\t<string>").append(xml(pageName)).append("</string>\n");
        out.append("\t\t<key>size</key>\n\t\t<string>{").append(width).append(',').append(height)
                .append("}</string>\n");
        out.append("\t</dict>\n");
        out.append("\t<key>texture</key>\n\t<dict>\n");
        out.append("\t\t<key>width</key>\n\t\t<integer>").append(width).append("</integer>\n");
        out.append("\t\t<key>height</key>\n\t\t<integer>").append(height).append("</integer>\n");
        out.append("\t</dict>\n");
        out.append("</dict>\n</plist>\n");
        return out.toString();
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

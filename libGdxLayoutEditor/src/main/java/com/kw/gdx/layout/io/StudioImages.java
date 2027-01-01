package com.kw.gdx.layout.io;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.core.LayoutDocument;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** CSD 只使用单图，合图的编辑信息单独保存到 Studio 3.10 的 .csi。 */
final class StudioImages {
    private final Path root;
    private final Map<Path, Pack> packs = new LinkedHashMap<>();
    private final Set<Path> descriptors = new HashSet<>();
    private final Set<Path> individual = new HashSet<>();

    StudioImages(Path root) { this.root = root; }

    private static final class Pack {
        final Map<String, Path> singles = new LinkedHashMap<>();
        final Map<Path, AssetIndex.Art> extracted = new LinkedHashMap<>();
        final Set<Path> pages = new HashSet<>();
        Path csi;
        int size = 1024;

        Path find(String key) throws IOException {
            Path exact = singles.get(key);
            if (exact != null) return exact;
            // 早期布局只存文件名，只有唯一匹配时才能恢复。
            Path match = null;
            for (Map.Entry<String, Path> entry : singles.entrySet()) {
                if (!entry.getKey().endsWith("/" + key)) continue;
                if (match != null) throw new IOException("子图名不唯一  " + key);
                match = entry.getValue();
            }
            if (match == null) throw new IOException("找不到合图子图  " + key);
            return match;
        }
    }

    private Pack pack(Path file) throws IOException {
        Path atlas = AtlasManifest.isManifest(file) ? AtlasManifest.atlasPath(file) : file;
        Pack cached = packs.get(atlas);
        if (cached != null) return cached;
        String stem = atlas.getFileName().toString().replaceFirst("(?i)[.](plist|atlas)$", "");
        Path manifest = AtlasManifest.isManifest(file) ? file : atlas.resolveSibling(stem + ".atlas.json");
        Pack p = new Pack();
        p.csi = atlas.resolveSibling(stem + ".csi");
        descriptors.add(atlas);
        if (Files.isRegularFile(manifest) && AtlasManifest.atlasPath(manifest).equals(atlas)) {
            AtlasManifest.Atlas a = AtlasManifest.read(manifest);
            descriptors.add(manifest);
            p.pages.add(a.page);
            for (AtlasManifest.Entry entry : a.entries) {
                Path single = AtlasManifest.sourceFor(a, entry);
                if (Files.isRegularFile(single)) p.singles.put(entry.region, single);
            }
        }
        if (Files.isRegularFile(atlas)) {
            for (AssetIndex.Art art : AssetIndex.regions(atlas)) {
                p.pages.add(art.page.toAbsolutePath().normalize());
                if (p.singles.containsKey(art.region)) continue;
                // 外部合图没有源图清单，按合图隔离同名子图，禁止相对路径越界。
                Path dir = atlas.resolveSibling(stem + "_images");
                Path single = dir.resolve(art.region.replace('\\', '/') + ".png").normalize();
                if (!single.startsWith(dir) || Files.exists(single) || p.extracted.put(single, art) != null)
                    throw new IOException("子图输出路径冲突  " + single);
                p.singles.put(art.region, single);
            }
            for (Path page : p.pages) {
                java.awt.Dimension pixels = StudioGeometry.imageSize(page);
                if (pixels != null) p.size = Math.max(p.size, Math.max(pixels.width, pixels.height));
            }
        }
        packs.put(atlas, p);
        return p;
    }

    void single(JsonValue node) throws IOException {
        for (String key : LayoutDocument.RESOURCE_FIELDS) {
            JsonValue ref = node.get(key);
            if (ref == null || !ref.isObject()) continue;
            String plist = ref.getString("Plist", "").replace('\\', '/');
            String raw = ref.getString("Path", "").replace('\\', '/');
            if (plist.isEmpty()) {
                if ("MarkedSubImage".equals(ref.getString("Type", "")) || "PlistSubImage".equals(ref.getString("Type", "")))
                    ref.get("Type").set("Normal");
                if (root != null && !raw.isEmpty()) individual.add(root.resolve(raw).normalize());
                continue;
            }
            if (root != null) {
                Path atlas = root.resolve(plist).normalize();
                if (Files.isRegularFile(atlas)) {
                    Path source = pack(atlas).find(raw.replaceFirst("(?i)\\.png$", ""));
                    raw = AssetIndex.relative(root, source);
                } else if (!Files.isRegularFile(root.resolve(raw).normalize())) {
                    throw new IOException("缺少合图和单图  " + raw);
                }
                individual.add(root.resolve(raw).normalize());
            }
            ref.remove("Path");
            ref.remove("Type");
            ref.remove("Plist");
            ref.addChild("Path", new JsonValue(raw));
            ref.addChild("Type", new JsonValue("Normal"));
            ref.addChild("Plist", new JsonValue(""));
        }
    }

    void export(FinalExport.Plan plan, boolean replace, CsdFormat.ExportResult result) throws IOException {
        for (Path file : new ArrayList<>(plan.resources.keySet()))
            if (ResourceTree.pack(file)) pack(file);
        for (Path file : descriptors) plan.resources.remove(file);
        for (Pack p : packs.values()) {
            for (Path file : p.pages) if (!individual.contains(file)) plan.resources.remove(file);
            if (p.singles.isEmpty()) continue;
            Set<Path> images = new LinkedHashSet<>(p.singles.values());
            for (Path image : images) {
                if (!image.startsWith(root) || !image.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*[.](png|jpe?g|bmp|webp)"))
                    throw new IOException("无效合图源图  " + image);
                if (p.extracted.containsKey(image)) continue;
                if (!image.toRealPath().startsWith(root.toRealPath())) throw new IOException("源图超出项目目录  " + image);
                plan.resources.put(image, root.relativize(image));
            }
            Map<Path, BufferedImage> sheets = new HashMap<>();
            for (Map.Entry<Path, AssetIndex.Art> item : p.extracted.entrySet()) {
                Path dest = target(plan, item.getKey(), replace, result);
                if (dest == null) continue;
                AssetIndex.Art art = item.getValue();
                if (!art.page.toRealPath().startsWith(root.toRealPath())) throw new IOException("贴图在项目之外  " + art.page);
                BufferedImage sheet = sheets.get(art.page);
                if (sheet == null) {
                    sheet = ImageIO.read(art.page.toFile());
                    if (sheet == null) throw new IOException("无法读取贴图  " + art.page);
                    sheets.put(art.page, sheet);
                }
                java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
                if (!ImageIO.write(extract(sheet, art), "png", png)) throw new IOException("写入 PNG 失败  " + dest);
                CsdFormat.writeResource(png.toByteArray(), dest, replace, result);
            }
            Path dest = target(plan, p.csi, replace, result);
            if (dest != null) {
                CsdFormat.writeResource(csi(p, images).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        dest, replace, result);
            }
        }
    }

    private Path target(FinalExport.Plan plan, Path path, boolean replace, CsdFormat.ExportResult result) throws IOException {
        if (!path.startsWith(root)) throw new IOException("输出路径超出资源目录  " + path);
        Path dest = plan.target(root.relativize(path));
        if (Files.exists(dest) && !replace) { result.skippedResources++; return null; }
        Files.createDirectories(dest.getParent());
        return dest;
    }

    private static BufferedImage extract(BufferedImage sheet, AssetIndex.Art art) {
        if (!art.rotate) return sheet.getSubimage(art.x, art.y, art.w, art.h);
        boolean plist = art.file.toString().toLowerCase(Locale.ROOT).endsWith(".plist");
        BufferedImage image = new BufferedImage(art.w, art.h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < art.w; y++) for (int x = 0; x < art.h; x++)
            image.setRGB(plist ? y : art.w - 1 - y, plist ? art.h - 1 - x : x, sheet.getRGB(art.x + x, art.y + y));
        return image;
    }

    private String csi(Pack pack, Set<Path> files) {
        String name = pack.csi.getFileName().toString().replaceFirst("[.]csi$", "");
        UUID id = UUID.nameUUIDFromBytes(AssetIndex.relative(root, pack.csi).getBytes(StandardCharsets.UTF_8));
        StringBuilder xml = new StringBuilder("<PlistInfoProjectFile>\n  <PropertyGroup Name=\"")
                .append(CsdFormat.xml(name)).append("\" Type=\"Plist\" ID=\"").append(id)
                .append("\" Version=\"3.10.0.0\" />\n")
                .append("  <Content ExportType=\"Png\" SortAlgorithm=\"MaxRects\" PicturePadding=\"0\" AllowRotation=\"True\" AllowAnySize=\"False\" AllowTrim=\"False\" ctype=\"PlistInfoData\">\n    <ImageFiles>\n");
        for (Path file : files)
            xml.append("      <FilePathData Path=\"").append(CsdFormat.xml(AssetIndex.relative(root, file))).append("\" />\n");
        return xml.append("    </ImageFiles>\n    <MaxSize Width=\"").append(pack.size)
                .append("\" Height=\"").append(pack.size).append("\" />\n  </Content>\n</PlistInfoProjectFile>\n").toString();
    }
}

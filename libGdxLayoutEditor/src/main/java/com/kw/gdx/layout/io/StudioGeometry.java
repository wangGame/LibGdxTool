package com.kw.gdx.layout.io;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Dimension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Cocos Studio 用原图尺寸显示 Sprite，用四条 Eage 设置九宫格。只改导出副本。 */
final class StudioGeometry {
    private final Path base;
    private final Map<Path, Dimension> images = new HashMap<>();
    private final Map<Path, Map<String, Dimension>> atlases = new HashMap<>();

    StudioGeometry(Path base) { this.base = base; }

    void prepare(JsonValue node) throws IOException {
        String type = node.getString("ctype", "");
        JsonValue size = node.get("Size");
        if ("SingleNodeObjectData".equals(type) && size != null && size.getDouble("X", 0) > 0
                && size.getDouble("Y", 0) > 0 && node.has("Children")) {
            // Studio 的普通节点没有可用于锚点定位的内容尺寸。
            node.get("ctype").set("PanelObjectData");
            if (!node.has("BackColorAlpha")) node.addChild("BackColorAlpha", new JsonValue(0));
            return;
        }
        if (!"SpriteObjectData".equals(type) && !"ImageViewObjectData".equals(type)) return;
        JsonValue ref = node.get("FileData");
        if (ref == null) return;
        Dimension pixels = dimensions(ref);
        if (node.getBoolean("Scale9Enable", false)) {
            node.get("ctype").set("ImageViewObjectData");
            if (pixels == null) return;
            int left = node.getInt("Scale9OriginX", 0), top = node.getInt("Scale9OriginY", 0);
            int right = pixels.width - left - node.getInt("Scale9Width", pixels.width);
            int bottom = pixels.height - top - node.getInt("Scale9Height", pixels.height);
            // Eage 是 3.10 原生 CSD 实际使用的拼写。这里不能用拉伸后的 Size。
            put(node, "LeftEage", left);
            put(node, "RightEage", right);
            put(node, "TopEage", top);
            put(node, "BottomEage", bottom);
        } else if (pixels != null && size != null && "SpriteObjectData".equals(type)) {
            double width = size.getDouble("X", pixels.width), height = size.getDouble("Y", pixels.height);
            if (width <= 0 || height <= 0 || (width == pixels.width && height == pixels.height)) return;
            JsonValue scale = node.get("Scale");
            if (scale == null) {
                scale = new JsonValue(JsonValue.ValueType.object);
                node.addChild("Scale", scale);
            }
            put(scale, "ScaleX", scale.getDouble("ScaleX", 1) * width / pixels.width);
            put(scale, "ScaleY", scale.getDouble("ScaleY", 1) * height / pixels.height);
            put(size, "X", pixels.width);
            put(size, "Y", pixels.height);
        }
    }

    private static void put(JsonValue object, String name, double value) {
        object.remove(name);
        object.addChild(name, new JsonValue(value));
    }

    private Dimension dimensions(JsonValue ref) throws IOException {
        if (base == null) return null;
        String path = ref.getString("Path", "").replace('\\', '/');
        String plist = ref.getString("Plist", "").replace('\\', '/');
        if (path.isEmpty()) return null;
        if (!plist.isEmpty()) {
            Path file = base.resolve(plist).normalize();
            if (AtlasManifest.isManifest(file)) file = AtlasManifest.atlasPath(file);
            if (!Files.isRegularFile(file)) return null;
            Map<String, Dimension> frames = atlases.get(file);
            if (frames == null) {
                frames = new HashMap<>();
                for (AssetIndex.Art art : AssetIndex.regions(file))
                    if (art.region != null && art.w > 0 && art.h > 0)
                        frames.put(art.region, new Dimension(art.w, art.h));
                atlases.put(file, frames);
            }
            return frames.getOrDefault(path, frames.get(path.replaceFirst("(?i)\\.png$", "")));
        }
        Path image = base.resolve(path).normalize();
        if (images.containsKey(image)) return images.get(image);
        Dimension pixels = imageSize(image);
        images.put(image, pixels);
        return pixels;
    }

    static Dimension imageSize(Path image) throws IOException {
        if (!Files.isRegularFile(image)) return null;
        try (ImageInputStream input = ImageIO.createImageInputStream(image.toFile())) {
            if (input == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return new Dimension(reader.getWidth(0), reader.getHeight(0));
            } finally { reader.dispose(); }
        }
    }
}

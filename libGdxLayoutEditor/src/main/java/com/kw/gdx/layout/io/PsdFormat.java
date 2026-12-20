package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.LayoutDocument;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;

import library.psd.Layer;
import library.psd.Psd;

/**
 * 把 Photoshop .psd 设计稿原地转换为编辑器可打开的 Cocos 运行时布局。
 *
 * <p>每个可见图层导出为独立 PNG，放在以 PSD 主名命名的子目录里（如
 * {@code 1_2_3_reset/}），布局 JSON 与 PSD 同目录，图片路径写成
 * {@code <主名>/<图层>.png}，相对布局文件即可命中。文件夹图层映射为 Group
 * （{@code SingleNodeObjectData}），图片和文本图层映射为 {@code SpriteObjectData}
 * ——文本图层用 PSD 里已渲染好的图像导出，视觉与设计稿一致。</p>
 *
 * <p>PSD 的原点是左上、Y 向下；Cocos / scene2d 的原点是左下、Y 向上。一个图层
 * 的 PSD 边界 (left, top, width, height) 在父容器高度 H 下换算为左下角
 * (left, H - top - height)，再按锚点 (ax, ay) 写成锚点位置
 * Position = 左下角 + (ax*w, ay*h)。编辑器与运行时都按此约定解析
 * （见 BaseWidgetParser：actor.setPosition(Position - origin)）。</p>
 */
public final class PsdFormat {
    private PsdFormat() { }

    /** 是否是可转换的 .psd 文件。 */
    public static boolean isPsd(Path file) {
        return file != null && file.getFileName() != null
                && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".psd");
    }

    public static boolean isPsd(java.io.File file) {
        return file != null && isPsd(file.toPath());
    }

    /** 单个 PSD 的转换结果。 */
    public static final class Result {
        public final Path json;          // 生成的布局 JSON
        public final Path images;        // 图片输出目录
        public final int imagesWritten;  // 导出的 PNG 数量
        public final int nodes;          // 生成的图元节点数（不含根）
        public final int folders;        // Group 节点数

        public Result(Path json, Path images, int imagesWritten, int nodes, int folders) {
            this.json = json;
            this.images = images;
            this.imagesWritten = imagesWritten;
            this.nodes = nodes;
            this.folders = folders;
        }
    }

    /** 已用过的文件名（大小写不敏感，跨整个 PSD），避免图层重名互相覆盖。 */
    private static final class Names {
        private final Set<String> used = new HashSet<>();

        public String unique(String layerName) {
            String base = clean(layerName);
            String candidate = base;
            int n = 2;
            while (!used.add(candidate.toLowerCase(Locale.ROOT))) {
                candidate = base + "_" + (n++);
            }
            return candidate;
        }

        /** 清洗成安全文件名：去掉路径分隔符与 Windows 保留字符，压缩空白。 */
        private static String clean(String raw) {
            if (raw == null) return "layer";
            String s = raw;
            int at = s.indexOf('@');
            if (at >= 0) s = s.substring(0, at);              // 去掉 gdx-psd 的参数后缀
            String slash = s.replace('\\', '/');
            if (slash.lastIndexOf('/') >= 0) s = slash.substring(slash.lastIndexOf('/') + 1);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c < 32 || c == '/' || c == '\\' || c == ':' || c == '*'
                        || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') {
                    out.append('_');
                } else if (Character.isWhitespace(c)) {
                    if (out.length() == 0 || out.charAt(out.length() - 1) != '_') out.append('_');
                } else {
                    out.append(c);
                }
            }
            while (out.length() > 0 && out.charAt(out.length() - 1) == '_') out.setLength(out.length() - 1);
            if (out.length() == 0) return "layer";
            return out.toString();
        }
    }

    /**
     * 转换单个 PSD：导出 PNG 到 {@code <psdName>/} 子目录，生成同目录的布局 JSON。
     * 若目标 JSON 已存在且比 PSD 新，默认跳过（调用方另行决定），由 {@code overwrite} 控制。
     */
    public static Result convert(Path source, boolean overwrite) throws IOException {
        if (!isPsd(source)) throw new IllegalArgumentException("不是 .psd 文件：" + source);
        Path psd = source.toAbsolutePath().normalize();
        Path dir = psd.getParent();
        if (dir == null) throw new IOException("PSD 没有所在目录：" + psd);

        String fileName = psd.getFileName().toString();
        String main = fileName.substring(0, fileName.length() - 4);
        Path images = dir.resolve(main);
        Files.createDirectories(images);
        Path jsonTarget = dir.resolve(main + ".json");

        Psd document;
        try {
            document = new Psd(psd.toFile());
        } catch (Exception e) {
            throw new IOException("无法解析 PSD " + psd + "：" + e.getMessage(), e);
        }

        Names names = new Names();
        Counter counter = new Counter();
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Name", new JsonValue(main));
        root.addChild("Type", new JsonValue("Scene"));
        root.addChild("Version", new JsonValue("3.10.0.0"));
        JsonValue content = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Content", content);
        JsonValue inner = new JsonValue(JsonValue.ValueType.object);
        inner.addChild("ctype", new JsonValue("GameFileData"));
        inner.addChild("UsedResources", new JsonValue(JsonValue.ValueType.array));
        inner.addChild("AnimationList", new JsonValue(JsonValue.ValueType.array));
        JsonValue animation = new JsonValue(JsonValue.ValueType.object);
        animation.addChild("Duration", new JsonValue(0));
        animation.addChild("Speed", new JsonValue(1));
        animation.addChild("Timelines", new JsonValue(JsonValue.ValueType.array));
        animation.addChild("ctype", new JsonValue("TimelineActionData"));
        inner.addChild("Animation", animation);
        content.addChild("Content", inner);

        JsonValue objectData = new JsonValue(JsonValue.ValueType.object);
        objectData.addChild("Name", new JsonValue("Root"));
        objectData.addChild("ctype", new JsonValue("SingleNodeObjectData"));
        objectData.addChild("Size", pair(document.getWidth(), document.getHeight()));
        inner.addChild("ObjectData", objectData);

        int canvasH = document.getHeight();
        List<Layer> layers = document.getLayers();
        if (layers != null) {
            for (Layer layer : layers) {
                // 顶层图层直接挂在根下：根容器左上角 (0,0)、高度 = 画布高度。
                JsonValue node = node(layer, 0, 0, canvasH, images, main, names, counter, 1f);
                if (node != null) {
                    if (!objectData.has("Children"))
                        objectData.addChild("Children", new JsonValue(JsonValue.ValueType.array));
                    objectData.get("Children").addChild(node);
                }
            }
        }

        // 结构自检：产出的 JSON 必须能被编辑器直接读取
        byte[] bytes = (root.prettyPrint(JsonWriter.OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
        Path tmp = Files.createTempFile(dir, ".psd-", ".json.tmp");
        try {
            Files.write(tmp, bytes);
            LayoutDocument.read(tmp);
            if (overwrite || !Files.isRegularFile(jsonTarget)) {
                move(tmp, jsonTarget);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        return new Result(jsonTarget, images, counter.images, counter.nodes, counter.folders);
    }

    private static final class Counter {
        public int images, nodes, folders;
    }

    /**
     * 一个 PSD 图层 -> 一个 Cocos 节点。文件夹递归成 Group；图片 / 文本导出 PNG 成 Sprite。
     *
     * <p>PSD 图层坐标是画布绝对坐标（左上原点、Y 向下）；Cocos 子节点坐标相对父容器
     * 左下角（Y 向上）。对父容器左上角 (px, py)、高度 ph，画布中图层左下角
     * (left, canvasBottom) 换算为父内左下角，再按锚点写成锚点位置。</p>
     *
     * @param px 父容器左上角的画布 X
     * @param py 父容器左上角的画布 Y（PSD 坐标，向下）
     * @param ph 父容器高度（画布坐标）
     */
    private static JsonValue node(Layer layer, int px, int py, int ph, Path images,
                                  String main, Names names, Counter counter, float parentAlpha) throws IOException {
        if (!layer.isVisible()) return null;
        float alpha = parentAlpha * (layer.getAlpha() & 0xff) / 255f;
        if (alpha <= 0f) return null; // 完全透明的图层无需导出

        // 相对父容器左下角的锚点位置（scene2d 坐标，Y 向上）
        float[] pos = anchorPosition(layer.getX(), layer.getY(), layer.getWidth(), layer.getHeight(), px, py, ph, .5f, .5f);

        if (layer.isFolder()) {
            Rectangle b = unionBounds(layer);           // 文件夹真实边界 = 可见子图层的并集
            int w = Math.max(1, b.width), h = Math.max(1, b.height);
            int fx = b.x, fy = b.y;

            JsonValue group = new JsonValue(JsonValue.ValueType.object);
            group.addChild("Name", new JsonValue(safeName(layer.getName(), "Folder")));
            group.addChild("ctype", new JsonValue("SingleNodeObjectData"));
            // Group 锚点 (0,0)，Position 即其左下角在父内坐标
            float gl = fx - px;
            float gb = ph - (fy + h - py);
            group.addChild("Size", pair(w, h));
            group.addChild("Position", pair(gl, gb));
            group.addChild("AnchorPoint", anchorPair(0, 0));
            counter.folders++;

            List<Layer> children = layer.getLayers();
            if (children != null) {
                for (Layer child : children) {
                    // 子节点相对本 Group：左上角 (fx, fy)、高度 h
                    JsonValue kid = node(child, fx, fy, h, images, main, names, counter, alpha);
                    if (kid != null) {
                        if (!group.has("Children")) group.addChild("Children", new JsonValue(JsonValue.ValueType.array));
                        group.get("Children").addChild(kid);
                    }
                }
            }
            return group;
        }

        BufferedImage image = layer.getImage();
        if (image == null) return null; // 调整图层等非图像图层跳过
        image = applyOpacity(image, alpha);

        String base = names.unique(layer.getName());
        String png = base + ".png";
        ImageIO.write(image, "png", images.resolve(png).toFile());
        counter.images++;

        int w = layer.getWidth() > 1 ? layer.getWidth() : image.getWidth();
        int h = layer.getHeight() > 1 ? layer.getHeight() : image.getHeight();
        if (w != layer.getWidth() || h != layer.getHeight()) {
            pos = anchorPosition(layer.getX(), layer.getY(), w, h, px, py, ph, .5f, .5f);
        }

        JsonValue sprite = new JsonValue(JsonValue.ValueType.object);
        sprite.addChild("Name", new JsonValue(safeName(base, "Layer")));
        sprite.addChild("ctype", new JsonValue("SpriteObjectData"));
        JsonValue file = new JsonValue(JsonValue.ValueType.object);
        file.addChild("Type", new JsonValue("Normal"));
        file.addChild("Path", new JsonValue(main + "/" + png));
        file.addChild("Plist", new JsonValue(""));
        sprite.addChild("FileData", file);
        sprite.addChild("Size", pair(w, h));
        sprite.addChild("AnchorPoint", anchorPair(.5f, .5f));
        sprite.addChild("Position", pair(pos[0], pos[1]));
        if (!layer.isVisible()) sprite.addChild("VisibleForFrame", new JsonValue(false));
        counter.nodes++;
        return sprite;
    }

    /**
     * 把图层不透明度（含父 Group 累计值）烘焙进 PNG 的 alpha 通道。
     * java-psd-library 的 {@code Layer.getImage()} 只返回原始像素，会忽略 {@code Layer.getAlpha()}；
     * 不处理的话半透明黑色遮罩会导出成全不透明黑图，盖住下面的图层。
     * Photoshop 图层蒙版由 PS 切图脚本处理（切图产物自带正确 alpha），这里不再碰二进制 PSD。
     */
    public static BufferedImage applyOpacity(BufferedImage src, float layerAlpha) {
        float factor = Math.max(0f, Math.min(1f, layerAlpha));
        if (factor >= 1f) return src;

        BufferedImage out = src;
        if (src.getType() != BufferedImage.TYPE_INT_ARGB) {
            out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = out.createGraphics();
            try {
                g.drawImage(src, 0, 0, null);
            } finally {
                g.dispose();
            }
        }
        int[] pixels = ((java.awt.image.DataBufferInt) out.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            int a = (int) (((argb >>> 24) & 0xff) * factor + .5f);
            pixels[i] = (a << 24) | (argb & 0xffffff);
        }
        return out;
    }

    /** 文件夹真实边界 = 所有可见子图层边界的并集（PSD 不给文件夹有效 x/y/w/h）。 */
    private static Rectangle unionBounds(Layer folder) {
        Rectangle out = null;
        List<Layer> children = folder.getLayers();
        if (children != null) {
            for (Layer child : children) {
                if (!child.isVisible()) continue;
                Rectangle r = child.isFolder() ? unionBounds(child)
                        : new Rectangle(child.getX(), child.getY(), child.getWidth(), child.getHeight());
                if (r == null || r.width <= 0 && r.height <= 0) continue;
                if (out == null) out = r;
                else out.add(r);
            }
        }
        if (out == null) return new Rectangle(folder.getX(), folder.getY(), folder.getWidth(), folder.getHeight());
        return out;
    }

    /**
     * PSD 画布绝对边界 (left, top, w, h) -> 父容器内的 Cocos 锚点位置 (x, y)。
     * 父容器左上角在画布 (px, py)，高度 ph；返回 [锚点X, 锚点Y]。
     */
    public static float[] anchorPosition(int left, int top, int w, int h,
                                  int px, int py, int ph, float ax, float ay) {
        float relLeft = left - px;
        float relBottom = ph - (top + h - py);
        return new float[]{relLeft + ax * w, relBottom + ay * h};
    }

    private static String safeName(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        String s = raw;
        int at = s.indexOf('@');
        if (at >= 0) s = s.substring(0, at);
        return s.trim().isEmpty() ? fallback : s;
    }

    /** (X, Y) 数值对（Position / Size 用）。 */
    private static JsonValue pair(float x, float y) {
        return fieldPair("X", "Y", x, y);
    }

    /** 锚点用 ScaleX / ScaleY（Cocos 约定，Pose 与 WidgetParser 按此读取）。 */
    private static JsonValue anchorPair(float x, float y) {
        return fieldPair("ScaleX", "ScaleY", x, y);
    }

    private static JsonValue fieldPair(String kx, String ky, float x, float y) {
        JsonValue p = new JsonValue(JsonValue.ValueType.object);
        p.addChild(kx, Pose.number(x));
        p.addChild(ky, Pose.number(y));
        return p;
    }

    private static void move(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // 便于在不写盘的情况下预览转换（测试 / 调参）
    public static List<String> layerNames(Path source) throws IOException {
        try {
            Psd document = new Psd(source.toFile());
            List<String> names = new ArrayList<>();
            collect(document.getLayers(), names);
            return names;
        } catch (Exception e) {
            throw new IOException("无法解析 PSD：" + e.getMessage(), e);
        }
    }

    private static void collect(List<Layer> layers, List<String> out) {
        if (layers == null) return;
        for (Layer l : layers) {
            out.add((l.isFolder() ? "F/" : l.isTextLayer() ? "T/" : "P/") + l.getName());
            if (l.isFolder()) collect(l.getLayers(), out);
        }
    }
}

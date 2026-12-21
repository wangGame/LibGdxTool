package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.Pose;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 把 Photoshop 切图脚本的产物（Spine 风格 JSON + 逐层 PNG）接入编辑器。
 *
 * <p>切图脚本（tools/PsdSliceLayout.jsx）在 PS 里把每个可见图层单独导出为透明 PNG，
 * 图层不透明度和蒙版由 Photoshop 自己烘焙进 PNG，避免 Java 侧重新解析 PSD 二进制。
 * 它同时输出一份 Spine 风格的描述：slots 给出绘制顺序，skins.default 给出每张图的
 * 中心坐标与尺寸（左下原点，与 Cocos 一致），skeleton 里附带画布宽高。</p>
 *
 * <p>注意：当前脚本（tools/PsdSliceLayout.jsx）已改为直接产出可打开的
 * {@code <PSD 名>.layout.json}，不再写这份描述 JSON。本类保留用于兼容早期脚本产物，
 * 以及用户手头已有的 {@code <PSD 名>.json}。旧产物结构为
 * {@code <PSD 所在目录>/<PSD 名>.json} 与 {@code <PSD 所在目录>/<PSD 名>/*.png}，
 * {@code skeleton.images} 记录图片目录相对 JSON 的路径。</p>
 *
 * <p>本类把这份描述转换成编辑器原生 Cocos 运行时 JSON：根节点 Size 为画布尺寸，
 * 每个 slot 变成一个 SpriteObjectData，Position 直接用切图给出的中心点
 * （AnchorPoint = 0.5,0.5），FileData.Path 指向 {@code skeleton.images} 下的 PNG。
 * 生成的布局文件放在源 JSON 旁边，文件名加 {@code .layout} 后缀，不覆盖原始切图描述。</p>
 */
public final class SlicedImportFormat {
    private SlicedImportFormat() { }

    public static final class Result {
        public final Path json;
        public int nodes;
        public final List<String> missing = new ArrayList<>();

        public Result(Path json, int nodes) {
            this.json = json;
            this.nodes = nodes;
        }
    }

    /** 快速判断一个 JSON 是否像切图脚本产物。 */
    public static boolean isSlicedJson(Path file) {
        if (file == null || file.getFileName() == null) return false;
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".json") || name.endsWith(".layout.json")) return false;
        try {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            JsonValue json = parse(text);
            return json != null && json.get("skeleton") != null
                    && json.get("slots") != null && json.get("skins") != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static JsonValue parse(String text) {
        String s = text.startsWith("\uFEFF") ? text.substring(1) : text;
        return new JsonReader().parse(s);
    }

    /**
     * 转换单个切图描述文件。输出 JSON 写到 {@code <源文件名去.json>.layout.json}。
     * 找不到对应 PNG 的图片会跳过并记录在 {@link Result#missing} 中。
     */
    public static Result convert(Path source) throws IOException {
        Path file = source.toAbsolutePath().normalize();
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        JsonValue spine = parse(text);
        if (spine == null || spine.get("skeleton") == null || spine.get("slots") == null
                || spine.get("skins") == null) {
            throw new IOException("不是 Photoshop 切图脚本生成的 JSON：" + file);
        }

        String name = file.getFileName().toString();
        String base = name.substring(0, name.length() - 5);
        Path target = file.resolveSibling(base + ".layout.json");

        JsonValue skeleton = spine.get("skeleton");
        String imagesDir = skeleton.getString("images", "");
        imagesDir = imagesDir.replace('\\', '/').trim();
        if (!imagesDir.isEmpty() && !imagesDir.endsWith("/")) imagesDir += "/";
        if (imagesDir.startsWith("./")) imagesDir = imagesDir.substring(2);

        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Name", new JsonValue(base));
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

        // 画布尺寸：优先取脚本写入的 skeleton.width/height；老脚本没有则从图片外接矩形推算。
        int width = Math.round(skeleton.getFloat("width", 0));
        int height = Math.round(skeleton.getFloat("height", 0));
        if (width <= 0 || height <= 0) {
            float[] derived = deriveCanvas(spine);
            if (width <= 0) width = Math.max(1, Math.round(derived[0]));
            if (height <= 0) height = Math.max(1, Math.round(derived[1]));
        }
        JsonValue objectData = new JsonValue(JsonValue.ValueType.object);
        objectData.addChild("Name", new JsonValue("Root"));
        objectData.addChild("ctype", new JsonValue("SingleNodeObjectData"));
        objectData.addChild("Size", pair(width, height));
        inner.addChild("ObjectData", objectData);

        JsonValue skin = defaultSkin(spine.get("skins"));
        Result result = new Result(target, 0);
        for (JsonValue slot = spine.get("slots").child; slot != null; slot = slot.next) {
            String slotName = slot.getString("name", "");
            String attachment = slot.getString("attachment", slotName);
            JsonValue holder = skin == null ? null : skin.get(slotName);
            JsonValue placement = holder == null ? null : holder.get(attachment);
            if (placement == null) continue;
            String png = attachment + ".png";
            Path image = file.resolveSibling(imagesDir + png);
            if (!Files.isRegularFile(image)) {
                result.missing.add(png);
                continue;
            }
            JsonValue sprite = new JsonValue(JsonValue.ValueType.object);
            sprite.addChild("Name", new JsonValue(attachment));
            sprite.addChild("ctype", new JsonValue("SpriteObjectData"));
            JsonValue fileData = new JsonValue(JsonValue.ValueType.object);
            fileData.addChild("Type", new JsonValue("Normal"));
            fileData.addChild("Path", new JsonValue(imagesDir + png));
            fileData.addChild("Plist", new JsonValue(""));
            sprite.addChild("FileData", fileData);
            sprite.addChild("Size", pair(placement.getFloat("width", 0), placement.getFloat("height", 0)));
            sprite.addChild("AnchorPoint", fieldPair("ScaleX", "ScaleY", .5f, .5f));
            sprite.addChild("Position", pair(placement.getFloat("x", 0), placement.getFloat("y", 0)));
            if (!objectData.has("Children"))
                objectData.addChild("Children", new JsonValue(JsonValue.ValueType.array));
            objectData.get("Children").addChild(sprite);
            result.nodes++;
        }

        byte[] bytes = (root.prettyPrint(JsonWriter.OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
        Path tmp = Files.createTempFile(file.getParent(), ".slice-", ".json.tmp");
        try {
            Files.write(tmp, bytes);
            LayoutDocument.read(tmp); // 结构自检：产出必须能被编辑器直接打开
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return result;
    }

    /** 老脚本没写画布尺寸：用图片外接矩形推算，通常背景图正好覆盖整张画布。 */
    private static float[] deriveCanvas(JsonValue spine) {
        JsonValue skin = defaultSkin(spine.get("skins"));
        float maxX = 0, maxY = 0, minX = 0, minY = 0;
        for (JsonValue slot = spine.get("slots").child; slot != null; slot = slot.next) {
            String slotName = slot.getString("name", "");
            String attachment = slot.getString("attachment", slotName);
            JsonValue holder = skin == null ? null : skin.get(slotName);
            JsonValue p = holder == null ? null : holder.get(attachment);
            if (p == null) continue;
            float x = p.getFloat("x", 0), y = p.getFloat("y", 0);
            float w = p.getFloat("width", 0) / 2, h = p.getFloat("height", 0) / 2;
            maxX = Math.max(maxX, x + w);
            maxY = Math.max(maxY, y + h);
            minX = Math.min(minX, x - w);
            minY = Math.min(minY, y - h);
        }
        return new float[]{Math.max(maxX, -minX), Math.max(maxY, -minY)};
    }

    private static JsonValue defaultSkin(JsonValue skins) {
        if (skins == null) return null;
        JsonValue skin = skins.get("default");
        return skin != null ? skin : skins.child;
    }

    private static JsonValue pair(float x, float y) {
        return fieldPair("X", "Y", x, y);
    }

    private static JsonValue fieldPair(String kx, String ky, float x, float y) {
        JsonValue p = new JsonValue(JsonValue.ValueType.object);
        p.addChild(kx, Pose.number(x));
        p.addChild(ky, Pose.number(y));
        return p;
    }
}

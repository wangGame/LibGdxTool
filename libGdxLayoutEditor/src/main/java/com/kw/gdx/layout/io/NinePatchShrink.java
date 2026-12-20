package com.kw.gdx.layout.io;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 九宫格压缩导出：把一张大图四个角的像素抠出来，拼成一张尽量小的图。
 *
 * <p>算法与切图脚本一致：设 a/b/c/d 为左/右/上/下四个角的尺寸，原图中间的可拉伸区
 * （宽 {@code W-a-b}、高 {@code H-c-d}）被丢弃，输出图为 {@code (a+b)×(c+d)}：
 * 左上角取源图 {@code [0,a)×[0,c)}，右上角取 {@code [W-b,W)×[0,c)}，左下角取
 * {@code [0,a)×[H-d,H)}，右下角取 {@code [W-b,W)×[H-d,H)}。</p>
 *
 * <p>运行时用九宫格（边距 a/b/c/d）拉伸这张小图即可还原大图的四角效果，
 * 因为四条边与中心是纯色 / 渐变，可以靠拉伸角区像素补出来，从而省下大量纹理空间。</p>
 *
 * <p>导出同时写一份同名描述 JSON，字段与编辑器布局节点里的 Scale9 一致，
 * 可直接把参数抄到 Cocos 的九宫格节点：</p>
 * <pre>
 * {"Scale9Enable":true,"Scale9OriginX":a,"Scale9OriginY":c,
 *  "Scale9Width":b,"Scale9Height":d,
 *  "Source":{"X":W,"Y":H},"Output":{"X":a+b,"Y":c+d},"Image":"xxx_9.png"}
 * </pre>
 */
public final class NinePatchShrink {
    private NinePatchShrink() { }

    /** 压缩结果。 */
    public static final class Result {
        public final BufferedImage image;
        public final int sourceWidth, sourceHeight;
        public final int left, right, top, bottom;

        public Result(BufferedImage image, int sourceWidth, int sourceHeight,
               int left, int right, int top, int bottom) {
            this.image = image;
            this.sourceWidth = sourceWidth;
            this.sourceHeight = sourceHeight;
            this.left = left;
            this.right = right;
            this.top = top;
            this.bottom = bottom;
        }

        public int width() { return image.getWidth(); }
        public int height() { return image.getHeight(); }

        /** 生成供 Cocos / 编辑器节点使用的九宫格参数 JSON。 */
        public String descriptor(String imageName) {
            JsonValue root = new JsonValue(JsonValue.ValueType.object);
            root.addChild("Scale9Enable", new JsonValue(true));
            root.addChild("Scale9OriginX", new JsonValue(left));
            root.addChild("Scale9OriginY", new JsonValue(top));
            root.addChild("Scale9Width", new JsonValue(right));
            root.addChild("Scale9Height", new JsonValue(bottom));
            JsonValue source = new JsonValue(JsonValue.ValueType.object);
            source.addChild("X", new JsonValue(sourceWidth));
            source.addChild("Y", new JsonValue(sourceHeight));
            root.addChild("Source", source);
            JsonValue output = new JsonValue(JsonValue.ValueType.object);
            output.addChild("X", new JsonValue(width()));
            output.addChild("Y", new JsonValue(height()));
            root.addChild("Output", output);
            root.addChild("Image", new JsonValue(imageName));
            return root.prettyPrint(JsonWriter.OutputType.json, 0) + "\n";
        }
    }

    /**
     * 按四边角区尺寸压缩图片。返回新的小图，不改动源 BufferedImage。
     *
     * @throws IllegalArgumentException 参数非法（负数、四边溢出、角区为 0 等）
     */
    public static Result shrink(BufferedImage source, int left, int right, int top, int bottom) {
        if (source == null) throw new IllegalArgumentException("请先打开一张图片");
        int w = source.getWidth(), h = source.getHeight();
        if (left < 0 || right < 0 || top < 0 || bottom < 0)
            throw new IllegalArgumentException("四边角区尺寸不能为负数");
        if (left + right >= w || top + bottom >= h)
            throw new IllegalArgumentException("四边角区尺寸之和必须小于原图 " + w + " × " + h);
        int outW = left + right, outH = top + bottom;
        BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < outH; y++) {
            int srcY = y < top ? y : h - bottom + (y - top);
            for (int x = 0; x < outW; x++) {
                int srcX = x < left ? x : w - right + (x - left);
                out.setRGB(x, y, source.getRGB(srcX, srcY));
            }
        }
        return new Result(out, w, h, left, right, top, bottom);
    }

    /** 把压缩结果写到磁盘：图片用 PNG，参数写同名 .json（双方都以 9 结尾）。 */
    public static void write(Result result, Path png, Path json) throws java.io.IOException {
        if (!javax.imageio.ImageIO.write(result.image, "png", png.toFile()))
            throw new java.io.IOException("PNG 写入失败：" + png);
        Files.write(json, result.descriptor(png.getFileName().toString()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}

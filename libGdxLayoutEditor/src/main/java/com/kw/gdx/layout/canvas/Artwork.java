package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.canvas.SlicePreview;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;


import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.SpriteDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.JsonValue;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

/**
 * 节点外观工厂：把 LayoutDocument.Node 的 JSON 字段转换成可渲染的 Actor（图片、文字、九宫格、颜色等），并提供九宫格边距修改弹窗；改尺寸 / 缩放 /
  锚点时保持锚点位置不动。
 */
public final class Artwork {
    /**
     * 灰度原来的大小,顺道将位置更新一下
     *
     * @param scene
     * @param history
     * @param n
     */
    public static void originalSize(PreviewScene scene, History history, Node n) {
        //恢复原来的大小
        TextureRegion region = scene.imageRegion(n);
        Actor actor = scene.actors.get(n);
        Pose before = new Pose(n, actor), after = new Pose(before);
        after.w = region.getRegionWidth();
        after.h = region.getRegionHeight();

        if (region instanceof TextureAtlas.AtlasRegion) {
            TextureAtlas.AtlasRegion part = (TextureAtlas.AtlasRegion) region;
            if (part.originalWidth > 0 && part.originalHeight > 0) {
                after.w = part.originalWidth;
                after.h = part.originalHeight;
            }
        }
        after.sx = after.sy = 1;
        after.x += (before.w - after.w) * before.ax;
        after.y += (before.h - after.h) * before.ay;
        history.edit(n, actor, before, after);
    }

    /**
     * 替换字体
     *
     * @param scene
     * @param h
     * @param n
     * @param file
     */
    public static void replaceFont(PreviewScene scene, History h, Node n, Path file) {
        if (scene == null || n == null) throw new IllegalArgumentException("请先选中一个文字节点");
        if (!(scene.actors.get(n) instanceof Label)) throw new IllegalArgumentException("请选择一个文字节点");
        JsonValue ref = n.data.get("LabelBMFontFile_CNB");
        if (ref == null || !ref.isObject())
            throw new IllegalArgumentException("该文字使用 TTF 字体（FontResource），不支持直接更换为位图字体 .fnt");
        if (file == null || !java.nio.file.Files.isRegularFile(file))
            throw new IllegalArgumentException("请选择存在的 .fnt 字体文件");
        Label label = (Label) scene.actors.get(n);
        BitmapFont font = scene.font(file); // 先加载新字体，缺失或损坏时抛出错误且不改动节点
        String original = ref.getString("Path", "");
        String path = scene.base.relativize(file).toString().replace('\\', '/');
        Label.LabelStyle before = label.getStyle();
        Label.LabelStyle after = new Label.LabelStyle(before);
        after.font = font;
        if (original.equals(path)) {
            // 字体文件之前缺失（占位字体）现在补齐了：只刷新预览，JSON 无需改动
            if (before.font != font) label.setStyle(after);
            return;
        }
        Runnable redo = () -> {
            ref.get("Path").set(path);
            label.setStyle(after);
        };
        redo.run();
        h.record(n, false, () -> {
            ref.get("Path").set(original);
            label.setStyle(before);
        }, redo);
    }

    /** 该节点是否是可换纹理的图片节点（Image 且带 FileData）。 */
    public static boolean replaceable(PreviewScene scene, Node node) {
        return scene != null && node != null && scene.actors.get(node) instanceof Image
                && node.data.get("FileData") != null;
    }

    /**
     * 替换图片纹理：保留节点位置、尺寸与缩放，仅更新 FileData 中的纹理引用并重建 Drawable；
     * 九宫格节点按原边距重建，边距超出新纹理尺寸时给出明确提示。走 History 可撤销 / 重做。
     *
     * @param scene   当前预览场景
     * @param history 撤销栈
     * @param node    目标图片节点
     * @param art     资源库条目（单图或合图子图）
     */
    public static void replaceTexture(PreviewScene scene, History history, Node node, AssetIndex.Art art) {
        applyTexture(scene, history, node, art);
    }

    /**
     * 仅替换节点纹理，不写入撤销栈：用于合图文件内容变化后修正引用（例如合图子图被移除后切回原单图）。
     * 调用方需要自行标记布局已修改。
     */
    public static void replaceTexture(PreviewScene scene, Node node, AssetIndex.Art art) {
        applyTexture(scene, null, node, art);
    }

    private static void applyTexture(PreviewScene scene, History history, Node node, AssetIndex.Art art) {
        applyTexture(scene, history, node, art, null);
    }

    /** 后台标签尚未创建 Actor 时只改文档，首次打开直接按新引用加载。
     * 之后撤销/重做再在 GL 帧中按当前引用重建 Drawable。 */
    public static void applyTexture(PreviewScene scene, History history, Node node, AssetIndex.Art art,
                                    java.util.function.Consumer<Runnable> enqueue) {
        if (scene == null || node == null) throw new IllegalArgumentException("请先选择一张图片");
        if (art == null || !art.texture()) throw new IllegalArgumentException("请选择图片或合图子图");
        boolean deferred = enqueue != null && scene.root == null;
        if (!deferred && !(scene.actors.get(node) instanceof Image)) throw new IllegalArgumentException("请先选择一张图片");
        JsonValue file = node.data.get("FileData");
        if (file == null) throw new IllegalArgumentException("图片没有资源路径");
        Image image = (Image) scene.actors.get(node);

        boolean atlas = art.region != null;
        String path = atlas ? art.region + ".png" : AssetIndex.relative(scene.base, art.file);
        String plist = atlas ? AssetIndex.relative(scene.base, art.file) : "";
        String type = atlas ? "PlistSubImage" : "Normal";
        String prevPath = file.getString("Path", "");
        String prevPlist = file.getString("Plist", "");
        String prevType = file.getString("Type", "");
        final String oldPath = prevPath == null ? "" : prevPath;
        final String oldPlist = prevPlist == null ? "" : prevPlist;
        final String oldType = prevType == null ? "" : prevType;
        final boolean hadPath = file.has("Path"), hadPlist = file.has("Plist"), hadType = file.has("Type");
        if (path.equals(oldPath) && plist.equals(oldPlist)) return;

        // 先加载新纹理并构建 Drawable，失败时不改动节点与 JSON
        Drawable before = deferred ? null : image.getDrawable();
        Drawable after = deferred ? null : drawable(node, scene.textureRegion(art));
        Runnable refresh = () -> {
            if (scene.root == null) return;
            enqueue.accept(() -> {
                Actor actor = scene.actors.get(node);
                if (actor instanceof Image) ((Image)actor).setDrawable(drawable(node, scene.imageRegion(node)));
            });
        };
        Runnable redo = () -> {
            put(file, "Path", path, true);
            put(file, "Plist", plist, true);
            put(file, "Type", type, true);
            if (deferred) refresh.run();
            else image.setDrawable(after);
        };
        Runnable undo = () -> {
            put(file, "Path", oldPath, hadPath);
            put(file, "Plist", oldPlist, hadPlist);
            put(file, "Type", oldType, hadType);
            if (deferred) refresh.run();
            else image.setDrawable(before);
        };
        redo.run();
        if (history != null) history.record(node, false, undo, redo);
    }

    /** 仅在 GL 帧重建受影响的 Drawable，不重建节点或改变它的尺寸和选区。 */
    public static int refreshAtlas(PreviewScene scene, Path manifest, Path plist, Path page, Path restored) {
        scene.invalidateAtlas(plist);
        scene.invalidateAtlas(page);
        int failures = 0;
        for (Map.Entry<Node, Actor> entry : scene.actors.entrySet()) {
            if (!(entry.getValue() instanceof Image)) continue;
            Node node = entry.getKey();
            JsonValue data = node.data.get("FileData");
            if (data == null) continue;
            try {
                String pack = AssetIndex.normalizePath(data.getString("Plist", ""));
                Path ref = scene.base.resolve(pack.isEmpty()
                        ? AssetIndex.normalizePath(data.getString("Path", "")) : pack).normalize();
                if (!ref.equals(plist) && !ref.equals(manifest) && !ref.equals(page) && !ref.equals(restored)) continue;
                ((Image)entry.getValue()).setDrawable(drawable(node, scene.imageRegion(node)));
            } catch (RuntimeException ex) {
                scene.warnings.add(node.name + "    " + ex.getMessage());
                failures++;
            }
        }
        return failures;
    }

    /** 按节点九宫格设置把纹理区域包装为 Drawable（与加载器 / 九宫格对话框规则一致）。 */
    private static Drawable drawable(Node node, TextureRegion region) {
        if (node.data.getBoolean("Scale9Enable", false)) {
            int[] margins = nineMargins(node, region.getRegionWidth(), region.getRegionHeight());
            return new NinePatchDrawable(new NinePatch(region, margins[0], margins[1], margins[2], margins[3]));
        }
        return region instanceof TextureAtlas.AtlasRegion
                ? new SpriteDrawable(new TextureAtlas.AtlasSprite((TextureAtlas.AtlasRegion) region))
                : new TextureRegionDrawable(region);
    }

    /** 计算节点九宫格边距 [左, 右, 上, 下]，边距超出新纹理尺寸时抛出可读提示。 */
    public static int[] nineMargins(Node node, int w, int h) {
        int left = node.data.getInt("Scale9OriginX", 0);
        int top = node.data.getInt("Scale9OriginY", 0);
        int right = w - left - node.data.getInt("Scale9Width", w);
        int bottom = h - top - node.data.getInt("Scale9Height", h);
        if (left < 0 || top < 0 || right < 0 || bottom < 0 || left + right >= w || top + bottom >= h)
            throw new IllegalArgumentException("九宫格边距超出新纹理 " + w + " × " + h + "，请先用「九宫格」调整边距");
        return new int[]{left, right, top, bottom};
    }

    private static void put(JsonValue obj, String key, String value, boolean present) {
        if (!present) {
            obj.remove(key);
            return;
        }
        JsonValue old = obj.get(key);
        if (old == null) obj.addChild(key, new JsonValue(value));
        else old.set(value);
    }

    /**
     * 九宫格
     *
     * @param enabled 开启和关闭
     * @param width
     * @param height
     * @param left
     * @param right
     * @param top
     * @param bottom
     * @return
     */
    public static Map<String, JsonValue> patch(boolean enabled, int width, int height, int left, int right, int top, int bottom) {
        if (enabled && (left < 0 || top < 0 || right < 0 || bottom < 0 || left + right >= width || top + bottom >= height)) {
            throw new IllegalArgumentException("中间拉伸区域至少保留 1 × 1 像素");
        }
        Map<String, JsonValue> result = new LinkedHashMap<>();
        result.put("Scale9Enable", new JsonValue(enabled));
        if (enabled) {
            result.put("Scale9OriginX", new JsonValue(left));
            result.put("Scale9OriginY", new JsonValue(top));
            result.put("Scale9Width", new JsonValue(width - left - right));
            result.put("Scale9Height", new JsonValue(height - top - bottom));
        }
        return result;
    }

    /**
     * apply()：同时修改 JSON 和图片显示
     *
     * @param n
     * @param image
     * @param drawable
     * @param fields
     */
    private static void apply(Node n, Image image, Drawable drawable, Map<String, JsonValue> fields) {
        fields.forEach((key, value) -> {
            n.data.remove(key);
            if (value != null) n.data.addChild(key, value);
        });
        image.setDrawable(drawable);
    }

    /**
     * 九宫格修改器
     *
     * @param owner
     * @param scene
     * @param history
     * @param node
     */
    /** 九宫格开关初始状态直接读取节点当前的 Scale9Enable，不默认勾选。 */
    public static JCheckBox patchToggle(Node node, int width, int height) {
        return Style.check("启用九宫格    " + width + " × " + height + " px", node.data.getBoolean("Scale9Enable", false));
    }

    public static void editPatch(JFrame owner, PreviewScene scene, History history, Node node) {
        if (!(scene.actors.get(node) instanceof Image)) {
            throw new IllegalArgumentException("请先选择一张图片");
        }
        Image image = (Image) scene.actors.get(node);
        Drawable original = image.getDrawable();
        TextureRegion region = scene.imageRegion(node);
        int w = region.getRegionWidth(), h = region.getRegionHeight();
        boolean enabled = node.data.getBoolean("Scale9Enable", false);
        int x = enabled ? node.data.getInt("Scale9OriginX", 0) : w / 3;
        int y = enabled ? node.data.getInt("Scale9OriginY", 0) : h / 3;
        int[] values = {x, enabled ? w - x - node.data.getInt("Scale9Width", w) : w / 3, y, enabled ? h - y - node.data.getInt("Scale9Height", h) : h / 3};
        JCheckBox use = patchToggle(node, w, h);
        JPanel fields = new JPanel(new GridLayout(2, 2, 8, 6));
        fields.setOpaque(false);
        String[] names = {"左", "右", "上", "下"};
        JSpinner[] inputs = new JSpinner[4];
        JLabel status = Style.label(" ", Style.SMALL, Style.DIM);
        Drawable normal = region instanceof TextureAtlas.AtlasRegion ? new SpriteDrawable(new TextureAtlas.AtlasSprite((TextureAtlas.AtlasRegion) region)) : new TextureRegionDrawable(region);
        Runnable preview = () -> {
            try {
                patch(use.isSelected(), w, h, values[0], values[1], values[2], values[3]);
                if (use.isSelected()) {
                    image.setDrawable(new NinePatchDrawable(new NinePatch(region, values[0], values[1], values[2], values[3])));
                    status.setText("拉伸区   " + (w - values[0] - values[1]) + " × " + (h - values[2] - values[3]) + "    ·    画布实时预览");
                } else {
                    image.setDrawable(normal);
                    status.setText(enabled ? "已取消九宫格    ·    画布恢复普通图片" : "当前未启用九宫格    ·    勾选后可设置边距并实时预览");
                }
                status.setForeground(Style.DIM);
            } catch (IllegalArgumentException e) {
                status.setText(e.getMessage());
                status.setForeground(Style.GOLD);
            }
        };
        for (int i = 0; i < 4; i++) {
            final int k = i;
            int max = i < 2 ? w : h;
            values[i] = Math.max(0, Math.min(max, values[i]));
            inputs[i] = Style.spinner(new SpinnerNumberModel(values[i], 0, max, 1));
            inputs[i].setPreferredSize(new java.awt.Dimension(96, 30));
            ((JSpinner.DefaultEditor) inputs[i].getEditor()).getTextField().enableInputMethods(false);
            inputs[i].addChangeListener(e -> {
                values[k] = (int) inputs[k].getValue();
                preview.run();
            });
            JPanel cell = new JPanel(new BorderLayout(6, 0));
            cell.setOpaque(false);
            cell.add(Style.label(names[i], Style.SMALL, Style.DIM), BorderLayout.WEST);
            cell.add(inputs[i], BorderLayout.CENTER);
            fields.add(cell);
        }
        SlicePreview guides = new SlicePreview(region, values, inputs);
        guides.setBorder(BorderFactory.createLineBorder(Style.LINE, 1, true));
        for (JSpinner input : inputs) input.addChangeListener(e -> guides.repaint());
        use.addActionListener(e -> preview.run());
        preview.run();

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);
        panel.add(use, BorderLayout.NORTH);
        panel.add(guides, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.setOpaque(false);
        south.add(Style.label("拖动预览上的辅助线可调整边距", Style.SMALL, Style.DIM), BorderLayout.NORTH);
        south.add(fields, BorderLayout.CENTER);
        south.add(status, BorderLayout.SOUTH);
        panel.add(south, BorderLayout.SOUTH);

        Dialogs.Sheet sheet = new Dialogs.Sheet(owner, "九宫格", String.valueOf(node));
        sheet.content(panel);
        boolean[] accepted = {false};
        JButton cancel = Style.button("取消", sheet::close);
        JButton apply = Style.primary("应用", () -> {
            try {
                for (JSpinner input : inputs) input.commitEdit();
                for (int i = 0; i < 4; i++) values[i] = (Integer) inputs[i].getValue();
                Map<String, JsonValue> next = patch(use.isSelected(), w, h, values[0], values[1], values[2], values[3]);
                // 未修改任何项时直接关闭：避免在普通图片上仅点击「应用」就写入 Scale9Enable:false 并产生一条撤销记录
                boolean changed = false;
                for (Map.Entry<String, JsonValue> item : next.entrySet()) {
                    JsonValue before = node.data.get(item.getKey());
                    JsonValue after = item.getValue();
                    if (after.isBoolean()) {
                        if ((before != null && before.asBoolean()) != after.asBoolean()) { changed = true; break; }
                    } else if (before == null || !before.isNumber() || before.asInt() != after.asInt()) {
                        changed = true;
                        break;
                    }
                }
                if (!changed) {
                    accepted[0] = true;
                    sheet.close();
                    return;
                }
                Map<String, JsonValue> previous = new LinkedHashMap<>();
                for (String key : next.keySet()) previous.put(key, node.data.get(key));
                Drawable result = image.getDrawable();
                Runnable redo = () -> apply(node, image, result, next);
                redo.run();
                history.record(node, false, () -> apply(node, image, original, previous), redo);
                accepted[0] = true;
                sheet.close();
            } catch (java.text.ParseException | IllegalArgumentException ex) {
                status.setText(ex instanceof IllegalArgumentException ? ex.getMessage() : "请检查边距，拉伸区必须大于零");
                status.setForeground(Style.GOLD);
            }
        });
        sheet.buttons(cancel, apply);
        sheet.defaultButton(apply);
        sheet.show();
        if (!accepted[0]) image.setDrawable(original);
    }
}

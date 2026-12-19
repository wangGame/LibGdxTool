package com.kw.gdx.layout;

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
import com.kw.gdx.layout.LayoutDocument.Node;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

final class Artwork {
    /**
     * 灰度原来的大小,顺道将位置更新一下
     *
     * @param scene
     * @param history
     * @param n
     */
    static void originalSize(PreviewScene scene, History history, Node n) {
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
    static void replaceFont(PreviewScene scene, History h, Node n, Path file) {
        Label label = (Label) scene.actors.get(n);
        Label.LabelStyle before = label.getStyle();
        Label.LabelStyle after = new Label.LabelStyle(before);
        after.font = scene.font(file);
        JsonValue ref = n.data.get("LabelBMFontFile_CNB");
        String original = ref.getString("Path");
        String path = scene.base.relativize(file).toString().replace('\\', '/');
        if (original.equals(path)) return;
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
    static boolean replaceable(PreviewScene scene, Node node) {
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
    static void replaceTexture(PreviewScene scene, History history, Node node, AssetIndex.Art art) {
        if (scene == null || node == null) throw new IllegalArgumentException("请先选择一张图片");
        if (art == null || !art.texture()) throw new IllegalArgumentException("请选择图片或合图子图");
        if (!(scene.actors.get(node) instanceof Image)) throw new IllegalArgumentException("请先选择一张图片");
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
        Drawable before = image.getDrawable();
        Drawable after = drawable(node, scene.textureRegion(art));
        Runnable redo = () -> {
            put(file, "Path", path, true);
            put(file, "Plist", plist, true);
            put(file, "Type", type, true);
            image.setDrawable(after);
        };
        Runnable undo = () -> {
            put(file, "Path", oldPath, hadPath);
            put(file, "Plist", oldPlist, hadPlist);
            put(file, "Type", oldType, hadType);
            image.setDrawable(before);
        };
        redo.run();
        history.record(node, false, undo, redo);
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
    static int[] nineMargins(Node node, int w, int h) {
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
    static Map<String, JsonValue> patch(boolean enabled, int width, int height, int left, int right, int top, int bottom) {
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
    static void editPatch(JFrame owner, PreviewScene scene, History history, Node node) {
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
        JCheckBox use = new JCheckBox("启用九宫格    " + w + " × " + h + " px", true);
        JPanel panel = new JPanel(new BorderLayout(8, 10));
        JPanel fields = new JPanel(new GridLayout(2, 4, 6, 6));
        String[] names = {"左", "右", "上", "下"};
        JSpinner[] inputs = new JSpinner[4];
        JLabel status = new JLabel();
        panel.add(use, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.add(fields, BorderLayout.SOUTH);
        panel.add(body);
        panel.add(status, BorderLayout.SOUTH);
        Drawable normal = region instanceof TextureAtlas.AtlasRegion ? new SpriteDrawable(new TextureAtlas.AtlasSprite((TextureAtlas.AtlasRegion) region)) : new TextureRegionDrawable(region);
        Runnable preview = () -> {
            try {
                patch(use.isSelected(), w, h, values[0], values[1], values[2], values[3]);
                if (use.isSelected()) {
                    image.setDrawable(new NinePatchDrawable(new NinePatch(region, values[0], values[1], values[2], values[3])));
                    status.setText("拉伸区   " + (w - values[0] - values[1]) + " × " + (h - values[2] - values[3]) + "    ·    画布实时预览");
                } else {
                    image.setDrawable(normal);
                    status.setText("恢复普通图片");
                }
            } catch (IllegalArgumentException e) {
                status.setText(e.getMessage());
            }
        };
        for (int i = 0; i < 4; i++) {
            final int k = i;
            int max = i < 2 ? w : h;
            values[i] = Math.max(0, Math.min(max, values[i]));
            inputs[i] = new JSpinner(new SpinnerNumberModel(values[i], 0, max, 1));
            ((JSpinner.DefaultEditor) inputs[i].getEditor()).getTextField().enableInputMethods(false);
            inputs[i].addChangeListener(e -> {
                values[k] = (int) inputs[k].getValue();
                preview.run();
            });
            fields.add(new JLabel(names[i]));
            fields.add(inputs[i]);
        }
        SlicePreview guides = new SlicePreview(region, values, inputs);
        body.add(guides);
        for (JSpinner input : inputs) input.addChangeListener(e -> guides.repaint());
        use.addActionListener(e -> preview.run());
        preview.run();
        boolean accepted = false;
        try {
            while (JOptionPane.showConfirmDialog(owner, panel, "九宫格  ·  " + node, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                try {
                    for (JSpinner input : inputs) input.commitEdit();
                    Map<String, JsonValue> next = patch(use.isSelected(), w, h, values[0], values[1], values[2], values[3]);
                    Map<String, JsonValue> previous = new LinkedHashMap<>();
                    for (String key : next.keySet()) previous.put(key, node.data.get(key));
                    Drawable result = image.getDrawable();
                    Runnable redo = () -> apply(node, image, result, next);
                    redo.run();
                    history.record(node, false, () -> apply(node, image, original, previous), redo);
                    accepted = true;
                    break;
                } catch (java.text.ParseException | IllegalArgumentException ex) {
                    status.setText("请检查边距，拉伸区必须大于零");
                }
            }
        } finally {
            if (!accepted) image.setDrawable(original);
        }
    }
}

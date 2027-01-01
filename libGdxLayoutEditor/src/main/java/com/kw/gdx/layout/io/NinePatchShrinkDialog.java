package com.kw.gdx.layout.io;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.spinner;

import com.kw.gdx.layout.io.NinePatchPreview;
import com.kw.gdx.layout.io.NinePatchShrink;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;


import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;


/**
 * 九宫格压缩导出弹窗：拖动辅助线或输入四边角区尺寸，把大图四角拼成小图，
 * 导出 PNG 与九宫格参数 JSON。参数字段与编辑器 / Cocos 的 Scale9 一致。
 */
public final class NinePatchShrinkDialog {
    private final java.awt.Component owner;
    private final Path source;
    private final Consumer<String> status;

    public NinePatchShrinkDialog(java.awt.Component owner, Path source, Consumer<String> status) {
        this.owner = owner;
        this.source = source;
        this.status = status;
    }

    /** 打开弹窗；无图或读图失败时通过状态栏反馈并返回。 */
    public void show() {
        show(source.getParent(), folder -> {});
    }

    public void show(Path directory, Consumer<Path> exported) {
        BufferedImage image;
        try {
            image = ImageIO.read(source.toFile());
        } catch (Exception ex) {
            if (status != null) status.accept("无法读取图片：" + source);
            return;
        }
        if (image == null) {
            if (status != null) status.accept("不是可识别的图片：" + source);
            return;
        }
        int w = image.getWidth(), h = image.getHeight();
        int[] values = {Math.min(30, w / 3), Math.min(30, w / 3), Math.min(30, h / 3), Math.min(30, h / 3)};
        JSpinner[] inputs = new JSpinner[4];
        String[] names = {"左 a", "右 b", "上 c", "下 d"};
        JPanel fields = new JPanel(new java.awt.GridLayout(2, 2, 8, 6));
        fields.setOpaque(false);

        ResultView resultView = new ResultView();
        resultView.setPreferredSize(new Dimension(180, 250));
        javax.swing.JLabel size = label(" ", SMALL, MINT);
        javax.swing.JLabel hint = label(" ", SMALL, GOLD);
        final Dialogs.Sheet[] box = new Dialogs.Sheet[1];

        // 统一刷新：结果预览、尺寸/压缩比、错误提示；参数非法只提示不写盘
        Runnable refresh = () -> {
            for (int i = 0; i < 4; i++) {
                int cap = i < 2 ? w - 1 - values[i ^ 1] : h - 1 - values[i ^ 1];
                SpinnerNumberModel m = (SpinnerNumberModel) inputs[i].getModel();
                m.setMaximum(cap);
            }
            try {
                NinePatchShrink.Result r = NinePatchShrink.shrink(image, values[0], values[1], values[2], values[3]);
                resultView.setImage(r.image);
                int saved = (int) Math.round(100d * (1d - (double) (r.width() * r.height()) / (w * h)));
                size.setText("小图 " + r.width() + " × " + r.height() + "    ·    省 " + saved + "%");
                size.setForeground(MINT);
                hint.setText(" ");
                if (box[0] != null) box[0].note(" ", false);
            } catch (IllegalArgumentException ex) {
                size.setText(" ");
                hint.setText(ex.getMessage());
                if (box[0] != null) box[0].note(ex.getMessage(), true);
            }
        };

        for (int i = 0; i < 4; i++) {
            final int k = i;
            int max = i < 2 ? w - 1 - values[i ^ 1] : h - 1 - values[i ^ 1];
            inputs[i] = spinner(new SpinnerNumberModel(values[i], 0, max, 1));
            inputs[i].setPreferredSize(new Dimension(96, 30));
            ((JSpinner.DefaultEditor) inputs[i].getEditor()).getTextField().enableInputMethods(false);
            inputs[i].addChangeListener(e -> {
                values[k] = (Integer) inputs[k].getValue();
                refresh.run();
            });
            JPanel cell = new JPanel(new BorderLayout(6, 0));
            cell.setOpaque(false);
            cell.add(label(names[i], SMALL, DIM), BorderLayout.WEST);
            cell.add(inputs[i], BorderLayout.CENTER);
            fields.add(cell);
        }

        NinePatchPreview preview = new NinePatchPreview(image, values, inputs, refresh);
        preview.setBorder(BorderFactory.createLineBorder(Style.LINE, 1, true));

        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.add(label("压缩结果", BOLD, TEXT), BorderLayout.NORTH);
        right.add(resultView, BorderLayout.CENTER);
        JPanel resultFoot = new JPanel();
        resultFoot.setOpaque(false);
        resultFoot.add(size);
        right.add(resultFoot, BorderLayout.SOUTH);

        JPanel center = new JPanel(new java.awt.GridLayout(1, 2, 14, 0));
        center.setOpaque(false);
        center.add(preview);
        center.add(right);

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);
        panel.add(label("原图 " + w + " × " + h + "    ·    拖动绿 / 黄辅助线或输入角区尺寸，中间拉伸区将被压掉",
                SMALL, DIM), BorderLayout.NORTH);
        panel.add(center, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setOpaque(false);
        south.add(fields, BorderLayout.NORTH);
        south.add(hint, BorderLayout.CENTER);
        south.add(label("导出：小 PNG + 九宫格参数 JSON（Scale9Enable / OriginX / OriginY / Width / Height）",
                SMALL, DIM), BorderLayout.SOUTH);
        panel.add(south, BorderLayout.SOUTH);

        Dialogs.Sheet sheet = new Dialogs.Sheet(owner, "九宫格压缩导出", source.getFileName().toString());
        box[0] = sheet;
        sheet.content(panel);
        JButton cancel = button("取消", sheet::close);
        JButton export = primary("导出", () -> {
            try {
                for (JSpinner in : inputs) in.commitEdit();
                for (int i = 0; i < 4; i++) values[i] = (Integer) inputs[i].getValue();
                final NinePatchShrink.Result result = NinePatchShrink.shrink(image, values[0], values[1], values[2], values[3]);
                File picked = Dialogs.saveFile(owner, "导出九宫格小图",
                        directory.toFile(),
                        new File(directory.toFile(), baseName(source) + "_9.png"),
                        new javax.swing.filechooser.FileNameExtensionFilter("PNG 图片", "png"), "导出");
                if (picked == null) return;
                Path png = picked.toPath();
                if (!png.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                    png = png.resolveSibling(png.getFileName() + ".png");
                Path json = png.resolveSibling(stripPng(png.getFileName().toString()) + ".json");
                if (Files.exists(png) && !Dialogs.confirm(owner, "覆盖文件",
                        "已存在：" + png.getFileName() + "\n\n是否覆盖？", "覆盖", true)) return;
                NinePatchShrink.write(result, png, json);
                exported.accept(png.toAbsolutePath().getParent());
                if (status != null) status.accept("已导出九宫格小图    " + result.width() + " × " + result.height()
                        + "    ·    " + png.getFileName() + " + " + json.getFileName());
                sheet.close();
            } catch (Exception ex) {
                sheet.note(ex.getMessage() == null ? ex.toString() : ex.getMessage(), true);
            }
        });
        sheet.buttons(cancel, export);
        sheet.defaultButton(export);
        refresh.run();
        sheet.show();
    }

    private static final class ResultView extends JComponent {
        private BufferedImage img;
        public void setImage(BufferedImage image) { this.img = image; repaint(); }
        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(Style.BACK);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (img == null) return;
            float zoom = Math.min((getWidth() - 16f) / img.getWidth(), (getHeight() - 16f) / img.getHeight());
            int iw = Math.max(1, Math.round(img.getWidth() * zoom)), ih = Math.max(1, Math.round(img.getHeight() * zoom));
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(img, (getWidth() - iw) / 2, (getHeight() - ih) / 2, iw, ih, null);
            g2.dispose();
        }
    }

    private static String baseName(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String stripPng(String name) {
        return name.replaceAll("(?i)\\.png$", "");
    }
}

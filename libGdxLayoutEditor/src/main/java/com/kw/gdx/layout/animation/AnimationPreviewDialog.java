package com.kw.gdx.layout.animation;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.check;
import static com.kw.gdx.layout.ui.Style.combo;
import static com.kw.gdx.layout.ui.Style.field;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.row;

import com.kw.gdx.layout.animation.AnimationPreview;
import com.kw.gdx.layout.asset.AnimAssets;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;



import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * 「动画预览」弹窗：按指定布局尺寸播放 Spine 动画与 libGDX 粒子特效。
 * 画面由 AnimationPreview 在编辑器现有 GL 上下文中离屏渲染后回读显示，不创建第二个 OpenGL 画布。
 */
public final class AnimationPreviewDialog {
    private static final int PREVIEW_W = 360;
    private static final int PREVIEW_H = 520;
    private static final String[] SPEEDS = {"0.25×", "0.5×", "1×", "1.5×", "2×"};

    private final JDialog dialog;
    private final Board board;
    private final Path root;
    private final AnimationPreview preview = new AnimationPreview();
    private final PreviewCanvas canvas = new PreviewCanvas();
    private final JLabel note = label(" ", SMALL, DIM);
    private final JLabel spineMeta = label(" ", SMALL, DIM);
    private final JLabel particleMeta = label(" ", SMALL, DIM);
    private final JTextField widthField = field(), heightField = field();
    private final JComboBox<String> spineCombo = combo(), animCombo = combo(), skinCombo = combo();
    private final JComboBox<String> attachCombo = combo(), particleCombo = combo(), speedCombo = combo();
    private final JButton playPause = button("暂停"), restart = button("重播");
    private final JButton chooseTexture = button("选择图片…"), clearOverrides = button("恢复原贴图");
    private final JCheckBox loopCheck = check("循环", true);
    private final JTabbedPane tabs = new JTabbedPane();
    private final JPanel spineTab = new JPanel(), particleTab = new JPanel();
    private final Map<String, Path> spineNames = new LinkedHashMap<>();
    private final Map<String, Path> particleNames = new LinkedHashMap<>();
    private final Map<String, Path> overrides = new LinkedHashMap<>();
    private boolean updating, closed, playing = true;

    public AnimationPreviewDialog(Component anchor, Board board, Path assetRoot, float layoutWidth, float layoutHeight) {
        this.board = board;
        this.root = assetRoot;
        Window owner = anchor instanceof Window ? (Window) anchor
                : anchor == null ? null : SwingUtilities.getWindowAncestor(anchor);
        dialog = new JDialog(owner, "动画预览", Dialog.ModalityType.MODELESS);
        dialog.setUndecorated(true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBackground(PANEL);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 14, 12, 14)));

        // ---- 标题栏 ----
        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        JLabel title = label("动画预览", BOLD, TEXT);
        JLabel sub = label("Spine 动画 / 粒子特效 · 按布局尺寸查看显示效果", SMALL, MINT);
        JPanel titleRow = row(title, sub);
        head.add(titleRow, BorderLayout.WEST);
        JButton shut = button("×", this::close);
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        shut.setToolTipText("关闭 (Esc)");
        head.add(shut, BorderLayout.EAST);
        drag(titleRow, title, sub);
        content.add(head, BorderLayout.NORTH);

        // ---- 左侧控制区 ----
        widthField.setPreferredSize(new Dimension(76, 30));
        heightField.setPreferredSize(new Dimension(76, 30));
        widthField.enableInputMethods(false);
        heightField.enableInputMethods(false);
        widthField.setText(String.valueOf(Math.max(1, Math.round(layoutWidth))));
        heightField.setText(String.valueOf(Math.max(1, Math.round(layoutHeight))));
        JButton applySize = button("应用尺寸", this::applyLayoutSize);
        JPanel sizeRow = new JPanel(new BorderLayout(6, 0));
        sizeRow.setOpaque(false);
        JLabel sizeLabel = label("布局尺寸", SMALL, MINT);
        sizeLabel.setPreferredSize(new Dimension(58, 28));
        sizeRow.add(sizeLabel, BorderLayout.WEST);
        sizeRow.add(row(widthField, label("×", SMALL, DIM), heightField, label("px", SMALL, DIM), applySize),
                BorderLayout.CENTER);
        widthField.addActionListener(e -> applyLayoutSize());
        heightField.addActionListener(e -> applyLayoutSize());

        buildSpineTab();
        buildParticleTab();
        tabs.addTab("Spine 动画", spineTab);
        tabs.addTab("粒子特效", particleTab);
        tabs.setPreferredSize(new Dimension(338, 430));
        Style.tabs(tabs);

        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setOpaque(false);
        left.setPreferredSize(new Dimension(338, 520));
        JPanel sizeBox = new JPanel(new BorderLayout(0, 4));
        sizeBox.setOpaque(false);
        sizeBox.add(sizeRow, BorderLayout.NORTH);
        JLabel sizeHint = label("布局尺寸只用于预览取景与裁剪，不会修改当前布局文件", SMALL, DIM);
        sizeBox.add(sizeHint, BorderLayout.SOUTH);
        left.add(sizeBox, BorderLayout.NORTH);
        left.add(tabs, BorderLayout.CENTER);

        JPanel body = new JPanel(new BorderLayout(12, 0));
        body.setOpaque(false);
        body.add(left, BorderLayout.WEST);
        body.add(canvas, BorderLayout.CENTER);
        content.add(body, BorderLayout.CENTER);

        // ---- 底部控制区 ----
        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.setOpaque(false);
        note.setBorder(new EmptyBorder(0, 0, 0, 4));
        footer.add(note, BorderLayout.CENTER);
        playPause.setToolTipText("暂停 / 继续播放当前动画");
        restart.setToolTipText("从头重新播放当前动画（自动恢复播放）");
        playPause.addActionListener(e -> {
            playing = !playing;
            preview.setPlaying(playing);
            playPause.setText(playing ? "暂停" : "播放");
            note(playing ? "已继续播放" : "已暂停", false);
        });
        restart.addActionListener(e -> {
            playing = true;
            preview.setPlaying(true);
            playPause.setText("暂停");
            preview.restart();
            note("已从头重播", false);
        });
        for (String s : SPEEDS) speedCombo.addItem(s);
        speedCombo.setSelectedItem("1×");
        speedCombo.setPreferredSize(new Dimension(74, 30));
        speedCombo.setToolTipText("播放速度倍率");
        speedCombo.addActionListener(e -> {
            if (updating) return;
            String value = String.valueOf(speedCombo.getSelectedItem()).replace("×", "").trim();
            try {
                preview.setSpeed(Float.parseFloat(value));
            } catch (NumberFormatException ignored) {
            }
        });
        loopCheck.setToolTipText("循环播放当前动画 / 粒子");
        loopCheck.addActionListener(e -> preview.setLoop(loopCheck.isSelected()));
        footer.add(row(playPause, restart, speedCombo, loopCheck), BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);

        dialog.setContentPane(content);
        dialog.getRootPane().registerKeyboardAction(e -> close(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                detach();
            }
        });

        // ---- 扫描资源并接上预览 ----
        prepareChoices();
        preview.setLayout(widthFieldValue(layoutWidth), heightFieldValue(layoutHeight));
        preview.setViewSize(PREVIEW_W, PREVIEW_H);
        preview.setListener(new AnimationPreview.Listener() {
            @Override
            public void info(List<String> animations, List<String> skins, List<String> attachments,
                             String animation, String skin) {
                runOnEdt(() -> applySpineInfo(animations, skins, attachments, animation, skin));
            }

            @Override
            // 接收 GL 线程的异常并切回 EDT 显示，避免跨线程改 Swing。
            public void error(String message) {
                runOnEdt(() -> showError(message));
            }

            @Override
            public void frame(BufferedImage image) {
                runOnEdt(() -> canvas.setImage(image));
            }
        });
        tabs.addChangeListener(e -> {
            if (updating) return;
            if (tabs.getSelectedIndex() == 0) {
                preview.setMode(AnimationPreview.Mode.SPINE);
                canvas.setMessage("Spine 动画预览");
                note("Spine 动画预览", false);
            } else {
                preview.setMode(AnimationPreview.Mode.PARTICLE);
                canvas.setMessage("粒子特效预览");
                note("粒子特效预览", false);
            }
        });
        board.attachPreview(preview);
        if (spineCombo.getItemCount() > 0) {
            spineCombo.setSelectedIndex(0);
        } else {
            spineMeta.setText("未找到 Spine 资源（需要 .json / .skel 与同名或同目录唯一的 .atlas）");
            canvas.setMessage("未找到可预览的 Spine 资源");
        }
    }

    // 构建 Spine 标签页：骨架文件、动画、皮肤、速度等控件。
    private void buildSpineTab() {
        spineTab.setOpaque(false);
        spineTab.setLayout(new BoxLayout(spineTab, BoxLayout.Y_AXIS));
        spineTab.setBorder(new EmptyBorder(8, 8, 8, 8));

        spineCombo.setToolTipText("项目内带 .atlas 贴图集的 Spine 骨骼文件");
        spineCombo.addActionListener(e -> {
            if (updating) return;
            Path selected = spineNames.get(String.valueOf(spineCombo.getSelectedItem()));
            if (selected == null) return;
            overrides.clear();
            clearOverrides.setEnabled(false);
            attachCombo.removeAllItems();
            preview.setOverrides(Collections.emptyMap());
            preview.setSpine(selected);
            canvas.setMessage("正在加载 Spine 动画…");
            note("正在加载 " + AnimAssets.display(root, selected), false);
        });
        animCombo.addActionListener(e -> {
            if (updating) return;
            String name = (String) animCombo.getSelectedItem();
            if (name == null) return;
            preview.setAnimation(name);
            note("Spine 动画：" + name, false);
        });
        skinCombo.addActionListener(e -> {
            if (updating) return;
            String name = (String) skinCombo.getSelectedItem();
            if (name == null) return;
            preview.setSkin(name);
            note("Spine 皮肤：" + name, false);
        });
        attachCombo.setToolTipText("由 SpineActor.updateAttribute 替换贴图的附件（Region / Mesh）");
        chooseTexture.setToolTipText("选择一张项目图片替换当前附件的贴图，并立即在预览中查看效果");
        chooseTexture.addActionListener(e -> chooseOverrideTexture());
        clearOverrides.setEnabled(false);
        clearOverrides.setToolTipText("移除所有附件贴图替换，重新加载 Spine 原始贴图");
        clearOverrides.addActionListener(e -> {
            if (overrides.isEmpty()) return;
            overrides.clear();
            preview.setOverrides(Collections.emptyMap());
            clearOverrides.setEnabled(false);
            canvas.setMessage("正在恢复 Spine 原始贴图…");
            note("已恢复 Spine 原始贴图", false);
        });

        spineTab.add(fieldRow("Spine", spineCombo));
        spineTab.add(Box.createVerticalStrut(6));
        spineTab.add(fieldRow("动画", animCombo));
        spineTab.add(Box.createVerticalStrut(6));
        spineTab.add(fieldRow("皮肤", skinCombo));
        spineTab.add(Box.createVerticalStrut(10));
        spineTab.add(fieldRow("替换贴图", attachCombo));
        spineTab.add(Box.createVerticalStrut(6));
        JPanel overrideButtons = row(chooseTexture, clearOverrides);
        overrideButtons.setAlignmentX(Component.LEFT_ALIGNMENT);
        spineTab.add(overrideButtons);
        spineTab.add(Box.createVerticalStrut(8));
        spineMeta.setAlignmentX(Component.LEFT_ALIGNMENT);
        spineTab.add(spineMeta);
        spineTab.add(Box.createVerticalStrut(4));
        JLabel hint = label("替换贴图通过 SpineActor.updateAttribute 实时生效，可恢复原贴图。", SMALL, DIM);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        spineTab.add(hint);
        spineTab.add(Box.createVerticalGlue());
    }

    // 构建粒子标签页：特效文件、播放与速度控件。
    private void buildParticleTab() {
        particleTab.setOpaque(false);
        particleTab.setLayout(new BoxLayout(particleTab, BoxLayout.Y_AXIS));
        particleTab.setBorder(new EmptyBorder(8, 8, 8, 8));
        particleCombo.setToolTipText("项目内的 libGDX 粒子文件（.p 或首行为 p1 的粒子文本）");
        particleCombo.addActionListener(e -> {
            if (updating) return;
            Path selected = particleNames.get(String.valueOf(particleCombo.getSelectedItem()));
            if (selected == null) return;
            preview.setParticle(selected);
            canvas.setMessage("正在加载粒子特效…");
            note("正在加载粒子 " + AnimAssets.display(root, selected), false);
        });
        particleTab.add(fieldRow("粒子文件", particleCombo));
        particleTab.add(Box.createVerticalStrut(8));
        particleMeta.setAlignmentX(Component.LEFT_ALIGNMENT);
        particleTab.add(particleMeta);
        particleTab.add(Box.createVerticalStrut(4));
        JLabel hint = label("粒子贴图与粒子文件放在同一目录（或同目录唯一的 .atlas）。", SMALL, DIM);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        particleTab.add(hint);
        particleTab.add(Box.createVerticalStrut(4));
        JLabel hint2 = label("播放时按上方布局尺寸居中显示，超出布局范围的部分会被裁剪。", SMALL, DIM);
        hint2.setAlignmentX(Component.LEFT_ALIGNMENT);
        particleTab.add(hint2);
        particleTab.add(Box.createVerticalGlue());
    }

    private static JPanel fieldRow(String title, JComponent input) {
        JPanel line = new JPanel(new BorderLayout(6, 0));
        line.setOpaque(false);
        JLabel tag = label(title, SMALL, DIM);
        tag.setPreferredSize(new Dimension(56, 28));
        line.add(tag, BorderLayout.WEST);
        line.add(input, BorderLayout.CENTER);
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        line.setAlignmentX(Component.LEFT_ALIGNMENT);
        return line;
    }

    // 准备动画 / 皮肤下拉项与可替换附件贴图列表。
    private void prepareChoices() {
        updating = true;
        try {
            AnimAssets.Sources sources = AnimAssets.scan(root);
            spineNames.clear();
            spineCombo.removeAllItems();
            for (Path file : sources.spines) {
                String label = AnimAssets.display(root, file);
                spineNames.put(label, file);
                spineCombo.addItem(label);
            }
            particleNames.clear();
            particleCombo.removeAllItems();
            for (Path file : sources.particles) {
                String label = AnimAssets.display(root, file);
                particleNames.put(label, file);
                particleCombo.addItem(label);
            }
        } finally {
            updating = false;
        }
        if (particleCombo.getItemCount() > 0) {
            updating = true;
            particleCombo.setSelectedIndex(0);
            preview.setParticle(particleNames.get(String.valueOf(particleCombo.getSelectedItem())));
            updating = false;
            particleMeta.setText("找到 " + particleCombo.getItemCount() + " 个粒子文件");
        } else {
            particleMeta.setText("未找到粒子文件（.p 或首行为 p1 的粒子文本）");
        }
        attachCombo.setEnabled(false);
        chooseTexture.setEnabled(false);
    }

    private void applySpineInfo(List<String> animations, List<String> skins, List<String> attachments,
                                String animation, String skin) {
        if (closed) return;
        updating = true;
        try {
            animCombo.removeAllItems();
            for (String a : animations) animCombo.addItem(a);
            if (animation != null && !animation.isEmpty()) animCombo.setSelectedItem(animation);
            skinCombo.removeAllItems();
            for (String s : skins) skinCombo.addItem(s);
            if (skin != null && !skin.isEmpty()) skinCombo.setSelectedItem(skin);
            attachCombo.removeAllItems();
            for (String a : attachments) attachCombo.addItem(a);
        } finally {
            updating = false;
        }
        boolean hasAnim = !animations.isEmpty();
        animCombo.setEnabled(hasAnim);
        skinCombo.setEnabled(skins.size() > 1);
        attachCombo.setEnabled(!attachments.isEmpty());
        chooseTexture.setEnabled(!attachments.isEmpty());
        clearOverrides.setEnabled(!overrides.isEmpty());
        StringBuilder meta = new StringBuilder();
        meta.append(animations.size()).append(" 个动画 · ").append(skins.size()).append(" 个皮肤");
        if (!attachments.isEmpty()) meta.append(" · ").append(attachments.size()).append(" 个可替换附件");
        spineMeta.setText(meta.toString());
        if (!hasAnim) {
            canvas.setMessage("该 Spine 文件没有动画，可在右侧查看静态姿势");
            note("Spine 已加载，但没有可播放的动画", false);
        } else {
            note("Spine 已加载：" + animation + (skins.size() > 1 ? " · 皮肤 " + skin : ""), false);
        }
    }

    // 为选中的附件选择替换贴图。
    private void chooseOverrideTexture() {
        String attachment = (String) attachCombo.getSelectedItem();
        if (attachment == null) {
            note("请先加载 Spine 并选择要替换的附件", true);
            return;
        }
        File start = root != null && Files.isDirectory(root) ? root.toFile() : null;
        File chosen = Dialogs.openFile(dialog, "选择替换贴图", start,
                new FileNameExtensionFilter("图片 (*.png, *.jpg, *.jpeg)", "png", "jpg", "jpeg"));
        if (chosen == null) return;
        Path image = chosen.toPath().toAbsolutePath().normalize();
        if (!Files.isRegularFile(image)) {
            note("图片不存在：" + image, true);
            return;
        }
        overrides.put(attachment, image);
        preview.setOverrides(overrides);
        clearOverrides.setEnabled(true);
        canvas.setMessage("正在应用替换贴图…");
        note("替换附件 " + attachment + " → " + image.getFileName(), false);
    }

    // 把输入的宽高同步到离屏预览区域。
    private void applyLayoutSize() {
        int w, h;
        try {
            w = Integer.parseInt(widthField.getText().trim());
            h = Integer.parseInt(heightField.getText().trim());
            if (w < 1 || h < 1 || w > 100000 || h > 100000) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            note("布局宽高请输入正整数（1 ~ 100000）", true);
            return;
        }
        preview.setLayout(w, h);
        note("已应用预览布局尺寸 " + w + " × " + h + "（不会修改当前布局）", false);
    }

    private static float widthFieldValue(float value) {
        return value >= 1 ? value : 1080f;
    }

    private static float heightFieldValue(float value) {
        return value >= 1 ? value : 1920f;
    }

    private void showError(String message) {
        if (closed) return;
        note(message == null ? "预览加载失败" : message, true);
        canvas.setMessage(message == null ? "预览加载失败" : message);
    }

    private void note(String message, boolean error) {
        boolean empty = message == null || message.trim().isEmpty();
        note.setText(empty ? " " : message);
        note.setForeground(error ? GOLD : DIM);
        note.setToolTipText(empty ? null : message);
    }

    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) action.run();
        else SwingUtilities.invokeLater(action);
    }

    // 显示弹窗并请求首帧渲染。
    public void show(Component anchor) {
        ImeGuard.disable(dialog);
        dialog.pack();
        dialog.setLocationRelativeTo(anchor);
        dialog.setVisible(true);
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void toFront() {
        dialog.toFront();
        dialog.requestFocus();
    }

    public void close() {
        dialog.dispose();
    }

    // 关闭时停止渲染并解绑预览监听。
    private void detach() {
        if (closed) return;
        closed = true;
        preview.setListener(null);
        board.detachPreview(preview);
    }

    private void drag(Component... targets) {
        MouseAdapter mover = new MouseAdapter() {
            private Point pressed, origin;

            @Override
            public void mousePressed(MouseEvent e) {
                pressed = e.getLocationOnScreen();
                origin = dialog.getLocation();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (pressed == null || origin == null) return;
                Point now = e.getLocationOnScreen();
                dialog.setLocation(origin.x + now.x - pressed.x, origin.y + now.y - pressed.y);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                pressed = null;
            }
        };
        for (Component target : targets) {
            if (target == null) continue;
            target.addMouseListener(mover);
            target.addMouseMotionListener(mover);
            target.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
    }

    /** 独立绘制的预览面板：绘制离屏回读的 BufferedImage 或加载/错误提示。 */
    private static final class PreviewCanvas extends JPanel {
        private BufferedImage image;
        private String message = "请选择要预览的资源";

        public PreviewCanvas() {
            setOpaque(false);
            setPreferredSize(new Dimension(PREVIEW_W + 16, PREVIEW_H + 16));
        }

        // 更新预览图片。
        public void setImage(BufferedImage image) {
            this.image = image;
            this.message = null;
            repaint();
        }

        // 更新预览状态文案。
        public void setMessage(String message) {
            this.image = null;
            this.message = message;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setColor(BACK);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
            g2.setColor(LINE);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
            BufferedImage img = image;
            if (img != null) {
                int iw = img.getWidth(), ih = img.getHeight();
                double scale = Math.min((w - 16.0) / iw, (h - 16.0) / ih);
                int dw = Math.max(1, (int) Math.round(iw * scale));
                int dh = Math.max(1, (int) Math.round(ih * scale));
                int x = (w - dw) / 2, y = (h - dh) / 2;
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(img, x, y, dw, dh, null);
            } else if (message != null) {
                g2.setFont(SMALL);
                g2.setColor(DIM);
                FontMetrics fm = g2.getFontMetrics();
                // 按面板宽度折行绘制提示文本
                int maxWidth = Math.max(40, w - 32);
                List<String> lines = new ArrayList<>();
                StringBuilder line = new StringBuilder();
                for (int i = 0; i < message.length(); i++) {
                    char ch = message.charAt(i);
                    if (ch == '\n' || fm.stringWidth(line.toString() + ch) > maxWidth) {
                        lines.add(line.toString());
                        line.setLength(0);
                        if (ch == '\n') continue;
                    }
                    line.append(ch);
                }
                if (line.length() > 0) lines.add(line.toString());
                int lineHeight = fm.getHeight();
                int total = lines.size() * lineHeight;
                int y = Math.max(20, (h - total) / 2) + fm.getAscent();
                for (String text : lines) {
                    int x = Math.max(12, (w - fm.stringWidth(text)) / 2);
                    g2.drawString(text, x, y);
                    y += lineHeight;
                }
            }
            g2.dispose();
        }
    }
}

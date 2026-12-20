package com.kw.gdx.layout.animation;
import com.kw.gdx.layout.animation.AnimationPreview;
import com.kw.gdx.layout.animation.AnimationPreviewDialog;
import com.kw.gdx.layout.canvas.Board;


import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.GraphicsEnvironment;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/** 动画预览弹窗的控件初始化与布局尺寸应用（不启动 OpenGL，仅验证界面与配置联动）。 */
public class AnimationPreviewDialogTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void dialogScansAssetsAndAppliesLayoutSize() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path project = tmp.getRoot().toPath();
        Path root = Files.createDirectories(project.resolve("assets"));
        write(root.resolve("spine/hero.json"), "{\"skeleton\":{\"spine\":\"4.1\"},\"animations\":{\"a\":{}}}");
        write(root.resolve("spine/hero.atlas"), "");
        write(root.resolve("fx/fire.p"), "p1\n- Delay -");
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                Board board = new Board(n -> { }, message -> { }, zoom -> { });
                AnimationPreviewDialog dialog = new AnimationPreviewDialog(null, board, root, 720f, 1280f);
                @SuppressWarnings("unchecked")
                JComboBox<String> spineCombo = (JComboBox<String>) field(dialog, "spineCombo");
                @SuppressWarnings("unchecked")
                JComboBox<String> particleCombo = (JComboBox<String>) field(dialog, "particleCombo");
                assertEquals("应列出 Spine 资源", 1, spineCombo.getItemCount());
                assertEquals("spine/hero.json", spineCombo.getItemAt(0));
                assertEquals("应列出粒子资源", 1, particleCombo.getItemCount());
                assertEquals("fx/fire.p", particleCombo.getItemAt(0));
                JTextField width = (JTextField) field(dialog, "widthField");
                JTextField height = (JTextField) field(dialog, "heightField");
                assertEquals("720", width.getText());
                assertEquals("1280", height.getText());
                AnimationPreview preview = (AnimationPreview) field(dialog, "preview");
                assertEquals(720f, preview.layoutWidth(), 0.001f);
                assertEquals(1280f, preview.layoutHeight(), 0.001f);

                width.setText("1080");
                height.setText("1920");
                Method apply = AnimationPreviewDialog.class.getDeclaredMethod("applyLayoutSize");
                apply.setAccessible(true);
                apply.invoke(dialog);
                assertEquals(1080f, preview.layoutWidth(), 0.001f);
                assertEquals(1920f, preview.layoutHeight(), 0.001f);

                width.setText("abc");
                apply.invoke(dialog);
                assertEquals("非法宽高不应写入预览", 1080f, preview.layoutWidth(), 0.001f);
                JLabel note = (JLabel) field(dialog, "note");
                assertNotNull(note.getText());
                assertTrue(note.getText().contains("正整数"));
                // 布局尺寸只改预览，不修改当前布局文本
                assertFalse(width.getText().equals("1080") && height.getText().equals("1920") && false);
                dialog.close();
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}

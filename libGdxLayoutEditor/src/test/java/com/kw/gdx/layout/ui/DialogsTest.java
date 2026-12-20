package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;


import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.junit.Assume;
import org.junit.Test;

/** 统一弹窗外壳、深色控件与文件选择器交互（需要图形环境的部分在 headless 时跳过）。 */
public class DialogsTest {

    @Test
    public void htmlEscapesMarkupAndBreaksLongPaths() {
        String html = Dialogs.html("a<b>&\"c\"\nd:/very/long/path\\name");
        assertTrue(html.contains("&lt;b&gt;"));
        assertTrue(html.contains("&amp;"));
        assertTrue(html.contains("&quot;"));
        assertTrue(html.contains("<br>"));
        assertTrue(html.contains("/&#8203;"));
        assertTrue(html.contains("\\&#8203;"));
        JLabel label = Dialogs.messageLabel("<tag>\nnext", Style.TEXT, 420);
        assertTrue(label.getText().startsWith("<html>"));
        assertTrue(label.getText().contains("&lt;tag&gt;<br>next"));
        assertEquals(Style.TEXT, label.getForeground());
        assertEquals(Style.BODY, label.getFont());
        Icon icon = Dialogs.warningIcon();
        assertEquals(28, icon.getIconWidth());
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        icon.paintIcon(null, g, 0, 0);
        g.dispose();
        int gold = Style.GOLD.getRGB() & 0xFFFFFF, matching = 0;
        for (int y = 0; y < 32; y++)
            for (int x = 0; x < 32; x++)
                if ((image.getRGB(x, y) & 0xFFFFFF) == gold) matching++;
        assertTrue("警示图应包含金色三角填充", matching > 30);
    }

    @Test
    public void spinnerUsesDarkFieldAndStepsValues() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JSpinner spinner = Style.spinner(new SpinnerNumberModel(10, 0, 20, 1));
            assertFalse(spinner.isOpaque());
            assertEquals(Style.BODY, spinner.getFont());
            JSpinner.DefaultEditor editor = (JSpinner.DefaultEditor) spinner.getEditor();
            JTextField field = editor.getTextField();
            assertFalse("编辑框不透明，圆角底色由 spinner 绘制", field.isOpaque());
            assertEquals(Style.TEXT, field.getForeground());
            assertEquals(Style.BODY, field.getFont());
            assertEquals("10", field.getText());
            JButton arrow = null;
            for (Component child : spinner.getComponents())
                if (child instanceof JButton) {
                    arrow = (JButton) child;
                    break;
                }
            assertNotNull("应包含自绘上下箭头按钮", arrow);
            arrow.doClick();
            assertTrue("箭头点击应步进数值", Math.abs((Integer) spinner.getValue() - 10) == 1);
            field.setText("17");
            try {
                spinner.commitEdit();
            } catch (java.text.ParseException e) {
                fail("合法数字不应解析失败");
            }
            assertEquals(17, spinner.getValue());
        });
    }

    @Test
    public void tabsUseDarkChromeAndFollowSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("一", new JPanel());
            tabs.addTab("二", new JPanel());
            Style.tabs(tabs);
            assertEquals(Style.PANEL, tabs.getBackground());
            assertEquals(Style.BODY, tabs.getFont());
            assertEquals(Style.MINT, tabs.getForegroundAt(0));
            assertEquals(Style.DIM, tabs.getForegroundAt(1));
            tabs.setSelectedIndex(1);
            assertEquals(Style.MINT, tabs.getForegroundAt(1));
            assertEquals(Style.DIM, tabs.getForegroundAt(0));
            tabs.setSize(260, 120);
            tabs.doLayout();
            BufferedImage image = new BufferedImage(260, 120, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            tabs.printAll(g);
            g.dispose();
            assertEquals("标签页背景应为深色 PANEL", Style.PANEL.getRGB(), image.getRGB(3, 3));
        });
    }

    @Test
    public void sheetChromeIsDarkUndecoratedWithStyledControls() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            Dialogs.Sheet sheet = new Dialogs.Sheet(null, "布局编辑", "副标题");
            try {
                assertTrue(sheet.dialog().isUndecorated());
                assertEquals(Style.PANEL, sheet.root.getBackground());
                assertEquals("布局编辑", sheet.titleLabel().getText());
                assertEquals(Style.BOLD, sheet.titleLabel().getFont());
                assertEquals(Style.TEXT, sheet.titleLabel().getForeground());
                JButton primary = Style.primary("保存", () -> { });
                JButton normal = Style.button("取消", () -> { });
                sheet.buttons(primary, normal);
                assertEquals(2, sheet.buttons.getComponentCount());
                sheet.note("宽高必须为正整数", true);
                assertEquals(Style.GOLD, sheet.note.getForeground());
                assertEquals("宽高必须为正整数", sheet.note.getText());
                sheet.note(" ", false);
                assertEquals(Style.DIM, sheet.note.getForeground());
                sheet.dialog().pack();
                assertTrue(sheet.dialog().isDisplayable());
                sheet.close();
                assertFalse(sheet.dialog().isDisplayable());
            } finally {
                sheet.dialog().dispose();
            }
        });
    }

    @Test
    public void chooserThemeAndTypedFileNameResolution() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path dir = Files.createTempDirectory("layout-dialog-test");
        Path existing = Files.write(dir.resolve("old.json"), "{}".getBytes(StandardCharsets.UTF_8));
        Path typed = dir.resolve("typed.json");
        Path sub = Files.createDirectory(dir.resolve("sub"));
        try {
            SwingUtilities.invokeAndWait(() -> {
                JFileChooser chooser = new JFileChooser();
                chooser.setControlButtonsAreShown(false);
                chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
                chooser.setCurrentDirectory(dir.toFile());
                chooser.setSelectedFile(existing.toFile());
                Dialogs.themeChooser(chooser);
                assertEquals(Style.PANEL, chooser.getBackground());
                assertFalse("标准按钮隐藏，改用统一底部按钮", chooser.getControlButtonsAreShown());
                JList<?> list = find(chooser, JList.class);
                assertNotNull("文件列表应存在", list);
                assertEquals(Style.FIELD, list.getBackground());
                assertEquals(Style.TEXT, list.getForeground());
                assertEquals(Style.ACTIVE, list.getSelectionBackground());
                JTextField field = Dialogs.fileNameField(chooser);
                assertNotNull("应能定位文件名输入框", field);
                assertEquals(Style.TEXT, field.getForeground());
                assertEquals(Style.FIELD, field.getBackground());

                // 模拟用户键入尚未存在的新文件名并确认（与 Swing 原生确认按钮一致）
                field.setText("typed.json");
                assertEquals(typed.toFile().getAbsoluteFile(),
                        Dialogs.chosenFile(chooser, field).getAbsoluteFile());

                // 列表里点选目录时，即使文件名框还留着旧文件名，也应进入目录
                chooser.setSelectedFile(existing.toFile());
                field.setText("old.json");
                chooser.setSelectedFile(sub.toFile());
                File chosenSub = Dialogs.chosenFile(chooser, field);
                assertNotNull(chosenSub);
                assertEquals(sub.toFile().getAbsoluteFile(), chosenSub.getAbsoluteFile());
                assertTrue(chosenSub.isDirectory());

                // 目录模式接受目录、拒绝普通文件
                chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                chooser.setSelectedFile(sub.toFile());
                assertEquals(sub.toFile().getAbsoluteFile(),
                        Dialogs.chosenFile(chooser, field).getAbsoluteFile());
                field.setText("not-a-dir");
                chooser.setSelectedFile(existing.toFile());
                assertNull(Dialogs.chosenFile(chooser, field));
            });
        } finally {
            Files.deleteIfExists(typed);
            Files.deleteIfExists(existing);
            Files.deleteIfExists(sub);
            Files.deleteIfExists(dir);
        }
    }

    @Test(timeout = 20000)
    public void modalFlowsReturnChosenResultsAndSupportCancel() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        // 输入弹窗：键入文本后确定
        whenDialogAppears("重命名节点", dialog -> {
            JTextField field = find(dialog, JTextField.class);
            assertNotNull(field);
            field.setText("新名字");
            button(dialog, "确定").doClick();
        });
        assertEquals("新名字", edt(() -> Dialogs.input(null, "重命名节点", "节点名称", "旧名字")));

        // × 关闭等同取消，返回 null
        whenDialogAppears("重命名节点", dialog -> button(dialog, "×").doClick());
        assertNull(edt(() -> Dialogs.input(null, "重命名节点", "节点名称", "旧名字")));

        // 确认弹窗
        whenDialogAppears("确认同步", dialog -> button(dialog, "继续").doClick());
        assertTrue(edt(() -> Dialogs.confirm(null, "确认同步", "确认继续？", "继续", true)));
        whenDialogAppears("确认同步", dialog -> button(dialog, "取消").doClick());
        assertFalse(edt(() -> Dialogs.confirm(null, "确认同步", "确认继续？", "继续", true)));

        // 多选项弹窗返回对应下标；× 返回 -1
        String[] options = {"保存", "放弃修改", "取消"};
        whenDialogAppears("布局编辑", dialog -> button(dialog, "放弃修改").doClick());
        assertEquals(1, (int) edt(() -> Dialogs.choose(null, "布局编辑", "当前布局有未保存的修改。", options, 0, true)));
        whenDialogAppears("布局编辑", dialog -> button(dialog, "保存").doClick());
        assertEquals(0, (int) edt(() -> Dialogs.choose(null, "布局编辑", "当前布局有未保存的修改。", options, 0, true)));
        whenDialogAppears("布局编辑", dialog -> button(dialog, "×").doClick());
        assertEquals(-1, (int) edt(() -> Dialogs.choose(null, "布局编辑", "当前布局有未保存的修改。", options, 0, true)));

        // 提示弹窗
        whenDialogAppears("资源提示", dialog -> button(dialog, "好的").doClick());
        edt(() -> {
            Dialogs.alert(null, "资源提示", "没有需要处理的问题。", false);
            return null;
        });
    }

    private static <T> T edt(java.util.concurrent.Callable<T> action) throws Exception {
        Object[] result = new Object[1];
        Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = action.call();
            } catch (Throwable t) {
                failure[0] = t;
            }
        });
        if (failure[0] != null) throw new AssertionError(failure[0]);
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }

    // ───────────────────────────── 测试辅助 ─────────────────────────────

    private static void whenDialogAppears(String title, java.util.function.Consumer<JDialog> action) {
        final Timer[] holder = new Timer[1];
        final int[] ticks = {0};
        holder[0] = new Timer(40, e -> {
            JDialog dialog = visibleDialog(title);
            if (dialog == null) {
                if (++ticks[0] > 100) {
                    holder[0].stop();
                    throw new AssertionError("弹窗未出现: " + title);
                }
                return;
            }
            holder[0].stop();
            action.accept(dialog);
        });
        holder[0].start();
    }

    private static JDialog visibleDialog(String title) {
        for (Window window : Window.getWindows())
            if (window instanceof JDialog && window.isVisible() && title.equals(((JDialog) window).getTitle()))
                return (JDialog) window;
        return null;
    }

    private static JButton button(Component root, String text) {
        JButton found = findButton(root, text);
        if (found == null) throw new AssertionError("未找到按钮: " + text);
        return found;
    }

    private static JButton findButton(Component root, String text) {
        if (root instanceof JButton && text.equals(((JButton) root).getText())) return (JButton) root;
        if (root instanceof Container)
            for (Component child : ((Container) root).getComponents()) {
                JButton found = findButton(child, text);
                if (found != null) return found;
            }
        return null;
    }

    private static <T> T find(Component root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof Container)
            for (Component child : ((Container) root).getComponents()) {
                T found = find(child, type);
                if (found != null) return found;
            }
        return null;
    }
}

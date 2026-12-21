package com.kw.gdx.layout.codegen;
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
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.row;

import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;



import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/**
 * 展示生成的 Java 代码：一个标签页是完整 Dialog 类（可保存 .java），另一个是
 * 可粘贴到现有类 initView() 的片段。样式与动画面板的代码弹窗保持一致。
 */
public final class CodeDialog {
    private final JDialog dialog;
    private final JTextArea fullArea = area();
    private final JTextArea snippetArea = area();
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel note = label("可粘贴到项目 Java 类；按 Ctrl+C 或点「复制」", SMALL, DIM);
    private Path saveTarget;

    public CodeDialog(Window owner, String title, String fullSource, String snippetSource) {
        dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(PANEL);
        root.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 12, 12, 12)));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(row(label("Java 代码", BOLD, TEXT), label(title, SMALL, MINT)), BorderLayout.WEST);
        JButton shut = button("×", dialog::dispose);
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        shut.setToolTipText("关闭 (Esc)");
        head.add(shut, BorderLayout.EAST);
        root.add(head, BorderLayout.NORTH);

        fullArea.setText(fullSource);
        snippetArea.setText(snippetSource);
        tabs.setFont(SMALL);
        tabs.addTab("完整 Dialog 类", wrap(fullArea));
        tabs.addTab("initView 片段", wrap(snippetArea));
        root.add(tabs, BorderLayout.CENTER);
        tabs.addChangeListener(e -> note.setText(tabs.getSelectedIndex() == 0
                ? "完整类可保存为 .java；按 Ctrl+C 或点「复制」复制当前标签页"
                : "片段粘贴到已有类的 initView() 中；按 Ctrl+C 或点「复制」复制当前标签页"));

        JButton copy = primary("复制", () -> copy(tabs.getSelectedIndex() == 0 ? fullSource : snippetSource));
        JButton save = button("保存 .java", () -> save(fullSource));
        save.setToolTipText("把「完整 Dialog 类」保存为 .java 文件");
        JButton close = button("关闭", dialog::dispose);
        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setOpaque(false);
        south.add(note, BorderLayout.CENTER);
        south.add(row(copy, save, close), BorderLayout.EAST);
        root.add(south, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        dialog.setSize(new Dimension(820, 600));
        dialog.setLocationRelativeTo(owner);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                javax.swing.KeyStroke.getKeyStroke("ESCAPE"), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        ImeGuard.disable(dialog);
    }

    private static JScrollPane wrap(JTextArea area) {
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        return scroll;
    }

    private static JTextArea area() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBackground(BACK);
        area.setForeground(TEXT);
        area.setCaretColor(MINT);
        area.setSelectionColor(Style.ACTIVE);
        area.setSelectedTextColor(MINT);
        area.setBorder(new EmptyBorder(8, 8, 8, 8));
        area.setLineWrap(false);
        return area;
    }

    private void copy(String source) {
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(source), null);
            note.setText("已复制到剪贴板，Ctrl+V 即可粘贴");
            note.setForeground(MINT);
        } catch (RuntimeException ex) {
            note.setText("复制失败，请手动全选复制");
            note.setForeground(GOLD);
        }
    }

    private void save(String source) {
        java.io.File dir = saveTarget == null ? null : saveTarget.getParent().toFile();
        java.io.File selected = saveTarget == null ? null : saveTarget.toFile();
        java.io.File picked = Dialogs.saveFile(dialog, "保存 Java 类", dir, selected,
                new javax.swing.filechooser.FileNameExtensionFilter("Java 源文件", "java"), "保存");
        if (picked == null) return;
        Path target = picked.toPath().toAbsolutePath().normalize();
        if (!target.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".java")) target = target.resolveSibling(target.getFileName() + ".java");
        try {
            Files.write(target, source.getBytes(StandardCharsets.UTF_8));
            saveTarget = target;
            note.setText("已保存  " + target.getFileName());
            note.setForeground(MINT);
        } catch (java.io.IOException ex) {
            note.setText("保存失败  " + ex.getMessage());
            note.setForeground(GOLD);
        }
    }

    public void show() {
        dialog.setVisible(true);
    }

    public static Window ownerOf(java.awt.Component component) {
        return component == null ? null : SwingUtilities.getWindowAncestor(component);
    }
}

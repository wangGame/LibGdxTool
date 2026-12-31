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

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/** 预览可重复生成的绑定类、独立业务示例及原有多米诺模板。 */
public final class CodeDialog {
    private final JDialog dialog;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel note = label("", SMALL, DIM);
    private final JTextField pkg = Style.field(), type = Style.field();
    private final JComboBox<String> platform = Style.combo();
    private final JButton save = button("保存 .java", this::save);
    private final JButton copy = primary("复制", this::copy);
    private final List<String> sources = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final LayoutDocument doc;
    private final LayoutCodeGen.Options options;
    private final String dominoPackage;
    private Path directory;
    private BindingCode generated;

    public CodeDialog(Window owner, LayoutDocument doc, LayoutCodeGen.Options options,
                      boolean dominoes, Path directory) {
        this.doc = doc;
        this.options = options;
        this.directory = directory;
        dominoPackage = options.packageName;
        dialog = new JDialog(owner, "生成代码", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(PANEL);
        root.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 12, 12, 12)));
        JPanel head = new JPanel(new BorderLayout(0, 8));
        head.setOpaque(false);
        head.add(row(label("生成 Java", BOLD, TEXT), label(options.cocosPath, SMALL, MINT)), BorderLayout.WEST);
        JButton shut = button("×", dialog::dispose);
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        head.add(shut, BorderLayout.EAST);
        platform.addItem("多米诺按钮");
        platform.addItem("LibGDX 原生");
        platform.setSelectedIndex(dominoes ? 0 : 1);
        platform.setPreferredSize(new Dimension(144, 30));
        pkg.setText(dominoes ? dominoPackage : "ui.generated");
        pkg.setPreferredSize(new Dimension(249, 30));
        type.setPreferredSize(new Dimension(225, 30));
        type.setText(options.className.replaceFirst("Dialog$", ""));
        head.add(row(label("监听器", SMALL, DIM), platform, label("包名", SMALL, DIM), pkg,
                label("类名前缀", SMALL, DIM), type), BorderLayout.SOUTH);
        root.add(head, BorderLayout.NORTH);
        tabs.setFont(SMALL);
        root.add(tabs);
        tabs.addChangeListener(e -> updateNote());
        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setOpaque(false);
        south.add(note);
        south.add(row(copy, save, button("关闭", dialog::dispose)), BorderLayout.EAST);
        root.add(south, BorderLayout.SOUTH);
        javax.swing.event.DocumentListener listener = new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { refresh(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { refresh(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { refresh(); }
        };
        pkg.getDocument().addDocumentListener(listener);
        type.getDocument().addDocumentListener(listener);
        platform.addActionListener(e -> {
            if (platform.getSelectedIndex() == 0 && pkg.getText().equals("ui.generated")) pkg.setText(dominoPackage);
            else if (platform.getSelectedIndex() == 1 && pkg.getText().equals(dominoPackage)) pkg.setText("ui.generated");
            refresh();
        });
        dialog.setContentPane(root);
        dialog.setSize(new Dimension(890, 610));
        dialog.setLocationRelativeTo(owner);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                javax.swing.KeyStroke.getKeyStroke("ESCAPE"), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        ImeGuard.disable(dialog);
        refresh();
    }

    private void refresh() {
        int previous = tabs.getSelectedIndex();
        tabs.removeAll();
        sources.clear();
        names.clear();
        generated = null;
        options.packageName = pkg.getText().trim();
        String prefix = type.getText().trim();
        if (!options.packageName.isEmpty()) for (String part : options.packageName.split("\\.", -1)) {
            if (!BindingCode.validIdentifier(part)) { issue("请输入合法的 Java 包名"); return; }
        }
        if (!BindingCode.validIdentifier(prefix)) { issue("请输入合法的 Java 类名前缀"); return; }
        options.className = prefix + "Dialog";
        boolean nativeMode = platform.getSelectedIndex() == 1;
        options.listenerClass = nativeMode ? "ClickListener" : "DmnOrdinaryButtonListener";
        options.listenerImport = nativeMode ? "com.badlogic.gdx.scenes.scene2d.utils.ClickListener"
                : "com.tony.dominoes.listener.DmnOrdinaryButtonListener";
        BindingCode output = BindingCode.generate(doc, options);
        if (!output.errors.isEmpty()) {
            issue("请修正后重新生成\n\n" + String.join("\n", output.errors));
            return;
        }
        if (output.nodes == 0) {
            issue("尚未配置节点。请先在右侧属性中打开「事件绑定」，或添加动画调用。");
            return;
        }
        generated = output;
        tab("绑定类", output.source, output.className);
        tab("接入示例", output.example, null);
        if (!nativeMode) {
            tab("Dialog（需绑定类）", output.dialog, options.className);
            if (!BindingCode.hasConfiguration(doc)) {
                LayoutCodeGen.Result legacy = LayoutCodeGen.generate(doc, options);
                tab("独立 Dialog", legacy.full, options.className);
                tab("initView 片段", legacy.snippet, null);
            }
        }
        tab("清单 · " + output.events + " 个事件", String.join("\n", output.summary), null);
        if (previous >= 0 && previous < tabs.getTabCount()) tabs.setSelectedIndex(previous);
        updateNote();
    }

    private void issue(String message) {
        tab("生成检查", message, null);
        updateNote();
    }

    private void tab(String title, String source, String name) {
        JTextArea area = new JTextArea(source);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBackground(BACK);
        area.setForeground(TEXT);
        area.setCaretColor(MINT);
        area.setSelectionColor(Style.ACTIVE);
        area.setSelectedTextColor(MINT);
        area.setBorder(new EmptyBorder(9, 10, 9, 10));
        area.setCaretPosition(0);
        JScrollPane pane = new JScrollPane(area);
        pane.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
        sources.add(source);
        names.add(name);
        tabs.addTab(title, pane);
    }

    private void updateNote() {
        int at = tabs.getSelectedIndex();
        if (at < 0 || at >= names.size()) return;
        String name = names.get(at);
        save.setEnabled(generated != null && name != null);
        copy.setEnabled(generated != null);
        note.setForeground(generated == null ? GOLD : DIM);
        note.setText(generated == null ? "未生成文件" : at == 0
                ? name + ".java    ·    可重复生成，手写逻辑请放在业务类"
                : name != null ? name + ".java    ·    只新建，不覆盖已有类"
                : "复制当前内容，按需粘贴到业务类");
        note.setToolTipText(note.getText());
    }

    private void copy() {
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                    new StringSelection(sources.get(tabs.getSelectedIndex())), null);
            note.setText("已复制当前标签页");
            note.setForeground(MINT);
        } catch (RuntimeException ex) {
            note.setText("复制失败，请手动全选复制");
            note.setForeground(GOLD);
        }
    }

    private void save() {
        int at = tabs.getSelectedIndex();
        String name = names.get(at);
        if (generated == null || name == null) return;
        java.io.File dir = directory == null ? null : directory.toFile();
        java.io.File picked = Dialogs.saveFile(dialog, "保存 Java 类", dir, new java.io.File(dir, name + ".java"),
                new javax.swing.filechooser.FileNameExtensionFilter("Java 源文件", "java"), "保存");
        if (picked == null) return;
        Path file = picked.toPath().toAbsolutePath().normalize();
        if (file.getFileName().toString().equals(name)) file = file.resolveSibling(name + ".java");
        try {
            GeneratedJava.save(file, name, sources.get(at), options.cocosPath, at == 0);
            directory = file.getParent();
            note.setText("已保存    " + file.getFileName());
            note.setToolTipText(file.toString());
            note.setForeground(MINT);
        } catch (java.io.IOException ex) {
            note.setText("未写入    " + ex.getMessage());
            note.setToolTipText(note.getText());
            note.setForeground(GOLD);
        }
    }

    public void show() { dialog.setVisible(true); }
}

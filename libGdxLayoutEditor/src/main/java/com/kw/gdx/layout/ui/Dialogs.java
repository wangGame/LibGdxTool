package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.ACTIVE;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.GOLD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.SURFACE;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.label;
import static com.kw.gdx.layout.ui.Style.primary;
import static com.kw.gdx.layout.ui.Style.row;

import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.util.ImeGuard;



import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Path2D;
import java.io.File;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileFilter;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;

/**
 * 编辑器统一弹窗外壳与常用弹窗（提示 / 确认 / 选项 / 输入 / 文件选择）。
 * 全部弹窗使用与动画、颜色面板一致的深色无边框窗口：PANEL 背景、LINE 圆角描边、
 * 标题 + 副标题（MINT）+ 右上角关闭按钮；Esc 与 × 表示取消，底部按钮统一使用 Style.button / primary。
 */
public final class Dialogs {
    private Dialogs() {
    }

    private static final String WATCH_KEY = "LayoutStudio.darkWatch";

    /**
     * 统一深色弹窗外壳。无系统标题栏，标题区可拖动，Esc 关闭。
     */
    public static final class Sheet {
        public final JDialog dialog;
        public final JPanel root = new JPanel(new BorderLayout(0, 10));
        public final JPanel body = new JPanel(new BorderLayout(0, 10));
        public final JPanel footer = new JPanel(new BorderLayout(8, 0));
        public final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        public final JLabel note = label(" ", SMALL, DIM);
        private final Component anchor;
        private final JLabel titleLabel;

        public Sheet(Component parent, String title, String subtitle) {
            anchor = parent;
            Window owner = parent instanceof Window ? (Window) parent
                    : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
            dialog = new JDialog(owner, title == null ? "" : title, Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setUndecorated(true);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.setResizable(false);

            root.setBackground(PANEL);
            root.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(LINE, 1, true), new EmptyBorder(12, 14, 12, 14)));
            body.setOpaque(false);
            footer.setOpaque(false);
            buttons.setOpaque(false);
            note.setBorder(new EmptyBorder(0, 0, 0, 4));

            JPanel head = new JPanel(new BorderLayout(8, 0));
            head.setOpaque(false);
            titleLabel = label(title == null ? "" : title, BOLD, TEXT);
            JLabel sub = subtitle == null || subtitle.isEmpty() ? null : label(subtitle, SMALL, MINT);
            JComponent titleRow = sub == null ? row(titleLabel) : row(titleLabel, sub);
            head.add(titleRow, BorderLayout.WEST);
            JButton shut = button("×", this::close);
            shut.setBorder(new EmptyBorder(2, 7, 2, 7));
            shut.setToolTipText("关闭 (Esc)");
            head.add(shut, BorderLayout.EAST);
            drag(titleRow, titleLabel);
            if (sub != null) drag(sub);
            root.add(head, BorderLayout.NORTH);

            footer.add(note, BorderLayout.CENTER);
            footer.add(buttons, BorderLayout.EAST);
            root.add(body, BorderLayout.CENTER);
            root.add(footer, BorderLayout.SOUTH);

            dialog.setContentPane(root);
            dialog.getRootPane().registerKeyboardAction(e -> close(),
                    KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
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

        public void content(JComponent component) {
            body.removeAll();
            if (component != null) body.add(component, BorderLayout.CENTER);
        }

        public void buttons(JButton... list) {
            buttons.removeAll();
            for (JButton b : list) if (b != null) buttons.add(b);
        }

        public void defaultButton(JButton b) {
            if (b != null) dialog.getRootPane().setDefaultButton(b);
        }

        /** 底部行内提示（校验错误用 GOLD，普通说明用 DIM）。 */
        public void note(String text, boolean error) {
            boolean empty = text == null || text.trim().isEmpty();
            note.setText(empty ? " " : text);
            note.setForeground(error ? GOLD : DIM);
            note.setToolTipText(empty ? null : text);
        }

        public void show() {
            ImeGuard.disable(dialog);
            dialog.pack();
            dialog.setLocationRelativeTo(anchor);
            dialog.setVisible(true);
        }

        public void close() {
            dialog.dispose();
            Window owner = dialog.getOwner();
            if (owner != null && owner.isShowing()) {
                Component focus = owner.getMostRecentFocusOwner();
                if (focus != null) java.awt.EventQueue.invokeLater(focus::requestFocus);
            }
        }

        public JDialog dialog() {
            return dialog;
        }

        public JLabel titleLabel() {
            return titleLabel;
        }
    }

    // ───────────────────────────── 提示 / 确认 / 选项 / 输入 ─────────────────────────────

    /** 单个按钮的提示弹窗。 */
    public static void alert(Component parent, String title, String message, boolean warning) {
        Sheet sheet = new Sheet(parent, title, null);
        sheet.content(messageRow(message, warning));
        JButton ok = primary("好的", sheet::close);
        sheet.buttons(ok);
        sheet.defaultButton(ok);
        sheet.show();
    }

    /** 确认 / 取消弹窗，返回是否点击了确认按钮（Esc 或 × 返回 false）。 */
    public static boolean confirm(Component parent, String title, String message, String okText, boolean warning) {
        return confirm(parent, title, message, null, okText, warning);
    }

    /** 带附加内容（如引用列表）的确认弹窗。 */
    public static boolean confirm(Component parent, String title, String message, JComponent extra, String okText, boolean warning) {
        Sheet sheet = new Sheet(parent, title, null);
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(messageRow(message, warning), BorderLayout.NORTH);
        if (extra != null) content.add(extra, BorderLayout.CENTER);
        sheet.content(content);
        boolean[] result = {false};
        JButton cancel = button("取消", sheet::close);
        JButton ok = primary(okText == null ? "确定" : okText, () -> {
            result[0] = true;
            sheet.close();
        });
        sheet.buttons(cancel, ok);
        sheet.defaultButton(ok);
        sheet.show();
        return result[0];
    }

    /** 多个文字选项的弹窗，返回被点击的选项下标；Esc 或 × 返回 -1。 */
    public static int choose(Component parent, String title, String message, String[] options, int defaultIndex, boolean warning) {
        Sheet sheet = new Sheet(parent, title, null);
        sheet.content(messageRow(message, warning));
        return chooseButtons(sheet, options, defaultIndex);
    }

    /** 带自定义表单内容的多选项弹窗，返回选项下标；Esc 或 × 返回 -1。 */
    public static int choose(Component parent, String title, String subtitle, JComponent content, String[] options, int defaultIndex) {
        Sheet sheet = new Sheet(parent, title, subtitle);
        sheet.content(content);
        return chooseButtons(sheet, options, defaultIndex);
    }

    private static int chooseButtons(Sheet sheet, String[] options, int defaultIndex) {
        int[] result = {-1};
        JButton[] list = new JButton[options.length];
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            Runnable action = () -> {
                result[0] = idx;
                sheet.close();
            };
            list[i] = i == defaultIndex ? primary(options[i], action) : button(options[i], action);
        }
        sheet.buttons(list);
        if (defaultIndex >= 0 && defaultIndex < list.length) sheet.defaultButton(list[defaultIndex]);
        sheet.show();
        return result[0];
    }

    /** 单行文本输入弹窗；取消 / Esc / × 返回 null。 */
    public static String input(Component parent, String title, String prompt, String initial) {
        Sheet sheet = new Sheet(parent, title, null);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setOpaque(false);
        content.add(label(prompt == null ? "" : prompt, BODY, DIM), BorderLayout.NORTH);
        JTextField field = Style.field();
        field.setText(initial == null ? "" : initial);
        field.setPreferredSize(new Dimension(320, 32));
        content.add(field, BorderLayout.CENTER);
        sheet.content(content);
        String[] result = {null};
        JButton cancel = button("取消", sheet::close);
        JButton ok = primary("确定", () -> {
            result[0] = field.getText();
            sheet.close();
        });
        field.addActionListener(e -> ok.doClick());
        sheet.buttons(cancel, ok);
        sheet.defaultButton(ok);
        sheet.dialog().addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                field.requestFocusInWindow();
                field.selectAll();
            }
        });
        sheet.show();
        return result[0];
    }

    /** 展示任意深色内容（报告、日志等），底部仅「关闭」按钮。 */
    public static void showContent(Component parent, String title, String subtitle, JComponent content, String closeText) {
        Sheet sheet = new Sheet(parent, title, subtitle);
        sheet.content(content);
        JButton ok = primary(closeText == null ? "关闭" : closeText, sheet::close);
        sheet.buttons(ok);
        sheet.defaultButton(ok);
        sheet.show();
    }

    // ───────────────────────────── 表单辅助 ─────────────────────────────

    /** 纵向堆叠容器：子项按一行排列并左对齐，适合表单。 */
    public static JPanel column(Component... children) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        boolean first = true;
        for (Component child : children) {
            if (child == null) continue;
            if (!first) panel.add(Box.createVerticalStrut(10));
            first = false;
            if (child instanceof JComponent) ((JComponent) child).setAlignmentX(Component.LEFT_ALIGNMENT);
            panel.add(child);
        }
        return panel;
    }

    /** 上标题 + 下输入控件的表单项。 */
    public static JPanel labeled(String caption, JComponent field) {
        JPanel panel = new JPanel(new BorderLayout(0, 5));
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(label(caption, SMALL, DIM), BorderLayout.NORTH);
        panel.add(field, BorderLayout.CENTER);
        return panel;
    }

    // ───────────────────────────── 文件选择 ─────────────────────────────

    public static File openFile(Component parent, String title, File directory, FileFilter filter) {
        return chooseFile(parent, title, "打开", JFileChooser.FILES_ONLY, directory, null, filter);
    }

    public static File saveFile(Component parent, String title, File directory, File selected, FileFilter filter, String approveText) {
        return chooseFile(parent, title, approveText == null ? "保存" : approveText,
                JFileChooser.FILES_ONLY, directory, selected, filter);
    }

    public static File chooseDirectory(Component parent, String title, File directory) {
        return chooseFile(parent, title, "选择目录", JFileChooser.DIRECTORIES_ONLY, directory, null, null);
    }

    private static File chooseFile(Component parent, String title, String approveText, int mode,
                                   File directory, File selected, FileFilter filter) {
        Sheet sheet = new Sheet(parent, title, null);
        JFileChooser chooser = new JFileChooser();
        chooser.setControlButtonsAreShown(false);
        chooser.setFileSelectionMode(mode);
        chooser.setAcceptAllFileFilterUsed(filter == null);
        if (filter != null) chooser.setFileFilter(filter);
        if (directory != null) chooser.setCurrentDirectory(directory);
        if (selected != null) chooser.setSelectedFile(selected);
        chooser.setPreferredSize(new Dimension(720, 440));
        chooser.setBorder(new EmptyBorder(0, 0, 0, 0));

        File[] result = {null};
        JTextField nameField = fileNameField(chooser);
        Runnable accept = () -> {
            File file = chosenFile(chooser, nameField);
            if (file == null || file.getName().trim().isEmpty()) {
                sheet.note(mode == JFileChooser.DIRECTORIES_ONLY ? "请选择一个目录" : "请输入或选择一个文件", true);
                return;
            }
            if (mode == JFileChooser.DIRECTORIES_ONLY) {
                if (!file.isDirectory()) {
                    sheet.note("请选择一个目录", true);
                    return;
                }
            } else if (file.isDirectory()) {
                chooser.setCurrentDirectory(file);
                chooser.setSelectedFile(null);
                sheet.note(" ", false);
                return;
            }
            result[0] = file;
            sheet.close();
        };
        chooser.addActionListener(e -> {
            if (JFileChooser.APPROVE_SELECTION.equals(e.getActionCommand())) accept.run();
            else if (JFileChooser.CANCEL_SELECTION.equals(e.getActionCommand())) sheet.close();
        });
        themeChooser(chooser);
        sheet.content(chooser);
        JButton cancel = button("取消", sheet::close);
        JButton ok = primary(approveText, accept);
        sheet.buttons(cancel, ok);
        sheet.defaultButton(ok);
        sheet.show();
        return result[0];
    }

    /** 找到标准 Metal 文件选择器里的「文件名」输入框（供确认时读取用户键入的新名称）。 */
    public static JTextField fileNameField(JFileChooser chooser) {
        return findFileNameField(chooser, chooser);
    }

    private static JTextField findFileNameField(Component c, JFileChooser root) {
        if (c instanceof JTextField && c.getParent() != null && c.getParent().getParent() != null) {
            boolean inCombo = false;
            for (Component p = c.getParent(); p != null && p != root; p = p.getParent())
                if (p instanceof JComboBox || p instanceof JSpinner) {
                    inCombo = true;
                    break;
                }
            if (!inCombo) return (JTextField) c;
        }
        if (c instanceof Container) {
            for (Component child : ((Container) c).getComponents()) {
                JTextField found = findFileNameField(child, root);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * 确认时取用户实际选择的文件：优先「文件名」输入框里键入的内容（与 Swing 自带确认按钮一致），
     * 回退到列表选中项；在文件模式下选中目录时返回该目录以进入浏览。
     */
    public static File chosenFile(JFileChooser chooser, JTextField nameField) {
        File selected = chooser.getSelectedFile();
        String typedText = nameField == null || nameField.getText() == null ? "" : nameField.getText().trim();
        File typed = null;
        if (!typedText.isEmpty()) {
            typed = new File(typedText);
            if (!typed.isAbsolute()) {
                File dir = chooser.getCurrentDirectory();
                if (dir != null) typed = new File(dir, typedText);
            }
        }
        if (chooser.getFileSelectionMode() == JFileChooser.DIRECTORIES_ONLY) {
            if (selected != null && selected.isDirectory()) return selected;
            if (typed != null && typed.isDirectory()) return typed;
            return null;
        }
        if (selected != null && selected.isDirectory() && (typed == null || !typed.equals(selected))) return selected;
        return typed != null ? typed : selected;
    }

    /** 把标准 JFileChooser 全树套用深色主题（含懒创建的视图组件）。 */
    public static void themeChooser(JFileChooser chooser) {
        chooser.setBackground(PANEL);
        chooser.setForeground(TEXT);
        themeComponent(chooser);
    }

    private static void themeComponent(Component c) {
        if (c instanceof JFileChooser) {
            JComponent jc = (JComponent) c;
            jc.setBackground(PANEL);
            jc.setForeground(TEXT);
        } else if (c instanceof JScrollPane) {
            JScrollPane sp = (JScrollPane) c;
            sp.setBorder(BorderFactory.createLineBorder(LINE, 1, true));
            sp.getViewport().setBackground(FIELD);
            sp.setBackground(PANEL);
            Style.styleScrollBar(sp.getVerticalScrollBar());
            Style.styleScrollBar(sp.getHorizontalScrollBar());
        } else if (c instanceof JList) {
            JList<?> list = (JList<?>) c;
            list.setBackground(FIELD);
            list.setForeground(TEXT);
            list.setSelectionBackground(ACTIVE);
            list.setSelectionForeground(MINT);
            list.setFont(BODY);
            list.setFixedCellHeight(24);
            list.setBorder(new EmptyBorder(4, 4, 4, 4));
        } else if (c instanceof JTable) {
            JTable table = (JTable) c;
            table.setBackground(FIELD);
            table.setForeground(TEXT);
            table.setGridColor(LINE);
            table.setSelectionBackground(ACTIVE);
            table.setSelectionForeground(MINT);
            table.setFont(BODY);
            table.setRowHeight(24);
            table.setFillsViewportHeight(true);
            table.setShowVerticalLines(false);
        } else if (c instanceof JTableHeader) {
            JTableHeader header = (JTableHeader) c;
            header.setBackground(SURFACE);
            header.setForeground(TEXT);
            header.setFont(SMALL);
            header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
            TableCellRenderer old = header.getDefaultRenderer();
            header.setDefaultRenderer((table, value, isSelected, hasFocus, row, column) -> {
                Component cell = old.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                if (cell instanceof JComponent) {
                    cell.setBackground(SURFACE);
                    cell.setForeground(TEXT);
                    cell.setFont(SMALL);
                    ((JComponent) cell).setOpaque(true);
                    ((JComponent) cell).setBorder(new EmptyBorder(3, 6, 3, 6));
                }
                return cell;
            });
        } else if (c instanceof JTextField) {
            Style.fieldLook((JTextField) c);
        } else if (c instanceof JComboBox) {
            JComboBox<?> box = (JComboBox<?>) c;
            box.setOpaque(true);
            Style.themeCombo(box);
        } else if (c instanceof JToggleButton) {
            Style.restyleButton((AbstractButton) c);
        } else if (c instanceof JButton) {
            if (!(c.getParent() instanceof JComboBox)) Style.restyleButton((AbstractButton) c);
        } else if (c instanceof JLabel) {
            JLabel label = (JLabel) c;
            label.setForeground(TEXT);
            label.setFont(BODY);
            label.setOpaque(false);
        } else if (c instanceof JComponent) {
            JComponent jc = (JComponent) c;
            jc.setBackground(PANEL);
            jc.setForeground(TEXT);
        }
        if (c instanceof Container) {
            Container container = (Container) c;
            boolean watch = !(c instanceof JComponent)
                    || ((JComponent) c).getClientProperty(WATCH_KEY) == null;
            if (watch) {
                if (c instanceof JComponent) ((JComponent) c).putClientProperty(WATCH_KEY, Boolean.TRUE);
                container.addContainerListener(new ContainerAdapter() {
                    @Override
                    public void componentAdded(ContainerEvent e) {
                        themeComponent(e.getChild());
                    }
                });
            }
            for (Component child : container.getComponents()) themeComponent(child);
        }
    }

    // ───────────────────────────── 内部绘制件 ─────────────────────────────

    public static JPanel messageRow(String message, boolean warning) {
        JPanel row = new JPanel(new BorderLayout(warning ? 12 : 0, 0));
        row.setOpaque(false);
        if (warning) {
            JLabel icon = new JLabel(warningIcon());
            icon.setVerticalAlignment(JLabel.TOP);
            row.add(icon, BorderLayout.WEST);
        }
        row.add(messageLabel(message, TEXT, 420), BorderLayout.CENTER);
        return row;
    }

    /** 支持自动换行的深色消息文本（HTML 仅用于排版，文本内容会完整转义）。 */
    public static JLabel messageLabel(String text, Color color, int width) {
        JLabel label = new JLabel();
        label.setFont(BODY);
        label.setForeground(color);
        label.setText("<html><body style='width:" + width + "px'>" + html(text) + "</body></html>");
        return label;
    }

    /** 转义 HTML 并把换行转为 &lt;br&gt;；在路径分隔符后插入零宽空格，避免长路径撑破弹窗。 */
    public static String html(String text) {
        String source = text == null ? "" : text;
        StringBuilder out = new StringBuilder(source.length() + 32);
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            switch (ch) {
                case '&':
                    out.append("&amp;");
                    break;
                case '<':
                    out.append("&lt;");
                    break;
                case '>':
                    out.append("&gt;");
                    break;
                case '"':
                    out.append("&quot;");
                    break;
                case '\n':
                    out.append("<br>");
                    break;
                case '/':
                    out.append("/&#8203;");
                    break;
                case '\\':
                    out.append("\\&#8203;");
                    break;
                default:
                    out.append(ch);
            }
        }
        return out.toString();
    }

    /** 金色警示三角（矢量绘制，不依赖系统图标）。 */
    public static Icon warningIcon() {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return 28;
            }

            @Override
            public int getIconHeight() {
                return 28;
            }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x, y);
                Path2D.Float triangle = new Path2D.Float();
                triangle.moveTo(14f, 2.4f);
                triangle.lineTo(26.2f, 24.2f);
                triangle.lineTo(1.8f, 24.2f);
                triangle.closePath();
                g2.setColor(GOLD);
                g2.fill(triangle);
                g2.setColor(BACK);
                g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(14, 10, 14, 17);
                g2.fillOval(12, 19, 4, 4);
                g2.dispose();
            }
        };
    }
}

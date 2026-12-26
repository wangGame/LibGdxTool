package com.kw.gdx.layout.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.SpinnerModel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSpinnerUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.plaf.basic.BasicTextFieldUI;

/**
 * 编辑器统一的视觉样式与配色中心。
 * <p>
 * 保持深色主题，但引入了明确的层次：背景 → 面板 → 抬升表面 → 输入控件，
 * 并为主色、强调色与禁用态补充了专用色彩。所有控件在此处统一绘制，
 * 保证圆角、描边、悬停与按下反馈的一致性。
 */
public final class Style {
    public static final Color
            BACK = new Color(0x10141C),
            PANEL = new Color(0x191F2A),
            SURFACE = new Color(0x232C3B),
            FIELD = new Color(0x252E3D),
            LINE = new Color(0x323C4D),
            TEXT = new Color(0xE6EDF8),
            DIM = new Color(0x98A9C1),
            MINT = new Color(0x67E5C1),
            MINT_DARK = new Color(0x3AA98B),
            ACTIVE = new Color(0x204246),
            GOLD = new Color(0xFFCB75),
            BLUE = new Color(0x90BCFF),
            DISABLED = new Color(0x5C6A7E);

    /**
     * Panel 布局
     *
     * @param c   背景色
     * @param gap 水平和竖直间距
     * @return 配置好的面板
     */
    public static JPanel panel(Color c, int gap) {
        JPanel p = new JPanel(new BorderLayout(gap, gap));
        p.setBackground(c);
        return p;
    }

    /**
     * 文本标签
     */
    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.putClientProperty("html.disable", true);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /**
     * 单行水平容器，左对齐、透明背景
     */
    public static JPanel row(Component... children) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        for (Component child : children) {
            p.add(child);
        }
        return p;
    }

    /**
     * 次要按钮：深色底，悬停抬升，按下回退，键盘聚焦有描边
     */
    public static JButton button(String text, Runnable action) {
        return button(text, action, false);
    }

    /**
     * 无预设动作的按钮，供调用方稍后自行注册监听器
     */
    public static JButton button(String text) {
        return button(text, null, false);
    }

    /**
     * 深色主题复选框，选中态以主色高亮
     */
    public static JCheckBox check(String text, boolean selected) {
        JCheckBox b = new JCheckBox(text, selected);
        b.setFont(BODY);
        b.setForeground(TEXT);
        b.setOpaque(false);
        b.setFocusPainted(false);
        b.setBorder(new EmptyBorder(2, 0, 2, 0));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setIcon(checkIcon());
        return b;
    }

    private static Icon checkIcon() {
        return new Icon() {
            public int getIconWidth() {
                return 15;
            }

            public int getIconHeight() {
                return 15;
            }

            public void paintIcon(Component c, Graphics g, int x, int y) {
                AbstractButton b = (AbstractButton) c;
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean on = b.isSelected();
                boolean enabled = b.isEnabled();
                g2.setColor(on && enabled ? MINT : enabled ? FIELD : PANEL);
                g2.fillRoundRect(x, y, 14, 14, 4, 4);
                g2.setColor(on && enabled ? MINT : enabled ? LINE : DISABLED);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(x, y, 14, 14, 4, 4);
                if (on && enabled) {
                    g2.setColor(BACK);
                    g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawPolyline(new int[]{x + 3, x + 6, x + 11}, new int[]{y + 8, y + 11, y + 4}, 3);
                }
                g2.dispose();
            }
        };
    }

    /**
     * 主要按钮：主色实底，用于打开、保存等高频操作
     */
    public static JButton primary(String text, Runnable action) {
        return button(text, action, true);
    }

    private static JButton button(String text, Runnable action, boolean primary) {
        JButton b = new JButton(text);
        Hover hover = new Hover(b);
        b.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                AbstractButton btn = (AbstractButton) c;
                boolean enabled = btn.isEnabled();
                float amount = hover.amount;
                boolean pressed = btn.getModel().isPressed();
                Color fill;
                Color stroke;
                if (!enabled) {
                    fill = FIELD;
                    stroke = LINE;
                } else if (primary) {
                    fill = pressed ? MINT_DARK : blend(MINT, MINT.brighter(), amount);
                    stroke = pressed ? MINT_DARK : fill;
                } else {
                    fill = pressed ? ACTIVE.darker() : blend(FIELD, ACTIVE, amount);
                    stroke = pressed ? MINT_DARK : blend(LINE, MINT_DARK, amount);
                }
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), 9, 9);
                g2.setColor(stroke);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, 9, 9);
                if (enabled && c.hasFocus()) {
                    g2.setColor(MINT);
                    g2.setStroke(new BasicStroke(1.5f));
                    g2.drawRoundRect(2, 2, c.getWidth() - 5, c.getHeight() - 5, 7, 7);
                }
                g2.dispose();
                if (pressed && enabled) g.translate(0, 1);
                super.paint(g, c);
                if (pressed && enabled) g.translate(0, -1);
            }
        });
        b.setFont(primary ? BODY.deriveFont(Font.BOLD) : BODY);
        b.setForeground(primary ? BACK : TEXT);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setBorder(new EmptyBorder(6, 11, 6, 11));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (action != null) b.addActionListener(e -> action.run());
        return b;
    }

    private static Color blend(Color a, Color b, float t) {
        if (t <= 0) return a;
        if (t >= 1) return b;
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** 仅在鼠标进入或离开的短暂过渡期重绘，按下立即反馈。 */
    private static final class Hover {
        float amount;
        private boolean inside;
        private long last;

        Hover(JButton button) {
            javax.swing.Timer timer = new javax.swing.Timer(16, e -> {
                long now = System.nanoTime();
                float delta = (now - last) / 100_000_000f;
                last = now;
                amount = inside ? Math.min(1, amount + delta) : Math.max(0, amount - delta);
                if (amount == 0 || amount == 1 || !button.isShowing())
                    ((javax.swing.Timer)e.getSource()).stop();
                button.repaint();
            });
            button.addChangeListener(e -> {
                boolean next = button.isEnabled() && button.getModel().isRollover();
                if (next == inside) return;
                inside = next;
                last = System.nanoTime();
                if (button.isShowing()) timer.start();
                else amount = inside ? 1 : 0;
            });
        }
    }

    /**
     * 输入框：圆角背景在 paintComponent 阶段绘制（早于文字），边框只负责描边。
     * 注意不能在 paintBorder 里填充背景——那会覆盖掉已绘制的文字。
     */
    public static JTextField field() {
        JTextField f = new JTextField() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean focus = isEnabled() && hasFocus();
                g2.setColor(isEnabled() ? (focus ? SURFACE : FIELD) : PANEL);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                // opaque=false 时 UI 只绘制文字，不会用矩形背景覆盖圆角
                super.paintComponent(g);
            }
        };
        f.setUI(new BasicTextFieldUI());
        f.setFont(BODY);
        f.setForeground(TEXT);
        f.setCaretColor(MINT);
        f.setOpaque(false);
        f.setBorder(fieldBorder(6, 9, 6, 9));
        return f;
    }

    /**
     * 紧凑输入框，用于属性面板等空间有限的区域
     */
    public static JTextField compactField() {
        JTextField f = field();
        f.setBorder(fieldBorder(2, 7, 2, 7));
        return f;
    }

    /**
     * 给已存在的输入控件套用深色配色（文件选择器等由 Swing 内部创建的实例）。
     * 这类实例无法重写 paintComponent，因此用 FIELD 实底 + 圆角描边尽量贴近 field()。
     */
    public static void fieldLook(JTextField f) {
        f.setUI(new BasicTextFieldUI());
        f.setFont(BODY);
        f.setForeground(TEXT);
        f.setCaretColor(MINT);
        f.setSelectionColor(ACTIVE);
        f.setSelectedTextColor(MINT);
        f.setDisabledTextColor(DIM);
        f.setBackground(FIELD);
        f.setOpaque(true);
        f.setBorder(fieldBorder(3, 7, 3, 7));
    }

    /**
     * 深色主题数字输入框：圆角 FIELD 底、自定义上下箭头、聚焦描边与样式内一致的字体配色。
     */
    public static JSpinner spinner(SpinnerModel model) {
        JSpinner spinner = new JSpinner(model) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isEnabled() ? (focused(this) ? SURFACE : FIELD) : PANEL);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        spinner.setUI(new BasicSpinnerUI() {
            @Override
            protected Component createNextButton() {
                JButton b = spinnerArrow(true);
                installNextButtonListeners(b);
                return b;
            }

            @Override
            protected Component createPreviousButton() {
                JButton b = spinnerArrow(false);
                installPreviousButtonListeners(b);
                return b;
            }

            @Override
            protected JComponent createEditor() {
                JComponent editor = super.createEditor();
                if (editor instanceof JSpinner.DefaultEditor) {
                    JTextField field = ((JSpinner.DefaultEditor) editor).getTextField();
                    field.setUI(new BasicTextFieldUI());
                    field.setOpaque(false);
                    field.setFont(BODY);
                    field.setForeground(TEXT);
                    field.setCaretColor(MINT);
                    field.setSelectionColor(ACTIVE);
                    field.setSelectedTextColor(MINT);
                    field.setDisabledTextColor(DIM);
                    field.setBackground(PANEL);
                    field.setBorder(new EmptyBorder(0, 7, 0, 2));
                    field.addFocusListener(new FocusAdapter() {
                        @Override
                        public void focusGained(FocusEvent e) {
                            spinner.repaint();
                        }

                        @Override
                        public void focusLost(FocusEvent e) {
                            spinner.repaint();
                        }
                    });
                }
                return editor;
            }
        });
        spinner.setOpaque(false);
        spinner.setFont(BODY);
        spinner.setBorder(fieldBorder(2, 2, 2, 2));
        spinner.setPreferredSize(new Dimension(84, 28));
        return spinner;
    }

    private static JButton spinnerArrow(boolean up) {
        JButton b = new JButton() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean active = isEnabled() && (getModel().isPressed() || getModel().isRollover());
                g2.setColor(!isEnabled() ? DISABLED : active ? MINT : DIM);
                int cx = getWidth() / 2, cy = getHeight() / 2;
                int[] xs = {cx - 3, cx + 3, cx};
                int[] ys = up ? new int[]{cy + 2, cy + 2, cy - 2} : new int[]{cy - 2, cy - 2, cy + 2};
                g2.fillPolygon(xs, ys, 3);
                g2.dispose();
            }
        };
        b.setBorder(null);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setPreferredSize(new Dimension(18, 11));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /**
     * 给已存在的按钮套用深色扁平样式（保留原图标与监听器，用于文件选择器等内部按钮）。
     */
    public static void restyleButton(AbstractButton b) {
        b.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean enabled = c.isEnabled();
                boolean selected = b.getModel().isSelected();
                boolean rollover = b.getModel().isRollover();
                boolean pressed = b.getModel().isPressed();
                Color fill = !enabled ? FIELD : selected || pressed ? ACTIVE : rollover ? ACTIVE : FIELD;
                Color stroke = !enabled ? LINE : selected || pressed || rollover ? MINT_DARK : LINE;
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), 7, 7);
                g2.setColor(stroke);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, 7, 7);
                g2.dispose();
                super.paint(g, c);
            }
        });
        b.setFont(BODY);
        b.setForeground(TEXT);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setBorder(new EmptyBorder(4, 7, 4, 7));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    /**
     * 深色主题标签页：选中标签主色指示线、PANEL 背景、无系统渐变。
     */
    public static void tabs(JTabbedPane tabs) {
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isSelected ? ACTIVE : PANEL);
                g2.fillRoundRect(x + 2, y + 1, w - 4, h + 6, 8, 8);
                g2.dispose();
            }

            @Override
            protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
                if (!isSelected) return;
                g.setColor(MINT);
                g.fillRoundRect(x + w / 2 - 12, y + h - 2, 24, 2, 2, 2);
            }

            @Override
            protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects, int tabIndex,
                                               Rectangle iconRect, Rectangle textRect, boolean isSelected) {
            }

            @Override
            protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
                // 内容页自身带边框，此处不绘制系统高亮边框
            }

            @Override
            protected void paintText(Graphics g, int tabPlacement, Font font, FontMetrics metrics, int tabIndex,
                                     String title, Rectangle textRect, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(font);
                g2.setColor(isSelected ? MINT : DIM);
                g2.drawString(title, textRect.x, textRect.y + metrics.getAscent());
                g2.dispose();
            }
        });
        tabs.setOpaque(true);
        tabs.setBackground(PANEL);
        tabs.setForeground(TEXT);
        tabs.setFont(BODY);
        tabs.setBorder(new EmptyBorder(6, 8, 8, 8));
        syncTabColors(tabs);
        tabs.addChangeListener(e -> syncTabColors(tabs));
    }

    private static void syncTabColors(JTabbedPane tabs) {
        for (int i = 0; i < tabs.getTabCount(); i++)
            tabs.setForegroundAt(i, i == tabs.getSelectedIndex() ? MINT : DIM);
    }

    /**
     * 全局深色默认项：覆盖未被自绘控件接管的标准 Swing 组件（文件选择器、提示气泡、弹出菜单等），
     * 避免出现白色背景、浅色按钮与默认 Metal 渐变。需在创建任何 Swing 组件前调用。
     */
    public static void installTheme() {
        Object[] palette = {
                "control", PANEL, "controlHighlight", SURFACE, "controlLtHighlight", SURFACE,
                "controlShadow", LINE, "controlDkShadow", LINE, "controlText", TEXT,
                "text", FIELD, "textText", TEXT, "textHighlight", ACTIVE, "textHighlightText", MINT,
                "textInactiveText", DIM, "window", PANEL, "windowBackground", PANEL, "windowText", TEXT,
                "info", PANEL, "infoText", TEXT, "menu", PANEL, "menuText", TEXT,
                "menuSelected", ACTIVE, "menuSelectedText", MINT, "menuDisabledForeground", DISABLED,
                "inactiveControlText", DIM, "inactiveSystemText", DIM, "desktop", BACK,
                "Panel.background", PANEL, "Viewport.background", PANEL, "ScrollPane.background", PANEL,
                "Label.background", PANEL, "Label.foreground", TEXT, "Label.disabledForeground", DISABLED,
                "Button.background", FIELD, "Button.foreground", TEXT, "Button.select", ACTIVE,
                "Button.focus", MINT, "Button.disabledText", DISABLED,
                "Button.highlight", SURFACE, "Button.light", SURFACE, "Button.shadow", LINE, "Button.darkShadow", LINE,
                "Button.toolBarBorderBackground", PANEL, "Button.disabledToolBarBorderBackground", PANEL,
                "TextField.background", FIELD, "TextField.foreground", TEXT, "TextField.caretForeground", MINT,
                "TextField.selectionBackground", ACTIVE, "TextField.selectionForeground", MINT,
                "TextField.disabledBackground", PANEL, "TextField.disabledForeground", DIM,
                "TextArea.background", BACK, "TextArea.foreground", TEXT, "TextArea.caretForeground", MINT,
                "TextArea.selectionBackground", ACTIVE, "TextArea.selectionForeground", MINT,
                "List.background", FIELD, "List.foreground", TEXT,
                "List.selectionBackground", ACTIVE, "List.selectionForeground", MINT,
                "Table.background", FIELD, "Table.foreground", TEXT, "Table.gridColor", LINE,
                "Table.selectionBackground", ACTIVE, "Table.selectionForeground", MINT,
                "TableHeader.background", SURFACE, "TableHeader.foreground", TEXT,
                "ComboBox.background", FIELD, "ComboBox.foreground", TEXT,
                "ComboBox.selectionBackground", ACTIVE, "ComboBox.selectionForeground", MINT,
                "ComboBox.disabledBackground", PANEL, "ComboBox.disabledForeground", DISABLED,
                "ScrollBar.background", PANEL, "ScrollBar.thumb", LINE.brighter(), "ScrollBar.track", PANEL,
                "ToolTip.background", SURFACE, "ToolTip.foreground", TEXT,
                "ToolTip.backgroundInactive", SURFACE, "ToolTip.foregroundInactive", DIM,
                "ToolTip.border", BorderFactory.createLineBorder(LINE),
                "ToolTip.borderInactive", BorderFactory.createLineBorder(LINE),
                "PopupMenu.background", PANEL, "PopupMenu.foreground", TEXT,
                "MenuItem.background", PANEL, "MenuItem.foreground", TEXT,
                "MenuItem.selectionBackground", ACTIVE, "MenuItem.selectionForeground", MINT,
                "MenuItem.disabledForeground", DISABLED,
                "MenuItem.acceleratorForeground", DIM, "MenuItem.acceleratorSelectionForeground", MINT,
                "Menu.background", PANEL, "Menu.foreground", TEXT,
                "Menu.selectionBackground", ACTIVE, "Menu.selectionForeground", MINT,
                "TabbedPane.background", PANEL, "TabbedPane.foreground", TEXT,
                "TabbedPane.selected", FIELD, "TabbedPane.contentAreaColor", PANEL,
                "TabbedPane.tabAreaBackground", PANEL, "TabbedPane.unselectedBackground", PANEL,
                "TabbedPane.highlight", LINE, "TabbedPane.light", PANEL, "TabbedPane.shadow", LINE,
                "TabbedPane.darkShadow", LINE, "TabbedPane.selectHighlight", MINT, "TabbedPane.focus", MINT,
                "OptionPane.background", PANEL, "OptionPane.messageForeground", TEXT,
                "FileChooser.background", PANEL, "FileChooser.foreground", TEXT,
                "Tree.paintLines", Boolean.FALSE, "Tree.background", PANEL, "Tree.textBackground", PANEL,
                "Tree.selectionBackground", ACTIVE, "Tree.selectionForeground", MINT,
                "Tree.textForeground", TEXT, "Tree.hash", LINE, "Tree.line", LINE,
                "Tree.selectionBorderColor", ACTIVE,
        };
        for (int i = 0; i < palette.length; i += 2)
            UIManager.put(palette[i], palette[i + 1] instanceof Color
                    ? new ColorUIResource((Color) palette[i + 1]) : palette[i + 1]);
        for (String key : new String[]{"Button.gradient", "ToggleButton.gradient", "CheckBox.gradient",
                "RadioButton.gradient", "MenuBar.gradient", "CheckBoxMenuItem.gradient", "RadioButtonMenuItem.gradient",
                "ScrollBar.gradient", "Slider.gradient", "Slider.focusGradient", "InternalFrame.activeTitleGradient"})
            UIManager.getDefaults().remove(key);
        FontUIResource body = new FontUIResource(BODY), small = new FontUIResource(SMALL);
        for (String key : new String[]{"Label.font", "Button.font", "ToggleButton.font", "RadioButton.font",
                "CheckBox.font", "ComboBox.font", "List.font", "Menu.font", "MenuItem.font", "PopupMenu.font",
                "TextField.font", "TextArea.font", "TitledBorder.font", "TabbedPane.font", "Table.font",
                "TableHeader.font", "Spinner.font", "Tree.font"})
            UIManager.put(key, body);
        for (String key : new String[]{"ToolTip.font", "OptionPane.messageFont", "OptionPane.buttonFont"})
            UIManager.put(key, small);
    }

    public static boolean focused(Component c) {
        if (!c.isEnabled()) return false;
        if (c.hasFocus()) return true;
        if (c instanceof JSpinner) {
            JComponent editor = ((JSpinner) c).getEditor();
            return editor instanceof JSpinner.DefaultEditor && ((JSpinner.DefaultEditor) editor).getTextField().hasFocus();
        }
        return false;
    }

    /**
     * 深色主题下拉框：圆角描边、聚焦高亮、自定义箭头、选项悬停反馈。
     * 视觉语言与 field()/button() 一致，用于属性面板中离散值的选择。
     */
    public static JComboBox<String> combo() {
        JComboBox<String> box = new JComboBox<String>() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean focus = isEnabled() && hasFocus();
                g2.setColor(isEnabled() ? (focus ? SURFACE : FIELD) : PANEL);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        box.setOpaque(false);
        themeCombo(box);
        return box;
    }

    /**
     * 给任意下拉框套用深色主题（含文件选择器等外部创建的实例）。
     * 注意：需要自带圆角背景时由调用方保留 opaque=false，否则外部组合框会以 FIELD 填充。
     */
    public @SuppressWarnings({"rawtypes", "unchecked"})
    static void themeCombo(JComboBox box) {
        box.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton b = new JButton() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        boolean focus = getParent() != null && getParent().hasFocus();
                        g2.setColor(focus ? MINT : DIM);
                        int cx = getWidth() / 2, cy = getHeight() / 2;
                        g2.fillPolygon(new int[]{cx - 4, cx + 4, cx}, new int[]{cy - 2, cy - 2, cy + 3}, 3);
                        g2.dispose();
                    }
                };
                b.setBorder(null);
                b.setContentAreaFilled(false);
                b.setFocusPainted(false);
                b.setOpaque(false);
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                return b;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                // 背景由 paintComponent 的圆角填充负责，避免方形底色覆盖圆角
            }
        });
        // BasicComboBoxUI 的单元格渲染会以背景色清屏，必须设为深色，否则文字画在白底上看不见
        box.setBackground(FIELD);
        box.setFont(BODY);
        box.setForeground(TEXT);
        box.setBorder(fieldBorder(2, 7, 2, 4));
        box.setRenderer((ListCellRenderer<Object>) (list, value2, index, selected, focus) ->
                comboCell(comboText(value2), BODY, selected, box.isEnabled()));
    }

    private static String comboText(Object value) {
        if (value instanceof javax.swing.filechooser.FileFilter)
            return ((javax.swing.filechooser.FileFilter) value).getDescription();
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 下拉框单元格：自绘底色并忽略 LAF 的背景覆盖，避免禁用态出现白色条带。
     */
    public static JLabel comboCell(String text, Font font, boolean selected, boolean enabled) {
        Color bg = selected ? ACTIVE : (enabled ? SURFACE : PANEL);
        Color fg = selected ? MINT : (enabled ? TEXT : DISABLED);
        JLabel l = new JLabel(text == null ? "" : text) {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(bg);
                g.fillRect(0, 0, getWidth(), getHeight());
                super.paintComponent(g);
            }

            @Override
            public void setBackground(Color c) { /* 忽略 BasicComboBoxUI 的 LAF 背景覆盖 */ }
        };
        l.setFont(font);
        l.setForeground(fg);
        l.setBorder(new EmptyBorder(3, 7, 3, 7));
        return l;
    }

    /**
     * 圆角输入框边框，随焦点改变描边颜色
     */
    public static Border fieldBorder(int top, int left, int bottom, int right) {
        return new FieldBorder(top, left, bottom, right);
    }

    private static final class FieldBorder extends AbstractBorder {
        private final Insets insets;

        public FieldBorder(int top, int left, int bottom, int right) {
            insets = new Insets(top, left, bottom, right);
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(insets.top, insets.left, insets.bottom, insets.right);
        }

        @Override
        public Insets getBorderInsets(Component c, Insets i) {
            i.set(insets.top, insets.left, insets.bottom, insets.right);
            return i;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean focus = focused(c);
            g2.setColor(focus ? MINT : LINE);
            g2.setStroke(new BasicStroke(focus ? 1.4f : 1f));
            g2.drawRoundRect(x, y, width - 1, height - 1, 8, 8);
            g2.dispose();
        }
    }

    /**
     * 列表与滚动条样式
     */
    public static JScrollPane scroll(JComponent c) {
        JScrollPane jScrollPane = new JScrollPane(c);
        jScrollPane.setBorder(null);
        jScrollPane.setBackground(PANEL);
        jScrollPane.getViewport().setBackground(PANEL);
        for (JScrollBar b : new JScrollBar[]{jScrollPane.getVerticalScrollBar(), jScrollPane.getHorizontalScrollBar()})
            styleScrollBar(b);
        return jScrollPane;
    }

    /** 单个滚动条的深色无箭头样式（供文件选择器等已有滚动面板复用）。 */
    public static void styleScrollBar(JScrollBar b) {
        b.setPreferredSize(new Dimension(10, 10));
        b.setUnitIncrement(20);
        b.setBackground(PANEL);
        b.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                trackColor = PANEL;
                thumbColor = LINE.brighter();
            }

            @Override
            protected JButton createDecreaseButton(int i) {
                JButton blank = new JButton();
                blank.setPreferredSize(new Dimension());
                return blank;
            }

            @Override
            protected JButton createIncreaseButton(int i) {
                return createDecreaseButton(i);
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle bounds) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(thumbColor);
                g2.fillRoundRect(bounds.x + 2, bounds.y + 2, Math.max(1, bounds.width - 4),
                        Math.max(1, bounds.height - 4), 6, 6);
                g2.dispose();
            }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle bounds) {
                // 轨道融入面板背景，不额外绘制
            }
        });
    }

    /**
     * list
     *
     * @param list
     */
    public static void list(JList<?> list) {
        list.setBackground(PANEL);
        list.setForeground(TEXT);
        list.setSelectionBackground(ACTIVE);
        list.setSelectionForeground(MINT);
        list.setFont(BODY);
        list.setFixedCellHeight(28);
    }

    /**
     * 分区标题：加粗主色文字，用于面板分组
     */
    public static JLabel section(String text) {
        JLabel l = label(text, BOLD, MINT);
        l.setHorizontalAlignment(SwingConstants.LEFT);
        return l;
    }

    /**
     * 类型徽章：小尺寸圆角色块，用于场景树节点类型标记
     */
    public static JLabel badge(String text, Color color) {
        JLabel l = new JLabel(text, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 46));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setFont(SMALL.deriveFont(Font.BOLD));
        l.setForeground(color);
        l.setOpaque(false);
        l.setBorder(new EmptyBorder(1, 4, 1, 4));
        return l;
    }

    /**
     * 树节点矢量图标。用绘制代替平台图标字体，保证任意主题/缩放下都清晰。
     *
     * @param kind   folder / layout / image / atlas / font / all
     * @param color 图标主色，选中时调用方传入 MINT
     */
    public static Icon treeIcon(String kind, Color color) {
        return new Icon() {
            public int getIconWidth() {
                return 16;
            }

            public int getIconHeight() {
                return 16;
            }

            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x, y);
                g2.setStroke(new BasicStroke(1.15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 48));
                switch (kind) {
                    case "folder":
                        g2.fillRoundRect(1, 4, 14, 10, 3, 3);
                        g2.setColor(color);
                        g2.drawRoundRect(1, 4, 14, 10, 3, 3);
                        g2.fillRoundRect(2, 2, 6, 4, 2, 2);
                        break;
                    case "layout":
                        g2.fillRoundRect(2, 1, 12, 14, 3, 3);
                        g2.setColor(color);
                        g2.drawRoundRect(2, 1, 12, 14, 3, 3);
                        g2.drawLine(5, 6, 11, 6);
                        g2.drawLine(5, 9, 11, 9);
                        g2.drawLine(5, 12, 9, 12);
                        break;
                    case "image":
                        g2.fillRoundRect(1, 2, 14, 12, 3, 3);
                        g2.setColor(color);
                        g2.drawRoundRect(1, 2, 14, 12, 3, 3);
                        g2.drawOval(9, 4, 3, 3);
                        g2.drawPolyline(new int[]{3, 6, 9, 12}, new int[]{12, 8, 11, 12}, 4);
                        break;
                    case "atlas":
                        g2.fillRoundRect(4, 1, 11, 11, 2, 2);
                        g2.setColor(color);
                        g2.drawRoundRect(4, 1, 11, 11, 2, 2);
                        g2.drawRoundRect(1, 4, 11, 11, 2, 2);
                        break;
                    case "font":
                        g2.fillRoundRect(1, 2, 14, 12, 3, 3);
                        g2.setColor(color);
                        g2.drawRoundRect(1, 2, 14, 12, 3, 3);
                        g2.setFont(SMALL.deriveFont(Font.BOLD, 10f));
                        g2.drawString("A", 5, 12);
                        break;
                    case "seq":
                        g2.fillRoundRect(3, 4, 10, 3, 1, 1);
                        g2.fillRoundRect(3, 9, 10, 3, 1, 1);
                        g2.setColor(color);
                        g2.drawRoundRect(3, 4, 10, 3, 1, 1);
                        g2.drawRoundRect(3, 9, 10, 3, 1, 1);
                        break;
                    case "par":
                        g2.fillRoundRect(3, 3, 4, 10, 2, 2);
                        g2.fillRoundRect(9, 3, 4, 10, 2, 2);
                        g2.setColor(color);
                        g2.drawRoundRect(3, 3, 4, 10, 2, 2);
                        g2.drawRoundRect(9, 3, 4, 10, 2, 2);
                        break;
                    case "step":
                        g2.fillRoundRect(2, 2, 12, 12, 3, 3);
                        g2.setColor(color);
                        g2.drawRoundRect(2, 2, 12, 12, 3, 3);
                        g2.fillOval(6, 6, 4, 4);
                        break;
                    case "clock":
                        g2.fillOval(2, 2, 12, 12);
                        g2.setColor(color);
                        g2.drawOval(2, 2, 12, 12);
                        g2.drawLine(8, 8, 8, 4);
                        g2.drawLine(8, 8, 11, 9);
                        break;
                    default:
                        g2.fillRoundRect(1, 1, 14, 14, 4, 4);
                        g2.setColor(color);
                        g2.drawRoundRect(1, 1, 14, 14, 4, 4);
                        g2.fillOval(4, 4, 3, 3);
                        g2.fillOval(9, 4, 3, 3);
                        g2.fillOval(4, 9, 3, 3);
                        g2.fillOval(9, 9, 3, 3);
                        break;
                }
                g2.dispose();
            }
        };
    }

    /**
     * 水平分隔线，用于工具栏视觉分组
     */
    public static JComponent divider() {
        return new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(LINE);
                int y = (getHeight() - 16) / 2;
                g.fillRect(getWidth() / 2, Math.max(0, y), 1, 16);
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(9, 24);
            }
        };
    }

    public static final Font
            BODY = new Font("Microsoft YaHei UI", Font.PLAIN, 13),
            SMALL = BODY.deriveFont(12f),
            BOLD = BODY.deriveFont(Font.BOLD, 14f);
}

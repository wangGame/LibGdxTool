package com.kw.gdx.layout;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

import javax.swing.AbstractButton;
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
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTextFieldUI;

/**
 * 编辑器统一的视觉样式与配色中心。
 * <p>
 * 保持深色主题，但引入了明确的层次：背景 → 面板 → 抬升表面 → 输入控件，
 * 并为主色、强调色与禁用态补充了专用色彩。所有控件在此处统一绘制，
 * 保证圆角、描边、悬停与按下反馈的一致性。
 */
final class Style {
    static final Color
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
    static JPanel panel(Color c, int gap) {
        JPanel p = new JPanel(new BorderLayout(gap, gap));
        p.setBackground(c);
        return p;
    }

    /**
     * 文本标签
     */
    static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.putClientProperty("html.disable", true);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /**
     * 单行水平容器，左对齐、透明背景
     */
    static JPanel row(Component... children) {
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
    static JButton button(String text, Runnable action) {
        return button(text, action, false);
    }

    /**
     * 无预设动作的按钮，供调用方稍后自行注册监听器
     */
    static JButton button(String text) {
        return button(text, null, false);
    }

    /**
     * 深色主题复选框，选中态以主色高亮
     */
    static JCheckBox check(String text, boolean selected) {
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
    static JButton primary(String text, Runnable action) {
        return button(text, action, true);
    }

    private static JButton button(String text, Runnable action, boolean primary) {
        JButton b = new JButton(text);
        b.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                AbstractButton btn = (AbstractButton) c;
                boolean enabled = btn.isEnabled();
                boolean rollover = btn.getModel().isRollover();
                boolean pressed = btn.getModel().isPressed();
                Color fill;
                Color stroke;
                if (!enabled) {
                    fill = FIELD;
                    stroke = LINE;
                } else if (primary) {
                    fill = pressed ? MINT_DARK : rollover ? MINT.brighter() : MINT;
                    stroke = pressed ? MINT_DARK : fill;
                } else {
                    fill = pressed ? ACTIVE.darker() : rollover ? ACTIVE : FIELD;
                    stroke = rollover || pressed ? MINT_DARK : LINE;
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
                super.paint(g, c);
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

    /**
     * 输入框：圆角背景在 paintComponent 阶段绘制（早于文字），边框只负责描边。
     * 注意不能在 paintBorder 里填充背景——那会覆盖掉已绘制的文字。
     */
    static JTextField field() {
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
    static JTextField compactField() {
        JTextField f = field();
        f.setBorder(fieldBorder(2, 7, 2, 7));
        return f;
    }

    /**
     * 深色主题下拉框：圆角描边、聚焦高亮、自定义箭头、选项悬停反馈。
     * 视觉语言与 field()/button() 一致，用于属性面板中离散值的选择。
     */
    static JComboBox<String> combo() {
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
            public void paintCurrentValueBackground(Graphics g, java.awt.Rectangle bounds, boolean hasFocus) {
                // 背景由 paintComponent 的圆角填充负责，避免方形底色覆盖圆角
            }
        });
        box.setOpaque(false);
        // BasicComboBoxUI 的单元格渲染会以背景色清屏，必须设为深色，否则文字画在白底上看不见
        box.setBackground(FIELD);
        box.setFont(BODY);
        box.setForeground(TEXT);
        box.setBorder(fieldBorder(2, 7, 2, 4));
        box.setRenderer((JList<? extends String> list, String value, int index, boolean selected, boolean focus) ->
                comboCell(value, BODY, selected, box.isEnabled()));
        return box;
    }

    /**
     * 下拉框单元格：自绘底色并忽略 LAF 的背景覆盖，避免禁用态出现白色条带。
     */
    static JLabel comboCell(String text, Font font, boolean selected, boolean enabled) {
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
    static Border fieldBorder(int top, int left, int bottom, int right) {
        return new FieldBorder(top, left, bottom, right);
    }

    private static final class FieldBorder extends AbstractBorder {
        private final Insets insets;

        FieldBorder(int top, int left, int bottom, int right) {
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
            boolean focus = c.isEnabled() && c.hasFocus();
            g2.setColor(focus ? MINT : LINE);
            g2.setStroke(new BasicStroke(focus ? 1.4f : 1f));
            g2.drawRoundRect(x, y, width - 1, height - 1, 8, 8);
            g2.dispose();
        }
    }

    /**
     * 列表与滚动条样式
     */
    static JScrollPane scroll(JComponent c) {
        JScrollPane jScrollPane = new JScrollPane(c);
        jScrollPane.setBorder(null);
        jScrollPane.getViewport().setBackground(PANEL);
        for (JScrollBar b : new JScrollBar[]{jScrollPane.getVerticalScrollBar(), jScrollPane.getHorizontalScrollBar()}) {
            b.setPreferredSize(new Dimension(10, 10));
            b.setUnitIncrement(20);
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
                protected void paintThumb(Graphics g, JComponent c, java.awt.Rectangle bounds) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(thumbColor);
                    g2.fillRoundRect(bounds.x + 2, bounds.y + 2, Math.max(1, bounds.width - 4),
                            Math.max(1, bounds.height - 4), 6, 6);
                    g2.dispose();
                }

                @Override
                protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle bounds) {
                    // 轨道融入面板背景，不额外绘制
                }
            });
        }
        return jScrollPane;
    }

    /**
     * list
     *
     * @param list
     */
    static void list(JList<?> list) {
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
    static JLabel section(String text) {
        JLabel l = label(text, BOLD, MINT);
        l.setHorizontalAlignment(SwingConstants.LEFT);
        return l;
    }

    /**
     * 类型徽章：小尺寸圆角色块，用于场景树节点类型标记
     */
    static JLabel badge(String text, Color color) {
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
    static Icon treeIcon(String kind, Color color) {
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
    static JComponent divider() {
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

    static final Font
            BODY = new Font("Microsoft YaHei UI", Font.PLAIN, 13),
            SMALL = BODY.deriveFont(12f),
            BOLD = BODY.deriveFont(Font.BOLD, 14f);
}

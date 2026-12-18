package com.kw.gdx.layout;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTextFieldUI;

final class Style {
    static final Color
            BACK = new Color(0x10141C),
            PANEL = new Color(0x191F2A),
            FIELD = new Color(0x252E3D),
            LINE = new Color(0x323C4D),
            TEXT = new Color(0xE6EDF8),
            DIM = new Color(0x98A9C1),
            MINT = new Color(0x67E5C1),
            ACTIVE = new Color(0x204246),
            GOLD = new Color(0xFFCB75),
            BLUE = new Color(0x90BCFF);

    /**
     * Panel 布局
     *
     * @param c
     * @param gap
     * @return
     */
    static JPanel panel(Color c, int gap) {
        //布局管理器   水平和数值间距
        JPanel p = new JPanel(new BorderLayout(gap, gap));
        //背景色
        p.setBackground(c);
        return p;
    }

    /**
     * 文本  字体  颜色
     *
     * @param text
     * @param font
     * @param color
     * @return
     */
    static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.putClientProperty("html.disable", true);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /**
     * row panel
     *
     * @param children
     * @return
     */
    static JPanel row(Component... children) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        for (Component child : children) {
            p.add(child);
        }
        return p;
    }

    static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                //抗锯齿
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                //悬停
                g2.setColor(b.getModel().isRollover() ? ACTIVE : FIELD);
                g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), 9, 9);
                g2.dispose();
                super.paint(g, c);
            }
        });
        b.setFont(BODY);
        b.setForeground(TEXT);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        //启用鼠标悬停状态
        b.setRolloverEnabled(true);
        //内部边距
        b.setBorder(new EmptyBorder(6, 11, 6, 11));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> action.run());
        return b;
    }

    static JTextField field() {
        JTextField f = new JTextField();
        f.setUI(new BasicTextFieldUI());
        f.setFont(BODY);
        f.setForeground(TEXT);
        f.setBackground(FIELD);
        f.setCaretColor(MINT);
        f.setBorder(new EmptyBorder(6, 9, 6, 9));
        return f;
    }

    static JScrollPane scroll(JComponent c) {
        JScrollPane jScrollPane = new JScrollPane(c);
        jScrollPane.setBorder(null);
        jScrollPane.getViewport().setBackground(PANEL);
        for (JScrollBar b : new JScrollBar[]{jScrollPane.getVerticalScrollBar(), jScrollPane.getHorizontalScrollBar()}) {
            b.setPreferredSize(new Dimension(9, 9));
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

    static final Font
            BODY = new Font("Microsoft YaHei UI", Font.PLAIN, 13),
            SMALL = BODY.deriveFont(12f),
            BOLD = BODY.deriveFont(Font.BOLD, 14f);


}

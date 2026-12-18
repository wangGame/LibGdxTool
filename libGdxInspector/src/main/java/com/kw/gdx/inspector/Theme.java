package com.kw.gdx.inspector;

import static javax.swing.BorderFactory.createEmptyBorder;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;

import javax.swing.AbstractButton;
import javax.swing.ButtonModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * Shared Swing styles, local to the inspector process.
 */
final class Theme {
    static final Color BACK = new Color(0x10141C), PANEL = new Color(0x1A202B), BAR = new Color(0x151B25);
    static final Color FIELD = new Color(0x242D3A), LINE = new Color(0x303A4A), DIM = new Color(0x8392A9);
    static final Color TEXT = new Color(0xEDF2FA), MUTED = new Color(0xAFBCD0), MINT = new Color(0x5EE3C1);
    static final Color GOLD = new Color(0xFFCB68), BLUE = new Color(0x8CBAFF), ACTIVE = new Color(0x1D4143);
    static final Font BODY = new Font("Microsoft YaHei UI", Font.PLAIN, 13);
    static final Font SMALL = BODY.deriveFont(12f), HEADING = BODY.deriveFont(Font.BOLD, 14f);
    static final Font NUMBER = new Font("Consolas", Font.PLAIN, 14);

    static JPanel panel(Color color) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(color);
        return panel;
    }

    static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    static Graphics2D smooth(Graphics g) {
        Graphics2D copy = (Graphics2D) g.create();
        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return copy;
    }

    static void style(AbstractButton b, Icon icon, Color accent) {
        b.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics graphics, JComponent c) {
                Graphics2D g = smooth(graphics);
                ButtonModel m = b.getModel();
                boolean on = m.isSelected();
                Color bg = on ? (accent == GOLD ? new Color(0x433727) : ACTIVE) : FIELD;
                g.setColor(m.isRollover() && b.isEnabled() ? bg.brighter() : bg);
                g.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), 9, 9);
                if (b.hasFocus()) {
                    g.setColor(accent);
                    g.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, 9, 9);
                }
                super.paint(g, c);
                g.dispose();
            }
        });
        b.setIcon(icon);
        b.setIconTextGap(7);
        b.setForeground(b.isSelected() ? accent : TEXT);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? accent : MUTED));
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setRolloverEnabled(true);
        b.setFont(BODY);
        b.setBorder(createEmptyBorder(6, 11, 6, 11));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    static JScrollPane scroll(JComponent content) {
        JScrollPane pane = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        pane.setBorder(null);
        pane.getViewport().setBackground(PANEL);
        JScrollBar bar = pane.getVerticalScrollBar();
        bar.setUnitIncrement(26);
        bar.setPreferredSize(new Dimension(9, 0));
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected JButton createDecreaseButton(int orientation) {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension());
                return b;
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return createDecreaseButton(orientation);
            }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                g.setColor(PANEL);
                g.fillRect(r.x, r.y, r.width, r.height);
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                g.setColor(isThumbRollover() ? DIM : new Color(0x455268));
                g.fillRoundRect(r.x + 1, r.y, r.width - 3, r.height, 6, 6);
            }
        });
        return pane;
    }

    enum Glyph implements Icon {
        LAYERS, OUTLINE, TARGET, WINDOW, SEARCH, RIGHT, DOWN, PLAY, EVENT;

        @Override
        public int getIconWidth() {
            return this == LAYERS ? 24 : 16;
        }

        @Override
        public int getIconHeight() {
            return getIconWidth();
        }

        @Override
        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = smooth(graphics);
            g.translate(x, y);
            g.setColor(c.getForeground());
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (this) {
                case LAYERS:
                    g.setColor(MINT);
                    g.fillPolygon(new int[]{1, 12, 23, 12}, new int[]{7, 1, 7, 13}, 4);
                    for (int i : new int[]{11, 16}) {
                        g.drawLine(2, i, 12, i + 5);
                        g.drawLine(12, i + 5, 22, i);
                    }
                    break;
                case OUTLINE:
                    g.drawRect(3, 3, 10, 10);
                    for (int i : new int[]{1, 11}) {
                        g.fillRect(i, 1, 4, 4);
                        g.fillRect(i, 11, 4, 4);
                    }
                    break;
                case TARGET:
                    g.drawOval(3, 3, 10, 10);
                    g.fillOval(6, 6, 4, 4);
                    g.drawLine(1, 8, 3, 8);
                    g.drawLine(13, 8, 15, 8);
                    g.drawLine(8, 1, 8, 3);
                    g.drawLine(8, 13, 8, 15);
                    break;
                case WINDOW:
                    g.drawRect(2, 6, 9, 8);
                    g.drawLine(5, 2, 14, 2);
                    g.drawLine(14, 2, 14, 10);
                    break;
                case SEARCH:
                    g.drawOval(2, 2, 9, 9);
                    g.drawLine(10, 10, 14, 14);
                    break;
                case RIGHT:
                case DOWN:
                    g.setColor(DIM);
                    if (this == DOWN) g.rotate(Math.PI / 2, 8, 8);
                    g.drawLine(6, 4, 10, 8);
                    g.drawLine(10, 8, 6, 12);
                    break;
                case PLAY:
                    g.fillPolygon(new int[]{4, 13, 4}, new int[]{2, 8, 14}, 3);
                    break;
                case EVENT:
                    g.drawRoundRect(2, 2, 12, 9, 4, 4);
                    g.drawLine(5, 11, 5, 14);
                    g.drawLine(5, 14, 9, 11);
                    break;
            }
            g.dispose();
        }
    }
}

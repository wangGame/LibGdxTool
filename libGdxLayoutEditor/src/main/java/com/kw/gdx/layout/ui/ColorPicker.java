package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.BOLD;
import static com.kw.gdx.layout.ui.Style.DIM;
import static com.kw.gdx.layout.ui.Style.FIELD;
import static com.kw.gdx.layout.ui.Style.LINE;
import static com.kw.gdx.layout.ui.Style.MINT;
import static com.kw.gdx.layout.ui.Style.PANEL;
import static com.kw.gdx.layout.ui.Style.SMALL;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.button;
import static com.kw.gdx.layout.ui.Style.compactField;
import static com.kw.gdx.layout.ui.Style.label;

import com.kw.gdx.layout.ui.ColorSwatch;



import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * 深色主题颜色选择器：HSV 饱和度/亮度区 + 色相条 + 透明度条 + R/G/B/A 数值 +
 * rgba()/hex 文本输入 + 预设色板。颜色以 8 位 RRGGBBAA 十六进制（与 Pose.rgba 一致）回调。
 */
public final class ColorPicker extends JPanel {
    /** 预设色（ARGB 整数；项目内 Alpha 有效范围 1–255：加载器会忽略 Alpha 0）。 */
    private static final int[] PRESETS = {
            0xFFFFFFFF, 0xFF000000, 0xFFFF3B30, 0xFFFF9500,
            0xFFFFC107, 0xFF34C759, 0xFF00C7BE, 0xFF30B0C7,
            0xFF007AFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55,
            0xFF8E8E93, 0xFFC7C7CC, 0xFF67E5C1, 0x8067E5C1
    };

    private final Consumer<String> listener;
    private Runnable close = () -> { };
    private final SVArea sv = new SVArea();
    private final SliderBar hueBar = new SliderBar(true);
    private final SliderBar alphaBar = new SliderBar(false);
    private final ColorSwatch before = new ColorSwatch(56, 32, null);
    private final ColorSwatch preview = new ColorSwatch(56, 32, null);
    private final JLabel hexLabel = label("", SMALL, DIM);
    private final JTextField text = compactField();
    private final JTextField r = compactField(), g = compactField(), b = compactField(), a = compactField();
    private final JTextField[] channels = {r, g, b, a};

    private float hue, sat, val;
    private int alpha = 255;
    private boolean syncing;

    public ColorPicker(String rgba, Consumer<String> listener) {
        super(new BorderLayout(0, 10));
        this.listener = listener;
        setBackground(PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1, true),
                new EmptyBorder(12, 12, 12, 12)));
        setPreferredSize(new Dimension(304, 432));

        JButton shut = button("×", () -> close.run());
        shut.setBorder(new EmptyBorder(2, 7, 2, 7));
        shut.setToolTipText("关闭 (Esc)");
        JPanel head = new JPanel(new BorderLayout(0, 0));
        head.setOpaque(false);
        head.add(label("颜色选择", BOLD, TEXT), BorderLayout.WEST);
        head.add(shut, BorderLayout.EAST);
        add(head, BorderLayout.NORTH);

        before.setToolTipText("原色");
        preview.setToolTipText("新颜色");
        JPanel prev = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        prev.setOpaque(false);
        prev.add(before);
        prev.add(label("→", SMALL, DIM));
        prev.add(preview);
        prev.add(hexLabel);

        JPanel bars = new JPanel(new GridLayout(2, 1, 0, 6));
        bars.setOpaque(false);
        bars.add(hueBar);
        bars.add(alphaBar);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(prev, BorderLayout.NORTH);
        center.add(sv, BorderLayout.CENTER);
        center.add(bars, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);

        JPanel values = new JPanel(new GridLayout(1, 4, 6, 0));
        values.setOpaque(false);
        String[] names = {"R", "G", "B", "A"};
        for (int i = 0; i < channels.length; i++) {
            JTextField field = channels[i];
            field.setHorizontalAlignment(JTextField.CENTER);
            field.setToolTipText(names[i] + "  0–255，回车应用");
            field.addActionListener(e -> commitFields());
            values.add(mini(names[i], field));
        }

        text.setToolTipText("输入 rgba(r,g,b,a)、rgb(r,g,b) 或 #RRGGBB / #RRGGBBAA，回车应用");
        text.addActionListener(e -> {
            if (syncing) return;
            String parsed = parseRgba(text.getText());
            if (parsed == null) {
                sync();
                return;
            }
            adopt(argb(parsed));
            commit();
        });
        text.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                text.selectAll();
            }
        });

        JPanel presets = new JPanel(new GridLayout(2, 8, 4, 4));
        presets.setOpaque(false);
        for (int preset : PRESETS) {
            ColorSwatch cell = new ColorSwatch(22, 17, () -> {
                adopt(preset);
                sync();
                commit();
            });
            cell.setArgb(preset);
            cell.setToolTipText("#" + hex8(preset));
            presets.add(cell);
        }

        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.setOpaque(false);
        south.add(values, BorderLayout.NORTH);
        south.add(text, BorderLayout.CENTER);
        south.add(presets, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        setColor(rgba);
    }

    private static JPanel mini(String name, JTextField field) {
        JPanel p = new JPanel(new BorderLayout(4, 0));
        p.setOpaque(false);
        p.add(label(name, SMALL, DIM), BorderLayout.WEST);
        p.add(field);
        return p;
    }

    public void setClose(Runnable close) {
        this.close = close == null ? () -> { } : close;
    }

    /** 设置当前颜色（8 位 RRGGBBAA，或任意 parseRgba 可解析文本）；无效时回退为白色。 */
    public void setColor(String rgba) {
        int argb = 0xFFFFFFFF;
        if (rgba != null) {
            String norm = parseRgba(rgba.trim());
            if (norm == null && rgba.trim().matches("(?i)[0-9a-f]{8}")) norm = rgba.trim().toUpperCase(Locale.ROOT);
            if (norm != null) argb = argb(norm);
        }
        before.setArgb(argb);
        adopt(argb);
    }

    public int argb() {
        int rgb = Color.HSBtoRGB(hue / 360f, sat, val) & 0xFFFFFF;
        return (Math.max(1, alpha) << 24) | rgb;
    }

    /** 以已解码的 ARGB 更新 HSV/Alpha 并刷新全部控件。 */
    private void adopt(int argb) {
        alpha = Math.max(1, (argb >>> 24) & 0xFF);
        int rgb = argb & 0xFFFFFF;
        float[] hsv = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
        hue = hsv[0] * 360f;
        sat = hsv[1];
        val = hsv[2];
        sync();
    }

    private void sync() {
        syncing = true;
        try {
            int argb = argb();
            preview.setArgb(argb);
            hexLabel.setText("#" + hex8(argb));
            r.setText(Integer.toString((argb >> 16) & 0xFF));
            g.setText(Integer.toString((argb >> 8) & 0xFF));
            b.setText(Integer.toString(argb & 0xFF));
            a.setText(Integer.toString((argb >>> 24) & 0xFF));
            text.setText(formatRgba(argb));
        } finally {
            syncing = false;
        }
        sv.repaint();
        hueBar.repaint();
        alphaBar.repaint();
    }

    private void commitFields() {
        if (syncing) return;
        try {
            int rr = clamp(Double.parseDouble(r.getText().trim()));
            int gg = clamp(Double.parseDouble(g.getText().trim()));
            int bb = clamp(Double.parseDouble(b.getText().trim()));
            int aa = Math.max(1, clamp(Double.parseDouble(a.getText().trim())));
            adopt((aa << 24) | (rr << 16) | (gg << 8) | bb);
            commit();
        } catch (NumberFormatException ex) {
            sync(); // 输入无效时恢复当前值
        }
    }

    private void commit() {
        if (listener != null) listener.accept(hex8(argb()));
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    // ---------------------------------------------------------------- 颜色文本解析

    /**
     * 解析颜色文本为 8 位大写 RRGGBBAA；支持
     * {@code rgba(r,g,b,a)}、{@code rgb(r,g,b)}、{@code #RGB}、{@code #RGBA}、
     * {@code #RRGGBB}、{@code #RRGGBBAA} 以及不带 # 的 6/8 位十六进制。
     * r/g/b 取 0–255（或百分比），a 取 0–255 整数、0–1 小数（含小数点）或百分比。
     * 无法解析时返回 null。
     */
    public static String parseRgba(String text) {
        if (text == null) return null;
        String s = text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (s.isEmpty()) return null;
        if (s.startsWith("rgba(") || s.startsWith("rgb(")) {
            boolean hasAlpha = s.startsWith("rgba(");
            if (!s.endsWith(")")) return null;
            String[] parts = s.substring(s.indexOf('(') + 1, s.length() - 1).split(",", -1);
            if (parts.length != (hasAlpha ? 4 : 3)) return null;
            try {
                int rr = channel(parts[0]);
                int gg = channel(parts[1]);
                int bb = channel(parts[2]);
                int aa = hasAlpha ? alpha(parts[3]) : 255;
                return hex8((aa << 24) | (rr << 16) | (gg << 8) | bb);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        String hex = s.startsWith("#") ? s.substring(1) : s;
        if (hex.startsWith("0x")) hex = hex.substring(2);
        if (hex.isEmpty() || !hex.matches("[0-9a-f]+")) return null;
        if (hex.length() == 3 || hex.length() == 4) {
            StringBuilder expanded = new StringBuilder(8);
            for (int i = 0; i < hex.length(); i++) expanded.append(hex.charAt(i)).append(hex.charAt(i));
            hex = expanded.toString();
            if (hex.length() == 6) hex += "ff";
        } else if (hex.length() == 6) {
            hex = hex + "ff";
        } else if (hex.length() != 8) {
            return null;
        }
        return hex.toUpperCase(Locale.ROOT);
    }

    private static int channel(String token) {
        double value = token.endsWith("%")
                ? Double.parseDouble(token.substring(0, token.length() - 1)) / 100d * 255d
                : Double.parseDouble(token);
        return clamp(value);
    }

    private static int alpha(String token) {
        if (token.endsWith("%")) return clamp(Double.parseDouble(token.substring(0, token.length() - 1)) / 100d * 255d);
        double value = Double.parseDouble(token);
        // 带小数点的按 CSS 的 0–1 语义，其余按 0–255（与项目 Alpha 通道一致）
        return clamp(token.indexOf('.') >= 0 ? value * 255d : value);
    }

    public static String formatRgba(int argb) {
        return "rgba(" + ((argb >> 16) & 0xFF) + ", " + ((argb >> 8) & 0xFF) + ", " + (argb & 0xFF) + ", " + ((argb >>> 24) & 0xFF) + ")";
    }

    /** 项目内颜色文本：8 位大写 RRGGBBAA（与 Pose.rgba / libGDX Color.toString 一致）。 */
    public static String hex8(int argb) {
        return String.format("%02X%02X%02X%02X", (argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    /** 把 RRGGBBAA 文本转换为 AARRGGBB 整数。 */
    public static int argb(String rrggbbaa) {
        int v = (int) Long.parseLong(rrggbbaa, 16);
        return ((v & 0xFF) << 24) | ((v >>> 8) & 0xFFFFFF);
    }

    // ---------------------------------------------------------------- 自绘部件

    /** 饱和度（横）× 亮度（纵）取色区。 */
    private final class SVArea extends JComponent {
        public SVArea() {
            setOpaque(false);
            setPreferredSize(new Dimension(200, 150));
            setMinimumSize(new Dimension(120, 90));
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            setToolTipText("拖动选择饱和度与亮度");
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    pick(e);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    pick(e);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    pick(e);
                    commit();
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private void pick(MouseEvent e) {
            sat = clamp01(e.getX() / (float) Math.max(1, getWidth() - 1));
            val = 1f - clamp01(e.getY() / (float) Math.max(1, getHeight() - 1));
            sync();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (w <= 1 || h <= 1) {
                g2.dispose();
                return;
            }
            Shape old = g2.getClip();
            Shape clip = new RoundRectangle2D.Float(.5f, .5f, w - 1f, h - 1f, 8, 8);
            g2.setClip(clip);
            g2.setColor(Color.getHSBColor(hue / 360f, 1f, 1f));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 255), w, 0, new Color(255, 255, 255, 0)));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 255)));
            g2.fillRect(0, 0, w, h);
            int cx = Math.round(sat * (w - 1)), cy = Math.round((1f - val) * (h - 1));
            g2.setColor(new Color(0, 0, 0, 150));
            g2.fillOval(cx - 7, cy - 7, 14, 14);
            g2.setColor(Color.WHITE);
            g2.fillOval(cx - 5, cy - 5, 10, 10);
            g2.setClip(old);
            g2.setColor(LINE);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(clip);
            g2.dispose();
        }
    }

    /** 横向滑条：色相 0–360，或透明度 1–255。 */
    private final class SliderBar extends JComponent {
        private final boolean hueBar;

        public SliderBar(boolean hueBar) {
            this.hueBar = hueBar;
            setOpaque(false);
            setPreferredSize(new Dimension(0, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(hueBar ? "色相 0°–360°" : "透明度 1–255（0 会被加载器忽略）");
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    pick(e);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    pick(e);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    pick(e);
                    commit();
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private void pick(MouseEvent e) {
            float f = clamp01(e.getX() / (float) Math.max(1, getWidth() - 1));
            if (hueBar) hue = f * 360f;
            else alpha = Math.max(1, Math.round(1 + f * 254));
            sync();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (w <= 1 || h <= 1) {
                g2.dispose();
                return;
            }
            Shape old = g2.getClip();
            Shape clip = new RoundRectangle2D.Float(.5f, .5f, w - 1f, h - 1f, 6, 6);
            g2.setClip(clip);
            if (hueBar) {
                for (int x = 0; x < w; x++) {
                    g2.setColor(Color.getHSBColor(x / (float) Math.max(1, w - 1), 1f, 1f));
                    g2.fillRect(x, 0, 1, h);
                }
            } else {
                int cell = 5;
                g2.setColor(FIELD);
                g2.fillRect(0, 0, w, h);
                g2.setColor(LINE);
                for (int y = 0; y < h; y += cell)
                    for (int x = 0; x < w; x += cell)
                        if (((x / cell) + (y / cell)) % 2 == 0) g2.fillRect(x, y, cell, cell);
                int rgb = Color.HSBtoRGB(hue / 360f, sat, val) & 0xFFFFFF;
                int rr = (rgb >> 16) & 0xFF, gg = (rgb >> 8) & 0xFF, bb = rgb & 0xFF;
                for (int x = 0; x < w; x++) {
                    int aa = Math.round(x / (float) Math.max(1, w - 1) * 255);
                    g2.setColor(new Color(rr, gg, bb, aa));
                    g2.fillRect(x, 0, 1, h);
                }
            }
            float f = hueBar ? hue / 360f : (alpha - 1) / 254f;
            int x = Math.round(clamp01(f) * (w - 1));
            g2.setColor(new Color(0, 0, 0, 170));
            g2.fillRect(Math.max(0, x - 2), 0, 5, h);
            g2.setColor(Color.WHITE);
            g2.fillRect(Math.max(0, x - 1), 0, 2, h);
            g2.setClip(old);
            g2.setColor(LINE);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(clip);
            g2.dispose();
        }
    }
}

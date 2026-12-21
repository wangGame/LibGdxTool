package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.math.Rectangle;

/**
 * Visible device area in design coordinates. The game centers the root on its viewport.
 * <p>
 * 设备的可视区域
 */
public final class DeviceFrame {
    /**
     * 设计区域的宽高
     */
    public final int width, height;
    /**
     * 使用的模式
     */
    public final Mode mode;

    public DeviceFrame(int width, int height, Mode mode) {
        this.width = width;
        this.height = height;
        this.mode = mode;
    }

    public Rectangle bounds(float w, float h) {
        float factor = mode == Mode.Fill ? Math.max(width / w, height / h) : Math.min(width / w, height / h);
        float x = width / factor, y = height / factor;
        return new Rectangle((w - x) / 2, (h - y) / 2, x, y);
    }

    @Override
    public String toString() {
        return width + " × " + height + "   " + mode;
    }

    public enum Mode {Extend, Fit, Fill}
}

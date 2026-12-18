package com.kw.gdx.layout;

import com.badlogic.gdx.math.Rectangle;

/**
 * Visible device area in design coordinates. The game centers the root on its viewport.
 */
final class DeviceFrame {
    final int width, height;
    final Mode mode;

    DeviceFrame(int width, int height, Mode mode) {
        this.width = width;
        this.height = height;
        this.mode = mode;
    }

    Rectangle bounds(float w, float h) {
        float factor = mode == Mode.Fill ? Math.max(width / w, height / h) : Math.min(width / w, height / h);
        float x = width / factor, y = height / factor;
        return new Rectangle((w - x) / 2, (h - y) / 2, x, y);
    }

    @Override
    public String toString() {
        return width + " × " + height + "   " + mode;
    }

    enum Mode {Extend, Fit, Fill}
}

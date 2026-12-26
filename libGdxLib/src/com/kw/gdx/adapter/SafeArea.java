package com.kw.gdx.adapter;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * 屏幕安全区（挖孔、刘海、圆角、折叠屏铰链）换算到世界坐标。
 * 单位为世界坐标，方向遵循 ViewAdapterAll 的偏移约定：
 * left/bottom 为正值表示内容内缩，top/right 为负值表示内容内缩。
 */
public final class SafeArea {
    public float left;
    public float right;
    public float top;
    public float bottom;

    private float rawLeft;
    private float rawRight;
    private float rawTop;
    private float rawBottom;

    /** 读取当前平台的安全区像素值（桌面为 0）。 */
    public static int[] currentPlatformInsets() {
        if (Gdx.app == null || Gdx.graphics == null
                || Gdx.app.getType() == Application.ApplicationType.Desktop) {
            return new int[]{0, 0, 0, 0};
        }
        return new int[]{
                Gdx.graphics.getSafeInsetLeft(),
                Gdx.graphics.getSafeInsetRight(),
                Gdx.graphics.getSafeInsetTop(),
                Gdx.graphics.getSafeInsetBottom()
        };
    }

    /** 按当前视口刷新安全区；桌面平台安全区为 0。 */
    public void update(Viewport viewport) {
        if (Gdx.app == null || Gdx.graphics == null) {
            reset();
            return;
        }
        int[] insets = currentPlatformInsets();
        int insetLeft = insets[0];
        int insetRight = insets[1];
        int insetTop = insets[2];
        int insetBottom = insets[3];
        rawLeft = insetLeft;
        rawRight = insetRight;
        rawTop = insetTop;
        rawBottom = insetBottom;

        float worldPerPixelX = 1f;
        float worldPerPixelY = 1f;
        if (viewport != null) {
            worldPerPixelX = viewport.getWorldWidth() / Math.max(1, viewport.getScreenWidth());
            worldPerPixelY = viewport.getWorldHeight() / Math.max(1, viewport.getScreenHeight());
        }
        left = insetLeft * worldPerPixelX;
        right = -insetRight * worldPerPixelX;
        top = -insetTop * worldPerPixelY;
        bottom = insetBottom * worldPerPixelY;
    }

    /** 便于测试或自定义平台手动注入安全区（像素）。 */
    public void setInsets(int insetLeft, int insetRight, int insetTop, int insetBottom,
                          float worldPerPixelX, float worldPerPixelY) {
        rawLeft = insetLeft;
        rawRight = insetRight;
        rawTop = insetTop;
        rawBottom = insetBottom;
        left = insetLeft * worldPerPixelX;
        right = -insetRight * worldPerPixelX;
        top = -insetTop * worldPerPixelY;
        bottom = insetBottom * worldPerPixelY;
    }

    public boolean insetsChanged(int insetLeft, int insetRight, int insetTop, int insetBottom) {
        return rawLeft != insetLeft || rawRight != insetRight
                || rawTop != insetTop || rawBottom != insetBottom;
    }

    public void reset() {
        left = right = top = bottom = 0;
        rawLeft = rawRight = rawTop = rawBottom = 0;
    }
}

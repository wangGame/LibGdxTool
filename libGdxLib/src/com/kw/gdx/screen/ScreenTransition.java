package com.kw.gdx.screen;

import com.badlogic.gdx.Screen;

/** 屏幕转场动画，由 ScreenStack.render(delta) 驱动，无需额外后台线程。 */
public interface ScreenTransition {
    float getDuration();

    /** 绘制覆盖层；from/to 可能为 null（例如首次 push 或退栈到底）。 */
    void render(float delta, Screen from, Screen to);

    /** 动画结束或被打断时释放临时 GPU 资源。 */
    void finish();

    boolean isFinished(float elapsed);
}

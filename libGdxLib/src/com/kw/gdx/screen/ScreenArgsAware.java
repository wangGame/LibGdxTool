package com.kw.gdx.screen;

/** 实现此接口的 Screen 会在通过 ScreenStack 激活时收到跳转参数。 */
public interface ScreenArgsAware {
    void onParams(ScreenParams params);
}

package com.kw.gdx.screen;

import com.badlogic.gdx.Screen;

/** ScreenStack 与具体 Game 宿主之间的最小接口，便于替换与单元测试。 */
public interface ScreenHost {
    void show(Screen screen);

    void dispose(Screen screen);

    Screen current();
}

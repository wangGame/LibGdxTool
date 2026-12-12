package com.libGdx.test.screen;

import com.kw.gdx.constant.Constant;
import com.kw.gdx.resource.annotation.GameInfo;
import com.libGdx.test.base.LibGdxTestMain;
import com.tony.dominoes.screen.LoadingScreen;

@GameInfo(width = 180,height = 1920,viewportType = Constant.STRETCHVIEWPORT)
public class ScreenApp2 extends LibGdxTestMain {
    public static void main(String[] args) {
        ScreenApp2 screenApp2 = new  ScreenApp2();
        screenApp2.start();
    }

    @Override
    protected void loadingView() {
        setScreen(new StrScreen(this));
    }
}

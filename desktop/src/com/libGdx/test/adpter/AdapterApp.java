package com.libGdx.test.adpter;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.adapter.ActorTransformData;
import com.kw.gdx.adapter.ViewAdapterAll;
import com.kw.gdx.asset.Asset;
import com.libGdx.test.base.LibGdxTestMain;

public class AdapterApp extends LibGdxTestMain {
    public static void main(String[] args) {
        AdapterApp adapterApp = new  AdapterApp();
        adapterApp.start();
    }

    @Override
    protected void loadingView() {
        setScreen(new TestAdapterScreen(this));
    }
}

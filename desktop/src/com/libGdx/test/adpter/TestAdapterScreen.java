package com.libGdx.test.adpter;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.BaseGame;
import com.kw.gdx.adapter.ViewAdapterAll;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.screen.BaseScreen;

public class TestAdapterScreen extends BaseScreen {
    public TestAdapterScreen(BaseGame game) {
        super(game);
    }

    private Image image;

    @Override
    public void initView() {
        super.initView();
        image = new Image(Asset.getAsset().getTexture("000.png"));
        rootView.addActor(image);
    }

    @Override
    protected void adpterAll(){
        ViewAdapterAll.offsetLeftAndTop(image);
    }
}

package com.libGdx.test.single;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.GameContext;
import com.kw.gdx.asset.Asset;
import com.libGdx.test.base.LibGdxTestMain;

public class SingleRepleace extends LibGdxTestMain {
    private GameContext context;
    public static void main(String[] args) {
        SingleRepleace singleRepleace = new SingleRepleace();
        singleRepleace.start();
    }

    @Override
    public void useShow(Group group) {
        super.useShow(group);
        context = GameContext.start();
        context.bindSingleton(Asset.class,Asset.getAsset());
        Asset asset = context.get(Asset.class);
        Texture texture = asset.getTexture("assets/ball.png");
        Image image = new Image(texture);
        addActor(image);
    }
}

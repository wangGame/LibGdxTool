package com.libGdx.test.shaper;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.constant.Constant;
import com.libGdx.test.base.LibGdxTestMain;

public class DongApp extends LibGdxTestMain {
    public static void main(String[] args) {
        DongApp app = new DongApp();
        app.start();
    }

    @Override
    public void useShow(Group group) {
        super.useShow(group);
        Image bg = new Image(Asset.getAsset().getTexture("white.png"));
        bg.setSize(Constant.GAMEWIDTH, Constant.GAMEHIGHT);
        addActor(bg);
        TutorialSpotlight mask = new TutorialSpotlight(
                new TextureRegion(
                        Asset.getAsset().getTexture("white.png")
                )
        );
        // 遮罩覆盖整个游戏区域
        mask.setPosition(0, 0);
        mask.setSize(
                Constant.GAMEWIDTH,
                Constant.GAMEHIGHT
        );
     
        addActor(mask);
        mask.setPosition(1100, 100);
    }
}

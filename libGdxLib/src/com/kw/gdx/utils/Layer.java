package com.kw.gdx.utils;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.constant.Constant;

public class Layer {
    private static Texture shadowTexture;

    public static Texture getShadowTexture() {
        if (shadowTexture == null) {
            Pixmap pixmap = new Pixmap(
                    20, 20, Pixmap.Format.RGBA8888
            );
            pixmap.setColor(Color.WHITE);
            pixmap.fill();

            shadowTexture = new Texture(pixmap);

            pixmap.dispose();
        }

        return shadowTexture;
    }

    public static Image getShadow() {

        Image shadow = new Image(getShadowTexture());

        shadow.setSize(
                Constant.GAMEWIDTH,
                Constant.GAMEHIGHT
        );

        return shadow;
    }

    public static void dispose() {
        if (shadowTexture != null) {
            shadowTexture.dispose();
            shadowTexture = null;
        }
    }
}

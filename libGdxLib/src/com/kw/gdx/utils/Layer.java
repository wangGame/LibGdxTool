package com.kw.gdx.utils;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.constant.Constant;

/** 通用纯色图层，共享纹理避免每次弹窗重新分配 GPU 资源。 */
public class Layer {
    private static Texture shadowTexture;

    public static Image getShadow(){
        if (shadowTexture == null) {
            Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixmap.setColor(Color.WHITE);
            pixmap.fill();
            shadowTexture = new Texture(pixmap);
            pixmap.dispose();
        }
        Image shadow = new Image(shadowTexture);
        shadow.setSize(Constant.GAMEWIDTH, Constant.GAMEHIGHT);
        return shadow;
    }

    /** 在纹理不再被任何 Stage 引用时调用（例如游戏销毁）。 */
    public static void disposeShadow() {
        if (shadowTexture != null) {
            shadowTexture.dispose();
            shadowTexture = null;
        }
    }
}

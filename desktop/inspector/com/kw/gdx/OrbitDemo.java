package com.kw.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.kw.gdx.constant.Constant;
import com.kw.gdx.listener.ButtonListener;
import com.kw.gdx.resource.annotation.GameInfo;
import com.kw.gdx.screen.BaseScreen;

import java.util.Random;

import static com.badlogic.gdx.scenes.scene2d.actions.Actions.*;

@GameInfo(width = 800, height = 600, viewportType = Constant.FITVIEWPORT)
final class OrbitDemo extends BaseGame {
    private Texture disc, sky;

    @Override protected void loadingView() {
        disc = new Texture("ball.png");
        disc.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        Pixmap map = new Pixmap(800, 600, Pixmap.Format.RGBA8888);
        map.setColor(0.04f, 0.08f, 0.16f, 1);
        map.fill();
        Random random = new Random(42);
        for (int i = 0; i < 320; i++) {
            map.setColor(.75f, .89f, 1, random.nextFloat() * .8f);
            map.fillCircle(random.nextInt(800), random.nextInt(600), i % 5 == 0 ? 1 : 0);
        }
        map.setColor(.2f, .33f, .5f, 1);
        map.drawCircle(400, 300, 148);
        map.drawCircle(400, 300, 240);
        sky = new Texture(map);
        map.dispose();

        setScreen(new BaseScreen(this) {
            @Override public void initView() {
                rootView.setName("星系");
                Image background = new Image(sky);
                background.setName("星空");
                background.setTouchable(Touchable.disabled);
                rootView.addActor(background);
                Image sun = planet(rootView, "太阳", 400, 300, 132, "FFC15A");
                sun.addAction(forever(sequence(scaleTo(1.07f, 1.07f, 1.4f, Interpolation.sine),
                    scaleTo(1, 1, 1.4f, Interpolation.sine))));
                sun.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent event, float x, float y) {
                        sun.addAction(sequence(color(Color.WHITE, .25f), color(Color.valueOf("FFC15A"), .75f)));
                    }
                });
                orbit(rootView, "内轨道", 148, 10, "59E4C8");
                orbit(rootView, "外轨道", 240, 18, "96A6FF");
            }
        });
    }

    private void orbit(Group parent, String name, int radius, int duration, String tint) {
        Group group = new Group();
        group.setName(name);
        group.setPosition(400, 300);
        parent.addActor(group);
        group.addAction(forever(rotateBy(360, duration)));
        Image planet = planet(group, "行星", radius, 0, 66, tint);
        planet.addListener(new ButtonListener() {
            @Override public void clickEffect() {
                planet.addAction(sequence(fadeOut(.3f), fadeIn(.6f)));
            }
        });
    }

    private Image planet(Group parent, String name, int x, int y, int size, String tint) {
        Image image = new Image(disc);
        image.setName(name);
        image.setSize(size, size);
        image.setOrigin(Align.center);
        image.setPosition(x, y, Align.center);
        image.setColor(Color.valueOf(tint));
        parent.addActor(image);
        return image;
    }

    @Override protected void otherDispose() {
        if (disc != null) disc.dispose();
        if (sky != null) sky.dispose();
    }
}

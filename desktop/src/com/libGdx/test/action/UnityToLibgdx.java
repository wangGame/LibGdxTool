package com.libGdx.test.action;

import static com.badlogic.gdx.scenes.scene2d.actions.Actions.alpha;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.delay;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeIn;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeOut;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.moveTo;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.parallel;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.scaleTo;
import static com.badlogic.gdx.scenes.scene2d.actions.Actions.sequence;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.actions.TemporalAction;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.kw.gdx.asset.Asset;
import com.libGdx.test.base.LibGdxTestMain;

public class UnityToLibgdx extends LibGdxTestMain {

    public static void main(String[] args) {
        UnityToLibgdx unityToLibgdx = new UnityToLibgdx();
        unityToLibgdx.start();
    }

    @Override
    public void useShow(Group group) {
        super.useShow(group);

        Texture texture = Asset.getAsset().getTexture("assets/white.png");

        // 1. Punch 缩放动画（红色）
        Image root = new Image(texture);
        root.setSize(100, 100);
        root.setPosition(200, 500);
        root.setOrigin(50, 50);
        root.setColor(Color.RED);
        group.addActor(root);

        root.addAction(new TemporalAction(0.24f) {
            float startX;
            float startY;

            @Override
            protected void begin() {
                startX = getActor().getScaleX();
                startY = getActor().getScaleY();
            }

            @Override
            protected void update(float t) {
                float wave = (float) Math.sin(Math.PI * 4 * t);
                if (wave < 0f) wave *= 0.5f;

                float offset = 0.10f * wave * (1f - t);

                getActor().setScale(
                        startX + offset,
                        startY + offset
                );
            }
        });

        // 2. Punch 缩放动画（黄色）
        Image count = new Image(texture);
        count.setSize(100, 100);
        count.setPosition(350, 500);
        count.setOrigin(50, 50);
        count.setColor(Color.YELLOW);
        group.addActor(count);

        count.addAction(new TemporalAction(0.22f) {
            float startX;
            float startY;

            @Override
            protected void begin() {
                startX = getActor().getScaleX();
                startY = getActor().getScaleY();
            }

            @Override
            protected void update(float t) {
                float wave = (float) Math.sin(Math.PI * t);
                float offset = 0.50f * wave * (1f - t);

                getActor().setScale(
                        startX + offset,
                        startY + offset
                );
            }
        });

        // 3. 第一个 HudFx（蓝色）
        Image fx = new Image(texture);
        fx.setSize(100, 100);
        fx.setPosition(100, 300);
        fx.setOrigin(50, 50);
        fx.setColor(Color.BLUE);
        group.addActor(fx);

        fx.addAction(sequence(
                parallel(
                        moveTo(400, 300, 0.08f),
                        scaleTo(-0.8310f, 0.5313f, 0.08f)
                ),
                scaleTo(-0.5585f, 0.8310f, 0.1076f),
                scaleTo(-0.4256f, 0.4256f, 0.3814f),
                scaleTo(-0.3192f, 0.5746f, 0.10f)
        ));

        // 4. 第二个 HudFx（绿色）
        Image floatingFx = new Image(texture);
        floatingFx.setSize(100, 100);
        floatingFx.setPosition(100, 200);
        floatingFx.setOrigin(50, 50);
        floatingFx.setScale(0.08f);
        floatingFx.setColor(Color.GREEN);
        group.addActor(floatingFx);

        floatingFx.addAction(parallel(
                scaleTo(0.40f, 0.40f, 0.18f),
                moveTo(100, 400, 0.60f)
        ));

        // 5. 延迟淡出（紫色）
        Image fadeTarget = new Image(texture);
        fadeTarget.setSize(100, 100);
        fadeTarget.setPosition(250, 200);
        fadeTarget.setColor(Color.PURPLE);
        group.addActor(fadeTarget);

        fadeTarget.addAction(
                delay(0.40f, fadeOut(0.20f))
        );

        // 6. 教程手指动画（橙色）
        Image hand = new Image(texture);
        hand.setSize(60, 100);
        hand.setPosition(100, 100);
        hand.setColor(Color.ORANGE);
        group.addActor(hand);

        hand.addAction(sequence(
                alpha(0f),
                delay(0.40f),
                fadeIn(0.20f),
                moveTo(200, 200, 0.50f),
                moveTo(400, 300, 0.50f),
                fadeOut(0.20f)
        ));
    }
}

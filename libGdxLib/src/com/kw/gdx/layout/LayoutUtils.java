package com.kw.gdx.layout;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Scaling;


public class LayoutUtils {

    /**
     * 需要平均哪些
     * 左边
     * 右边
     * 模式
     *
     * @param actors
     * @param left
     * @param right
     * @param mode
     */
    public static void horizontallyCenter(
            Array<Actor> actors,
            float left,
            float right,
            DistributeMode mode) {

        if (actors == null || actors.size == 0) {
            return;
        }
        int size = actors.size;
        float width = right - left;
        // 只有一个Actor时，直接居中
        if (size == 1) {
            actors.first().setX((left + right) / 2f, Align.center);
            return;
        }

        Actor first = actors.first();
        Actor last = actors.peek();

        float start;
        float end;
        float step;

        switch (mode) {
            case CENTER: {
                start = left + first.getWidth() / 2f;
                end = right - last.getWidth() / 2f;
                step = (end - start) / (size - 1);
                for (int i = 0; i < size; i++) {
                    actors.get(i).setX(
                            start + step * i,
                            Align.center
                    );
                }
                break;
            }

            case SPACE: {
                float totalWidth = 0;

                for (Actor actor : actors) {
                    totalWidth += actor.getWidth();
                }

                float spacing = (width - totalWidth)
                        / (size - 1);

                float x = left;

                for (Actor actor : actors) {
                    actor.setX(x);
                    x += actor.getWidth() + spacing;
                }
                break;
            }

            case LEFT: {
                start = left;
                end = right - last.getWidth();

                step = (end - start) / (size - 1);

                for (int i = 0; i < size; i++) {
                    actors.get(i).setX(
                            start + step * i,
                            Align.left
                    );
                }
                break;
            }

            case RIGHT: {
                start = left + first.getWidth();
                end = right;

                step = (end - start) / (size - 1);

                for (int i = 0; i < size; i++) {
                    actors.get(i).setX(
                            start + step * i,
                            Align.right
                    );
                }
                break;
            }
        }
    }

    public static void scaleActor(
            Actor actor,
            float width,
            float height,
            Scaling scaling) {

        scaleActor(actor, 0, 0, width, height, scaling);
    }

    /**
     *
     * eg:
     * // 等比例铺满
     * scaleActor(actor, 1080, 1920, Scaling.fill);
     * <p>
     * // 等比例完整显示
     * scaleActor(actor, 1080, 1920, Scaling.fit);
     * <p>
     * // 宽高强制拉伸
     * scaleActor(actor, 1080, 1920, Scaling.stretch);
     * <p>
     * // 根据宽度等比例缩放
     * scaleActor(actor, 1080, 1920, Scaling.fillX);
     * <p>
     * // 根据高度等比例缩放
     * scaleActor(actor, 1080, 1920, Scaling.fillY);
     * <p>
     * // 指定目标区域的位置和大小
     * scaleActor(actor, 100, 200, 800, 600, Scaling.fill);
     *
     * @param actor
     * @param x
     * @param y
     * @param width
     * @param height
     * @param scaling
     */
    public static void scaleActor(
            Actor actor,
            float x,
            float y,
            float width,
            float height,
            Scaling scaling) {

        if (actor == null
                || actor.getWidth() <= 0
                || actor.getHeight() <= 0
                || width <= 0
                || height <= 0) {
            return;
        }

        float actorWidth = actor.getWidth();
        float actorHeight = actor.getHeight();

        Vector2 size = scaling.apply(
                actorWidth,
                actorHeight,
                width,
                height
        );

        actor.setOrigin(Align.center);

        actor.setScale(
                size.x / actorWidth,
                size.y / actorHeight
        );

        actor.setPosition(
                x + width / 2f,
                y + height / 2f,
                Align.center
        );
    }

    public static Table layoutTable(Actor... actors) {
        return new Table();
    }
}
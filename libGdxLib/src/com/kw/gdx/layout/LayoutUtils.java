package com.kw.gdx.layout;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;


public class LayoutUtils {

    /**
     *
     * 需要平均哪些
     * 左边
     * 右边
     * 模式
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
}
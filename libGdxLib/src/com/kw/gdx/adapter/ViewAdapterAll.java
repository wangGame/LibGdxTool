package com.kw.gdx.adapter;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Align;

import java.util.WeakHashMap;

/**
 * 推荐一种适配方式：通过此类管理，缓存 Actor 的设计坐标。
 * 原始坐标保存在独立弱引用表中，不占用 Actor.userObject。
 */
public class ViewAdapterAll {
    private static float offsetX;
    private static float offsetY;
    private static float offsetLeft;
    private static float offsetRight;
    private static float offsetTop;
    private static float offsetBottom;
    private static final WeakHashMap<Actor, ActorTransformData> BASELINES =
            new WeakHashMap<Actor, ActorTransformData>();

    /** 兼容旧接口：同时设置左右方向的偏移。 */
    public static void setOffsetX(float offsetX) {
        ViewAdapterAll.offsetX = offsetX;
        ViewAdapterAll.offsetLeft = offsetX;
        ViewAdapterAll.offsetRight = offsetX;
    }

    /** 兼容旧接口：同时设置上下方向的偏移。 */
    public static void setOffsetY(float offsetY) {
        ViewAdapterAll.offsetY = offsetY;
        ViewAdapterAll.offsetTop = offsetY;
        ViewAdapterAll.offsetBottom = offsetY;
    }

    /** 按设计区偏移 + 安全区偏移分别设置四边（符号遵循 ViewAdapterAll 偏移约定）。 */
    public static void setSafeOffsets(float left, float right, float top, float bottom) {
        offsetLeft = offsetX + left;
        offsetRight = offsetX + right;
        offsetTop = offsetY + top;
        offsetBottom = offsetY + bottom;
    }

    /** 切屏或重建 Stage 时可主动清空缓存。 */
    public static void clearCache() {
        BASELINES.clear();
    }

    private static ActorTransformData baseline(Actor actor) {
        ActorTransformData data = BASELINES.get(actor);
        if (data == null) {
            data = new ActorTransformData();
            data.setX(actor.getX(Align.center));
            data.setY(actor.getY(Align.center));
            BASELINES.put(actor, data);
        }
        return data;
    }

    public static void offsetLeftAndBottom(Actor actor){
        offsetLeft(actor);
        offsetBottom(actor);
    }

    public static void offsetLeftAndTop(Actor actor){
        offsetLeft(actor);
        offsetTop(actor);
    }

    public static void offsetRightAndBottom(Actor actor){
        offsetRight(actor);
        offsetBottom(actor);
    }

    public static void offsetRightAndTop(Actor actor){
        offsetRight(actor);
        offsetTop(actor);
    }

    public static void offsetLeft(Actor actor){
        offsetLeft(actor, offsetLeft);
    }

    public static void offsetRight(Actor actor){
        offsetRight(actor, offsetRight);
    }

    public static void offsetTop(Actor actor){
        offsetTop(actor, offsetTop);
    }

    public static void offsetBottom(Actor actor){
        offsetBottom(actor, offsetBottom);
    }

    public static void offsetTop(Actor actor, float offsetY){
        if(actor != null){
            actor.setY(baseline(actor).getY() + offsetY, Align.center);
        }
    }

    public static void offsetBottom(Actor actor,float offsetY){
        if(actor != null){
            actor.setY(baseline(actor).getY() - offsetY, Align.center);
        }
    }

    public static void offsetLeft(Actor actor, float offsetX){
        if(actor != null){
            actor.setX(baseline(actor).getX() - offsetX, Align.center);
        }
    }

    public static void offsetRight(Actor actor,float offsetX){
        if(actor != null){
            actor.setX(baseline(actor).getX() + offsetX, Align.center);
        }
    }
}

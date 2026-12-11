package com.kw.gdx.adapter;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Align;

/**
 * 推荐一种适配方式  通过此类来管理，在使用此类的适配的时候，他会将actor的参数进行缓存。
 *
 * 不过这种
 *
 */
public class ViewAdapterAll {
    private static float offsetX;
    private static float offsetY;

    public static void setOffsetX(float offsetX) {
        ViewAdapterAll.offsetX = offsetX;
    }

    public static void setOffsetY(float offsetY) {
        ViewAdapterAll.offsetY = offsetY;
    }


    public static void offsetLeftAndBottom(Actor actor){
        offsetLeft(actor, offsetX);
        offsetBottom(actor, offsetY);
    }

    public static void offsetLeftAndTop(Actor actor){
        offsetLeft(actor, offsetX);
        offsetTop(actor, offsetY);
    }

    public static void offsetRightAndBottom(Actor actor){
        offsetRight(actor, offsetX);
        offsetBottom(actor, offsetY);
    }

    public static void offsetRightAndTop(Actor actor){
        offsetRight(actor, offsetX);
        offsetTop(actor, offsetY);
    }

    public static void offsetLeft(Actor actor){
        offsetLeft(actor, offsetX);
    }

    public static void offsetRight(Actor actor){
        offsetRight(actor, offsetX);
    }

    public static void offsetTop(Actor actor){
        offsetTop(actor, offsetY);
    }

    public static void offsetBottom(Actor actor){
        offsetBottom(actor, offsetY);
    }

    public static void offsetTop(Actor actor, float offsetY){
        if(actor != null){
            Object userObject = actor.getUserObject();
            if (userObject == null) {
                ActorTransformData actorTransformData = new ActorTransformData();
                actorTransformData.setX(actor.getX(Align.center));
                actorTransformData.setY(actor.getY(Align.center));
                actor.setUserObject(actorTransformData);
            }
            if (userObject instanceof ActorTransformData){
                ActorTransformData actorTransformData = (ActorTransformData) userObject;
                actor.setY(actorTransformData.getY() + offsetY, Align.center);
            }
        }
    }

    public static void offsetBottom(Actor actor,float offsetY){
        if(actor != null){
            Object userObject = actor.getUserObject();
            if (userObject == null) {
                ActorTransformData actorTransformData = new ActorTransformData();
                actorTransformData.setX(actor.getX(Align.center));
                actorTransformData.setY(actor.getY(Align.center));
                actor.setUserObject(actorTransformData);
            }
            if (userObject instanceof ActorTransformData){
                ActorTransformData actorTransformData = (ActorTransformData) userObject;
                actor.setY(actorTransformData.getY() - offsetY, Align.center);
            }
        }
    }

    public static void offsetLeft(Actor actor, float offsetX){
        if(actor != null){
            Object userObject = actor.getUserObject();
            if (userObject == null) {
                ActorTransformData actorTransformData = new ActorTransformData();
                actorTransformData.setX(actor.getX(Align.center));
                actorTransformData.setY(actor.getY(Align.center));
                actor.setUserObject(actorTransformData);
            }
            if (userObject instanceof ActorTransformData){
                ActorTransformData actorTransformData = (ActorTransformData) userObject;
                actor.setX(actorTransformData.getX() - offsetX, Align.center);
            }
        }
    }

    public static void offsetRight(Actor actor,float offsetX){
        if(actor != null){
            Object userObject = actor.getUserObject();
            if (userObject == null) {
                ActorTransformData actorTransformData = new ActorTransformData();
                actorTransformData.setX(actor.getX(Align.center));
                actorTransformData.setY(actor.getY(Align.center));
                actor.setUserObject(actorTransformData);
            }
            if (userObject instanceof ActorTransformData){
                ActorTransformData actorTransformData = (ActorTransformData) userObject;
                actor.setX(actorTransformData.getX() + offsetX, Align.center);
            }
        }
    }
}

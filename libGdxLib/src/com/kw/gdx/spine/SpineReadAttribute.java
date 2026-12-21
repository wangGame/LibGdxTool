package com.kw.gdx.spine;


import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ArrayMap;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.Bone;
import com.esotericsoftware.spine.Slot;
import com.esotericsoftware.spine.attachments.ActorAttachment;
import com.esotericsoftware.spine.loader.SpineActor;
import com.kw.gdx.utils.Layer;

public class SpineReadAttribute {
    private SpineActor spineActor;
    private Actor targetActor;
    private boolean isAnimationing;
    private ArrayMap<Actor, Bone> scaleMap;
    private ArrayMap<Actor, Slot> colorMap;
    private ArrayMap<Actor, TransBean> transMap;
    private ArrayMap<Actor, Bone> rotationMap;
    private Action controller;
    private AnimationState.AnimationStateAdapter completer;
    private boolean onceTimes = true;
    private boolean stopController;

    public void setStopController(boolean stopController) {
        this.stopController = stopController;
    }

    public boolean isStopController() {
        return stopController;
    }

    public SpineReadAttribute(Actor actor, SpineActor spineActor){
        this.spineActor = spineActor;
        this.targetActor = actor;
    }

    public void setOnceTimes(boolean onceTimes) {
        this.onceTimes = onceTimes;
    }


    public void startAnimation(String animationName, boolean isLoop){
        startAnimation(animationName,isLoop,true);
    }

    public void startAnimation(String animationName, boolean isLoop,boolean delete){
        if (spineActor==null || targetActor == null)return;
        // 重复调用时先解绑上一次添加的 Action 与动画监听，避免多个控制器叠加执行
        unbindController();
        isAnimationing = true;
        spineActor.setAnimation(animationName,isLoop);
        completer = new AnimationState.AnimationStateAdapter() {
            @Override
            public void complete(AnimationState.TrackEntry entry) {
                super.complete(entry);
                isAnimationing = false;
            }
        };
        spineActor.getAnimaState().addListener(completer);
        controller = new Action() {
            @Override
            public boolean act(float delta) {
                if (stopController)return true;
                if (scaleMap!=null){
                    if (scaleMap.size>0) {
                        for (int i = 0; i < scaleMap.size; i++) {
                            Actor actorTemp = scaleMap.getKeyAt(i);
                            Bone bone = scaleMap.get(actorTemp);
                            if (bone == null) continue;
                            float scaleX = bone.getScaleX();
                            float scaleY = bone.getScaleY();
                            if (actorTemp instanceof Label){
                                ((Label) actorTemp).setFontScale(scaleX,scaleY);
                            }else {
                                actorTemp.setScale(scaleX,scaleY);
                            }
                        }
                    }
                }

                if (colorMap!=null){
                    if (colorMap.size>0) {
                        for (int i = 0; i < colorMap.size; i++) {
                            Actor actorTemp = colorMap.getKeyAt(i);
                            Slot slot = colorMap.get(actorTemp);
                            if (slot == null) continue;
                            actorTemp.setColor(slot.getColor());
                        }
                    }
                }

                if (rotationMap!=null){
                    if (rotationMap.size>0) {
                        for (int i = 0; i < rotationMap.size; i++) {
                            Actor actorTemp = rotationMap.getKeyAt(i);
                            Bone bone = rotationMap.get(actorTemp);
                            if (bone == null) continue;
                            actorTemp.setRotation(bone.getWorldRotationX());
                        }
                    }
                }

                if (transMap!=null){
                    if (transMap.size>0) {
                        for (int i = 0; i < transMap.size; i++) {
                            Actor actorTemp = transMap.getKeyAt(i);
                            TransBean transBean = transMap.get(actorTemp);
                            Bone bone = transBean.getBone();
                            if (bone == null) continue;
                            float xx = bone.getX();
                            float yy = bone.getY();
                            actorTemp.setPosition(transBean.getBaseX()+xx - transBean.getWorldOffX(),transBean.getBaseY() + yy- transBean.getWorldOffY(), Align.center);
                        }
                    }
                }

                if (!isLoop) {
                    if (delete) {
                        if (!isAnimationing) {
                            if (onceTimes) {
                                spineActor.remove();
                            }
                        }
                    }
                    return !isAnimationing;
                }else {
                    return false;
                }
            }
        };
        targetActor.addAction(controller);
    }

    /** 解除目标 Actor 上由本对象添加的读取控制器，并移除动画完成监听。 */
    public void stop() {
        unbindController();
        isAnimationing = false;
    }

    private void unbindController() {
        if (controller != null && targetActor != null) targetActor.removeAction(controller);
        if (completer != null && spineActor != null) spineActor.getAnimaState().removeListener(completer);
        controller = null;
        completer = null;
    }

    /** 替换 Spine 附件贴图，等价于直接调用 SpineActor.updateAttribute。 */
    public int updateAttribute(String name, TextureRegion region) {
        return spineActor == null ? 0 : spineActor.updateAttribute(name, region);
    }

    /** 替换 Spine 附件贴图，等价于直接调用 SpineActor.updateAttribute。 */
    public int updateAttribute(String name, Texture texture) {
        return spineActor == null ? 0 : spineActor.updateAttribute(name, texture);
    }

    /** 把指定附件替换成自定义 ActorAttachment，等价于直接调用 SpineActor.updateAttribute。 */
    public int updateAttribute(String name, ActorAttachment attachment) {
        return spineActor == null ? 0 : spineActor.updateAttribute(name, attachment);
    }

    public void setScale(String name){
        setScale(name,targetActor);
    }

    public void setScale(String name,Actor actor){
        if (actor == null)return;
        Bone bone = requireBone(name);
        if (scaleMap == null) {
            scaleMap = new ArrayMap<>();
        }
        scaleMap.put(actor,bone);
    }


    public void setColor(String name) {
        setColor(name,targetActor);
    }

    public void setColor(String name,Actor actor){
        if (actor == null)return;
        Slot slot = requireSlot(name);
        if (colorMap == null) {
            colorMap = new ArrayMap<>();
        }
        colorMap.put(actor,slot);
    }

    /** 让目标 Actor 跟随骨骼的世界旋转角度。 */
    public void setRotation(String name) {
        setRotation(name, targetActor);
    }

    /** 让指定 Actor 跟随骨骼的世界旋转角度。 */
    public void setRotation(String name, Actor actor) {
        if (actor == null) return;
        Bone bone = requireBone(name);
        if (rotationMap == null) {
            rotationMap = new ArrayMap<>();
        }
        rotationMap.put(actor, bone);
    }

    public void setTrans(float baseX,float baseY,String name) {
        setTrans(baseX,baseY,name,targetActor);
    }

    public void setTrans(float baseX,float baseY,String name,Actor actor){
        if (actor == null)return;

        Bone bone = requireBone(name);
        if (transMap == null) {
            transMap = new ArrayMap<>();
        }
        TransBean transBean = new TransBean();
        transBean.setBaseX(baseX);
        transBean.setBaseY(baseY);
        transBean.setWorldOffX(0);
        transBean.setWorldOffY(0);
        transBean.setBone(bone);
        actor.setPosition(baseX + bone.getWorldX(),baseY + bone.getWorldY(), Align.center);
        transMap.put(actor,transBean);
    }

    public void setTrans(float baseX,float baseY,String name,Actor actor,float wordx,float worldy){
        if (actor == null)return;

        Bone bone = requireBone(name);
        if (transMap == null) {
            transMap = new ArrayMap<>();
        }
        TransBean transBean = new TransBean();
        transBean.setBaseX(baseX);
        transBean.setBaseY(baseY);
        transBean.setWorldOffX(wordx);
        transBean.setWorldOffY(worldy);
        transBean.setBone(bone);
        transMap.put(actor,transBean);
    }

    private Bone requireBone(String name) {
        Bone bone = spineActor == null || spineActor.getSkeleton() == null ? null : spineActor.getSkeleton().findBone(name);
        if (bone == null) throw new IllegalArgumentException("Spine 中找不到骨骼: " + name);
        return bone;
    }

    private Slot requireSlot(String name) {
        Slot slot = spineActor == null || spineActor.getSkeleton() == null ? null : spineActor.getSkeleton().findSlot(name);
        if (slot == null) throw new IllegalArgumentException("Spine 中找不到插槽: " + name);
        return slot;
    }



    class TransBean{
        private float worldOffX;
        private float worldOffY;
        private float baseX;
        private float baseY;

        private Bone bone;

        public Bone getBone() {
            return bone;
        }

        public float getBaseX() {
            return baseX;
        }

        public void setBaseX(float baseX) {
            this.baseX = baseX;
        }

        public float getBaseY() {
            return baseY;
        }

        public void setBaseY(float baseY) {
            this.baseY = baseY;
        }

        public void setBone(Bone bone) {
            this.bone = bone;
        }

        public float getWorldOffX() {
            return worldOffX;
        }

        public void setWorldOffX(float worldOffX) {
            this.worldOffX = worldOffX;
        }

        public float getWorldOffY() {
            return worldOffY;
        }

        public void setWorldOffY(float worldOffY) {
            this.worldOffY = worldOffY;
        }
    }

}
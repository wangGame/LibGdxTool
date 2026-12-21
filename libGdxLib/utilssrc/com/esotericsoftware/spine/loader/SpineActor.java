package com.esotericsoftware.spine.loader;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import com.esotericsoftware.spine.Animation;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.AnimationStateData;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.SkeletonRendererDebug;
import com.esotericsoftware.spine.Skin;
import com.esotericsoftware.spine.Slot;
import com.esotericsoftware.spine.attachments.ActorAttachment;
import com.esotericsoftware.spine.attachments.AtlasAttachmentLoader;
import com.esotericsoftware.spine.attachments.Attachment;
import com.esotericsoftware.spine.attachments.MeshAttachment;
import com.esotericsoftware.spine.attachments.RegionAttachment;
import com.kw.gdx.asset.Asset;

public class SpineActor extends Actor {
    protected Skeleton skeleton;
    private AnimationState state;
    private SkeletonRenderer renderer;
    private SkeletonRendererDebug rendererDebug;
    private AnimationStateData animData;
    private String path;
    private float rootBoneScaleX  = 1,rootBoneScaleY=1;
    private float offsetX,offsetY;
    private AssetManager assetamnagerinstance;
    private boolean active;
    private boolean isClip;
    private float w;
    private float h;

    public SpineActor(String path) {
        this.path = path;
        flushAsset();
        init(path);
    }

    public String getPath() {
        return path;
    }

    public SpineActor(String path, boolean flag) {
        this.path = path;
        flushAsset();
        init(path);
    }

    public SpineActor(String path, String atlas) {
        this(path,atlas,"");
    }

    public SpineActor(String path, String atlas,String preStr) {
        this.path = path;
        assetamnagerinstance = Asset.getAsset().getAssetManager();
        if(!assetamnagerinstance.isLoaded(path+".json")) {
            SkeletonDataLoader.SkeletonDataParameter mainSkeletonParameter = new SkeletonDataLoader.SkeletonDataParameter();
            mainSkeletonParameter.atlasName = atlas;
            mainSkeletonParameter.preStr = preStr;
            assetamnagerinstance.load(path + ".json", SkeletonData.class,mainSkeletonParameter);
            assetamnagerinstance.finishLoading();
        }
        init(path);}

    public SpineActor(String path, String atlas,AssetManager assetManager) {
        this.path = path;
        assetamnagerinstance = assetManager;
        if(!assetamnagerinstance.isLoaded(path+".json")) {
            assetManager.load(atlas, TextureAtlas.class);
            assetManager.finishLoading();
            SkeletonDataLoader.SkeletonDataParameter mainSkeletonParameter = new SkeletonDataLoader.SkeletonDataParameter();
            mainSkeletonParameter.atlasName = atlas;
            assetamnagerinstance.load(path + ".json", SkeletonData.class,mainSkeletonParameter);
            assetamnagerinstance.finishLoading();
        }
        init(path);
    }

    /**
     * 直接使用外部加载好的 SkeletonData 与渲染器创建（预览工具等不依赖游戏 Asset 单例的场景）。
     */
    public SpineActor(SkeletonData data, SkeletonRenderer renderer) {
        if (data == null) throw new IllegalArgumentException("SkeletonData cannot be null.");
        this.path = null;
        this.renderer = renderer == null ? new SkeletonRenderer() : renderer;
        this.skeleton = new Skeleton(data);
        this.animData = new AnimationStateData(data);
        this.state = new AnimationState(animData);
        this.rootBoneScaleX = skeleton.getRootBone().getScaleX();
        this.rootBoneScaleY = skeleton.getRootBone().getScaleY();
    }

    public void flushAsset(){
        assetamnagerinstance = Asset.getAsset().getAssetManager();
        if(!assetamnagerinstance.isLoaded(path+".json")) {
            assetamnagerinstance.load(path + ".json", SkeletonData.class);
            assetamnagerinstance.finishLoading();
        }
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isActive() {
        return active;
    }

    @Override
    public void setColor(Color color) {
        skeleton.setColor(color);
        super.setColor(color);
    }

    @Override
    public void setSize(float width, float height) {
        super.setSize(width, height);
        skeleton.getRootBone().setPosition(width/2,height/2);
    }

    public void init(String path) {
        renderer = Asset.getAsset().getRenderer();
        SkeletonData data = assetamnagerinstance.get(path+".json");
        skeleton = new Skeleton(data);
        animData = new AnimationStateData(data);
        state = new AnimationState(animData);
        rootBoneScaleX = skeleton.getRootBone().getScaleX();
        rootBoneScaleY = skeleton.getRootBone().getScaleY();
    }

    public void setAnimation(String name, boolean loop){
        state.setAnimation(0,name,loop);
    }

    public void setAnimation(int trackIndex,String name, boolean loop){
        state.setAnimation(trackIndex,name,loop);
    }

    public void setSpineOffset(float offsetX,float offsetY){
        this.offsetX = offsetX;
        this.offsetY = offsetY;
    }

    public void setAnimation(String name,String name2){
        setAnimation(name,false);
        getAnimaState().addListener(new AnimationState.AnimationStateAdapter() {
            @Override
            public void complete(AnimationState.TrackEntry entry) {
                setAnimation(name2,true);
            }
        });
    }

    @Override
    public void setScale(float scaleXY) {
        super.setScale(scaleXY);
        skeleton.getRootBone().setScale(scaleXY);
    }

    @Override
    protected void positionChanged() {
        super.positionChanged();
        skeleton.setPosition(getX() + offsetX,getY() + offsetY);
    }

    @Override
    public void setRotation(float degrees) {
        skeleton.getRootBone().setRotation(degrees);
        super.setRotation(degrees);
    }

    public void setSkin(String name){
        skeleton.setSkin(name);
        skeleton.setSlotsToSetupPose();
    }


    public Skeleton getSkeleton() {
        return skeleton;
    }

    public void dispose(){
        remove();
    }


    public void unloadSpine(){
        if(Asset.getAsset().getAssetManager().isLoaded(path+".json")){
            Asset.getAsset().getAssetManager().unload(path+".json");
        }
        remove();
    }


    @Override
    public void addAction(Action action) {
        super.addAction(action);
    }

    @Override
    public void act(float delta) {
        super.act(delta);



        if (customize){
            skeleton.getRootBone().setScale(rootBoneScaleX*getScaleX(),
                    getScaleY()*rootBoneScaleY);
        }

        state.update(Gdx.graphics.getDeltaTime());
        state.apply(skeleton);
        skeleton.updateWorldTransform(null);

    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = this.getColor().a*parentAlpha;
        Color color = skeleton.getColor();
        float oldAlpha = color.a;
        skeleton.getColor().a *= alpha;


        int src = batch.getBlendSrcFunc();
        int dst = batch.getBlendDstFunc();
        if (isClip) {
            batch.flush();
            if (clipBegin(getX() + beginX,getY() + beginY , w, h)) {
                renderer.draw(batch, skeleton);
                batch.flush();
                clipEnd();
            }
        }else {
            renderer.draw(batch, skeleton);
        }
        batch.setBlendFunction(src,dst);
        color.a = oldAlpha;

        super.draw(batch,parentAlpha);
        if (getDebug()) {
            if (rendererDebug != null){
                rendererDebug = Asset.getAsset().rendererDebug();
            }
            rendererDebug.draw(skeleton);
        }
    }

    public void setH(float h) {
        this.h = h;
    }

    public void setW(float w) {
        this.w = w;
    }

    public void setClip(boolean clip) {
        isClip = clip;
    }

    @Override
    public Stage getStage() {
        return super.getStage();
    }

    public AnimationState getAnimaState(){
        return state;
    }
    public SkeletonData getsData() {
        return skeleton.getData();
    }

    private boolean customize = true;
    public void setCustomizeScale(boolean b) {
        this.customize = b;
    }

    public void setTimeScale(float timeScale){
        state.setTimeScale(timeScale);
    }

    public void completeDispose() {
        getAnimaState().addListener(new AnimationState.AnimationStateAdapter() {
            @Override
            public void complete(AnimationState.TrackEntry entry) {
                super.complete(entry);
                remove();
            }
        });
    }

    public void completeRomove() {
        getAnimaState().addListener(new AnimationState.AnimationStateAdapter() {
            @Override
            public void complete(AnimationState.TrackEntry entry) {
                super.complete(entry);
                remove();
            }
        });
    }

    public void setFlipX(){
//        skeleton.setFlipX(false);
//        skeleton.setFlipY(false);
    }

    public int updateAttribute(String name, String texturePath) {
        return updateAttribute(name, Asset.getAsset().getTexture(texturePath));
    }

    public int updateAttribute(String name, Texture texture) {
        if (texture == null) return 0;
        return updateAttribute(name, new TextureRegion(texture));
    }

    /**
     * 按附件名或皮肤占位名替换 Spine 附件贴图，支持 RegionAttachment 与 MeshAttachment。
     * 先按完整名称精确匹配；没有精确匹配时再兼容旧的结尾匹配（例如 "images/head" 用 "head" 命中）。
     * 名称可带 .png / .jpg / .jpeg 扩展名。
     *
     * @return 被替换的附件数量
     */
    public int updateAttribute(String name, TextureRegion re) {
        if (name == null || re == null || skeleton == null) return 0;
        String key = name.trim();
        if (key.isEmpty()) return 0;
        String base = stripImageExtension(key);
        int changed = 0;
        for (int pass = 0; pass < 2 && changed == 0; pass++) {
            boolean exact = pass == 0;
            for (Skin skin : skeleton.getData().getSkins()) {
                Array<Skin.SkinEntry> attachments = skin.getAttachments();
                for (Skin.SkinEntry entry : attachments) {
                    Attachment attachment = entry.getAttachment();
                    if (!matches(entry.getName(), attachment, key, base, exact)) continue;
                    if (attachment instanceof RegionAttachment) {
                        RegionAttachment region = (RegionAttachment) attachment;
                        region.setRegion(re);
                        region.resetSize();
                        region.updateRegion();
                        changed++;
                    } else if (attachment instanceof MeshAttachment) {
                        MeshAttachment mesh = (MeshAttachment) attachment;
                        mesh.setRegion(re);
                        mesh.resetSize();
                        mesh.updateRegion();
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    public int updateAttribute(String name, ActorAttachment actorAttachment) {
        if (name == null || actorAttachment == null || skeleton == null) return 0;
        String key = name.trim();
        if (key.isEmpty()) return 0;
        String base = stripImageExtension(key);
        int changed = 0;
        for (int pass = 0; pass < 2 && changed == 0; pass++) {
            boolean exact = pass == 0;
            for (Skin skin : skeleton.getData().getSkins()) {
                for (Skin.SkinEntry entry : skin.getAttachments()) {
                    if (!matches(entry.getName(), entry.getAttachment(), key, base, exact)) continue;
                    Attachment previous = entry.getAttachment();
                    entry.setAttachment(actorAttachment);
                    if (previous != null && previous != actorAttachment) {
                        for (Slot slot : skeleton.getSlots())
                            if (slot.getAttachment() == previous) slot.setAttachment(actorAttachment);
                    }
                    changed++;
                }
            }
        }
        return changed;
    }

    private static String stripImageExtension(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        for (String ext : new String[]{".png", ".jpg", ".jpeg"})
            if (lower.endsWith(ext)) return name.substring(0, name.length() - ext.length());
        return name;
    }

    private static boolean matches(String entryName, Attachment attachment, String key, String base, boolean exact) {
        return nameMatches(entryName, key, base, exact)
                || attachment != null && nameMatches(attachment.getName(), key, base, exact);
    }

    private static boolean nameMatches(String value, String key, String base, boolean exact) {
        if (value == null) return false;
        if (exact) return value.equals(key) || value.equals(base);
        return value.endsWith(key) || !base.equals(key) && value.endsWith(base);
    }




    private float beginY;
    public void setBeginY(int i) {
        this.beginY = i;
    }

    private float beginX;
    public void setBeginX(int i) {
        this.beginX = i;
    }

    public void sdebug() {
        setSize(400,400);
        setDebug(true);
    }

    public void setTransformScale(int i, int i1) {
        Animation animation = state.getData().getSkeletonData().findAnimation("obtain");
        animation.setUserScaleX(i);
        animation.setUserScaleY(i1);
    }
}

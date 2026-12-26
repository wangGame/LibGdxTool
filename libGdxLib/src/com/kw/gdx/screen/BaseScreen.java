package com.kw.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.kw.gdx.BaseGame;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.adapter.SafeArea;
import com.kw.gdx.adapter.ViewAdapterAll;
import com.kw.gdx.constant.Configuration;
import com.kw.gdx.constant.Constant;
import com.kw.gdx.screen.ScreenArgsAware;
import com.kw.gdx.screen.ScreenParams;
import com.kw.gdx.resource.annotation.AnnotationInfo;
import com.kw.gdx.resource.annotation.ScreenResource;
import com.kw.gdx.resource.cocosload.CocosResource;
import com.kw.gdx.utils.ads.BannerManager;
import com.kw.gdx.utils.ads.BannerView;
import com.kw.gdx.view.dialog.DialogManager;
import com.kw.gdx.view.dialog.base.BaseDialog;

import java.lang.reflect.Constructor;

public class BaseScreen implements Screen, ScreenArgsAware {
    protected boolean dispose;
    protected final Stage stage;
    protected Group rootView;
    protected String viewpath;
    protected float offsetLeft;
    protected float offsetRight;
    protected float offsetTop;
    protected float offsetBottom;
    //使用上下左右四个方位   如果存在挖孔，两个偏移存在问题。
//    建议使用offsetX
    @Deprecated
    protected float offsetY;
    @Deprecated
    protected float offsetX;
    protected BaseGame game;
    protected final DialogManager dialogManager;
    protected final BannerManager bannerManager;
    protected float centerX;
    protected float centerY;
    private InputMultiplexer multiplexer;
    protected float bannerHight;
    protected boolean activeScreen;
    protected Vector2 screenSize;
    protected Array<ScreenLife> screenLifes;
    protected final SafeArea safeArea = new SafeArea();
    private final String assetOwner = "screen:" + getClass().getName() + "@" + System.identityHashCode(this);
    private boolean inited;
    private boolean touchInited;
    /** 通过 ScreenStack 跳转时传入的参数。 */
    protected ScreenParams params;

    @Override
    public void onParams(ScreenParams params) {
        this.params = params;
    }


    public BaseScreen(BaseGame game){
        activeScreen = true;
        this.inited = false;
        this.screenLifes = new Array<>();
        this.game = game;
        this.screenSize = new Vector2(Constant.GAMEWIDTH,Constant.GAMEHIGHT);
        this.stage = new Stage(getStageViewport(), getBatch());
        this.bannerManager = new BannerManager(stage);
        stage.addListener(new InputListener(){
            @Override
            public boolean keyUp(InputEvent event, int keycode) {
                if (keycode == Input.Keys.R) {
                    r();
                }
                return super.keyUp(event, keycode);
            }
        });
        this.dialogManager = new DialogManager(stage);
        multiplexer = new InputMultiplexer();
        Gdx.input.setInputProcessor(multiplexer);
        multiplexer.addProcessor(stage);
        uiResize();
    }

    private void uiResize() {
        if (Constant.viewportType == Constant.EXTENDVIEWPORT) {
            this.offsetY = (Constant.GAMEHIGHT - Constant.HIGHT) / 2;
            this.offsetX = (Constant.GAMEWIDTH - Constant.WIDTH) / 2;
        }else if (Constant.viewportType == Constant.SCALINGVIEWPORTX){
            this.offsetY = (Constant.GAMEHIGHT - Constant.HIGHT) / 2;
            this.offsetX = (Constant.GAMEWIDTH - Constant.WIDTH) / 2;
        }else if (Constant.viewportType == Constant.SCALINGVIEWPORTY){
            this.offsetY = (Constant.GAMEHIGHT - Constant.HIGHT) / 2;
            this.offsetX = (Constant.GAMEWIDTH - Constant.WIDTH) / 2;
        }
        this.bannerManager.init(offsetY);
        if (Constant.DEBUG) {
            this.bannerManager.setVisible(true);
        }
        this.centerX = Constant.GAMEWIDTH / 2;
        this.centerY = Constant.GAMEHIGHT / 2;

        bannerHight = BannerView.pxToDp(Configuration.bannerHeight);
//        stage.getRoot().setPosition(Constant.GAMEWIDTH/2,Constant.GAMEHIGHT/2,Align.center);
        if (rootView!=null){
            rootView.setPosition(Constant.GAMEWIDTH/2,Constant.GAMEHIGHT/2, Align.center);
        }
        safeArea.update(getStageViewport());
        offsetLeft = offsetX + safeArea.left;
        offsetRight = offsetX + safeArea.right;
        offsetTop = offsetY + safeArea.top;
        offsetBottom = offsetY + safeArea.bottom;

        Constant.offsetBottom = offsetBottom;
        Constant.offsetTop = offsetTop;
        Constant.offsetLeft = offsetLeft;
        Constant.offsetRight = offsetRight;

        ViewAdapterAll.setOffsetX(offsetX);
        ViewAdapterAll.setOffsetY(offsetY);
        ViewAdapterAll.setSafeOffsets(safeArea.left, safeArea.right, safeArea.top, safeArea.bottom);
    }

    protected void r() {

    }

    protected void initAnnotation(){

    }

    public DialogManager getDialogManager(){
        return dialogManager;
    }

    private Batch getBatch() {
        return game.getBatch();
    }

    private Viewport getStageViewport() {
        return game.getStageViewport();
    }

    public void touchDisable(){
        Gdx.input.setInputProcessor(null);
    }

    public void touchEnable(){
        Gdx.input.setInputProcessor(multiplexer);
    }

    @Override
    public void show() {
        initTouch();
        initRootView();
        initAnnotation();
        initData();
        initView();
        inited = true;
    }

    protected void initData() {

    }

    public void initView(){}

    private void initRootView() {
        ScreenResource annotation = AnnotationInfo.checkClassAnnotation(this, ScreenResource.class);
        if (annotation!=null){
            if (annotation.userMain()){
                viewpath = annotation.mainValue();
            }else {
                viewpath = annotation.subValue();
            }
            Asset.getAsset().retain(assetOwner, viewpath);
            rootView = CocosResource.loadFile(viewpath);
            stage.addActor(rootView);
            rootView.setPosition(Constant.GAMEWIDTH/2,Constant.GAMEHIGHT/2, Align.center);
        }else {
            rootView = new Group();
            stage.addActor(rootView);
            rootView.setSize(Constant.WIDTH,Constant.HIGHT);
            rootView.setPosition(Constant.GAMEWIDTH/2,Constant.GAMEHIGHT/2, Align.center);
        }
    }

    protected void initTouch() {
        if (!touchInited) {
            stage.addListener(BackInputListener());
            touchInited = true;
        }
        touchEnable();
    }

    private InputListener BackInputListener() {
        return new InputListener(){
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if ((keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK)) {
                    back();
                }
                return super.keyDown(event, keycode);
            }
        };
    }

    protected BaseDialog back() {
        BaseDialog back = dialogManager.back();
        if (back != null) {
            return back;
        }
        if (game != null && game.hasScreenStack()) {
            game.getScreenStack().back();
        }
        return null;
    }

    @Override
    public void render(float delta) {
        stage.act();
        stage.draw();
//        banner.toFront();
        bannerManager.toFront();
//        o.toFront();
    }

    private float oldWidth;
    private float oldHeight;

    @Override
    public void resize(int width, int height) {
        int[] insets = SafeArea.currentPlatformInsets();
        if (oldWidth != Constant.GAMEWIDTH || oldHeight != Constant.GAMEHIGHT
                || safeArea.insetsChanged(insets[0], insets[1], insets[2], insets[3])) {
            this.oldWidth = Constant.GAMEWIDTH;
            this.oldHeight = Constant.GAMEHIGHT;
            uiResize();
            if (dialogManager != null) {
                dialogManager.resize(width, height);
            }
            if (inited) {
                adpterAll();
            }
        }
    }

    /**
     * 一定要注意，次方法可能调用多次，不要加入add方法。
     */
    protected void adpterAll(){

    }

    @Override
    public void pause() {
        if (screenLifes!=null) {
            for (ScreenLife screenLife : screenLifes) {
                screenLife.pause();
            }
        }
    }

    @Override
    public void resume() {

        if (screenLifes!=null) {
            for (ScreenLife screenLife : screenLifes) {
                screenLife.resume();
            }
        }
    }

    @Override
    public void hide() {
        if (dispose){
            Gdx.app.postRunnable(new Runnable() {
                @Override
                public void run() {
                    hideRootView();
                }
            });
        }

        if (screenLifes!=null) {
            screenLifes.clear();
            screenLifes = null;
        }
    }

    @Override
    public void dispose() {
        if (Gdx.input.getInputProcessor() == multiplexer || Gdx.input.getInputProcessor() == stage) {
            Gdx.input.setInputProcessor(null);
        }
        if (Constant.currentActiveScreen == this) {
            Constant.currentActiveScreen = null;
        }
        stage.dispose();
        Asset.getAsset().release(assetOwner);
        viewpath = null;

        if (screenLifes!=null) {
            screenLifes.clear();
            screenLifes = null;
        }
    }

    public void addActor(Actor addActor){
        stage.addActor(addActor);
    }


    public void setScreen(BaseScreen screen) {
        setScreen(screen,false);
    }
    public void setScreen(BaseScreen screen,boolean isGc) {
        if (isGc){
            game.setScreen(screen,isGc);
        }else {
            game.setScreen(screen);
        }
    }

    public void setScreen(Class<? extends BaseScreen> t) {
        setScreen(t,false);
    }

    public void setScreen(Class<? extends BaseScreen> t,boolean isGc) {
        game.setScreen(game.newScreen(t), isGc);
    }

    public <T extends Actor> T findActor(String name){
        return rootView.findActor(name);
    }

    public void showDialog(BaseDialog baseDialog){
        dialogManager.showDialog(baseDialog);
    }

    public void showDialog(Class<? extends BaseDialog> t){
        try {
            Constructor<? extends BaseDialog> constructor = t.getDeclaredConstructor();
            constructor.setAccessible(true);
            dialogManager.showDialog(constructor.newInstance());
        } catch (Exception e) {
            throw new RuntimeException("Cannot create dialog " + t.getName(), e);
        }
    }

    public void actorOffset(Actor actor,int align){
        if (align == Align.left) {
            actor.setX(actor.getX(Align.center)-offsetX,Align.center);
        }else if (align==Align.right){
            actor.setX(actor.getX(Align.center)+offsetX,Align.center);
        }else if (align == Align.bottom){
            actor.setY(actor.getY(Align.center)-offsetY,Align.center);
        }else if (align == Align.top){
            actor.setY(actor.getY(Align.center)+offsetY,Align.center);
        }
    }

    public void actorOffset(Actor actor,float baseXY,int align){
        if (align == Align.left) {
            actor.setX(baseXY-offsetX,Align.center);
        }else if (align==Align.right){
            actor.setX(baseXY+offsetX,Align.center);
        }else if (align == Align.bottom){
            actor.setY(baseXY-offsetY,Align.center);
        }else if (align == Align.top){
            actor.setY(baseXY+offsetY,Align.center);
        }
    }


    private void hideRootView() {
        Asset.getAsset().release(assetOwner);
        viewpath = null;
    }


    public InputMultiplexer getMultiplexer() {
        return multiplexer;
    }

    public float getOffsetTop() {
        return offsetTop;
    }

    public float getOffsetLeft() {
        return offsetLeft;
    }

    public float getOffsetRight() {
        return offsetRight;
    }

    public float getOffsetBottom() {
        return offsetBottom;
    }

    public void zhuanCEnd() {
        game.zhuancEnd();
    }
}


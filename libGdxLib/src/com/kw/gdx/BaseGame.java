package com.kw.gdx;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.CpuPolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.FillViewport;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.ScalingViewport;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.badlogic.gdx.utils.viewport.StretchViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.esotericsoftware.spine.utils.TwoColorPolygonBatch;
import com.kw.gdx.anr.ANRError;
import com.kw.gdx.anr.ANRListener;
import com.kw.gdx.anr.ANRDEMO;
import com.kw.gdx.anr.ANRWatchDog;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.config.GameConfig;
import com.kw.gdx.constant.Constant;
import com.kw.gdx.crash.CrashUtils;
import com.kw.gdx.resource.annotation.AnnotationInfo;
import com.kw.gdx.resource.annotation.GameInfo;
import com.kw.gdx.resource.cocosload.LayoutResource;
import com.kw.gdx.save.SaveManager;
import com.kw.gdx.screen.BaseScreen;
import com.kw.gdx.screen.ScreenHost;
import com.kw.gdx.screen.ScreenParams;
import com.kw.gdx.screen.ScreenStack;
import com.kw.gdx.sound.AudioManager;
import com.kw.gdx.utils.log.NLog;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;

/**
 * 转场
 */
public class BaseGame extends Game {
    private Screen zhuanCScreen;
    private Batch batch;
    private GameContext gameContext;
    private ScreenStack screenStack;
    private SaveManager saveManager;
    private AudioManager audioManager;
    protected Viewport stageViewport;
    protected ANRWatchDog dog;

    @Override
    public void create() {
        gameContext = GameContext.start();
        printInfo();
        gameInfoConfig();
        gameConfig();
        anrTest();
        initInstance();
        initViewport();
        initExtends();
        initScreen();
    }

    protected void initScreen() {
        Gdx.app.postRunnable(()->{
            // 目前的问题是，需要存储权限
            if (Constant.crashlog){
                new CrashUtils();
            }
            loadingView();
        });
    }

    protected void anrTest() {
        ANRDEMO anrdemo = AnnotationInfo.checkClassAnnotation(this, ANRDEMO.class);
        if (anrdemo!=null) {
            long delaytime = anrdemo.delaytime();
            ANRWatchDog anrWatchDog = new ANRWatchDog(delaytime);
//            anrWatchDog.setIgnoreDebugger(true); //忽略
//            anrWatchDog.setReportThreadNamePrefix("main"); //指定线程
            anrWatchDog.setReportMainThreadOnly(); //
            dog = anrWatchDog;
            anrWatchDog.start();
        }
    }

    public static void setText(String start) {

    }

    protected void printInfo() {
        if (Constant.DEBUG) {
            String version = Gdx.gl.glGetString(GL20.GL_VERSION);
            String glslVersion = Gdx.gl.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION);
            NLog.i("version: %s ,glslVersion : %s",version,glslVersion);
            NLog.i("LibgdxTool version: %s",Version.VERSION);
        }
    }

    private void initExtends() {
        Asset.getAsset();
    }

    protected void gameInfoConfig() {
        GameInfo info = AnnotationInfo.checkClassAnnotation(this,GameInfo.class);
        Constant.updateInfo(info);
    }

    /** 可选 JSON 配置覆盖 @GameInfo 基线，在 initViewport 之前生效。 */
    protected void gameConfig() {
        GameConfig config = GameConfig.getInstance();
        config.load("config/game.json");
        config.applyToConstant();
    }

    public GameConfig getGameConfig() {
        return GameConfig.getInstance();
    }

    protected void loadingView(){}

    protected void initInstance(){
        Gdx.input.setCatchKey(Input.Keys.BACK,true);
    }

    protected void initViewport() {
        if (Constant.viewportType == Constant.EXTENDVIEWPORT) {
            stageViewport = new ExtendViewport(Constant.WIDTH, Constant.HIGHT,
                    Constant.MAXWIDTH, Constant.MAXHIGHT);
        }else if (Constant.viewportType == Constant.FITVIEWPORT){
            stageViewport = new FitViewport(Constant.WIDTH, Constant.HIGHT);
        }else if (Constant.viewportType == Constant.STRETCHVIEWPORT){
            stageViewport = new StretchViewport(Constant.WIDTH, Constant.HIGHT);
        }else if (Constant.viewportType == Constant.FILLVIEWPORT){
            stageViewport = new FillViewport(Constant.WIDTH,Constant.HIGHT);
        }else if (Constant.viewportType == Constant.SCALINGVIEWPORTX){
            stageViewport = new ScalingViewport(Scaling.fillX,Constant.WIDTH,Constant.HIGHT);
        }else if (Constant.viewportType == Constant.SCALINGVIEWPORTY){
            stageViewport = new ScalingViewport(Scaling.fillY,Constant.WIDTH,Constant.HIGHT);
        }else if (Constant.viewportType == Constant.SCREENVIEWPORT){
            stageViewport = new ScreenViewport();
        }
    }

    @Override
    public void resize(int width, int height) {
        viewPortResize(width, height);
        super.resize(width,height);
        if (zhuanCScreen!=null){
            zhuanCScreen.resize(width, height);
        }
    }

    private void viewPortResize(int width, int height) {
        stageViewport.update(width,height,true);
        Constant.updateSize(stageViewport);
    }

    @Override
    public void render() {
        Gdx.gl.glClearColor(Constant.viewColor.r,Constant.viewColor.g,Constant.viewColor.b,Constant.viewColor.a);
        Gdx.gl.glClear(
                GL20.GL_COLOR_BUFFER_BIT
                | GL20.GL_DEPTH_BUFFER_BIT
                | GL20.GL_STENCIL_BUFFER_BIT);
        if (Constant.SHOWFRAMESPERSECOND){
            NLog.i("FramesPerSecond %s",Gdx.app.getGraphics().getFramesPerSecond());
        }

        super.render();

        if (LayoutResource.getPendingCount() > 0) {
            LayoutResource.update();
        }
        if (audioManager != null) {
            audioManager.update(Gdx.graphics.getDeltaTime());
        }
        if (screenStack != null) {
            screenStack.render(Gdx.graphics.getDeltaTime());
        }
        if (zhuanCScreen!=null){
            zhuanCScreen.render(Gdx.graphics.getDeltaTime());
        }
    }

    public Viewport getStageViewport() {
        return stageViewport;
    }

    public Batch getBatch() {
        if (batch==null) {
            if (Constant.batchType == Constant.COUPOLYGONBATCH) {
                batch = new CpuPolygonSpriteBatch();
            }else if (Constant.batchType == Constant.SPRITEBATCH){
                batch = new SpriteBatch();
            }else {
                batch = new CpuPolygonSpriteBatch();
            }
//            batch = new TwoColorPolygonBatch();
        }
        return batch;
    }

    @Override
    public void dispose() {
        try {
            super.dispose();
            preDiapose();
            if (batch!=null) {
                batch.dispose();
                batch = null;
            }
            if (zhuanCScreen!=null){
                zhuanCScreen.dispose();
                zhuanCScreen = null;
            }
            if (audioManager != null) {
                audioManager.saveVolumes();
                audioManager.dispose();
                audioManager = null;
            }
            if (saveManager != null) {
                saveManager.close();
                saveManager = null;
            }
            if (screenStack != null) {
                screenStack.dispose();
                screenStack = null;
            }
            if (dog != null) {
                dog.interrupt();
                dog = null;
            }
            otherDispose();
        } finally {
            if (gameContext != null) {
                gameContext.dispose();
                gameContext = null;
            }
        }
    }

    /** 懒加载统一屏幕栈；首次获取时会把当前 BaseScreen 作为栈底。 */
    public ScreenStack getScreenStack() {
        if (screenStack == null) {
            screenStack = new ScreenStack(
                    new ScreenHost() {
                        @Override
                        public void show(Screen screen) {
                            setHostScreen(screen);
                        }

                        @Override
                        public void dispose(Screen screen) {
                            if (screen != null) {
                                screen.dispose();
                            }
                        }

                        @Override
                        public Screen current() {
                            return hostCurrentScreen();
                        }
                    },
                    new ScreenStack.ScreenFactory() {
                        @SuppressWarnings("unchecked")
                        @Override
                        public BaseScreen create(Class<? extends Screen> type, ScreenParams params) {
                            return newScreen((Class<? extends BaseScreen>) type);
                        }
                    });
        }
        return screenStack;
    }

    public boolean hasScreenStack() {
        return screenStack != null;
    }

    /** 子类可重写以配置存档版本、迁移规则与存储实现。 */
    protected SaveManager createSaveManager() {
        return new SaveManager() {
            @Override
            public void save(String key, int value) {

            }
        };
    }

    public SaveManager getSaveManager() {
        if (saveManager == null) {
            saveManager = createSaveManager();
            saveManager.ensureMigrated();
        }
        return saveManager;
    }

    public boolean hasSaveManager() {
        return saveManager != null;
    }

    /** 子类可重写以替换音频后端；首次获取时自动接入存档音量持久化。 */
    protected AudioManager createAudioManager() {
        AudioManager manager = new AudioManager();
        manager.setSaveManager(getSaveManager());
        manager.loadVolumes();
        return manager;
    }

    public AudioManager getAudioManager() {
        if (audioManager == null) {
            audioManager = createAudioManager();
        }
        return audioManager;
    }

    private Screen hostCurrentScreen() {
        return super.getScreen();
    }

    /** ScreenStack 直接同步切屏，避免 postRunnable 造成同一帧内连续 push/pop 状态错乱。 */
    private void setHostScreen(Screen screen) {
        if (screen instanceof BaseScreen) {
            Constant.currentActiveScreen = (BaseScreen) screen;
        } else if (Constant.currentActiveScreen == hostCurrentScreen()) {
            Constant.currentActiveScreen = null;
        }
        BaseGame.super.setScreen(screen);
    }

    public void setScreen(Class<? extends BaseScreen> t) {
        setScreen(t,false);
    }

    /** 优先使用 BaseGame 构造函数，避免依赖 getConstructors() 的不确定顺序。 */
    public BaseScreen newScreen(Class<? extends BaseScreen> t) {
        try {
            Constructor<? extends BaseScreen> constructor = t.getDeclaredConstructor(BaseGame.class);
            constructor.setAccessible(true);
            return constructor.newInstance(this);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot create screen " + t.getName(), e);
        }
    }

    public void setScreen(Class<? extends BaseScreen> t,boolean isGc) {
        BaseScreen baseScreen = newScreen(t);
        if (isGc) {
            zhuanCScreen = baseScreen;
            zhuanCScreen.show();
            zhuanCScreen.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }else {
            setScreen(baseScreen);
        }
    }

    //TODO  目前没遇到这种场景
    public void setScreenTo(Class<? extends BaseScreen> t){
        setScreen(newScreen(t));
    }

    @Override
    public void setScreen(Screen screen) {
        setScreen(screen,false);
    }

    public void setScreen(Screen screen,boolean isGuc) {
        if (!isGuc) {
            if (screenStack != null) {
                screenStack.clear();
            }
            if (screen instanceof BaseScreen) {
                Constant.currentActiveScreen = (BaseScreen) screen;
                Gdx.app.postRunnable(new Runnable() {
                    @Override
                    public void run() {
                        BaseGame.super.setScreen(screen);
                    }
                });
            } else {
                BaseGame.super.setScreen(screen);
            }
        }else {
            zhuanCScreen = screen;
            zhuanCScreen.show();
            zhuanCScreen.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }
    }

    protected void preDiapose(){

    }

    protected void otherDispose(){

    }

    @Override
    public void pause () {
        if (audioManager != null) {
            audioManager.setOnFocus(false);
        }
        if (saveManager != null) {
            saveManager.close();
        }
        super.pause();
        if (zhuanCScreen!=null) {
            zhuanCScreen.pause();
        }
    }

    @Override
    public void resume () {
        if (audioManager != null) {
            audioManager.setOnFocus(true);
        }
        super.resume();
        if (zhuanCScreen!=null){
            zhuanCScreen.resume();
        }
    }

    public void zhuancEnd() {
        if (zhuanCScreen!=null) {
            zhuanCScreen.hide();
            zhuanCScreen.dispose();
            zhuanCScreen = null;
        }
    }

}


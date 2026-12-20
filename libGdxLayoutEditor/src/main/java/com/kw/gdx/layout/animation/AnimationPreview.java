package com.kw.gdx.layout.animation;
import com.kw.gdx.layout.asset.AnimAssets;


import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.ParticleEffect;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ScreenUtils;
import com.esotericsoftware.spine.Animation;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonBinary;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonJson;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.Skin;
import com.esotericsoftware.spine.attachments.AtlasAttachmentLoader;
import com.esotericsoftware.spine.attachments.Attachment;
import com.esotericsoftware.spine.attachments.AttachmentLoader;
import com.esotericsoftware.spine.attachments.MeshAttachment;
import com.esotericsoftware.spine.attachments.RegionAttachment;
import com.esotericsoftware.spine.loader.SpineActor;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 离屏渲染 Spine 动画 / 粒子特效到布局尺寸的 FrameBuffer，并把画面回读为 BufferedImage 交给弹窗显示。
 * 复用编辑器唯一的 OpenGL 上下文（由 Board.render 在 GL 线程调用），不创建第二个 LwjglCanvas。
 */
public final class AnimationPreview implements Disposable {
    public enum Mode {SPINE, PARTICLE}

    public interface Listener {
        public void info(List<String> animations, List<String> skins, List<String> attachments, String animation, String skin);

        public void error(String message);

        public void frame(BufferedImage image);
    }

    private static final long FRAME_INTERVAL_NS = 33_000_000L; // 回读约 30fps，避免每帧拷贝像素拖慢编辑器
    private static final float[] PAGE_TOP = {.156f, .199f, .278f};
    private static final float[] PAGE_BOTTOM = {.101f, .128f, .180f};

    private Listener listener;
    private Mode mode = Mode.SPINE;
    private Path spine, particle;
    private String animation = "", skin = "";
    private boolean loop = true, playing = true;
    private float speed = 1f;
    private float layoutW = 1080f, layoutH = 1920f;
    private int viewW = 380, viewH = 560;
    private Map<String, Path> overrides = Collections.emptyMap();
    private int restartToken;

    // ---- GL 资源（仅在 render / dispose 中创建与释放） ----
    private FrameBuffer fbo;
    private OrthographicCamera camera;
    private ShapeRenderer shapes;
    private PolygonSpriteBatch batch;

    private SkeletonRenderer spineRenderer;
    private TextureAtlas skeletonAtlas;
    private SkeletonData skeletonData;
    private SpineActor spineActor;
    private final Map<Path, Texture> overrideTextures = new LinkedHashMap<>();
    private Path loadedSpine;
    private Map<String, Path> loadedOverrides = Collections.emptyMap();
    private String appliedAnimation, appliedSkin;
    private Boolean appliedLoop;
    private int appliedRestart;

    private ParticleEffect particleEffect;
    private TextureAtlas particleAtlas;
    private Path loadedParticle;
    private int appliedParticleRestart;

    private Mode loadedMode;
    private String failedKey = "";
    private boolean forcePresent = true;
    private long lastPresent;
    private byte[] rawBytes;
    private int[] argb;

    // ---- 弹窗侧设置（EDT 上调用） ----
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setMode(Mode mode) {
        if (mode != null) this.mode = mode;
    }

    public Mode mode() {
        return mode;
    }

    // 设置要预览的 Spine 骨架文件。
    public void setSpine(Path file) {
        if (!Objects.equals(spine, file)) {
            spine = file;
            animation = "";
            skin = "";
        }
    }

    // 切换 Spine 动画。
    public void setAnimation(String name) {
        animation = name == null ? "" : name;
    }

    public void setSkin(String name) {
        skin = name == null ? "" : name;
    }

    // 设置要预览的粒子特效文件。
    public void setParticle(Path file) {
        particle = file;
    }

    public void setLoop(boolean loop) {
        this.loop = loop;
    }

    // 播放 / 暂停当前动画。
    public void setPlaying(boolean playing) {
        this.playing = playing;
    }

    public void setSpeed(float speed) {
        if (speed > 0 && Float.isFinite(speed)) this.speed = speed;
    }

    // 按布局 JSON 的宽高设置预览区域。
    public void setLayout(float width, float height) {
        if (width >= 1 && height >= 1 && Float.isFinite(width) && Float.isFinite(height)) {
            layoutW = width;
            layoutH = height;
            forcePresent = true;
        }
    }

    public float layoutWidth() {
        return layoutW;
    }

    public float layoutHeight() {
        return layoutH;
    }

    // 设置离屏渲染的像素尺寸。
    public void setViewSize(int width, int height) {
        viewW = Math.max(48, width);
        viewH = Math.max(48, height);
    }

    public void setOverrides(Map<String, Path> map) {
        overrides = map == null ? Collections.emptyMap() : new LinkedHashMap<>(map);
    }

    // 从头重新播放当前动画。
    public void restart() {
        restartToken++;
        forcePresent = true;
    }

    /** Board.render 在 GL 线程中每帧调用。 */
    public void render(float delta) {
        if (Gdx.gl == null || Gdx.gl20 == null || Gdx.graphics == null) return;
        if (!(delta > 0) || !Float.isFinite(delta)) delta = 1 / 60f;
        ensureTools();
        if (loadedMode != mode) {
            if (mode == Mode.SPINE) disposeParticle();
            else disposeSpine();
            loadedMode = mode;
            failedKey = "";
            forcePresent = true;
        }
        camera.setToOrtho(false, layoutW, layoutH);
        boolean ok = mode == Mode.SPINE ? updateSpine(delta) : updateParticle(delta);
        renderFrame(ok);
    }

    private void ensureTools() {
        if (shapes == null) shapes = new ShapeRenderer();
        if (batch == null) batch = new PolygonSpriteBatch();
        if (camera == null) camera = new OrthographicCamera();
    }

    // ======================= Spine =======================

    private boolean updateSpine(float delta) {
        if (spine == null || !Files.isRegularFile(spine)) {
            fail("请选择 Spine 资源（.json / .skel + 同名 .atlas）");
            return false;
        }
        Path atlasFile = AnimAssets.atlasFor(spine);
        if (atlasFile == null) {
            fail("找不到对应的 .atlas 贴图集：" + spine.getFileName());
            return false;
        }
        String key = spine + "|" + atlasFile + "|" + overrides;
        if (key.equals(failedKey)) return false;
        if (!spine.equals(loadedSpine) || !overrides.equals(loadedOverrides)) {
            disposeSpine();
            try {
                loadSpine(spine, atlasFile);
                loadedSpine = spine;
                loadedOverrides = new LinkedHashMap<>(overrides);
                appliedAnimation = null;
                appliedSkin = null;
                appliedLoop = null;
                failedKey = "";
                applyOverrides();
                reportInfo();
                forcePresent = true;
            } catch (RuntimeException ex) {
                disposeSpine();
                loadedSpine = null;
                loadedOverrides = Collections.emptyMap();
                failedKey = key;
                notifyError("Spine 加载失败：" + message(ex));
                return false;
            }
        }
        if (spineActor == null) return false;
        Skeleton skeleton = spineActor.getSkeleton();
        AnimationState state = spineActor.getAnimaState();
        if (skin != null && !skin.isEmpty() && !skin.equals(appliedSkin)
                && skeleton.getData().findSkin(skin) != null) {
            spineActor.setSkin(skin);
            appliedSkin = skin;
        } else if (appliedSkin == null) {
            Skin current = skeleton.getSkin();
            appliedSkin = current == null ? "" : current.getName();
            if (skin.isEmpty()) skin = appliedSkin;
        }
        if (!animation.isEmpty() && (!animation.equals(appliedAnimation) || appliedRestart != restartToken)) {
            state.setAnimation(0, animation, loop);
            appliedAnimation = animation;
            appliedLoop = loop;
            appliedRestart = restartToken;
        }
        if (appliedLoop == null || appliedLoop != loop) {
            AnimationState.TrackEntry current = state.getCurrent(0);
            if (current != null) {
                current.setLoop(loop);
                appliedLoop = loop;
            }
        }
        if (playing) state.update(delta * speed);
        state.apply(skeleton);
        SkeletonData data = skeleton.getData();
        float centerX = data.getX() + data.getWidth() / 2f;
        float centerY = data.getY() + data.getHeight() / 2f;
        skeleton.setScale(1f, 1f);
        skeleton.setPosition(layoutW / 2f - centerX, layoutH / 2f - centerY);
        skeleton.updateWorldTransform(Skeleton.Physics.reset);
        return true;
    }

    // 从 .skel/.json + .atlas 加载 Spine 骨架并应用皮肤。
    private void loadSpine(Path skeletonFile, Path atlasFile) {
        TextureAtlas atlas = new TextureAtlas(new FileHandle(atlasFile.toFile()));
        try {
            AttachmentLoader loader = new AtlasAttachmentLoader(atlas);
            FileHandle handle = new FileHandle(skeletonFile.toFile());
            String lower = skeletonFile.getFileName().toString().toLowerCase(Locale.ROOT);
            SkeletonData data = lower.endsWith(".skel")
                    ? new SkeletonBinary(loader).readSkeletonData(handle)
                    : new SkeletonJson(loader).readSkeletonData(handle);
            spineRenderer = new SkeletonRenderer();
            spineActor = new SpineActor(data, spineRenderer);
            skeletonData = data;
            skeletonAtlas = atlas;
        } catch (RuntimeException ex) {
            atlas.dispose();
            throw ex;
        }
    }

    // 把用户选择的贴图替换到 Spine 骨架对应的 attachment 上。
    private void applyOverrides() {
        if (spineActor == null || overrides.isEmpty()) return;
        for (Map.Entry<String, Path> entry : overrides.entrySet()) {
            Path file = entry.getValue();
            if (file == null || !Files.isRegularFile(file)) {
                notifyError("替换贴图不存在：" + file);
                continue;
            }
            try {
                Texture texture = overrideTextures.computeIfAbsent(file.toAbsolutePath().normalize(),
                        p -> new Texture(new FileHandle(p.toFile())));
                spineActor.updateAttribute(entry.getKey(), texture);
            } catch (RuntimeException ex) {
                notifyError("替换贴图失败 " + file.getFileName() + "：" + message(ex));
            }
        }
        forcePresent = true;
    }

    private void reportInfo() {
        if (listener == null || skeletonData == null || spineActor == null) return;
        List<String> animations = new ArrayList<>();
        for (Animation anim : skeletonData.getAnimations()) animations.add(anim.getName());
        List<String> skins = new ArrayList<>();
        for (Skin s : skeletonData.getSkins()) skins.add(s.getName());
        Set<String> attachments = new LinkedHashSet<>();
        for (Skin s : skeletonData.getSkins()) {
            for (Skin.SkinEntry entry : s.getAttachments()) {
                Attachment a = entry.getAttachment();
                if (a != null && (a instanceof RegionAttachment || a instanceof MeshAttachment)) attachments.add(a.getName());
            }
        }
        if (animation.isEmpty() || !animations.contains(animation))
            animation = animations.isEmpty() ? "" : animations.get(0);
        if (skin.isEmpty() || !skins.contains(skin)) {
            Skin current = spineActor.getSkeleton().getSkin();
            skin = current != null && skins.contains(current.getName()) ? current.getName()
                    : skins.isEmpty() ? "" : skins.get(0);
        }
        listener.info(animations, skins, new ArrayList<>(attachments), animation, skin);
    }

    private void disposeSpine() {
        spineActor = null;
        skeletonData = null;
        spineRenderer = null;
        if (skeletonAtlas != null) {
            skeletonAtlas.dispose();
            skeletonAtlas = null;
        }
        for (Texture texture : overrideTextures.values()) texture.dispose();
        overrideTextures.clear();
        loadedSpine = null;
        loadedOverrides = Collections.emptyMap();
        appliedAnimation = null;
        appliedSkin = null;
        appliedLoop = null;
    }

    // ======================= 粒子 =======================

    private boolean updateParticle(float delta) {
        if (particle == null || !Files.isRegularFile(particle)) {
            fail("请选择粒子文件（.p 或 libGDX 粒子文本）");
            return false;
        }
        String key = particle.toString();
        if (key.equals(failedKey)) return false;
        if (!particle.equals(loadedParticle) || particleEffect == null) {
            disposeParticle();
            try {
                loadParticle(particle);
                loadedParticle = particle;
                failedKey = "";
                appliedParticleRestart = restartToken;
                forcePresent = true;
            } catch (RuntimeException ex) {
                disposeParticle();
                loadedParticle = null;
                failedKey = key;
                notifyError("粒子加载失败：" + message(ex));
                return false;
            }
        }
        if (particleEffect == null) return false;
        particleEffect.setPosition(layoutW / 2f, layoutH / 2f);
        if (appliedParticleRestart != restartToken) {
            particleEffect.reset();
            particleEffect.setPosition(layoutW / 2f, layoutH / 2f);
            particleEffect.start();
            appliedParticleRestart = restartToken;
            forcePresent = true;
        }
        if (playing) {
            particleEffect.update(delta * speed);
            if (loop && particleEffect.isComplete()) {
                particleEffect.reset();
                particleEffect.setPosition(layoutW / 2f, layoutH / 2f);
                particleEffect.start();
            }
        }
        return true;
    }

    // 加载 libGDX 粒子特效 .p 文件。
    private void loadParticle(Path file) {
        FileHandle effectFile = new FileHandle(file.toFile());
        RuntimeException first;
        try {
            ParticleEffect effect = new ParticleEffect();
            effect.load(effectFile, new FileHandle(file.getParent().toFile()));
            particleEffect = effect;
            return;
        } catch (RuntimeException ex) {
            first = ex;
        }
        // 同目录有贴图集时再尝试从 atlas 取粒子贴图
        Path atlasFile = AnimAssets.atlasFor(file);
        if (atlasFile != null) {
            TextureAtlas atlas = new TextureAtlas(new FileHandle(atlasFile.toFile()));
            try {
                ParticleEffect effect = new ParticleEffect();
                effect.load(effectFile, atlas, null);
                particleEffect = effect;
                particleAtlas = atlas;
                return;
            } catch (RuntimeException ignored) {
                atlas.dispose();
            }
        }
        throw first;
    }

    private void disposeParticle() {
        if (particleEffect != null) {
            particleEffect.dispose();
            particleEffect = null;
        }
        if (particleAtlas != null) {
            particleAtlas.dispose();
            particleAtlas = null;
        }
        loadedParticle = null;
    }

    // ======================= 离屏渲染与回读 =======================

    private void renderFrame(boolean contentOk) {
        if (!contentOk) return;
        float fit = Math.min(viewW / layoutW, viewH / layoutH);
        int fw = Math.max(1, Math.round(layoutW * fit));
        int fh = Math.max(1, Math.round(layoutH * fit));
        if (fbo == null || fbo.getWidth() != fw || fbo.getHeight() != fh) {
            if (fbo != null) fbo.dispose();
            fbo = new FrameBuffer(Pixmap.Format.RGBA8888, fw, fh, false);
            rawBytes = null;
            argb = null;
            forcePresent = true;
        }
        fbo.begin();
        try {
            Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
            Gdx.gl.glClearColor(0.04f, 0.055f, 0.08f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            drawPage();
            if (contentOk) {
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                try {
                    if (mode == Mode.SPINE && spineActor != null && spineRenderer != null) {
                        spineRenderer.draw(batch, spineActor.getSkeleton());
                    } else if (mode == Mode.PARTICLE && particleEffect != null) {
                        particleEffect.draw(batch);
                    }
                } finally {
                    batch.end();
                }
            }
            long now = System.nanoTime();
            if (listener != null && (forcePresent || now - lastPresent >= FRAME_INTERVAL_NS)) {
                forcePresent = false;
                lastPresent = now;
                listener.frame(readFrame(fw, fh));
            }
        } finally {
            fbo.end();
        }
    }

    // 离屏渲染一帧并回调给弹窗显示。
    private void drawPage() {
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        try {
            int bands = 24;
            float bh = layoutH / bands;
            for (int i = 0; i < bands; i++) {
                float t = (i + .5f) / bands;
                shapes.setColor(lerp(PAGE_BOTTOM[0], PAGE_TOP[0], t), lerp(PAGE_BOTTOM[1], PAGE_TOP[1], t),
                        lerp(PAGE_BOTTOM[2], PAGE_TOP[2], t), 1f);
                float y0 = i * bh, y1 = i == bands - 1 ? layoutH : y0 + bh;
                shapes.rect(0, y0, layoutW, y1 - y0);
            }
            float step = Math.max(layoutW, layoutH) / 10f;
            shapes.setColor(.62f, .74f, .92f, .06f);
            for (float x = step; x < layoutW - step * .1f; x += step)
                shapes.rect(x - layoutW * .0008f, 0, Math.max(layoutW * .0016f, 1f), layoutH);
            for (float y = step; y < layoutH - step * .1f; y += step)
                shapes.rect(0, y - layoutH * .0008f, layoutW, Math.max(layoutH * .0016f, 1f));
        } finally {
            shapes.end();
        }
        shapes.begin(ShapeRenderer.ShapeType.Line);
        try {
            shapes.setColor(.40f, .52f, .68f, .95f);
            shapes.rect(0, 0, layoutW, layoutH);
        } finally {
            shapes.end();
        }
    }

    // 从 GL 离屏缓冲读取像素为 BufferedImage。
    private BufferedImage readFrame(int w, int h) {
        Pixmap pixmap = ScreenUtils.getFrameBufferPixmap(0, 0, w, h);
        try {
            ByteBuffer buffer = pixmap.getPixels();
            int size = w * h * 4;
            if (rawBytes == null || rawBytes.length != size) {
                rawBytes = new byte[size];
                argb = new int[w * h];
            }
            buffer.position(0);
            buffer.get(rawBytes, 0, size);
            for (int y = 0; y < h; y++) {
                int srcRow = (h - 1 - y) * w * 4;
                int dst = y * w;
                for (int x = 0; x < w; x++) {
                    int i = srcRow + x * 4;
                    int r = rawBytes[i] & 0xff, g = rawBytes[i + 1] & 0xff, b = rawBytes[i + 2] & 0xff,
                            a = rawBytes[i + 3] & 0xff;
                    argb[dst + x] = a << 24 | r << 16 | g << 8 | b;
                }
            }
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, w, h, argb, 0, w);
            return image;
        } finally {
            pixmap.dispose();
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private void fail(String message) {
        if (!message.equals(failedKey)) {
            failedKey = message;
            notifyError(message);
        }
        forcePresent = false;
    }

    private void notifyError(String message) {
        if (listener != null) listener.error(message);
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        return text == null || text.trim().isEmpty() ? error.getClass().getSimpleName() : text;
    }

    @Override
    public void dispose() {
        disposeSpine();
        disposeParticle();
        if (fbo != null) {
            fbo.dispose();
            fbo = null;
        }
        if (shapes != null) {
            shapes.dispose();
            shapes = null;
        }
        if (batch != null) {
            batch.dispose();
            batch = null;
        }
    }
}

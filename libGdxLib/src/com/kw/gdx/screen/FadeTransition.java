package com.kw.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.kw.gdx.constant.Constant;

/**
 * 淡出到纯色再淡入的转场动画。ShapeRenderer 延迟创建，未触发转场时不占 GPU 资源。
 */
public class FadeTransition implements ScreenTransition {
    private final float duration;
    private final Color color;
    private final Viewport viewport;
    private final Matrix4 defaultProjection = new Matrix4();
    private ShapeRenderer shapeRenderer;
    private float elapsed;

    public FadeTransition() {
        this(0.35f, Color.BLACK, null);
    }

    public FadeTransition(float duration) {
        this(duration, Color.BLACK, null);
    }

    public FadeTransition(float duration, Color color) {
        this(duration, color, null);
    }

    public FadeTransition(float duration, Color color, Viewport viewport) {
        this.duration = Math.max(0f, duration);
        this.color = color == null ? Color.BLACK : color;
        this.viewport = viewport;
    }

    /** 0→0.5 淡入遮盖，0.5→1 淡出显露；范围为 0..1。 */
    public static float alphaAt(float progress) {
        if (progress <= 0f || progress >= 1f) {
            return 0f;
        }
        return progress <= 0.5f ? progress * 2f : (1f - progress) * 2f;
    }

    @Override
    public float getDuration() {
        return duration;
    }

    public float getElapsed() {
        return elapsed;
    }

    @Override
    public boolean isFinished(float elapsed) {
        return duration <= 0f || elapsed >= duration;
    }

    @Override
    public void render(float delta, Screen from, Screen to) {
        elapsed += Math.max(0f, delta);
        if (isFinished(elapsed)) {
            finish();
            return;
        }
        if (Gdx.gl == null) {
            return;
        }
        if (shapeRenderer == null) {
            shapeRenderer = new ShapeRenderer();
        }
        float width = Constant.GAMEWIDTH;
        float height = Constant.GAMEHIGHT;
        Camera camera = viewport != null ? viewport.getCamera() : (Constant.camera != null ? Constant.camera : null);
        if (camera != null) {
            shapeRenderer.setProjectionMatrix(camera.combined);
        } else {
            defaultProjection.setToOrtho2D(0, 0, width, height);
            shapeRenderer.setProjectionMatrix(defaultProjection);
        }
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(color.r, color.g, color.b, alphaAt(elapsed / duration));
        shapeRenderer.rect(0, 0, width, height);
        shapeRenderer.end();
    }

    @Override
    public void finish() {
        elapsed = duration;
        if (shapeRenderer != null) {
            shapeRenderer.dispose();
            shapeRenderer = null;
        }
    }
}

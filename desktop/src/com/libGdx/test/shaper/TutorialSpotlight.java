package com.libGdx.test.shaper;


import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.kw.gdx.constant.Constant;

public final class TutorialSpotlight extends Actor {
    private final TextureRegion pixel;
    private ShaderProgram program;
    private float targetDim, targetSpot, targetRadius;
    private float dim, spot, radius;
    private float centerX, centerY;
    private float rectX0, rectY0, rectX1, rectY1, rectAlpha, rectVis;
    private boolean rectOn;
    private boolean active;

    public TutorialSpotlight(TextureRegion pixel) {
        this.pixel = pixel;
        setName("TutorialSpotlight");
        setSize(Constant.GAMEWIDTH, Constant.GAMEHIGHT);
        setPosition(0, 0);
        setTouchable(Touchable.disabled);
        program = new ShaderProgram(Gdx.files.internal("shader/tutorial.vert"), Gdx.files.internal("shader/tutorial.vert"));
    }

    /**
     * 只压暗（开场语 / 无目标物品）。
     */
    public void dimOnly(float targetDim) {
        this.active = true;
        this.targetDim = targetDim;
        this.targetSpot = 0f;
        this.targetRadius = 0f;
        this.rectOn = false;
    }

    /**
     * 压暗 + 圆形聚光；spot 为 0 时等同 dimOnly。
     */
    public void setMask(float targetDim, float centerX, float centerY, float radius, float spot) {
        this.active = true;
        this.targetDim = targetDim;
        this.centerX = centerX;
        this.centerY = centerY;
        this.targetSpot = spot;
        this.targetRadius = radius;
        if (spot <= 0f) this.rectOn = false;
    }

    /**
     * 高亮订单的圆角矩形透光孔（Stage 坐标，已含 y 翻转）。
     */
    public void setRect(float x0, float y0, float x1, float y1, float alpha) {
        this.rectX0 = Math.min(x0, x1);
        this.rectX1 = Math.max(x0, x1);
        this.rectY0 = Math.min(y0, y1);
        this.rectY1 = Math.max(y0, y1);
        this.rectAlpha = Math.max(0f, Math.min(1f, alpha));
        this.rectOn = this.rectAlpha > 0.001f;
    }

    public void clear() {
        this.active = false;
        this.targetDim = 0f;
        this.targetSpot = 0f;
        this.rectOn = false;
        this.dim = 0f;
        this.spot = 0f;
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        float k = Math.min(1f, delta * 9f);
        dim += (targetDim - dim) * k;
        if (!active && dim < 0.01f) dim = 0f;
        spot += (targetSpot - spot) * k;
        radius += (targetRadius - radius) * k;
        rectVis += ((rectOn ? 1f : 0f) - rectVis) * k;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (program == null) {
            // 着色器不可用时退化为普通半透明遮罩。
            if (dim > 0.001f) {
                batch.setColor(0f, 0f, 0f, dim * parentAlpha);
                batch.draw(pixel, 0, 0, getWidth(), getHeight());
                batch.setColor(1f, 1f, 1f, 1f);
            }
            return;
        }
        Viewport viewport = getStage() == null ? null : getStage().getViewport();
        float scale = viewport == null ? 1f : viewport.getScreenWidth() / Math.max(1f, viewport.getWorldWidth());
        float ox = viewport == null ? 0f : viewport.getScreenX();
        float oy = viewport == null ? 0f : viewport.getScreenY();
        batch.setShader(program);
        program.setUniformf("u_offset", ox, oy);
        program.setUniformf("u_scale", scale);
        program.setUniformf("u_center", centerX, centerY);
        program.setUniformf("u_radius", Math.max(radius, 0.001f));
        program.setUniformf("u_spot", spot);
        program.setUniformf("u_rect", rectOn ? rectX0 : 0f, rectOn ? rectY0 : 0f, rectOn ? rectX1 : 0f, rectOn ? rectY1 : 0f);
        program.setUniformf("u_rect_hole", rectVis * rectAlpha);
        batch.setColor(0f, 0f, 0f, dim * parentAlpha);
        batch.draw(pixel, 0, 0, getWidth(), getHeight());
        batch.setColor(1f, 1f, 1f, 1f);
        batch.setShader(null);
    }
}

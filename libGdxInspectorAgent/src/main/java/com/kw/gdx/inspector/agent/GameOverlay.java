package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.BufferUtils;

import java.nio.IntBuffer;

/**
 * Drawn after the game, without adding debug actors to its hierarchy or changing Actor.debug.
 */
final class GameOverlay {
    private final IntBuffer viewport = BufferUtils.newIntBuffer(16);
    private final Matrix4 projection = new Matrix4();
    private final Vector2[] corners = {new Vector2(), new Vector2(), new Vector2(), new Vector2()};
    private final Vector2 pivot = new Vector2();
    private ShapeRenderer shapes;

    void draw(Actor actor, boolean showOutline, boolean showAnchor) {
        int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        viewport.clear();
        Gdx.gl.glGetIntegerv(GL20.GL_VIEWPORT, viewport);
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        projection.setToOrtho2D(0, 0, w, h);
        try {
            if (shapes == null) shapes = new ShapeRenderer();
            shapes.setProjectionMatrix(projection);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            try {
                if (showOutline) outline(actor);
                if (showAnchor) anchor(actor);
            } finally {
                shapes.end();
            }
        } finally {
            Gdx.gl.glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
        }
    }

    private void outline(Actor actor) {
        float w = actor.getWidth(), h = actor.getHeight();
        corners[0].set(0, 0);
        corners[1].set(w, 0);
        corners[2].set(w, h);
        corners[3].set(0, h);
        for (Vector2 corner : corners) project(actor, corner);
        shapes.setColor(0.16f, 0.96f, 0.8f, 1f);
        for (int i = 0; i < 4; i++) {
            Vector2 corner = corners[i];
            shapes.rectLine(corner, corners[(i + 1) % 4], 2);
            shapes.rect(corner.x - 3, corner.y - 3, 6, 6);
        }
    }

    private void anchor(Actor actor) {
        pivot.set(actor.getOriginX(), actor.getOriginY());
        project(actor, pivot);
        float x = pivot.x, y = pivot.y;
        // Keep the marker readable on both bright sprites and dark backgrounds.
        shapes.setColor(0.09f, 0.09f, 0.12f, 1f);
        shapes.circle(x, y, 9, 32);
        shapes.rect(x - 12, y - 2, 24, 4);
        shapes.rect(x - 2, y - 12, 4, 24);
        shapes.setColor(1, 0.77f, 0.27f, 1);
        shapes.circle(x, y, 7.5f, 32);
        shapes.rect(x - 11, y - 1, 22, 2);
        shapes.rect(x - 1, y - 11, 2, 22);
        shapes.setColor(0.09f, 0.09f, 0.12f, 1f);
        shapes.circle(x, y, 5, 24);
        shapes.setColor(1, 0.77f, 0.27f, 1);
        shapes.circle(x, y, 2.5f, 16);
    }

    private void project(Actor actor, Vector2 point) {
        actor.getStage().getViewport().project(actor.localToStageCoordinates(point));
    }

    void dispose() {
        if (shapes != null) shapes.dispose();
    }
}

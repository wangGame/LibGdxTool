package com.kw.gdx;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.ScreenUtils;
import com.joker.domos.ui.BindingDemo;
import com.kotcrab.vis.ui.VisUI;

public final class BindingDemoApp extends ApplicationAdapter {
    private Stage stage;
    private BindingDemo demo;

    public static void main(String[] args) {
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.title = "Scene2D binding demo";
        config.width = 640;
        config.height = 360;
        new LwjglApplication(new BindingDemoApp(), config);
    }

    @Override
    public void create() {
        VisUI.load();
        stage = new Stage();
        demo = new BindingDemo(VisUI.getSkin());
        stage.addActor(demo);
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render() {
        ScreenUtils.clear(0.12f, 0.14f, 0.18f, 1f);
        stage.act();
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void dispose() {
        demo.close();
        stage.dispose();
        VisUI.dispose();
    }
}

package com.kw.gdx;

import com.badlogic.gdx.Gdx;
import com.kw.gdx.screen.BaseScreen;

public class PersistentGame extends BaseGame{
    private BaseScreen persistentScreen;

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        if (persistentScreen!=null){
            persistentScreen.resize(width, height);
        }
    }

    @Override
    public void render() {
        super.render();
        if (persistentScreen!=null){
            persistentScreen.render(Gdx.graphics.getDeltaTime());
        }
    }

    @Override
    public void dispose() {
        super.dispose();
        if (persistentScreen!=null){
            persistentScreen.dispose();
        }
    }


    public void setPersistentScreen(Class<? extends BaseScreen> t) {
        removePersistentScreen();
        persistentScreen = newScreen(t);
        persistentScreen.show();
        persistentScreen.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
    }

    @Override
    public void pause() {
        super.pause();
        if (persistentScreen!=null){
            persistentScreen.pause();
        }
    }

    @Override
    public void resume() {
        super.resume();
        if (persistentScreen!=null){
            persistentScreen.resume();
        }
    }


    public void removePersistentScreen() {
        if (persistentScreen!=null) {
            persistentScreen.hide();
            persistentScreen.dispose();
            persistentScreen = null;
        }
    }
}

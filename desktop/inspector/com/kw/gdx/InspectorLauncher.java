package com.kw.gdx;

import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;

/** Debug entry point. GameTestApp.main still starts the game directly. */
public final class InspectorLauncher {
    public static void main(String[] args) {
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.width = 800;
        config.height = 600;
        config.title = "Orbit";
        new LwjglApplication(new OrbitDemo(), config);
    }
}

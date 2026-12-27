package com.kw.gdx.manager;

import com.kw.gdx.save.SaveManager;

public class LevelManager {

    private final SaveManager saveManager;

    public LevelManager(SaveManager saveManager) {
        this.saveManager = saveManager;
    }

    public boolean unlockLevel(int level) {

        if (level <= 0) {
            return false;
        }

        saveManager.save("key",level);

        return true;
    }
}
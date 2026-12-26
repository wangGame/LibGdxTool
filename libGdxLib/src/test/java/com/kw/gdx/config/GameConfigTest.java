package com.kw.gdx.config;

import com.kw.gdx.abtest.ABTest;
import com.kw.gdx.constant.Constant;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class GameConfigTest {
    private GameConfig config;

    @Before
    public void setUp() {
        config = new GameConfig();
    }

    @Test
    public void typedGettersAndMerge() {
        config.loadFromString("{\"width\":720,\"audio\":{\"soundVolume\":0.6},\"features\":{\"shop\":true}}");
        assertEquals(720, config.getInt("width", 1080));
        assertEquals(0.6f, config.getFloat("audio.soundVolume", 1f), 0.0001f);
        assertTrue(config.isFeatureEnabled("shop", false));
        assertFalse(config.isFeatureEnabled("guild", false));
        assertEquals(1f, config.getFloat("audio.musicVolume", 1f), 0.0001f);

        config.merge("{\"width\":800,\"audio\":{\"musicVolume\":0.4}}");
        assertEquals(800, config.getInt("width", 1080));
        assertEquals(0.6f, config.getFloat("audio.soundVolume", 1f), 0.0001f);
        assertEquals(0.4f, config.getFloat("audio.musicVolume", 1f), 0.0001f);
    }

    @Test
    public void applyToConstantAndAbTest() {
        float oldWidth = Constant.WIDTH;
        int oldViewport = Constant.viewportType;
        String oldAB = null;
        try {
            config.loadFromString("{\"width\":640,\"height\":960,\"viewportType\":\"fit\",\"batchType\":\"sprite\","
                    + "\"isSound\":false,\"abTestVersion\":\"B\"}");
            config.applyToConstant();
            assertEquals(640f, Constant.WIDTH, 0.0001f);
            assertEquals(960f, Constant.HIGHT, 0.0001f);
            assertEquals(Constant.FITVIEWPORT, Constant.viewportType);
            assertEquals(Constant.SPRITEBATCH, Constant.batchType);
            assertFalse(Constant.isSound);
            assertTrue(ABTest.isVersion("B"));
        } finally {
            Constant.WIDTH = oldWidth;
            Constant.viewportType = oldViewport;
            ABTest.setCurrentV("A");
            Constant.isSound = true;
        }
    }

    @Test
    public void qualityProfileAndChangeListener() {
        config.loadFromString("{\"quality\":\"low\"}");
        GameConfig.QualityProfile low = config.getQualityProfile();
        assertEquals(GameConfig.Quality.LOW, low.quality);
        assertEquals(0.5f, low.textureScale, 0.0001f);
        assertFalse(low.particlesEnabled);
        assertEquals(30, low.targetFps);

        config.set("qualityConfig.textureScale", 0.8);
        assertEquals(0.8f, config.getQualityProfile().textureScale, 0.0001f);

        final AtomicInteger changes = new AtomicInteger();
        config.addChangeListener(new GameConfig.ConfigChangeListener() {
            @Override
            public void onChange(GameConfig cfg) {
                changes.incrementAndGet();
            }
        });
        config.set("quality", "high");
        config.merge("{\"showFps\":true}");
        assertEquals(2, changes.get());
    }
}

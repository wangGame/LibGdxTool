package com.kw.gdx.adapter;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SafeAreaTest {
    @Test
    public void convertsAllFourInsetsToWorldUnitsWithCorrectSign() {
        SafeArea area = new SafeArea();
        area.setInsets(30, 60, 90, 40, 0.5f, 0.25f);
        assertEquals(15f, area.left, 0.001f);
        assertEquals(-30f, area.right, 0.001f);
        assertEquals(-22.5f, area.top, 0.001f);
        assertEquals(10f, area.bottom, 0.001f);
        assertFalse(area.insetsChanged(30, 60, 90, 40));
        assertTrue(area.insetsChanged(30, 60, 0, 40));
    }

    @Test
    public void setSafeOffsetsCombinesDesignAndSafeOffsets() {
        ViewAdapterAll.setOffsetX(10);
        ViewAdapterAll.setOffsetY(20);
        SafeArea area = new SafeArea();
        area.setInsets(30, 60, 90, 40, 0.5f, 0.25f);
        ViewAdapterAll.setSafeOffsets(area.left, area.right, area.top, area.bottom);

        com.badlogic.gdx.scenes.scene2d.Actor actor = new com.badlogic.gdx.scenes.scene2d.Actor();
        actor.setPosition(100, 200, com.badlogic.gdx.utils.Align.center);
        ViewAdapterAll.offsetLeft(actor);
        assertEquals(75f, actor.getX(com.badlogic.gdx.utils.Align.center), 0.001f);
        ViewAdapterAll.offsetTop(actor);
        assertEquals(197.5f, actor.getY(com.badlogic.gdx.utils.Align.center), 0.001f);
        ViewAdapterAll.clearCache();
    }
}

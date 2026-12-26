package com.kw.gdx.adapter;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Align;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class ViewAdapterAllTest {
    @Test
    public void offsetsUseBaselineAndDoNotOverwriteUserObject() {
        ViewAdapterAll.setOffsetX(40);
        ViewAdapterAll.setOffsetY(60);

        Actor actor = new Actor();
        actor.setPosition(100, 200, Align.center);
        Object userData = new Object();
        actor.setUserObject(userData);

        ViewAdapterAll.offsetLeft(actor);
        assertEquals(60f, actor.getX(Align.center), 0.001f);
        assertSame(userData, actor.getUserObject());

        ViewAdapterAll.offsetLeft(actor);
        assertEquals(60f, actor.getX(Align.center), 0.001f);

        ViewAdapterAll.offsetTop(actor, 60);
        assertEquals(260f, actor.getY(Align.center), 0.001f);
        ViewAdapterAll.offsetBottom(actor, 60);
        assertEquals(140f, actor.getY(Align.center), 0.001f);
    }
}

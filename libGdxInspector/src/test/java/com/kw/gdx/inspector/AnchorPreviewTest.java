package com.kw.gdx.inspector;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AnchorPreviewTest {
    @Test public void showsScene2dPresetsAndKeepsNonstandardOrigins() {
        assertEquals("左下", AnchorPreview.description(0, 0));
        assertEquals("右上", AnchorPreview.description(1, 1));
        assertEquals("中心", AnchorPreview.description(.5f, .5f));
        assertEquals("自定义", AnchorPreview.description(.5f, .14f));
        assertEquals("范围外", AnchorPreview.description(-.1f, 0));
        assertEquals("比例未定义", AnchorPreview.description(1, Float.NaN));
    }
}

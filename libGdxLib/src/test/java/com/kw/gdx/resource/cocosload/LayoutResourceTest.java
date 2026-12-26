package com.kw.gdx.resource.cocosload;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class LayoutResourceTest {
    private static final String SAMPLE_JSON =
            "{\"Name\":\"demo\",\"ResourceRoot\":\"assets\",\"Content\":{\"Content\":{"
                    + "\"UsedResources\":[\"common/btn.png\"],"
                    + "\"ObjectData\":{\"Name\":\"Root\",\"Children\":["
                    + "{\"Name\":\"bg\",\"FileData\":{\"Path\":\"demo/bg.png\",\"Plist\":\"atlas/Atlas.plist\"}},"
                    + "{\"Name\":\"title\",\"LabelBMFontFile_CNB\":{\"Path\":\"font/number.fnt\"}}"
                    + "]}}}}";

    private static LayoutResource.FileExists setOf(final String... paths) {
        final Set<String> set = new HashSet<String>(Arrays.asList(paths));
        return new LayoutResource.FileExists() {
            @Override
            public boolean exists(String path) {
                return set.contains(path);
            }
        };
    }

    @Test
    public void normalizeAndResolvePath() {
        assertEquals("cocos/demo.layout.json", LayoutResource.normalizePath("assets\\cocos\\demo.layout.json"));
        LayoutResource.FileExists exists = setOf("cocos/1_2_3_reset.layout.json", "1_2_3_reset/bg.png");
        assertEquals("cocos/1_2_3_reset.layout.json", LayoutResource.resolvePath("assets/1_2_3_reset", exists));
        assertEquals("cocos/1_2_3_reset.layout.json", LayoutResource.resolvePath("1_2_3_reset.layout.json", exists));
        assertEquals("cocos/1_2_3_reset.layout.json", LayoutResource.resolvePath("cocos/1_2_3_reset", exists));
        assertEquals("missing.layout.json", LayoutResource.resolvePath("missing", exists));
    }

    @Test
    public void collectResourcePathsAndResourceRoot() {
        List<String> paths = LayoutResource.collectResourcePaths(SAMPLE_JSON);
        assertEquals(4, paths.size());
        assertTrue(paths.contains("common/btn.png"));
        assertTrue(paths.contains("demo/bg.png"));
        assertTrue(paths.contains("atlas/Atlas.plist"));
        assertTrue(paths.contains("font/number.fnt"));
        assertEquals("assets", LayoutResource.detectResourceRoot(SAMPLE_JSON));
        assertEquals("", LayoutResource.detectResourceRoot("{\"Name\":\"x\"}"));
    }

    @Test
    public void chooseResourceDirHonorsResourceRootAndExistingFiles() {
        assertEquals("", LayoutResource.chooseResourceDir("cocos/demo.layout.json", SAMPLE_JSON,
                setOf("common/btn.png", "demo/bg.png", "font/number.fnt")));

        String layout = "{\"Content\":{\"Content\":{\"UsedResources\":[\"1_2_3_reset/bg.png\"],"
                + "\"ObjectData\":{\"Name\":\"Root\"}}}}";
        assertEquals("cocos/", LayoutResource.chooseResourceDir("cocos/1_2_3_reset.layout.json", layout,
                setOf("cocos/1_2_3_reset/bg.png")));
        assertEquals("", LayoutResource.chooseResourceDir("1_2_3_reset.layout.json", layout,
                setOf("1_2_3_reset/bg.png")));
    }
}

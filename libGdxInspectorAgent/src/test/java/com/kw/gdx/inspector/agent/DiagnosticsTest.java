package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.assets.loaders.resolvers.InternalFileHandleResolver;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.inspector.protocol.Profile;
import com.kw.gdx.inspector.protocol.Snapshot;
import org.junit.Test;

import static org.junit.Assert.*;

public class DiagnosticsTest {
    @Test public void pauseAndStepDoNotInflateIntervals() {
        Diagnostics.Timing t = new Diagnostics.Timing();
        t.frame(1, 2_000_001, false);
        t.frame(16_000_001, 18_000_001, false);
        t.frame(56_000_001, 58_000_001, false);
        t.frame(60_000_001, 80_000_001, true);
        t.frame(800_000_001, 802_000_001, false);
        Profile p = new Profile();
        t.sample(p);
        assertEquals(4, p.frames);
        assertEquals(1, p.slow);
        assertEquals(28, p.interval, .001);
        assertEquals(40, p.p95, .001);
        assertEquals(40, p.worst, .001);
        assertEquals(2, p.render, .001);
        Profile empty = new Profile();
        t.sample(empty);
        assertEquals(0, empty.frames);
        assertEquals(0, empty.worst, 0);
    }

    @Test public void textureCostIncludesNonSquareMipTail() {
        assertEquals(32, ResourceMonitor.estimate(4, 2, false));
        assertEquals(44, ResourceMonitor.estimate(4, 2, true));
        assertEquals(28, ResourceMonitor.estimate(1, 4, true));
    }

    @Test public void screenSuspicionsRequireTimeAndGcAndResetOnReturn() {
        SceneModel scene = new SceneModel();
        Diagnostics d = scene.diagnostics;
        Snapshot s = new Snapshot();
        ScreenAdapter first = new ScreenAdapter();
        assertNull(d.sample(s, scene, first, 1));
        d.command(Profile.OPEN, 0, scene);
        d.sample(s, scene, first, 1);
        d.sample(s, scene, null, 2);
        Profile p = new Profile();
        d.observe(p, scene, null, 3, 2);
        d.observe(p, scene, null, 11_000_000_003L, 2);
        d.observe(p, scene, null, 11_000_000_004L, 3);
        d.observe(p, scene, first, 11_000_000_005L, 3);
        assertEquals("等待复查", p.watches.get(0)[0]);
        assertEquals("等待复查", p.watches.get(1)[0]);
        assertEquals("待排查", p.watches.get(2)[0]);
        assertEquals("场景中", p.watches.get(3)[0]);
        d.command(Profile.CLEAR, 0, scene);
        d.observe(p, scene, first, 11_000_000_006L, 3);
        assertEquals(4, p.watches.size());
        d.command(Profile.CLOSE, 0, scene);
        assertNull(d.sample(s, scene, first, 11_000_000_007L));
    }

    static class Assets extends AssetManager {
        boolean depends;
        Assets() { super(new InternalFileHandleResolver(), false); }
        void put(String path, Object o) { addAsset(path, Object.class, o); }
        @Override public Array<String> getDependencies(String path) {
            return depends && "atlas".equals(path) ? Array.with("image") : null;
        }
    }

    @Test public void sharedObjectAcrossManagersIsProtected() {
        boolean enabled = InspectorAgent.enabled;
        Assets first = new Assets(), second = new Assets();
        try {
            InspectorAgent.enabled = true;
            ResourceMonitor.manager(first);
            ResourceMonitor.manager(first);
            ResourceMonitor.manager(second);
            Object shared = new Object();
            first.put("image", shared);
            second.put("copy", shared);
            Profile p = new Profile();
            ResourceMonitor.sample(p);
            assertEquals(2, p.assets.size());
            int token = Integer.parseInt(p.assets.get(0)[0]);
            ResourceMonitor.unload(token);
            assertTrue(first.isLoaded("image"));
            second.unload("copy");
            ResourceMonitor.unload(token);
            assertFalse(first.isLoaded("image"));
        } finally {
            InspectorAgent.enabled = enabled;
            first.dispose();
            second.dispose();
        }
    }

    @Test public void unloadRevalidatesIdentityReferencesDependenciesAndAliases() {
        Assets manager = new Assets();
        try {
            Object image = new Object();
            manager.put("image", image);
            manager.put("atlas", new Object());
            ResourceMonitor.Asset expected = new ResourceMonitor.Asset(image);
            ResourceMonitor.unload(manager, "image", new ResourceMonitor.Asset(new Object()));
            assertTrue(manager.isLoaded("image"));
            manager.setReferenceCount("image", 2);
            ResourceMonitor.unload(manager, "image", expected);
            assertEquals(2, manager.getReferenceCount("image"));
            manager.setReferenceCount("image", 1);
            manager.depends = true;
            ResourceMonitor.unload(manager, "image", expected);
            assertTrue(manager.isLoaded("image"));
            manager.depends = false;
            manager.put("alias", image);
            ResourceMonitor.unload(manager, "image", expected);
            assertTrue(manager.isLoaded("image"));
            manager.unload("alias");
            ResourceMonitor.unload(manager, "image", expected);
            assertFalse(manager.isLoaded("image"));
        } finally { manager.dispose(); }
    }
}

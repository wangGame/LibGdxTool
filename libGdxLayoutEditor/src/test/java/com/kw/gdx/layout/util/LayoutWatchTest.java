package com.kw.gdx.layout.util;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.*;

public class LayoutWatchTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void sameLengthExternalEditAndOutdatedSaveAreDistinguished() throws Exception {
        Path dir = folder.getRoot().toPath();
        Path disk = dir.resolve("layout.json");
        LayoutFile file = new LayoutFile(LayoutDocument.blank(640, 480), dir);
        file.save(disk, false);
        LayoutWatch watch = new LayoutWatch(file, Collections.emptyMap());
        assertNull(watch.check());
        FileTime time = Files.getLastModifiedTime(disk);
        byte[] external = Files.readAllBytes(disk);
        external[2] ^= 1;
        Files.write(disk, external);
        Files.setLastModifiedTime(disk, time);
        LayoutWatch.Change change = watch.check();
        assertEquals(LayoutWatch.Kind.LAYOUT, change.kind);
        assertTrue(change.same(watch.check()));
        file.save(disk, true);
        assertFalse(watch.current(file));
        LayoutWatch next = new LayoutWatch(file, Collections.emptyMap());
        assertNull(next.check());
        file.move(dir.resolve("moved.json"), false);
        assertFalse(next.current(file));
        Files.delete(file.path);
        LayoutWatch.Change missing = new LayoutWatch(file, Collections.emptyMap()).check();
        assertEquals(LayoutWatch.Kind.MISSING, missing.kind);
        assertFalse(missing.reloadable());
    }

    @Test public void resourceAppearingChangingAndBeingRemoved() throws Exception {
        Path dir = folder.getRoot().toPath();
        Path image = dir.resolve("icon.png");
        LayoutFile file = new LayoutFile(LayoutDocument.blank(), dir);
        Map<Path, Long> missing = Collections.singletonMap(image, LayoutWatch.stamp(image));
        assertNull(new LayoutWatch(file, missing).check());
        file.save(dir.resolve("page.json"), false);
        LayoutWatch watch = new LayoutWatch(file, missing);
        assertNull(watch.check());
        Files.write(image, new byte[] {1});
        LayoutWatch.Change appeared = watch.check();
        assertEquals(LayoutWatch.Kind.RESOURCE, appeared.kind);
        assertTrue(appeared.reloadable());
        assertEquals(image, appeared.path);
        LayoutWatch loaded = new LayoutWatch(file, Collections.singletonMap(image, LayoutWatch.stamp(image)));
        assertNull(loaded.check());
        Files.write(image, new byte[] {2, 3});
        assertFalse(appeared.same(loaded.check()));
        Files.delete(image);
        assertFalse(loaded.check().reloadable());
    }
}

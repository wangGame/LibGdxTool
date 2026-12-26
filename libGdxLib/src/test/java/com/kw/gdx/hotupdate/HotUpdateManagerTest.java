package com.kw.gdx.hotupdate;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class HotUpdateManagerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final HotUpdateManager.Md5Checksum md5 = new HotUpdateManager.Md5Checksum();

    private static final class Fixture {
        final HotUpdateManager manager;
        final Map<String, byte[]> downloads = new HashMap<String, byte[]>();
        String remoteManifest = "{}";

        Fixture(Path root) {
            manager = new HotUpdateManager(root);
            manager.setManifestProvider(new HotUpdateManager.ManifestProvider() {
                @Override
                public String fetch() {
                    return remoteManifest;
                }
            });
            manager.setDownloader(new HotUpdateManager.Downloader() {
                @Override
                public byte[] download(String url) throws Exception {
                    byte[] data = downloads.get(url);
                    if (data == null) {
                        throw new IllegalArgumentException("Unknown url: " + url);
                    }
                    return data;
                }
            });
        }
    }

    private static String manifest(int version, String path, String md5, String url) {
        return "{\"version\":" + version + ",\"assets\":[{\"path\":\"" + path
                + "\",\"md5\":\"" + md5 + "\",\"size\":1,\"url\":\"" + url + "\"}]}";
    }

    @Test
    public void diffDownloadVerifyAndIncrementalUpdate() throws Exception {
        Fixture fx = new Fixture(folder.getRoot().toPath());
        byte[] v1 = "hello-v1".getBytes(StandardCharsets.UTF_8);
        fx.downloads.put("http://cdn/a.txt", v1);
        fx.remoteManifest = manifest(1, "a.txt", md5.of(v1), "http://cdn/a.txt");

        HotUpdateManager.UpdateResult check = fx.manager.check();
        assertTrue(check.hasUpdate);
        assertEquals(1, check.changes.size());
        assertEquals(0, check.fromVersion);
        assertEquals(1, check.toVersion);
        assertFalse(fx.manager.getExternalDir().resolve("a.txt").toFile().exists());

        HotUpdateManager.UpdateResult applied = fx.manager.update();
        assertTrue(applied.updated);
        assertNull(applied.error);
        assertEquals("hello-v1", new String(Files.readAllBytes(fx.manager.getExternalDir().resolve("a.txt")), StandardCharsets.UTF_8));
        assertEquals(1, fx.manager.getLocalManifest().version);

        byte[] v2 = "hello-v2".getBytes(StandardCharsets.UTF_8);
        fx.downloads.put("http://cdn/a.txt", v2);
        fx.remoteManifest = manifest(2, "a.txt", md5.of(v2), "http://cdn/a.txt");
        HotUpdateManager.UpdateResult second = fx.manager.update();
        assertTrue(second.updated);
        assertEquals("hello-v2", new String(Files.readAllBytes(fx.manager.getExternalDir().resolve("a.txt")), StandardCharsets.UTF_8));
        assertEquals(HotUpdateFileHandleResolver.getExternalDir(), fx.manager.getExternalDir().toString());
    }

    @Test
    public void checksumMismatchLeavesCurrentVersionIntact() throws Exception {
        Fixture fx = new Fixture(folder.getRoot().toPath());
        byte[] v1 = "stable".getBytes(StandardCharsets.UTF_8);
        fx.downloads.put("http://cdn/a.txt", v1);
        fx.remoteManifest = manifest(1, "a.txt", md5.of(v1), "http://cdn/a.txt");
        assertTrue(fx.manager.update().updated);

        fx.remoteManifest = manifest(2, "a.txt", md5.of("expected".getBytes(StandardCharsets.UTF_8)), "http://cdn/a.txt");
        HotUpdateManager.UpdateResult failed = fx.manager.update();
        assertFalse(failed.updated);
        assertNotNull(failed.error);
        assertTrue(failed.error.contains("Checksum mismatch"));
        assertEquals("stable", new String(Files.readAllBytes(fx.manager.getExternalDir().resolve("a.txt")), StandardCharsets.UTF_8));
        assertEquals(1, fx.manager.getLocalManifest().version);
    }

    @Test
    public void zipPatchAndRollback() throws Exception {
        Fixture fx = new Fixture(folder.getRoot().toPath());
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry("patched.txt"));
            zip.write("patched-content".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        byte[] patch = buffer.toByteArray();
        fx.downloads.put("http://cdn/patch.zip", patch);
        fx.remoteManifest = "{\"version\":2,\"patchUrl\":\"http://cdn/patch.zip\",\"patchMd5\":\"" + md5.of(patch) + "\"}";
        assertTrue(fx.manager.update().updated);
        assertEquals("patched-content",
                new String(Files.readAllBytes(fx.manager.getExternalDir().resolve("patched.txt")), StandardCharsets.UTF_8));

        assertTrue(fx.manager.rollback());
        assertNull(fx.manager.getLocalManifest());
        assertFalse(fx.manager.getExternalDir().resolve("patched.txt").toFile().exists());
    }

    @Test
    public void safeResolveBlocksTraversal() throws Exception {
        Path base = folder.getRoot().toPath();
        assertTrue(HotUpdateManager.safeResolve(base, "cocos/a.json").startsWith(base));
        try {
            HotUpdateManager.safeResolve(base, "../evil.txt");
            fail("expected traversal rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("escapes"));
        }
    }
}

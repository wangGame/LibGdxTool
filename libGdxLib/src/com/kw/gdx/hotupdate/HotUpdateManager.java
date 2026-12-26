package com.kw.gdx.hotupdate;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.utils.log.NLog;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 版本清单驱动的差量热更新：拉取远端 manifest → 计算差量 → 下载并校验 MD5 →
 * 写临时目录 → 原子切换 → 失败回滚。所有 IO 通过接口注入，便于单元测试。
 */
public class HotUpdateManager {
    public interface ManifestProvider {
        String fetch() throws Exception;
    }

    public interface Downloader {
        byte[] download(String url) throws Exception;
    }

    public interface Checksum {
        String of(byte[] data);
    }

    public interface PatchApplier {
        void apply(byte[] patchData, Path targetDir) throws Exception;
    }

    public static class AssetEntry {
        public String path = "";
        public String md5 = "";
        public long size;
        public String url = "";
    }

    public static class Manifest {
        public int version;
        public String patchUrl = "";
        public String patchMd5 = "";
        public final List<AssetEntry> assets = new ArrayList<AssetEntry>();

        public static Manifest parse(String json) {
            if (json == null || json.trim().length() == 0) {
                throw new IllegalArgumentException("Empty manifest");
            }
            JsonValue root = new JsonReader().parse(json);
            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException("Invalid manifest JSON");
            }
            Manifest manifest = new Manifest();
            manifest.version = root.getInt("version", 0);
            manifest.patchUrl = root.getString("patchUrl", "");
            manifest.patchMd5 = root.getString("patchMd5", "");
            JsonValue assets = root.get("assets");
            if (assets != null) {
                for (JsonValue item : assets) {
                    AssetEntry entry = new AssetEntry();
                    entry.path = item.getString("path", "").replace('\\', '/');
                    entry.md5 = item.getString("md5", "");
                    entry.size = item.getLong("size", 0L);
                    entry.url = item.getString("url", "");
                    if (entry.path.length() > 0) {
                        manifest.assets.add(entry);
                    }
                }
            }
            return manifest;
        }

        public String toJson() {
            JsonValue root = new JsonValue(JsonValue.ValueType.object);
            root.addChild("version", new JsonValue(version));
            if (patchUrl.length() > 0) {
                root.addChild("patchUrl", new JsonValue(patchUrl));
            }
            if (patchMd5.length() > 0) {
                root.addChild("patchMd5", new JsonValue(patchMd5));
            }
            JsonValue assetsNode = new JsonValue(JsonValue.ValueType.array);
            for (AssetEntry entry : assets) {
                JsonValue item = new JsonValue(JsonValue.ValueType.object);
                item.addChild("path", new JsonValue(entry.path));
                item.addChild("md5", new JsonValue(entry.md5));
                item.addChild("size", new JsonValue(entry.size));
                item.addChild("url", new JsonValue(entry.url));
                assetsNode.addChild(item);
            }
            root.addChild("assets", assetsNode);
            return root.toJson(JsonWriter.OutputType.json);
        }
    }

    public static class UpdateResult {
        public boolean hasUpdate;
        public boolean updated;
        public int fromVersion;
        public int toVersion;
        public final List<AssetEntry> changes = new ArrayList<AssetEntry>();
        public String error;
    }

    /** 默认下载器：支持 http/https/file URL。 */
    public static class UrlDownloader implements Downloader {
        @Override
        public byte[] download(String url) throws Exception {
            URLConnection connection = new URL(url).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(20_000);
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) != -1) {
                    out.write(buffer, 0, len);
                }
                return out.toByteArray();
            }
        }
    }

    /** 默认 MD5 校验。 */
    public static class Md5Checksum implements Checksum {
        @Override
        public String of(byte[] data) {
            try {
                MessageDigest digest = MessageDigest.getInstance("MD5");
                byte[] hash = digest.digest(data);
                StringBuilder sb = new StringBuilder(hash.length * 2);
                for (byte b : hash) {
                    sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                    sb.append(Character.forDigit(b & 0xF, 16));
                }
                return sb.toString();
            } catch (Exception e) {
                throw new IllegalStateException("MD5 unavailable", e);
            }
        }
    }

    /** Zip 差量包落地，带目录穿越防护。 */
    public static class ZipPatchApplier implements PatchApplier {
        @Override
        public void apply(byte[] patchData, Path targetDir) throws IOException {
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(patchData))) {
                ZipEntry entry;
                byte[] buffer = new byte[8192];
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) {
                        zis.closeEntry();
                        continue;
                    }
                    Path target = safeResolve(targetDir, entry.getName());
                    Files.createDirectories(target.getParent());
                    try (OutputStream out = Files.newOutputStream(target)) {
                        int len;
                        while ((len = zis.read(buffer)) != -1) {
                            out.write(buffer, 0, len);
                        }
                    }
                    zis.closeEntry();
                }
            }
        }
    }

    private static HotUpdateManager instance;

    public static HotUpdateManager getInstance() {
        if (instance == null) {
            instance = new HotUpdateManager(Paths.get("."));
        }
        return instance;
    }

    public static void setInstance(HotUpdateManager manager) {
        instance = manager;
    }

    private Path root;
    private Path externalDir;
    private Path tempDir;
    private Path backupDir;
    private Manifest localManifest;
    private Manifest pendingManifest;
    private List<AssetEntry> pendingChanges = Collections.emptyList();
    private ManifestProvider manifestProvider;
    private Downloader downloader = new UrlDownloader();
    private Checksum checksum = new Md5Checksum();
    private PatchApplier patchApplier = new ZipPatchApplier();

    public HotUpdateManager(Path root) {
        setRoot(root);
    }

    public void setRoot(Path root) {
        if (root == null) {
            throw new IllegalArgumentException("root must not be null");
        }
        this.root = root.toAbsolutePath().normalize();
        this.externalDir = this.root.resolve("hotupdate");
        this.tempDir = this.root.resolve("hotupdate_tmp");
        this.backupDir = this.root.resolve("hotupdate_backup");
        this.localManifest = readLocalManifest();
        HotUpdateFileHandleResolver.setExternalDir(this.externalDir.toString());
    }

    public void setManifestProvider(ManifestProvider manifestProvider) {
        this.manifestProvider = manifestProvider;
    }

    public void setDownloader(Downloader downloader) {
        this.downloader = downloader == null ? new UrlDownloader() : downloader;
    }

    public void setChecksum(Checksum checksum) {
        this.checksum = checksum == null ? new Md5Checksum() : checksum;
    }

    public void setPatchApplier(PatchApplier patchApplier) {
        this.patchApplier = patchApplier == null ? new ZipPatchApplier() : patchApplier;
    }

    public Path getExternalDir() {
        return externalDir;
    }

    public Manifest getLocalManifest() {
        return localManifest;
    }

    public List<AssetEntry> getPendingChanges() {
        return pendingChanges;
    }

    /** 只检查差异，不下载任何文件。 */
    public UpdateResult check() {
        UpdateResult result = new UpdateResult();
        result.fromVersion = localManifest == null ? 0 : localManifest.version;
        if (manifestProvider == null) {
            result.error = "ManifestProvider not configured";
            return result;
        }
        try {
            String remoteJson = manifestProvider.fetch();
            Manifest remote = Manifest.parse(remoteJson);
            pendingManifest = remote;
            result.toVersion = remote.version;
            Map<String, AssetEntry> localMap = new HashMap<String, AssetEntry>();
            if (localManifest != null) {
                for (AssetEntry entry : localManifest.assets) {
                    localMap.put(entry.path, entry);
                }
            }
            List<AssetEntry> changes = new ArrayList<AssetEntry>();
            if (remote.patchUrl != null && remote.patchUrl.length() > 0) {
                if (localManifest == null || !safeEquals(localManifest.patchMd5, remote.patchMd5)) {
                    AssetEntry patch = new AssetEntry();
                    patch.path = "__patch__.zip";
                    patch.md5 = remote.patchMd5;
                    patch.url = remote.patchUrl;
                    changes.add(patch);
                }
            } else {
                for (AssetEntry entry : remote.assets) {
                    AssetEntry old = localMap.get(entry.path);
                    if (old == null || !safeEquals(old.md5, entry.md5) || old.size != entry.size) {
                        changes.add(entry);
                    }
                }
            }
            pendingChanges = Collections.unmodifiableList(changes);
            result.changes.addAll(changes);
            result.hasUpdate = !changes.isEmpty() || result.fromVersion != result.toVersion;
            return result;
        } catch (Exception e) {
            result.error = e.getMessage();
            return result;
        }
    }

    /** 差量下载、校验并原子落地；失败时回滚到更新前状态。 */
    public UpdateResult update() {
        UpdateResult result = check();
        if (result.error != null || !result.hasUpdate) {
            return result;
        }
        Manifest remote = pendingManifest;
        boolean swapped = false;
        try {
            Files.createDirectories(tempDir);
            if (remote.patchUrl != null && remote.patchUrl.length() > 0) {
                byte[] patch = downloader.download(remote.patchUrl);
                verify("__patch__.zip", patch, remote.patchMd5);
                patchApplier.apply(patch, tempDir);
            } else {
                for (AssetEntry entry : pendingChanges) {
                    byte[] data = downloader.download(entry.url);
                    verify(entry.path, data, entry.md5);
                    Path target = safeResolve(tempDir, entry.path);
                    Files.createDirectories(target.getParent());
                    Files.write(target, data);
                }
            }
            Files.write(tempDir.resolve("manifest.json"), remote.toJson().getBytes(StandardCharsets.UTF_8));
            swapDirs();
            swapped = true;
            localManifest = remote;
            HotUpdateFileHandleResolver.setExternalDir(externalDir.toString());
            result.updated = true;
            NLog.i("HotUpdate applied to version %s (%s files)", remote.version, pendingChanges.size());
        } catch (Exception e) {
            result.error = e.getMessage();
            if (swapped) {
                rollback();
            } else {
                try {
                    deleteRecursively(tempDir);
                } catch (IOException cleanupError) {
                    NLog.e("HotUpdate cleanup failed: %s", cleanupError.getMessage());
                }
            }
        }
        return result;
    }

    /** 回退到上一次成功更新的备份目录。 */
    public boolean rollback() {
        if (!Files.exists(backupDir)) {
            return false;
        }
        try {
            deleteRecursively(externalDir);
            Files.move(backupDir, externalDir, StandardCopyOption.REPLACE_EXISTING);
            localManifest = readLocalManifest();
            HotUpdateFileHandleResolver.setExternalDir(externalDir.toString());
            return true;
        } catch (IOException e) {
            NLog.e("HotUpdate rollback failed: %s", e.getMessage());
            return false;
        }
    }

    private void swapDirs() throws IOException {
        if (Files.exists(backupDir)) {
            deleteRecursively(backupDir);
        }
        if (Files.exists(externalDir)) {
            Files.move(externalDir, backupDir, StandardCopyOption.REPLACE_EXISTING);
        } else {
            Files.createDirectories(backupDir);
        }
        try {
            Files.move(tempDir, externalDir, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            if (Files.exists(backupDir)) {
                Files.move(backupDir, externalDir, StandardCopyOption.REPLACE_EXISTING);
            }
            throw e;
        }
    }

    private Manifest readLocalManifest() {
        Path file = externalDir.resolve("manifest.json");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Manifest.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (Exception e) {
            NLog.e("Invalid local hot-update manifest: %s", e.getMessage());
            return null;
        }
    }

    private void verify(String path, byte[] data, String expectedMd5) throws IOException {
        if (expectedMd5 == null || expectedMd5.length() == 0) {
            return;
        }
        String actual = checksum.of(data);
        if (!safeEquals(actual, expectedMd5)) {
            throw new IOException("Checksum mismatch for " + path + ": expected " + expectedMd5 + ", got " + actual);
        }
    }

    private static boolean safeEquals(String a, String b) {
        return a != null && a.equalsIgnoreCase(b);
    }

    public static Path safeResolve(Path base, String relative) {
        if (relative == null || relative.length() == 0 || relative.startsWith("/") || relative.contains(":")) {
            throw new IllegalArgumentException("Illegal relative path: " + relative);
        }
        Path normalizedBase = base.toAbsolutePath().normalize();
        Path target = normalizedBase.resolve(relative.replace('\\', '/')).normalize();
        if (!target.startsWith(normalizedBase)) {
            throw new IllegalArgumentException("Path escapes base directory: " + relative);
        }
        return target;
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        Files.walkFileTree(path, new java.nio.file.SimpleFileVisitor<Path>() {
            @Override
            public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs)
                    throws IOException {
                Files.deleteIfExists(file);
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) {
                    throw exc;
                }
                Files.deleteIfExists(dir);
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
    }
}

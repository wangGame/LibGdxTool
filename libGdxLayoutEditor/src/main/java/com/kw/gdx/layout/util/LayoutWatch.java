package com.kw.gdx.layout.util;

import com.kw.gdx.layout.core.LayoutFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.LinkedHashMap;
import java.util.Map;

/** 在 EDT 取不可变输入，文件比较由后台线程完成。 */
public final class LayoutWatch {
    public enum Kind { LAYOUT, RESOURCE, MISSING, UNREADABLE }

    public static final class Change {
        public final Kind kind;
        public final Path path;
        public final long stamp;

        Change(Kind kind, Path path) {
            this.kind = kind;
            this.path = path;
            stamp = stamp(path);
        }

        public boolean same(Change other) {
            return other != null && kind == other.kind && path.equals(other.path) && stamp == other.stamp;
        }

        public boolean stillCurrent() {
            return stamp == stamp(path);
        }

        public String label() {
            switch (kind) {
                case LAYOUT: return "布局已更新";
                case RESOURCE: return "资源已更新";
                case MISSING: return "文件已删除";
                default: return "读取失败";
            }
        }

        public boolean reloadable() {
            return (kind == Kind.LAYOUT || kind == Kind.RESOURCE) && stamp != -1;
        }
    }

    public static long stamp(Path path) {
        try {
            BasicFileAttributes a = Files.readAttributes(path, BasicFileAttributes.class);
            return a.isRegularFile() ? a.lastModifiedTime().toMillis() * 31 + a.size() : -1;
        } catch (IOException | SecurityException ex) {
            return -1;
        }
    }

    private final LayoutFile.DiskVersion version;
    private final Map<Path, Long> assets;

    public LayoutWatch(LayoutFile file, Map<Path, Long> assets) {
        version = file.diskVersion();
        this.assets = new LinkedHashMap<>(assets);
    }

    public boolean current(LayoutFile file) {
        return version.current(file);
    }

    public Change check() {
        if (version.path == null) return null;
        try {
            if (version.changed())
                return new Change(Files.notExists(version.path) ? Kind.MISSING : Kind.LAYOUT, version.path);
        } catch (IOException | SecurityException e) {
            return new Change(Kind.UNREADABLE, version.path);
        }
        for (Map.Entry<Path, Long> entry : assets.entrySet()) {
            if (stamp(entry.getKey()) != entry.getValue()) return new Change(Kind.RESOURCE, entry.getKey());
        }
        return null;
    }
}

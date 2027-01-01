package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.LayoutDocument;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Keep paths in the live document relative to the initial resource base, including after Save As.
 */
public final class LayoutFile {
    private final LayoutDocument doc;
    private Path base;
    public Path path;
    private byte[] last;
    private boolean rootedOnDisk;

    public LayoutFile(LayoutDocument doc, Path base) {
        this.doc = doc;
        this.base = base.toAbsolutePath().normalize();
        path = doc.file;
        last = doc.source;
        rootedOnDisk = "assets".equals(doc.json.getString("ResourceRoot", ""));
    }

    public boolean externalChange() throws IOException {
        return diskVersion().changed();
    }

    /** 在编辑线程冻结路径和最近保存的字节，后台检测期间另存为或切换标签不会混用版本。 */
    public DiskVersion diskVersion() {
        return new DiskVersion(path, last);
    }

    /** 路径迁移只更新磁盘基线，画布上的其他未保存修改仍由历史栈管理。 */
    public void acceptRewrite(byte[] before, byte[] after) {
        if (Arrays.equals(last, before)) doc.source = last = after;
    }

    public void relocate(Path nextFile, Path nextBase) {
        path = nextFile;
        doc.file = nextFile;
        base = nextBase;
    }

    public static final class DiskVersion {
        public final Path path;
        private final byte[] saved;

        private DiskVersion(Path path, byte[] saved) {
            this.path = path;
            this.saved = saved;
        }

        public boolean current(LayoutFile file) {
            return java.util.Objects.equals(path, file.path) && saved == file.last;
        }

        public boolean changed() throws IOException {
            return path != null && (!Files.isRegularFile(path) || !Arrays.equals(saved, Files.readAllBytes(path)));
        }
    }

    public void move(Path target, boolean dirty) throws IOException {
        Path source = path;
        Path out = target.toAbsolutePath().normalize();
        if (source == null || externalChange())
            throw new IOException("源文件已在外部更改，请重新打开");
        if (Files.exists(out, LinkOption.NOFOLLOW_LINKS))
            throw new FileAlreadyExistsException(out.toString());
        Path sourceRoot = saveRoot(source);
        if (!dirty && rootedOnDisk && sourceRoot != null && sourceRoot.equals(saveRoot(out))) {
            Files.move(source, out);
        } else {
            // Publish the validated copy before removing the original. Do not overwrite concurrent changes.
            LayoutFile copy = new LayoutFile(doc, base);
            copy.save(out, false);
            if (externalChange()) throw new IOException("源文件已变化，已保留两份布局");
            Files.delete(source);
            last = copy.last;
            rootedOnDisk = copy.rootedOnDisk;
        }
        path = out;
    }

    private Path saveRoot(Path out) {
        if (!out.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")) return null;
        Path assets = LayoutDocument.assetRoot(out.getParent());
        if (assets != null) return assets;
        // 独立资源工程中，保留原有根路径标记。另存到工程外时仍按目标目录重算相对路径。
        return rootedOnDisk && out.startsWith(base) ? base : null;
    }

    private String relative(Path directory, String value, boolean rooted) {
        if (value.isEmpty()) return value;
        Path relative = directory.relativize(base.resolve(value.replace('\\', '/')).normalize());
        if ((rooted || directory.equals(LayoutDocument.assetRoot(directory))) && relative.startsWith(".."))
            throw new IllegalArgumentException("资源位于 assets 目录之外    " + value);
        return relative.toString().replace('\\', '/');
    }

    public byte[] encode(Path directory) {
        return encode(directory, false);
    }

    private byte[] encode(Path directory, boolean rooted) {
        JsonValue copy = new JsonReader().parse(doc.json.toJson(OutputType.json));
        copy.remove("ResourceRoot");
        if (rooted) copy.addChild("ResourceRoot", new JsonValue("assets"));
        JsonValue content = copy.get("Content").get("Content");
        Map<String, String> current = new LinkedHashMap<>();
        LayoutDocument.resourcePaths(content.get("ObjectData"), item -> {
            String path = item.asString().replace('\\', '/');
            item.set(current.computeIfAbsent(path, key -> relative(directory, key, rooted)));
        });
        // 保留无法从节点推导的手工依赖。已换图或删除的节点由当前引用重新生成。
        Set<String> names = new LinkedHashSet<>();
        JsonValue old = content.remove("UsedResources");
        if (old != null) for (JsonValue item : old) {
            String path = item.asString().replace('\\', '/');
            if (path.isEmpty()) continue;
            if (current.containsKey(path)) names.add(current.get(path));
            else if (!doc.originalResources.contains(path)) names.add(relative(directory, path, rooted));
        }
        names.addAll(current.values());
        JsonValue used = new JsonValue(JsonValue.ValueType.array);
        for (String name : names) used.addChild(new JsonValue(name));
        content.addChild("UsedResources", used);
        return (copy.prettyPrint(OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    public void save(Path target, boolean replace) throws IOException {
        Path out = target.toAbsolutePath().normalize();
        Path dir = out.getParent();
        Path assets = saveRoot(out);
        byte[] bytes = assets == null ? encode(dir) : encode(assets, true);
        Path tmp = Files.createTempFile(dir, ".layout-", ".tmp");
        try {
            Files.write(tmp, bytes);
            LayoutDocument.read(tmp);
            if (!replace) Files.move(tmp, out);
            else {
                try {
                    Files.move(tmp, out, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            path = out;
            last = bytes;
            rootedOnDisk = assets != null;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}

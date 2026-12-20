package com.kw.gdx.layout.util;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.util.RecentProjects;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** 同一草稿写入期间独占旁边的锁文件。进程异常退出后系统会释放锁。 */
public final class RecoveryDraft implements AutoCloseable {
    public static final Path FOLDER = RecentProjects.defaultStore().resolveSibling("recovery");
    public final Path path;
    private FileChannel owner;
    private String label;
    private long time;

    public RecoveryDraft(Path directory) {
        path = directory.resolve(UUID.randomUUID() + ".draft");
    }

    private RecoveryDraft(Path path, long time) {
        this.path = path;
        this.time = time;
    }

    public static List<RecoveryDraft> available(Path directory) throws IOException {
        List<RecoveryDraft> drafts = new ArrayList<>();
        if (!Files.isDirectory(directory)) return drafts;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.draft")) {
            for (Path file : files) {
                if (!Files.isRegularFile(file)) continue;
                try (RecoveryDraft draft = new RecoveryDraft(file, Files.getLastModifiedTime(file).toMillis())) {
                    if (!draft.claim()) continue;
                    try (BufferedReader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        draft.label = new JsonReader().parse(in.readLine()).getString("name");
                    } catch (RuntimeException | IOException invalid) {
                        draft.label = "无法读取    " + file.getFileName();
                    }
                    drafts.add(draft);
                } catch (NoSuchFileException ignored) {
                    // 另一个编辑器刚刚保存并清理了草稿。
                }
            }
        }
        drafts.sort(Comparator.comparingLong((RecoveryDraft d) -> d.time).reversed());
        return drafts;
    }

    public String toString() {
        return DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
                .format(java.time.Instant.ofEpochMilli(time)) + "    " + label;
    }

    public boolean claim() throws IOException {
        if (owner != null) return true;
        Files.createDirectories(path.getParent());
        FileChannel channel = FileChannel.open(lockPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            if (channel.tryLock() == null) return false;
            owner = channel;
            return true;
        } catch (OverlappingFileLockException busy) {
            return false;
        } finally {
            if (owner == null) channel.close();
        }
    }

    private Path lockPath() { return path.resolveSibling(path.getFileName() + ".lock"); }

    public static final class Snapshot {
        public final String header, json;
        public final Path root, base;
        public final String name;

        public Snapshot(Path root, Path base, String name, LayoutDocument doc) {
            this.root = root;
            this.base = base;
            this.name = name;
            JsonValue meta = new JsonValue(JsonValue.ValueType.object);
            meta.addChild("root", new JsonValue(root.toString()));
            meta.addChild("base", new JsonValue(base.toString()));
            meta.addChild("name", new JsonValue(name));
            header = meta.toJson(OutputType.json);
            // 保留原始路径基准及未知扩展字段，避免另存为后重新解释相对路径。
            JsonValue resources = new JsonValue(JsonValue.ValueType.array);
            for (String path : doc.originalResources) resources.addChild(new JsonValue(path));
            json = "{\"originalResources\":" + resources.toJson(OutputType.json)
                    + ",\"document\":" + doc.json.toJson(OutputType.json) + "}";
        }

        private Snapshot(String header, String json) {
            this.header = header;
            this.json = json;
            JsonValue meta = new JsonReader().parse(header);
            root = Paths.get(meta.getString("root"));
            base = Paths.get(meta.getString("base"));
            name = meta.getString("name");
        }

        public LayoutDocument document() {
            JsonValue data = new JsonReader().parse(json);
            LayoutDocument doc = new LayoutDocument(null, data.remove("document"));
            doc.originalResources.clear();
            for (JsonValue item : data.get("originalResources")) doc.originalResources.add(item.asString());
            return doc;
        }
    }

    public void write(Snapshot snapshot) throws IOException {
        if (!claim()) throw new IOException("草稿正在其他窗口中使用");
        Path temp = Files.createTempFile(path.getParent(), ".saving-", ".tmp");
        try {
            try (BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                out.write(snapshot.header);
                out.newLine();
                out.write(snapshot.json);
            }
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Snapshot read() throws IOException {
        try (BufferedReader in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return new Snapshot(in.readLine(), in.readLine());
        }
    }

    public void delete() throws IOException {
        if (!claim()) throw new IOException("草稿正在其他窗口中使用");
        try {
            Files.deleteIfExists(path);
        } finally {
            close();
        }
        Files.deleteIfExists(lockPath());
    }

    public void close() throws IOException {
        if (owner != null) owner.close();
        owner = null;
    }
}

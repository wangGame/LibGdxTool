package com.kw.gdx.layout.util;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** 只写入用户配置目录，避免项目布局、导出和版本控制收录编辑器状态。 */
public final class EditorSettings {
    private EditorSettings() {}

    public static Path file(Path root, String name) {
        Path folder = RecentProjects.defaultStore().resolveSibling("projects");
        String key = root.toAbsolutePath().normalize().toString();
        return folder.resolve(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString()).resolve(name + ".json");
    }

    public static JsonValue read(Path path) {
        try {
            JsonValue data = new JsonReader().parse(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
            if (data != null && data.isObject()) return data;
        } catch (IOException | RuntimeException ignored) { }
        return new JsonValue(JsonValue.ValueType.object);
    }

    public static void write(Path path, JsonValue value) throws IOException {
        byte[] bytes = value.toJson(JsonWriter.OutputType.json).getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), ".state-", ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}

package com.kw.gdx.save;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.utils.log.NLog;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 统一存档管理：JSON 序列化、版本迁移、自动保存节流、快照导入导出与云同步接口。
 * 底层存储通过 {@link SaveStorage} 注入，默认使用 libGDX Preferences。
 */
public abstract class SaveManager {
    private static final String VERSION_KEY = "__schema_version__";
    private static final String BACKUP_PREFIX = "__backup_v";

    public abstract void save(String key, int value);

    /** 版本迁移：targetVersion 表示从 targetVersion-1 升级到 targetVersion。 */
    public interface Migration {
        void migrate(SaveStorage storage, Json json);
    }

    /** 云同步钩子，由业务侧接入具体后端。 */
    public interface CloudSync {
        boolean upload(String snapshot);

        String download();
    }

    private static final class PendingAutoSave {
        final long lastTime;
        Object data;
        boolean dirty;

        PendingAutoSave(long lastTime, Object data) {
            this.lastTime = lastTime;
            this.data = data;
        }
    }

    private final int currentVersion;
    private final Json json = new Json();
    private final Map<Integer, Migration> migrations = new TreeMap<Integer, Migration>();
    private final Map<String, PendingAutoSave> pending = new LinkedHashMap<String, PendingAutoSave>();
    private SaveStorage storage;
    private CloudSync cloudSync;
    private long autoSaveIntervalMillis = 1000L;
    private boolean strictMigration;

    public SaveManager() {
        this(1, null);
    }

    public SaveManager(int currentVersion) {
        this(currentVersion, null);
    }

    public SaveManager(SaveStorage storage) {
        this(1, storage);
    }

    public SaveManager(int currentVersion, SaveStorage storage) {
        this.currentVersion = Math.max(0, currentVersion);
        this.storage = storage;
    }

    public Json getJson() {
        return json;
    }

    public SaveStorage getStorage() {
        if (storage == null) {
            storage = SaveStorage.preferences("kwgdx-save");
        }
        return storage;
    }

    public void registerMigration(int targetVersion, Migration migration) {
        if (targetVersion > 0 && migration != null) {
            migrations.put(targetVersion, migration);
        }
    }

    public void setStrictMigration(boolean strictMigration) {
        this.strictMigration = strictMigration;
    }

    public void setCloudSync(CloudSync cloudSync) {
        this.cloudSync = cloudSync;
    }

    public void setAutoSaveInterval(long intervalMillis) {
        this.autoSaveIntervalMillis = Math.max(0L, intervalMillis);
    }

    public boolean save(String key, Object data) {
        if (key == null) {
            return false;
        }
        try {
            getStorage().put(key, json.toJson(data));
            getStorage().flush();
            return true;
        } catch (Exception e) {
            NLog.e("SaveManager.save failed [%s]: %s", key, e.getMessage());
            return false;
        }
    }

    public <T> T load(String key, Class<T> type) {
        if (key == null || type == null) {
            return null;
        }
        String raw = getStorage().get(key);
        if (raw == null || raw.length() == 0) {
            return null;
        }
        try {
            return json.fromJson(type, raw);
        } catch (Exception e) {
            NLog.e("SaveManager.load failed [%s]: %s", key, e.getMessage());
            return null;
        }
    }

    public boolean contains(String key) {
        return getStorage().contains(key);
    }

    public void remove(String key) {
        getStorage().remove(key);
        getStorage().flush();
        pending.remove(key);
    }

    public static String slotKey(int slot) {
        return "slot_" + slot;
    }

    public boolean saveSlot(int slot, Object data) {
        return save(slotKey(slot), data);
    }

    public <T> T loadSlot(int slot, Class<T> type) {
        return load(slotKey(slot), type);
    }

    public void removeSlot(int slot) {
        remove(slotKey(slot));
    }

    /** 节流自动保存：interval 内仅缓存最新数据，由 flushAutoSave() 或 pause/dispose 落盘。 */
    public boolean autoSave(String key, Object data) {
        if (key == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        PendingAutoSave existing = pending.get(key);
        if (existing != null && now - existing.lastTime < autoSaveIntervalMillis) {
            existing.data = data;
            existing.dirty = true;
            return false;
        }
        Object payload = existing != null && existing.dirty ? existing.data : data;
        boolean ok = save(key, payload);
        pending.put(key, new PendingAutoSave(now, null));
        return ok;
    }

    public void flushAutoSave() {
        if (pending.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<String, PendingAutoSave> entry : pending.entrySet()) {
            PendingAutoSave state = entry.getValue();
            if (state.dirty) {
                save(entry.getKey(), state.data);
                state.data = null;
                state.dirty = false;
                state = new PendingAutoSave(now, null);
                entry.setValue(state);
            }
        }
    }

    public void clearPendingAutoSave() {
        pending.clear();
    }

    public int getSchemaVersion() {
        String raw = getStorage().get(VERSION_KEY);
        if (raw == null || raw.length() == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 执行版本迁移；迁移前自动备份快照，失败时回滚。 */
    public void ensureMigrated() {
        int from = getSchemaVersion();
        if (from == currentVersion) {
            return;
        }
        if (from > currentVersion) {
            throw new IllegalStateException("Save schema version " + from + " is newer than " + currentVersion);
        }
        String backup = exportSnapshot();
        getStorage().put(BACKUP_PREFIX + from, backup);
        try {
            for (int target = from + 1; target <= currentVersion; target++) {
                Migration migration = migrations.get(target);
                if (migration != null) {
                    migration.migrate(getStorage(), json);
                } else if (strictMigration) {
                    throw new IllegalStateException("Missing migration to schema version " + target);
                }
            }
            getStorage().put(VERSION_KEY, String.valueOf(currentVersion));
            getStorage().flush();
        } catch (RuntimeException e) {
            importSnapshot(backup, true);
            throw e;
        }
    }

    /** 导出全部键值对的 JSON 快照（不含内部 Pending 状态）。 */
    public String exportSnapshot() {
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        for (Map.Entry<String, String> entry : getStorage().entries().entrySet()) {
            root.addChild(entry.getKey(), new JsonValue(entry.getValue() == null ? "" : entry.getValue()));
        }
        return root.toJson(JsonWriter.OutputType.json);
    }

    /** 导入快照；overwrite=false 时仅补全缺失键。 */
    public boolean importSnapshot(String snapshot, boolean overwrite) {
        if (snapshot == null || snapshot.length() == 0) {
            return false;
        }
        try {
            JsonValue root = new JsonReader().parse(snapshot);
            if (root == null || !root.isObject()) {
                return false;
            }
            for (JsonValue child : root) {
                if (child.name == null) {
                    continue;
                }
                if (!overwrite && getStorage().contains(child.name)) {
                    continue;
                }
                getStorage().put(child.name, child.asString());
            }
            getStorage().flush();
            return true;
        } catch (Exception e) {
            NLog.e("SaveManager.importSnapshot failed: %s", e.getMessage());
            return false;
        }
    }

    public boolean upload() {
        return cloudSync != null && cloudSync.upload(exportSnapshot());
    }

    public boolean downloadAndMerge(boolean overwrite) {
        if (cloudSync == null) {
            return false;
        }
        String snapshot = cloudSync.download();
        return importSnapshot(snapshot, overwrite);
    }

    public void clearAll() {
        getStorage().clear();
        pending.clear();
    }

    /** 游戏 pause/dispose 时调用，确保节流中的自动保存落盘。 */
    public void close() {
        flushAutoSave();
        getStorage().flush();
    }
}

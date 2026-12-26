package com.kw.gdx.save;

import com.badlogic.gdx.utils.Json;
import org.junit.Test;

import static org.junit.Assert.*;

public class SaveManagerTest {
    public static class PlayerSave {
        public String name;
        public int level;
        public float hp;

        public PlayerSave() {
        }

        PlayerSave(String name, int level, float hp) {
            this.name = name;
            this.level = level;
            this.hp = hp;
        }
    }

    @Test
    public void saveLoadAndSlots() {
        SaveManager manager = new SaveManager(SaveStorage.inMemory());
        PlayerSave save = new PlayerSave("alice", 7, 88.5f);
        assertTrue(manager.save("player", save));
        PlayerSave loaded = manager.load("player", PlayerSave.class);
        assertNotNull(loaded);
        assertEquals("alice", loaded.name);
        assertEquals(7, loaded.level);
        assertEquals(88.5f, loaded.hp, 0.001f);

        assertTrue(manager.saveSlot(3, save));
        assertEquals(7, manager.loadSlot(3, PlayerSave.class).level);
        manager.removeSlot(3);
        assertNull(manager.loadSlot(3, PlayerSave.class));
    }

    @Test
    public void autoSaveThrottlesAndFlushesLatest() {
        SaveStorage storage = SaveStorage.inMemory();
        SaveManager manager = new SaveManager(storage);
        manager.setAutoSaveInterval(60_000L);

        assertTrue(manager.autoSave("progress", new PlayerSave("a", 1, 1f)));
        assertEquals("a", manager.load("progress", PlayerSave.class).name);
        assertFalse(manager.autoSave("progress", new PlayerSave("b", 2, 2f)));
        assertEquals("a", manager.load("progress", PlayerSave.class).name);

        manager.flushAutoSave();
        assertEquals("b", manager.load("progress", PlayerSave.class).name);
    }

    @Test
    public void migrationUpgradesAndBacksUp() {
        SaveStorage storage = SaveStorage.inMemory();
        storage.put("__schema_version__", "1");
        storage.put("slot_0", "{\"name\":\"bob\",\"level\":2}");
        SaveManager manager = new SaveManager(2, storage);
        manager.registerMigration(2, new SaveManager.Migration() {
            @Override
            public void migrate(SaveStorage storage, Json json) {
                PlayerSave old = json.fromJson(PlayerSave.class, storage.get("slot_0"));
                old.level += 10;
                storage.put("slot_0", json.toJson(old));
            }
        });
        manager.ensureMigrated();
        assertEquals(2, manager.getSchemaVersion());
        assertEquals(12, manager.loadSlot(0, PlayerSave.class).level);
        assertTrue(storage.contains("__backup_v1"));
    }

    @Test
    public void migrationRollbackOnFailure() {
        SaveStorage storage = SaveStorage.inMemory();
        storage.put("__schema_version__", "1");
        storage.put("score", "100");
        SaveManager manager = new SaveManager(2, storage);
        manager.registerMigration(2, new SaveManager.Migration() {
            @Override
            public void migrate(SaveStorage storage, Json json) {
                storage.put("score", "999");
                throw new IllegalStateException("migration failed");
            }
        });
        try {
            manager.ensureMigrated();
            fail("expected migration failure");
        } catch (IllegalStateException expected) {
            assertEquals("migration failed", expected.getMessage());
        }
        assertEquals(1, manager.getSchemaVersion());
        assertEquals("100", storage.get("score"));
    }

    @Test
    public void snapshotAndCloudSync() {
        final SaveStorage storage = SaveStorage.inMemory();
        SaveManager manager = new SaveManager(storage);
        manager.save("a", new PlayerSave("x", 1, 10f));
        String snapshot = manager.exportSnapshot();
        manager.clearAll();
        assertFalse(manager.contains("a"));
        assertTrue(manager.importSnapshot(snapshot, false));
        assertEquals("x", manager.load("a", PlayerSave.class).name);

        final String[] cloud = new String[1];
        manager.setCloudSync(new SaveManager.CloudSync() {
            @Override
            public boolean upload(String snapshot) {
                cloud[0] = snapshot;
                return true;
            }

            @Override
            public String download() {
                return cloud[0];
            }
        });
        assertTrue(manager.upload());
        manager.clearAll();
        assertTrue(manager.downloadAndMerge(false));
        assertEquals(1, manager.load("a", PlayerSave.class).level);
    }
}

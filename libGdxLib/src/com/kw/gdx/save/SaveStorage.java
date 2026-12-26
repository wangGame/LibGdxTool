package com.kw.gdx.save;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 存档底层存储抽象，默认基于 libGDX Preferences，测试可注入内存实现。 */
public interface SaveStorage {
    String get(String key);

    void put(String key, String value);

    boolean contains(String key);

    void remove(String key);

    void flush();

    void clear();

    /** 返回全部键值对的快照。 */
    Map<String, String> entries();

    static SaveStorage preferences(String name) {
        return new PreferencesStorage(name);
    }

    static SaveStorage inMemory() {
        return new InMemoryStorage();
    }

    class PreferencesStorage implements SaveStorage {
        private final Preferences preferences;

        public PreferencesStorage(String name) {
            if (Gdx.app == null) {
                throw new IllegalStateException("Gdx.app is not initialized; use SaveStorage.inMemory() instead");
            }
            this.preferences = Gdx.app.getPreferences(name == null ? "kwgdx-save" : name);
        }

        @Override
        public String get(String key) {
            return preferences.getString(key, null);
        }

        @Override
        public void put(String key, String value) {
            if (key != null) {
                preferences.putString(key, value == null ? "" : value);
            }
        }

        @Override
        public boolean contains(String key) {
            return key != null && preferences.contains(key);
        }

        @Override
        public void remove(String key) {
            if (key != null) {
                preferences.remove(key);
            }
        }

        @Override
        public void flush() {
            preferences.flush();
        }

        @Override
        public void clear() {
            preferences.clear();
            preferences.flush();
        }

        @Override
        public Map<String, String> entries() {
            Map<String, String> copy = new LinkedHashMap<String, String>();
            for (Map.Entry<String, ?> entry : preferences.get().entrySet()) {
                copy.put(entry.getKey(), String.valueOf(entry.getValue()));
            }
            return copy;
        }
    }

    class InMemoryStorage implements SaveStorage {
        private final Map<String, String> values = new LinkedHashMap<String, String>();

        @Override
        public synchronized String get(String key) {
            return values.get(key);
        }

        @Override
        public synchronized void put(String key, String value) {
            if (key != null) {
                values.put(key, value == null ? "" : value);
            }
        }

        @Override
        public synchronized boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public synchronized void remove(String key) {
            values.remove(key);
        }

        @Override
        public synchronized void flush() {
            // no-op
        }

        @Override
        public synchronized void clear() {
            values.clear();
        }

        @Override
        public synchronized Map<String, String> entries() {
            return Collections.unmodifiableMap(new LinkedHashMap<String, String>(values));
        }
    }
}

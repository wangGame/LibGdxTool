package com.kw.gdx.config;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.abtest.ABTest;
import com.kw.gdx.constant.Constant;
import com.kw.gdx.utils.log.NLog;

import java.util.ArrayList;
import java.util.List;

/**
 * JSON 配置驱动：以 @GameInfo 注解为基线，运行时用 config/game.json 与远程配置覆盖。
 * 支持点路径读取、配置合并、画质档位、ABTest 版本与变更监听。
 */
public class GameConfig {
    public enum Quality { LOW, MEDIUM, HIGH }

    public static class QualityProfile {
        public final Quality quality;
        public final float textureScale;
        public final int maxSoundVoices;
        public final boolean particlesEnabled;
        public final boolean shadowsEnabled;
        public final int targetFps;

        QualityProfile(Quality quality, float textureScale, int maxSoundVoices,
                       boolean particlesEnabled, boolean shadowsEnabled, int targetFps) {
            this.quality = quality;
            this.textureScale = textureScale;
            this.maxSoundVoices = maxSoundVoices;
            this.particlesEnabled = particlesEnabled;
            this.shadowsEnabled = shadowsEnabled;
            this.targetFps = targetFps;
        }
    }

    public interface ConfigChangeListener {
        void onChange(GameConfig config);
    }

    private static GameConfig instance;

    public static GameConfig getInstance() {
        if (instance == null) {
            instance = new GameConfig();
        }
        return instance;
    }

    public static void setInstance(GameConfig config) {
        instance = config;
    }

    private JsonValue root = new JsonReader().parse("{}");
    private final List<ConfigChangeListener> listeners = new ArrayList<ConfigChangeListener>();

    public void addChangeListener(ConfigChangeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeChangeListener(ConfigChangeListener listener) {
        listeners.remove(listener);
    }

    private void notifyChange() {
        for (ConfigChangeListener listener : new ArrayList<ConfigChangeListener>(listeners)) {
            listener.onChange(this);
        }
    }

    /** 先读热更目录(local)，再读包内(internal)；可选文件不存在时静默返回 false。 */
    public boolean load(String path) {
        return load(path, false);
    }

    public boolean load(String path, boolean required) {
        if (Gdx.files == null || path == null) {
            return false;
        }
        FileHandle handle = Gdx.files.local(path);
        if (!handle.exists()) {
            handle = Gdx.files.internal(path);
        }
        if (!handle.exists()) {
            if (required) {
                throw new IllegalStateException("Config file not found: " + path);
            }
            return false;
        }
        loadFromString(handle.readString("UTF-8"));
        return true;
    }

    public boolean save(String path) {
        if (Gdx.files == null || path == null) {
            return false;
        }
        Gdx.files.local(path).writeString(root.toJson(JsonWriter.OutputType.json), false);
        return true;
    }

    public void loadFromString(String json) {
        if (json == null || json.trim().length() == 0) {
            return;
        }
        JsonValue parsed = new JsonReader().parse(json);
        if (parsed == null || !parsed.isObject()) {
            return;
        }
        mergeInto(root, parsed);
    }

    /** 用远程/热更配置覆盖当前配置，仅覆盖出现的键。 */
    public void merge(String json) {
        loadFromString(json);
        notifyChange();
    }

    public void set(String dottedKey, Object value) {
        if (dottedKey == null || dottedKey.length() == 0) {
            return;
        }
        String[] parts = dottedKey.split("\\.");
        JsonValue node = root;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonValue child = node.get(parts[i]);
            if (child == null || !child.isObject()) {
                node.remove(parts[i]);
                child = new JsonValue(JsonValue.ValueType.object);
                node.addChild(parts[i], child);
            }
            node = child;
        }
        String leaf = parts[parts.length - 1];
        node.remove(leaf);
        if (value instanceof JsonValue) {
            node.addChild(leaf, (JsonValue) value);
        } else if (value instanceof Boolean) {
            node.addChild(leaf, new JsonValue((Boolean) value));
        } else if (value instanceof Number) {
            node.addChild(leaf, new JsonValue(((Number) value).doubleValue()));
        } else {
            node.addChild(leaf, new JsonValue(value == null ? "" : String.valueOf(value)));
        }
        notifyChange();
    }

    public JsonValue getJsonValue(String dottedKey) {
        if (dottedKey == null || dottedKey.length() == 0) {
            return null;
        }
        String[] parts = dottedKey.split("\\.");
        JsonValue node = root;
        for (String part : parts) {
            if (node == null || !node.isObject()) {
                return null;
            }
            node = node.get(part);
        }
        return node;
    }

    public String getString(String key, String defaultValue) {
        JsonValue value = getJsonValue(key);
        return value != null && value.isValue() && !value.isNull() ? value.asString() : defaultValue;
    }

    public int getInt(String key, int defaultValue) {
        JsonValue value = getJsonValue(key);
        return value != null && value.isNumber() ? value.asInt() : defaultValue;
    }

    public float getFloat(String key, float defaultValue) {
        JsonValue value = getJsonValue(key);
        return value != null && value.isNumber() ? value.asFloat() : defaultValue;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        JsonValue value = getJsonValue(key);
        return value != null && value.isBoolean() ? value.asBoolean() : defaultValue;
    }

    public boolean isFeatureEnabled(String feature, boolean defaultValue) {
        return getBoolean("features." + feature, defaultValue);
    }

    public String getQuality() {
        return getString("quality", "high");
    }

    public QualityProfile getQualityProfile() {
        Quality quality;
        String raw = getQuality().toLowerCase();
        if ("low".equals(raw) || "poor".equals(raw)) {
            quality = Quality.LOW;
        } else if ("medium".equals(raw) || "mid".equals(raw)) {
            quality = Quality.MEDIUM;
        } else {
            quality = Quality.HIGH;
        }
        float textureScale = quality == Quality.LOW ? 0.5f : (quality == Quality.MEDIUM ? 0.75f : 1f);
        int voices = quality == Quality.LOW ? 4 : (quality == Quality.MEDIUM ? 8 : 12);
        boolean particles = quality != Quality.LOW;
        boolean shadows = quality == Quality.HIGH;
        int fps = quality == Quality.LOW ? 30 : 60;
        return new QualityProfile(
                quality,
                getFloat("qualityConfig.textureScale", textureScale),
                getInt("qualityConfig.maxSoundVoices", voices),
                getBoolean("qualityConfig.particlesEnabled", particles),
                getBoolean("qualityConfig.shadowsEnabled", shadows),
                getInt("qualityConfig.targetFps", fps)
        );
    }

    public String toJson() {
        return root.toJson(JsonWriter.OutputType.json);
    }

    /** 将已有配置键应用到 Constant / ABTest；未出现的键保持 @GameInfo 基线不变。 */
    public void applyToConstant() {
        if (has("width")) Constant.WIDTH = getInt("width", (int) Constant.WIDTH);
        if (has("height")) Constant.HIGHT = getInt("height", (int) Constant.HIGHT);
        if (has("maxWidth")) Constant.MAXWIDTH = getInt("maxWidth", (int) Constant.MAXWIDTH);
        if (has("maxHeight")) Constant.MAXHIGHT = getInt("maxHeight", (int) Constant.MAXHIGHT);
        if (has("viewportType")) Constant.viewportType = resolveViewportType(getString("viewportType", ""));
        if (has("batchType")) Constant.batchType = resolveBatchType(getString("batchType", ""));
        if (has("isSound")) Constant.isSound = getBoolean("isSound", Constant.isSound);
        if (has("isMusic")) Constant.isMusic = getBoolean("isMusic", Constant.isMusic);
        if (has("soundVolume")) Constant.soundV = getFloat("soundVolume", Constant.soundV);
        if (has("debug")) Constant.DEBUG = getBoolean("debug", Constant.DEBUG);
        if (has("crashlog")) Constant.crashlog = getBoolean("crashlog", Constant.crashlog);
        if (has("showFps")) Constant.SHOWFRAMESPERSECOND = getBoolean("showFps", Constant.SHOWFRAMESPERSECOND);
        if (has("abTestVersion")) ABTest.setCurrentV(getString("abTestVersion", "A"));
        if (has("quality")) {
            QualityProfile profile = getQualityProfile();
            NLog.i("GameConfig quality=%s textureScale=%s", profile.quality, profile.textureScale);
        }
    }

    public boolean has(String dottedKey) {
        return getJsonValue(dottedKey) != null;
    }

    public static int resolveViewportType(String name) {
        if ("fit".equalsIgnoreCase(name)) return Constant.FITVIEWPORT;
        if ("fill".equalsIgnoreCase(name)) return Constant.FILLVIEWPORT;
        if ("stretch".equalsIgnoreCase(name)) return Constant.STRETCHVIEWPORT;
        if ("screen".equalsIgnoreCase(name)) return Constant.SCREENVIEWPORT;
        if ("scalingX".equalsIgnoreCase(name)) return Constant.SCALINGVIEWPORTX;
        if ("scalingY".equalsIgnoreCase(name)) return Constant.SCALINGVIEWPORTY;
        return Constant.EXTENDVIEWPORT;
    }

    public static int resolveBatchType(String name) {
        return "sprite".equalsIgnoreCase(name) ? Constant.SPRITEBATCH : Constant.COUPOLYGONBATCH;
    }

    private static void mergeInto(JsonValue target, JsonValue source) {
        if (target == null || source == null || !source.isObject()) {
            return;
        }
        for (JsonValue child : source) {
            JsonValue existing = target.get(child.name);
            if (existing != null && existing.isObject() && child.isObject()) {
                mergeInto(existing, child);
            } else {
                target.remove(child.name);
                target.addChild(child.name, copy(child));
            }
        }
    }

    private static JsonValue copy(JsonValue value) {
        return new JsonReader().parse(value.toJson(JsonWriter.OutputType.json));
    }
}

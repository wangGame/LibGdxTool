package com.kw.gdx.screen;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 屏幕跳转参数容器，提供类型安全的读取和默认值。
 * 与 libGDX 的 GL 上下文无关，可在单元测试中直接使用。
 */
public class ScreenParams {
    private final Map<String, Object> values = new LinkedHashMap<String, Object>();

    public static ScreenParams of(String key, Object value) {
        return new ScreenParams().put(key, value);
    }

    public ScreenParams put(String key, Object value) {
        if (key != null) {
            values.put(key, value);
        }
        return this;
    }

    public boolean contains(String key) {
        return values.containsKey(key);
    }

    public Object get(String key) {
        return values.get(key);
    }

    public Object get(String key, Object defaultValue) {
        Object value = values.get(key);
        return value != null ? value : defaultValue;
    }

    public String getString(String key, String defaultValue) {
        Object value = values.get(key);
        return value == null ? defaultValue : String.valueOf(value);
    }

    public int getInt(String key, int defaultValue) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).intValue() : defaultValue;
    }

    public long getLong(String key, long defaultValue) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).longValue() : defaultValue;
    }

    public float getFloat(String key, float defaultValue) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).floatValue() : defaultValue;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }

    public <T> T get(String key, Class<T> type) {
        if (type == null) {
            return null;
        }
        Object value = values.get(key);
        return type.isInstance(value) ? type.cast(value) : null;
    }

    public int size() {
        return values.size();
    }

    public Map<String, Object> asMap() {
        return Collections.unmodifiableMap(values);
    }

    public ScreenParams copy() {
        return new ScreenParams().putAll(values);
    }

    public ScreenParams putAll(Map<String, ?> source) {
        if (source != null) {
            values.putAll(source);
        }
        return this;
    }
}

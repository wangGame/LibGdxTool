package com.kw.gdx.layout.util;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 最近打开的项目记录（最新的排在最前）。持久化在用户目录下的 recent.json，
 * 读写失败只保留当前会话的内存记录，不影响编辑器启动。
 */
public final class RecentProjects {
    /** 最多保留的最近项目数量。 */
    public static final int LIMIT = 12;

    public static final class Entry {
        public final Path directory;
        public final String name;
        public final long openedAt;

        public Entry(Path directory, String name, long openedAt) {
            this.directory = directory;
            this.name = name;
            this.openedAt = openedAt;
        }

        /** 记录里的项目目录是否还在（被移动 / 删除后首页会标记出来）。 */
        public boolean exists() {
            return Files.isDirectory(directory);
        }
    }

    private final Path store;
    private final List<Entry> entries = new ArrayList<>();

    public RecentProjects(Path store) {
        this.store = store;
        read();
    }

    /** 默认记录文件：%APPDATA%/LayoutStudio/recent.json（非 Windows 为 ~/.layoutstudio/recent.json）。 */
    public static Path defaultStore() {
        String appData = System.getenv("APPDATA");
        Path folder = appData != null && !appData.trim().isEmpty()
                ? Paths.get(appData, "LayoutStudio")
                : Paths.get(System.getProperty("user.home", "."), ".layoutstudio");
        return folder.resolve("recent.json");
    }

    public static RecentProjects load() {
        return new RecentProjects(defaultStore());
    }

    /** 只读副本，按最近打开时间倒序。 */
    public List<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /** 记录一个项目目录：已存在时移到最前并更新时间，超出上限时丢弃最旧的记录。 */
    public Entry record(Path directory) {
        if (directory == null) return null;
        Path dir = directory.toAbsolutePath().normalize();
        entries.removeIf(e -> e.directory.equals(dir));
        Entry entry = new Entry(dir, nameOf(dir), System.currentTimeMillis());
        entries.add(0, entry);
        while (entries.size() > LIMIT) entries.remove(entries.size() - 1);
        save();
        return entry;
    }

    public boolean remove(Path directory) {
        if (directory == null) return false;
        Path dir = directory.toAbsolutePath().normalize();
        boolean removed = entries.removeIf(e -> e.directory.equals(dir));
        if (removed) save();
        return removed;
    }

    public static String nameOf(Path directory) {
        Path name = directory.getFileName();
        String text = name == null ? "" : name.toString().trim();
        return text.isEmpty() ? directory.toString() : text;
    }

    private void read() {
        if (store == null || !Files.isRegularFile(store)) return;
        try {
            String text = new String(Files.readAllBytes(store), StandardCharsets.UTF_8);
            JsonValue root = new JsonReader().parse(text);
            JsonValue list = root == null ? null : root.get("recent");
            if (list == null) return;
            for (JsonValue item = list.child; item != null; item = item.next) {
                String raw = item.getString("path", "");
                if (raw == null || raw.trim().isEmpty()) continue;
                Path dir;
                try {
                    dir = Paths.get(raw).toAbsolutePath().normalize();
                } catch (InvalidPathException ex) {
                    continue;
                }
                final Path candidate = dir;
                if (entries.stream().anyMatch(e -> e.directory.equals(candidate))) continue;
                entries.add(new Entry(dir, nameOf(dir), item.getLong("opened", 0L)));
                if (entries.size() >= LIMIT) break;
            }
        } catch (Exception ignored) {
            // 记录文件损坏时视为没有最近项目，不阻塞启动；下次记录会重写。
            entries.clear();
        }
    }

    private void save() {
        if (store == null) return;
        try {
            Path parent = store.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            StringBuilder out = new StringBuilder("{\n  \"recent\": [\n");
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                out.append("    {\"name\": \"").append(escape(e.name))
                        .append("\", \"path\": \"").append(escape(e.directory.toString()))
                        .append("\", \"opened\": ").append(e.openedAt).append('}')
                        .append(i + 1 < entries.size() ? ",\n" : "\n");
            }
            out.append("  ]\n}\n");
            Files.write(store, out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 写不进去也只保留内存记录。
        }
    }

    private static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\':
                    out.append("\\\\");
                    break;
                case '"':
                    out.append("\\\"");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.toString();
    }

    /** 最近打开时间的人性化文案：刚刚 / N 分钟前 / 今天 HH:mm / 昨天 HH:mm / M月d日 / yyyy年M月d日。 */
    public static String when(long openedAt, long now) {
        return when(openedAt, now, ZoneId.systemDefault());
    }

    public static String when(long openedAt, long now, ZoneId zone) {
        ZonedDateTime then = Instant.ofEpochMilli(openedAt).atZone(zone);
        ZonedDateTime current = Instant.ofEpochMilli(now).atZone(zone);
        long diff = Math.max(0L, now - openedAt);
        if (diff < 60_000L) return "刚刚";
        if (diff < 3_600_000L) return (diff / 60_000L) + " 分钟前";
        LocalDate today = current.toLocalDate(), day = then.toLocalDate();
        DateTimeFormatter clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
        if (day.equals(today)) return "今天 " + clock.format(then);
        if (day.equals(today.minusDays(1))) return "昨天 " + clock.format(then);
        if (day.getYear() == today.getYear()) return day.getMonthValue() + "月" + day.getDayOfMonth() + "日";
        return day.getYear() + "年" + day.getMonthValue() + "月" + day.getDayOfMonth() + "日";
    }
}

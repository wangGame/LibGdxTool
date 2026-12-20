package com.kw.gdx.layout.util;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 调用系统文件管理器定位资源。目录直接在文件管理器中打开，文件则定位并选中；
 * 文件已不存在时退回最近的已存在父目录，避免点击缺失字体等条目毫无反应。
 */
public final class SystemFiles {
    private SystemFiles() {
    }

    /** 定位结果：open 为实际要展示的路径（文件缺失时为其父目录）。 */
    public static final class Plan {
        public final Path open;
        public final boolean directory;
        public final boolean missing;

        public Plan(Path open, boolean directory, boolean missing) {
            this.open = open;
            this.directory = directory;
            this.missing = missing;
        }
    }

    public static Plan plan(Path target) {
        if (target == null) return null;
        Path abs = target.toAbsolutePath().normalize();
        boolean exists = Files.exists(abs);
        if (exists) return new Plan(abs, Files.isDirectory(abs), false);
        Path dir = abs.getParent();
        while (dir != null && !Files.isDirectory(dir)) dir = dir.getParent();
        return dir == null ? null : new Plan(dir, true, true);
    }

    /** 按系统生成打开文件管理器的命令；Windows 用 /select, 选中文件，macOS 用 Finder 的 -R。 */
    public static List<String> command(Path open, boolean directory, String osName) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String path = open.toString();
        if (os.contains("win"))
            return directory ? Arrays.asList("explorer.exe", path) : Arrays.asList("explorer.exe", "/select," + path);
        if (os.contains("mac"))
            return directory ? Arrays.asList("open", path) : Arrays.asList("open", "-R", path);
        Path parent = open.getParent();
        return Arrays.asList("xdg-open", directory || parent == null ? path : parent.toString());
    }

    /** 打开系统文件管理器；成功返回 true，并把结果写入 status 提示。 */
    public static boolean reveal(Path target, Consumer<String> status) {
        Plan plan = plan(target);
        if (plan == null) {
            if (status != null) status.accept("路径不存在  " + target);
            return false;
        }
        if (plan.missing) {
            if (status != null) status.accept("文件不存在，已打开所在目录  " + plan.open);
        }
        List<String> command = command(plan.open, plan.directory, System.getProperty("os.name", ""));
        try {
            new ProcessBuilder(command).start();
        } catch (IOException ex) {
            if (!desktopOpen(plan)) {
                if (status != null) status.accept("无法打开资源管理器  " + ex.getMessage());
                return false;
            }
        }
        if (!plan.missing && status != null)
            status.accept((plan.directory ? "已在资源管理器中打开  " : "已在资源管理器中显示  ") + plan.open);
        return true;
    }

    private static boolean desktopOpen(Plan plan) {
        try {
            if (!Desktop.isDesktopSupported()) return false;
            Desktop desktop = Desktop.getDesktop();
            if (!desktop.isSupported(Desktop.Action.OPEN)) return false;
            desktop.open(plan.open.toFile());
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }
}

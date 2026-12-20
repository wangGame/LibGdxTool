package com.kw.gdx.layout.io;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 后台调用本机 Photoshop 执行切图脚本（{@code PsdSliceLayout.jsx}）的桥接层。
 *
 * <p>Photoshop 没有真正的无窗口模式，进程会短暂启动；本类负责：定位 ps 可执行文件、
 * 把 jsx 与 config 复制到临时目录、以命令行方式启动、等待 done 标记、解析结果、并在
 * 结束时结束 PS 进程。整个流程对 Swing EDT 友好——{@link #run} 本身是阻塞的，
 * 调用方应在 SwingWorker 的 doInBackground 里调用。</p>
 *
 * <p>脚本会把图层样式（投影 / 内阴影 / 发光 / 描边）烘焙进 PNG，产出编辑器可直接打开的
 * {@code *.layout.json}，因此效果与 Photoshop 设计稿一致，弥补了 Java 侧
 * java-psd-library 不渲染图层样式的缺陷。</p>
 */
public final class PsBatch {
    private PsBatch() { }

    /** PS 切图结果。 */
    public static final class Result {
        public final boolean ok;
        public final int succeeded, failed, images, nodes;
        public final String log;

        public Result(boolean ok, int succeeded, int failed, int images, int nodes, String log) {
            this.ok = ok;
            this.succeeded = succeeded;
            this.failed = failed;
            this.images = images;
            this.nodes = nodes;
            this.log = log;
        }
    }

    /** 找不到 PS 时抛出，携带用户可读的查找路径说明。 */
    public static final class NotFoundException extends IOException {
        public NotFoundException(String message) { super(message); }
    }

    /**
     * 定位 Photoshop.exe。优先用显式配置（系统属性 layoutstudio.psd.ps / 环境变量
     * LAYOUT_STUDIO_PS），再搜索常见安装目录与开始菜单快捷方式指向的路径。
     */
    public static Path findPhotoshop() throws NotFoundException {
        String explicit = firstNonBlank(System.getProperty("layoutstudio.psd.ps"),
                System.getenv("LAYOUT_STUDIO_PS"));
        if (explicit != null) {
            Path p = Paths.get(explicit).toAbsolutePath().normalize();
            if (Files.isRegularFile(p)) return p;
            throw new NotFoundException("配置的 Photoshop 路径不存在：" + p);
        }

        Set<Path> candidates = new LinkedHashSet<>();
        String pf = env("ProgramFiles");
        String pf86 = env("ProgramFiles(x86)");
        for (String base : Arrays.asList(pf, pf86, env("ProgramW6432"))) {
            if (base == null || base.trim().isEmpty()) continue;
            Path b = Paths.get(base);
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2026/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2025/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2024/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2023/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2022/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2021/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop 2020/Photoshop.exe"));
            candidates.add(b.resolve("Adobe/Adobe Photoshop CC 2019/Photoshop.exe"));
            candidates.add(b.resolve("ps/Adobe Photoshop 2026/Photoshop.exe"));
            candidates.add(b.resolve("ps/Adobe Photoshop 2025/Photoshop.exe"));
        }
        // F:/Program Files/ps/... 这类非默认盘符：扫描各盘常见一级目录
        for (char drive = 'C'; drive <= 'Z'; drive++) {
            Path root = Paths.get(drive + ":/");
            if (!Files.isDirectory(root)) continue;
            candidates.add(root.resolve("Program Files/ps/Adobe Photoshop 2026/Photoshop.exe"));
            candidates.add(root.resolve("Program Files/ps/Adobe Photoshop 2025/Photoshop.exe"));
            candidates.add(root.resolve("ps/Adobe Photoshop 2026/Photoshop.exe"));
        }
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p.toAbsolutePath().normalize();
        }

        // 解析开始菜单快捷方式（.lnk）里指向的 Photoshop.exe
        Path shortcut = findShortcut();
        if (shortcut != null) {
            Path target = readLnkTarget(shortcut);
            if (target != null && Files.isRegularFile(target)) return target;
        }

        throw new NotFoundException("未在本机找到 Photoshop.exe。请安装 Photoshop，"
                + "或设置环境变量 LAYOUT_STUDIO_PS 指向 Photoshop.exe。");
    }

    /** 找到开始菜单里的 Adobe Photoshop 快捷方式（若有）。 */
    public static Path findShortcut() {
        List<Path> roots = new ArrayList<>();
        addIfDir(roots, env("ProgramData") + "/Microsoft/Windows/Start Menu/Programs");
        addIfDir(roots, env("APPDATA") + "/Microsoft/Windows/Start Menu/Programs");
        for (Path root : roots) {
            try (java.util.stream.Stream<Path> walk = Files.walk(root, 4)) {
                Path hit = walk.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).contains("photoshop"))
                        .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".lnk"))
                        .findFirst().orElse(null);
                if (hit != null) return hit;
            } catch (IOException ignored) { }
        }
        return null;
    }

    /** 从 .lnk 二进制里提取 exe 路径（同时兼容 ASCII 与 UTF-16 存储）。 */
    public static Path readLnkTarget(Path lnk) {
        try {
            byte[] bytes = Files.readAllBytes(lnk);
            String ascii = new String(bytes, StandardCharsets.ISO_8859_1);
            Path p = firstExePath(ascii);
            if (p != null) return p;
            String utf16 = new String(bytes, StandardCharsets.UTF_16LE);
            return firstExePath(utf16);
        } catch (IOException e) {
            return null;
        }
    }

    private static Path firstExePath(String text) {
        int i = 0;
        while (i < text.length()) {
            int colon = text.indexOf(":\\", i);
            if (colon < 1) return null;
            int start = colon - 1;
            if (!Character.isLetter(text.charAt(start))) { i = colon + 2; continue; }
            int end = start + 1;
            while (end < text.length()) {
                char c = text.charAt(end);
                if (c < 32 || c == '"' || c == '\uFFFD') break;
                end++;
            }
            String candidate = text.substring(start, end);
            int exe = candidate.toLowerCase(Locale.ROOT).indexOf("photoshop.exe");
            if (exe > 0) {
                Path p = Paths.get(candidate.substring(0, exe + "photoshop.exe".length()))
                        .toAbsolutePath().normalize();
                if (Files.isRegularFile(p)) return p;
            }
            i = colon + 2;
        }
        return null;
    }

    /**
     * UTF-8 percent 编码一个绝对路径，供 jsx 的 decodeURI 还原（支持中文）。
     *
     * <p>不能用 {@code java.net.URI} 构造：Windows 盘符路径 {@code C:/...} 会成为
     * opaque URI 或产生 {@code /C:/...}，ExtendScript 的 {@code new File()} 无法识别。
     * 这里只把非 ASCII 与 % # ? 编码，盘符和斜杠原样保留。</p>
     */
    public static String encodePath(Path path) {
        String s = path.toAbsolutePath().normalize().toString().replace('\\', '/');
        StringBuilder sb = new StringBuilder(s.length());
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            int v = b & 0xff;
            if (v < 128 && v != '%' && v != '#' && v != '?') {
                sb.append((char) v);
            } else {
                sb.append('%');
                sb.append(Character.toUpperCase(Character.forDigit((v >> 4) & 0xf, 16)));
                sb.append(Character.toUpperCase(Character.forDigit(v & 0xf, 16)));
            }
        }
        return sb.toString();
    }

    /**
     * 在临时目录准备 jsx 与 config，后台运行 PS，等待完成标记。
     *
     * @param psExe  Photoshop.exe 路径
     * @param psds    待处理的 PSD 列表
     * @param timeoutMs 最长等待时间（毫秒）
     */
    public static Result run(Path psExe, List<Path> psds, long timeoutMs) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory("layoutstudio-psd-ps");
        Path script = work.resolve("PsdSliceLayout.jsx");
        Path config = work.resolve("psd_batch_config.txt");
        Path done = work.resolve("done.txt");
        Path log = work.resolve("log.txt");

        copyScript(script);
        StringBuilder sb = new StringBuilder();
        sb.append("DONE=").append(encodePath(done)).append('\n');
        sb.append("LOG=").append(encodePath(log)).append('\n');
        for (Path psd : psds) sb.append("PSD=").append(encodePath(psd)).append('\n');
        Files.write(config, sb.toString().getBytes(StandardCharsets.UTF_8));

        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(psExe.toString(), script.toAbsolutePath().toString());
            pb.directory(work.toFile());
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            process = pb.start();

            long deadline = System.currentTimeMillis() + timeoutMs;
            String marker = null;
            while (System.currentTimeMillis() < deadline) {
                if (Files.isRegularFile(done)) {
                    marker = new String(Files.readAllBytes(done), StandardCharsets.UTF_8).trim();
                    if (!marker.isEmpty()) break;
                }
                if (!process.isAlive()) break;
                Thread.sleep(300);
            }
            if (marker == null) {
                destroy(process);
                String detail = Files.isRegularFile(log) ? tail(log, 800) : "";
                throw new IOException("Photoshop 切图超时（" + (timeoutMs / 1000) + " 秒）"
                        + (detail.isEmpty() ? "" : "：" + detail));
            }
            String logText = Files.isRegularFile(log)
                    ? new String(Files.readAllBytes(log), StandardCharsets.UTF_8) : "";
            return parse(marker, logText);
        } finally {
            if (process != null) destroy(process);
            deleteQuietly(work);
        }
    }

    /** 解析 done 标记：OK|成功|失败|图片数|节点数。 */
    public static Result parse(String marker, String log) {
        String[] parts = marker.split("\\|", -1);
        boolean ok = parts.length > 0 && "OK".equalsIgnoreCase(parts[0]);
        int s = number(parts, 1), f = number(parts, 2), imgs = number(parts, 3), nodes = number(parts, 4);
        return new Result(ok, s, f, imgs, nodes, log == null ? "" : log);
    }

    private static int number(String[] parts, int i) {
        if (i >= parts.length) return 0;
        try { return Integer.parseInt(parts[i].trim()); } catch (Exception e) { return 0; }
    }

    private static void copyScript(Path target) throws IOException {
        byte[] script = readScriptBytes();
        if (script == null) throw new IOException("找不到切图脚本 PsdSliceLayout.jsx");
        Files.write(target, script);
    }

    /** 读取 jsx：优先 classpath 资源，其次仓库 tools 目录（源码运行 / 开发时）。 */
    public static byte[] readScriptBytes() {
        try (java.io.InputStream in = PsBatch.class.getResourceAsStream("/com/kw/gdx/layout/PsdSliceLayout.jsx")) {
            if (in != null) return in.readAllBytes();
        } catch (IOException ignored) { }
        List<Path> candidates = new ArrayList<>();
        candidates.add(Paths.get("libGdxLayoutEditor/tools/PsdSliceLayout.jsx"));
        candidates.add(Paths.get("tools/PsdSliceLayout.jsx"));
        String repo = System.getProperty("layoutstudio.repo");
        if (repo != null && !repo.trim().isEmpty()) {
            candidates.add(Paths.get(repo).resolve("libGdxLayoutEditor/tools/PsdSliceLayout.jsx"));
        }
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try { return Files.readAllBytes(p); } catch (IOException ignored) { }
            }
        }
        return null;
    }

    private static String tail(Path file, int maxChars) {
        try {
            String s = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            return s.length() <= maxChars ? s : s.substring(s.length() - maxChars);
        } catch (IOException e) { return ""; }
    }

    private static void destroy(Process process) {
        try {
            if (process.isAlive()) {
                process.destroy();
                try {
                    if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
                } catch (InterruptedException e) {
                    process.destroyForcibly();
                    Thread.currentThread().interrupt();
                }
            }
        } catch (Exception ignored) { }
    }

    private static void deleteQuietly(Path dir) {
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) { }
            });
        } catch (IOException ignored) { }
    }

    private static void addIfDir(List<Path> out, String path) {
        if (path == null || path.trim().isEmpty()) return;
        Path p = Paths.get(path);
        if (Files.isDirectory(p)) out.add(p);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    private static String env(String name) {
        String v = System.getenv(name);
        return v == null ? "" : v;
    }
}

package com.kw.gdx.layout.io;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.kw.gdx.layout.core.LayoutDocument;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Studio 3.10 的黑色画布由工程的 SolutionSize 决定。同尺寸的布局共享一个资源工程。 */
public final class CsdProject {
    private CsdProject() {}

    public static final class Result {
        public final List<Path> projects = new ArrayList<>();
        public final List<String> errors = new ArrayList<>();
        public int scenes;
    }

    public static Result export(Path root, List<Path> layouts, Path destination) throws IOException {
        root = root.toAbsolutePath().normalize();
        Path out = destination.toAbsolutePath().normalize();
        if (!Files.isDirectory(out) || out.startsWith(root) || out.toRealPath().startsWith(root.toRealPath()))
            throw new IOException("请选择项目资源目录以外的文件夹");
        Result result = new Result();
        Map<String, List<Path>> groups = new LinkedHashMap<>();
        for (Path relative : layouts) {
            try {
                Path file = root.resolve(relative).normalize();
                if (relative.isAbsolute() || !file.startsWith(root) || !file.toRealPath().startsWith(root.toRealPath()))
                    throw new IOException("布局不在资源目录内");
                LayoutDocument doc = LayoutDocument.read(file);
                int w = Math.round(doc.width), h = Math.round(doc.height);
                if (w < 1 || h < 1 || !Float.isFinite(doc.width) || !Float.isFinite(doc.height))
                    throw new IOException("场景尺寸无效");
                groups.computeIfAbsent(w + "x" + h, k -> new ArrayList<>()).add(relative);
            } catch (Exception ex) {
                result.errors.add(relative + "    " + ex.getMessage());
            }
        }
        for (Map.Entry<String, List<Path>> group : groups.entrySet()) {
            String size = group.getKey();
            try {
                // 单独新建工程，不覆盖用户在 Cocos 里修改过的布局或工程配置。
                Path folder = createFolder(out, "Scene_" + size);
                Path assets = folder.resolve("cocosstudio");
                CsdFormat.ExportResult batch = CsdFormat.exportAll(root, group.getValue(), assets, false);
                result.errors.addAll(batch.errors);
                if (batch.written == 0) continue;
                String name = folder.getFileName().toString();
                Path solution = folder.resolve(name + ".ccs");
                Files.writeString(folder.resolve(name + ".cfg"), config(size.replace("x", " * ")), StandardOpenOption.CREATE_NEW);
                Files.writeString(solution, solution(name, assets), StandardOpenOption.CREATE_NEW);
                result.projects.add(solution);
                result.scenes += batch.written;
            } catch (Exception ex) {
                result.errors.add(size + "    " + ex.getMessage());
            }
        }
        return result;
    }

    private static Path createFolder(Path out, String name) throws IOException {
        for (int n = 1; ; n++) {
            try { return Files.createDirectory(out.resolve(n == 1 ? name : name + "_" + n)); }
            catch (FileAlreadyExistsException taken) { /* 尝试下一个编号 */ }
        }
    }

    private static String config(String size) {
        return "<SolutionConfig Version=\"3.10.0.0\">\n"
                + "  <PublishDirectory Value=\"res/\" />\n"
                + "  <PackageDirectory Value=\"package/\" />\n"
                + "  <PublishType Value=\"Reference\" />\n"
                + "  <SolutionSize Value=\"" + size + "\" />\n"
                + "  <ResolutionName Value=\"" + size + "\" />\n"
                + "  <DefaultSerializer Value=\"Serializer_FlatBuffers\" />\n"
                + "  <CustomSerializer Value=\"Serializer_FlatBuffers\" />\n"
                + "  <IsNameStandardized Value=\"False\" />\n"
                + "</SolutionConfig>\n";
    }

    private static String solution(String name, Path assets) throws IOException {
        StringBuilder xml = new StringBuilder("<Solution>\n  <PropertyGroup Name=\"")
                .append(CsdFormat.xml(name)).append("\" Version=\"3.10.0.0\" Type=\"CocosStudio\" />\n")
                .append("  <SolutionFolder>\n    <Group ctype=\"ResourceGroup\">\n      <RootFolder Name=\".\">\n");
        // 位图字体的贴图由 Fnt 复合资源管理，不在 .ccs 里重复登记。
        Set<Path> pages = new HashSet<>();
        try (Stream<Path> files = Files.walk(assets)) {
            files.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".fnt")).forEach(p -> {
                try {
                    BitmapFont.BitmapFontData font = new BitmapFont.BitmapFontData(new FileHandle(p.toFile()), false);
                    for (String page : font.getImagePaths()) pages.add(Paths.get(page).toAbsolutePath().normalize());
                } catch (RuntimeException ignored) { /* 缺失资源已由 exportAll 报告 */ }
            });
        }
        folder(xml, assets, pages, "        ");
        return xml.append("      </RootFolder>\n    </Group>\n  </SolutionFolder>\n</Solution>\n").toString();
    }

    private static void folder(StringBuilder xml, Path dir, Set<Path> pages, String indent) throws IOException {
        Path[] entries;
        try (Stream<Path> stream = Files.list(dir)) { entries = stream.sorted().toArray(Path[]::new); }
        for (Path file : entries) {
            if (pages.contains(file) || Files.isSymbolicLink(file)) continue;
            String name = CsdFormat.xml(file.getFileName().toString());
            if (Files.isDirectory(file)) {
                xml.append(indent).append("<Folder Name=\"").append(name).append("\">\n");
                folder(xml, file, pages, indent + "  ");
                xml.append(indent).append("</Folder>\n");
            } else {
                String lower = name.toLowerCase(Locale.ROOT);
                String tag = lower.endsWith(".csd") ? "Project" : lower.endsWith(".fnt") ? "Fnt"
                        : lower.matches(".*\\.(png|jpe?g|bmp|webp)") ? "Image"
                        : lower.endsWith(".csi") ? "PlistInfo" : "File";
                xml.append(indent).append('<').append(tag).append(" Name=\"").append(name).append('"');
                if (tag.equals("Project")) xml.append(" Type=\"Scene\"");
                if (tag.equals("PlistInfo")) xml.append(" Type=\"Plist\"");
                xml.append(" />\n");
            }
        }
    }
}

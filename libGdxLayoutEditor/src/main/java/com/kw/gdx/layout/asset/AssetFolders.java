package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AssetRename;


import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 项目资源目录内的文件夹管理：在所选目录下新建（子）文件夹、删除空文件夹。
 * 文件夹真实写入磁盘，重新打开项目后仍然保留；空文件夹也会登记进资源索引并显示在目录树。
 */
public final class AssetFolders {
    private static final Set<String> RESERVED = new HashSet<>(Arrays.asList(
            "con", "prn", "aux", "nul",
            "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9"));
    private static final String INVALID = "<>:\"|?*";

    private AssetFolders() {
    }

    /** 新建文件夹弹窗里的默认名称：新建文件夹、新建文件夹 2 …（避免与已有文件 / 文件夹重名）。 */
    public static String suggest(AssetIndex index, Path parent) {
        String base = "新建文件夹";
        if (index == null) return base;
        Path dir = parent == null ? index.root : parent.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root) || !Files.isDirectory(dir)) return base;
        if (!Files.exists(dir.resolve(base), LinkOption.NOFOLLOW_LINKS)) return base;
        for (int i = 2; i < 1000; i++) {
            String name = base + " " + i;
            if (!Files.exists(dir.resolve(name), LinkOption.NOFOLLOW_LINKS)) return name;
        }
        return base;
    }

    /**
     * 在 parent（项目资源目录内的已有目录）下新建名为 name 的子文件夹，并登记进资源索引。
     * 名称非法、重名或写入失败时抛出带中文提示的 IllegalArgumentException。
     */
    public static Path create(AssetIndex index, Path parent, String rawName) {
        if (index == null) throw new IllegalArgumentException("请先打开项目");
        Path dir = parent == null ? index.root : parent.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root))
            throw new IllegalArgumentException("只能在项目资源目录内新建文件夹  " + dir);
        if (!Files.isDirectory(dir))
            throw new IllegalArgumentException("目标目录不存在  " + dir);
        String name = rawName == null ? "" : rawName.trim();
        validate(name);
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(index.root) || target.equals(index.root))
            throw new IllegalArgumentException("文件夹必须位于项目资源目录内");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException((Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) ? "文件夹已存在  " : "同名文件已存在  ") + name);
        try {
            Files.createDirectory(target);
        } catch (FileAlreadyExistsException ex) {
            throw new IllegalArgumentException("文件夹已存在  " + name);
        } catch (IOException ex) {
            throw new IllegalArgumentException("无法创建文件夹  " + name + "  " + detail(ex));
        }
        index.registerFolder(target);
        return target;
    }

    /** 目录改名结果：新路径与引用同步的报告。 */
    public static final class RenameResult {
        public final Path target;
        public final AssetRename.Result references;

        public RenameResult(Path target, AssetRename.Result references) {
            this.target = target;
            this.references = references;
        }
    }

    /**
     * 重命名项目资源目录（含其中所有文件与子目录），同步资源索引及布局 / 合图中
     * 指向该目录的资源引用。名称非法、重名或移动失败时抛出带中文提示的 IllegalArgumentException。
     */
    public static RenameResult rename(AssetIndex index, Path folder, String rawName) {
        if (index == null) throw new IllegalArgumentException("请先打开项目");
        if (folder == null) throw new IllegalArgumentException("请选择要重命名的文件夹");
        Path dir = folder.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root))
            throw new IllegalArgumentException("只能重命名项目资源目录内的文件夹  " + folder);
        if (dir.equals(index.root))
            throw new IllegalArgumentException("不能重命名项目资源根目录  " + folder);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("文件夹不存在  " + folder);
        Path parent = dir.getParent();
        if (parent == null || !parent.startsWith(index.root))
            throw new IllegalArgumentException("文件夹必须位于项目资源目录内");

        String name = rawName == null ? "" : rawName.trim();
        validate(name);
        Path target = parent.resolve(name).normalize();
        if (!target.startsWith(index.root) || target.equals(index.root))
            throw new IllegalArgumentException("文件夹必须位于项目资源目录内");
        if (target.equals(dir))
            throw new IllegalArgumentException("名称没有变化  " + name);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException((Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)
                    ? "文件夹已存在  " : "同名文件已存在  ") + name);

        // 先在旧路径上改写引用：此时布局 / manifest 仍能被索引的相对路径找到。
        AssetRename.Result references;
        try {
            references = AssetRename.rewrite(index, dir, target);
        } catch (IOException ex) {
            throw new IllegalArgumentException("改写资源引用失败  " + detail(ex));
        }
        try {
            Files.move(dir, target);
        } catch (Exception ex) {
            throw new IllegalArgumentException("重命名文件夹失败  " + name + "  " + detail(ex));
        }
        AssetRename.migrateIndex(index, dir, target);
        return new RenameResult(target, references);
    }

    /** 删除项目资源目录内的空文件夹（含其中没有任何文件或子目录时），并从资源索引移除。 */
    public static void removeEmpty(AssetIndex index, Path folder) {
        if (index == null) throw new IllegalArgumentException("请先打开项目");
        if (folder == null) throw new IllegalArgumentException("请选择要删除的文件夹");
        Path dir = folder.toAbsolutePath().normalize();
        if (!dir.startsWith(index.root))
            throw new IllegalArgumentException("只能删除项目资源目录内的文件夹  " + folder);
        if (dir.equals(index.root))
            throw new IllegalArgumentException("不能删除项目资源根目录  " + folder);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("文件夹不存在  " + folder);
        if (!isEmpty(dir))
            throw new IllegalArgumentException("只能删除空文件夹（请先移走或删除其中的文件）  " + label(dir));
        try {
            Files.delete(dir);
        } catch (IOException ex) {
            throw new IllegalArgumentException("无法删除文件夹  " + label(dir) + "  " + detail(ex));
        }
        index.unregisterFolder(dir);
    }

    /** 目录存在且其中没有任何文件或子目录。 */
    public static boolean isEmpty(Path dir) {
        if (dir == null || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return false;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            return !entries.iterator().hasNext();
        } catch (IOException ex) {
            return false;
        }
    }

    private static void validate(String name) {
        if (name.isEmpty()) throw new IllegalArgumentException("请输入文件夹名称");
        if (name.equals(".") || name.equals(".."))
            throw new IllegalArgumentException("文件夹名称不能是 . 或 ..");
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0)
            throw new IllegalArgumentException("文件夹名称不能包含路径分隔符 / 或 \\；请先选中上级目录再新建子文件夹");
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 32 || INVALID.indexOf(c) >= 0)
                throw new IllegalArgumentException("文件夹名称不能包含 < > : \" | ? * 或控制字符");
        }
        if (name.endsWith(".") || name.endsWith(" "))
            throw new IllegalArgumentException("文件夹名称不能以点或空格结尾");
        String stem = name;
        int dot = stem.indexOf('.');
        if (dot >= 0) stem = stem.substring(0, dot);
        if (RESERVED.contains(stem.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("该名称是系统保留名称，请换一个  " + name);
    }

    private static String label(Path dir) {
        Path name = dir.getFileName();
        return name == null ? dir.toString() : name.toString();
    }

    private static String detail(Exception ex) {
        String message = ex.getMessage();
        return message == null || message.trim().isEmpty() ? ex.getClass().getSimpleName() : message;
    }
}

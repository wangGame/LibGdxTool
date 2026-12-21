package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 项目资源目录内的文件删除。只删除普通图片 / 字体单图；合图 manifest、图集页、合图子图
 * 与 PSD 切图脚本的中间产物一律拒绝，避免破坏合图或其他布局的引用。
 */
public final class AssetFiles {
    private AssetFiles() {
    }

    /** 删除是否允许：返回 null 表示允许，否则返回拒绝原因。 */
    public static String reject(AssetIndex index, Path file) {
        if (index == null) return "请先打开项目";
        if (file == null) return "请选择要删除的文件";
        Path abs = file.toAbsolutePath().normalize();
        if (!abs.startsWith(index.root)) return "只能删除项目资源目录内的文件  " + file;
        if (abs.equals(index.root)) return "不能删除资源根目录";
        if (!Files.isRegularFile(abs, LinkOption.NOFOLLOW_LINKS)) return "文件不存在  " + file;
        Path rel = index.root.relativize(abs);
        String name = abs.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean image = name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".fnt");
        if (!image) return "只能删除图片或字体文件  " + abs.getFileName();
        // 合图 manifest 与生成的图集页由合图管理，不能直接删文件
        if (AtlasManifest.isManifest(abs) || index.generated.contains(rel))
            return "合图文件请通过「从合图移除」处理，不要直接删除  " + abs.getFileName();
        return null;
    }

    /** 删除文件并从索引注销；调用前应先经 reject 校验。 */
    public static void delete(AssetIndex index, Path file) throws IOException {
        String reason = reject(index, file);
        if (reason != null) throw new IllegalArgumentException(reason);
        Path abs = file.toAbsolutePath().normalize();
        Path rel = index.root.relativize(abs);
        Files.delete(abs);
        index.unregisterFile(rel);
    }
}

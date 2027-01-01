package com.kw.gdx.layout.asset;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureAtlas.TextureAtlasData;
import com.ui.plist.PlistAtlas.PlistAtlasData;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 项目内移动原始单图。只改路径，保留合图区域名称和已打包像素。 */
public final class ImageMove {
    public final Map<Path, Path> paths;
    public final AssetRename.Result references;
    private final Path folder;

    public ImageMove(AssetIndex index, Collection<Path> images, Path directory) throws IOException {
        folder = directory.toAbsolutePath().normalize();
        Path root = index.root, realRoot = root.toRealPath();
        if (!folder.startsWith(root) || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)
                || !folder.toRealPath().startsWith(realRoot))
            throw new IOException("请选择当前项目资源目录内的文件夹");
        Map<Path, Path> moves = new LinkedHashMap<>();
        Set<Path> targets = new HashSet<>();
        for (Path image : images) {
            Path source = image.toAbsolutePath().normalize();
            if (moves.containsKey(source)) continue;
            if (!source.startsWith(root) || !Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)
                    || !source.toRealPath().startsWith(realRoot) || !index.files.contains(root.relativize(source))
                    || !source.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*[.](png|jpe?g)"))
                throw new IOException("只能移动项目内的原始单图    " + source);
            if (Files.isSameFile(folder, source.getParent())) continue;
            Path next = folder.resolve(source.getFileName());
            if (!targets.add(next) || Files.exists(next, LinkOption.NOFOLLOW_LINKS)
                    || index.generated.contains(root.relativize(next)))
                throw new IOException("目标文件重名，整批未移动    " + root.relativize(next));
            moves.put(source, next);
        }
        if (moves.isEmpty()) throw new IOException("所选单图已在此目录");
        paths = Collections.unmodifiableMap(moves);
        checkPages(index, targets);
        references = AssetRename.moveFiles(index, paths, this::moveImages);
        updateIndex(index);
    }

    // 外部图集和 BitmapFont 的整页贴图不能作为单图独立移动。
    private void checkPages(AssetIndex index, Set<Path> targets) throws IOException {
        for (Path rel : index.files) {
            Path file = index.root.resolve(rel);
            FileHandle handle = new FileHandle(file.toFile());
            try {
                if (AtlasManifest.isManifest(file)) {
                    AtlasManifest.Atlas atlas = AtlasManifest.read(file);
                    for (AtlasManifest.Entry entry : atlas.entries)
                        if (targets.contains(AtlasManifest.sourceFor(atlas, entry)))
                            throw new IOException("目标路径已被其他合图条目占用    " + rel);
                } else if (handle.extension().equalsIgnoreCase("fnt")) {
                    for (String page : new BitmapFont.BitmapFontData(handle, false).getImagePaths())
                        if (page != null) checkPage(Paths.get(page), rel);
                } else if (handle.extension().equalsIgnoreCase("atlas")) {
                    for (TextureAtlasData.Page page : new TextureAtlasData(handle, handle.parent(), false).getPages())
                        checkPage(page.textureFile.file().toPath(), rel);
                } else if (handle.extension().equalsIgnoreCase("plist")) {
                    for (PlistAtlasData.Page page : new PlistAtlasData(handle, handle.parent()).getPages())
                        checkPage(page.textureFile.file().toPath(), rel);
                }
            } catch (RuntimeException ex) {
                // 部分 plist 只是配置文件。解析不了时对清单中提及所选文件的情况保守处理。
                String text = new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8);
                for (Path path : paths.keySet())
                    if (text.contains(path.getFileName().toString()))
                        throw new IOException("无法确认贴图依赖，请检查    " + rel, ex);
            }
        }
    }

    private void checkPage(Path page, Path owner) throws IOException {
        if (paths.containsKey(page.toAbsolutePath().normalize()))
            throw new IOException("这是 " + owner + " 使用的整页贴图，不能单独移动");
    }

    private void moveImages() throws IOException {
        List<Path> moved = new ArrayList<>();
        try {
            for (Map.Entry<Path, Path> item : paths.entrySet()) {
                Files.move(item.getKey(), item.getValue());
                moved.add(item.getKey());
            }
        } catch (IOException | RuntimeException failure) {
            Collections.reverse(moved);
            List<Path> failed = new ArrayList<>();
            for (Path source : moved) {
                try { Files.move(paths.get(source), source); }
                catch (IOException | RuntimeException ex) {
                    failed.add(source);
                    failure.addSuppressed(ex);
                }
            }
            if (!failed.isEmpty()) throw new IOException("未能自动移回这些图片    " + failed, failure);
            throw failure;
        }
    }

    public void updateIndex(AssetIndex index) {
        index.files.replaceAll(rel -> {
            Path target = paths.get(index.root.resolve(rel));
            return target == null ? rel : index.root.relativize(target);
        });
        Collections.sort(index.files);
        index.registerFolder(folder);
        index.invalidateTextures();
    }
}

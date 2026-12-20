package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Prefab;


import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.PixmapPackerIO;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Export a copy only. Relative references in the snapshot are already based on the final directory.
 */
public final class AtlasExport {
    private static final String ATLAS = "images.atlas";

    public static int write(byte[] snapshot, Path folder, String filename) throws IOException {
        if (Files.exists(folder)) {
            throw new IOException("请选择一个新的输出目录，已有目录不会覆盖");
        }
        LayoutDocument copy = new LayoutDocument(null, new JsonReader().parse(new String(snapshot, StandardCharsets.UTF_8)));
        Map<Path, String> sources = new LinkedHashMap<>();
        Prefab.walk(copy.root, n -> {
            if (!"Image".equals(n.kind()) && !"NinePatch".equals(n.kind())) return;
            JsonValue file = n.data.get("FileData");
            if (file == null || !file.getString("Plist", "").isEmpty()) return;
            String path = file.getString("Path", "");
            if (path.isEmpty()) return;
            Path source = folder.resolve(path).normalize();
            String region = sources.computeIfAbsent(source, p -> "part_" + (sources.size() + 1));
            file.remove("Path");
            file.remove("Plist");
            file.remove("Type");
            file.addChild("Path", new JsonValue(region + ".png"));
            file.addChild("Plist", new JsonValue(ATLAS));
            file.addChild("Type", new JsonValue("PlistSubImage"));
        });
        if (sources.isEmpty()) throw new IOException("此布局没有引用可打包的单图");
        JsonValue used = copy.json.get("Content").get("Content").get("UsedResources");
        for (int i = used.size - 1; i >= 0; i--) {
            if (sources.containsKey(folder.resolve(used.getString(i)).normalize())) used.remove(i);
        }
        used.addChild(new JsonValue(ATLAS));

        Path temp = Files.createTempDirectory(folder.getParent(), ".layout-export-");
        try {
            pack(sources, temp);
            // Rooted output must point at the published atlas, not the staging folder.
            new LayoutFile(copy, LayoutDocument.assetRoot(folder) == null ? temp : folder).save(temp.resolve(filename), false);
            if (AssetIndex.regions(temp.resolve(ATLAS)).size() != sources.size())
                throw new IOException("合图回读校验失败");
            Files.move(temp, folder);
            return sources.size();
        } finally {
            if (Files.isDirectory(temp)) {
                try (Stream<Path> files = Files.list(temp)) {
                    for (Path p : files.toArray(Path[]::new)) Files.deleteIfExists(p);
                }
                Files.deleteIfExists(temp);
            }
        }
    }

    private static void pack(Map<Path, String> sources, Path output) throws IOException {
        int size = 256;
        long area = 0;
        Map<Path, Integer> heights = new LinkedHashMap<>();
        for (Path path : sources.keySet()) {
            Pixmap image = new Pixmap(new FileHandle(path.toFile()));
            try {
                int w = image.getWidth() + 6, h = image.getHeight() + 6;
                if (Math.max(w, h) > 4096)
                    throw new IOException("图片含边距超过 4096 像素    " + path);
                heights.put(path, h);
                area += (long) w * h;
                while (size < Math.max(w, h)) size *= 2;
            } finally {
                image.dispose();
            }
        }
        while (size < 2048 && size * size < area) size *= 2;
        PixmapPacker packer = new PixmapPacker(size, size, Pixmap.Format.RGBA8888, 2, true);
        try {
            List<Path> order = new ArrayList<>(sources.keySet());
            order.sort(Comparator.comparingInt(heights::get).reversed());
            for (Path path : order) {
                Pixmap image = new Pixmap(new FileHandle(path.toFile()));
                try {
                    packer.pack(sources.get(path), image);
                } finally {
                    image.dispose();
                }
            }
            PixmapPackerIO.SaveParameters params = new PixmapPackerIO.SaveParameters();
            params.minFilter = params.magFilter = TextureFilter.Linear;
            new PixmapPackerIO().save(new FileHandle(output.resolve(ATLAS).toFile()), packer, params);
        } finally {
            packer.dispose();
        }
    }
}

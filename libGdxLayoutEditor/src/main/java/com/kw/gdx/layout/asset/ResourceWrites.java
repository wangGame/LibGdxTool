package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutFile;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 一次资源操作涉及的文件先在内存中准备好，任何一步失败则恢复已写入的文件。 */
final class ResourceWrites {
    interface LastStep { void run() throws IOException; }
    private final Map<Path, byte[]> originals = new LinkedHashMap<>(), replacements = new LinkedHashMap<>();

    private static byte[] read(Path file) throws IOException {
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) return null;
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("不是普通文件  " + file);
        return Files.readAllBytes(file);
    }

    byte[] watch(Path file) throws IOException {
        if (!originals.containsKey(file)) originals.put(file, read(file));
        return originals.get(file);
    }

    void replace(Path file, byte[] content) throws IOException {
        replace(file, watch(file), content);
    }

    void replace(Path file, byte[] original, byte[] content) throws IOException {
        if (replacements.containsKey(file)) throw new IOException("写入目标重复  " + file);
        originals.put(file, original);
        if (!Arrays.equals(original, content)) replacements.put(file, content);
    }

    void sync(LayoutFile file) {
        if (replacements.containsKey(file.path)) file.acceptRewrite(originals.get(file.path), replacements.get(file.path));
    }

    private static void check(Path file, byte[] expected) throws IOException {
        if (!Arrays.equals(read(file), expected)) throw new IOException("文件已在外部更改，请刷新后重试  " + file);
    }

    void commit() throws IOException { commit(() -> {}); }

    void commit(LastStep last) throws IOException {
        List<Path> written = new ArrayList<>();
        try {
            for (Path file : originals.keySet()) check(file, originals.get(file));
            for (Path file : replacements.keySet()) {
                check(file, originals.get(file));
                if (originals.get(file) == null) {
                    Path tmp = Files.createTempFile(file.getParent(), ".restore-", ".tmp");
                    try {
                        Files.write(tmp, replacements.get(file));
                        Files.move(tmp, file);
                    } finally { Files.deleteIfExists(tmp); }
                } else AtlasManifest.writeAtomic(file, replacements.get(file));
                written.add(file);
            }
            last.run();
        } catch (IOException | RuntimeException failure) {
            Collections.reverse(written);
            List<Path> failed = new ArrayList<>();
            for (Path file : written) {
                try {
                    check(file, replacements.get(file));
                    byte[] previous = originals.get(file);
                    if (previous == null) Files.delete(file);
                    else AtlasManifest.writeAtomic(file, previous);
                } catch (IOException | RuntimeException ex) {
                    failed.add(file);
                    failure.addSuppressed(ex);
                }
            }
            if (!failed.isEmpty()) throw new IOException(failure.getMessage() + "    以下文件未能自动恢复  " + failed, failure);
            throw failure;
        }
    }
}

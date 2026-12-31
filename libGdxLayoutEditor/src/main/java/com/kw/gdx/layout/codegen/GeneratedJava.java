package com.kw.gdx.layout.codegen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;

/** 业务类只允许新建。绑定类更新前核对上次生成的内容，手写文件和改动过的副本均保留。 */
public final class GeneratedJava {
    private static final String HEADER = "// Layout Studio binding v1 ";
    private GeneratedJava() {}

    private static String digest(String source) {
        try {
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    public static void save(Path file, String className, String source, String layout, boolean binding) throws IOException {
        if (!file.getFileName().toString().equals(className + ".java"))
            throw new IOException("文件名应为 " + className + ".java");
        String prefix = HEADER + digest(layout) + " ";
        String next = binding ? prefix + digest(source) + "\n" + source : source;
        byte[] original = null;
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            if (!binding || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("已有业务文件，请另选目录或复制所需代码");
            original = Files.readAllBytes(file);
            String previous = new String(original, StandardCharsets.UTF_8).replace("\r\n", "\n");
            int end = previous.indexOf('\n');
            if (end < 0 || !previous.substring(0, end).equals(prefix + digest(previous.substring(end + 1))))
                throw new IOException("文件含手写修改或来自其他布局，已保留原文件");
            if (previous.equals(next)) return;
        }
        Path temp = Files.createTempFile(file.toAbsolutePath().getParent(), ".binding-", ".tmp");
        try {
            Files.write(temp, next.getBytes(StandardCharsets.UTF_8));
            if (original == null) Files.move(temp, file);
            else {
                if (!Arrays.equals(original, Files.readAllBytes(file))) throw new IOException("文件已变化，请重新检查");
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } finally { Files.deleteIfExists(temp); }
    }
}

package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Keep paths in the live document relative to the initial resource base, including after Save As.
 */
final class LayoutFile {
    private final LayoutDocument doc;
    private final Path base;
    Path path;
    private byte[] last;
    private boolean rootedOnDisk;

    LayoutFile(LayoutDocument doc, Path base) {
        this.doc = doc;
        this.base = base.toAbsolutePath().normalize();
        path = doc.file;
        last = doc.source;
        rootedOnDisk = "assets".equals(doc.json.getString("ResourceRoot", ""));
    }

    boolean externalChange() throws IOException {
        return path != null && (!Files.isRegularFile(path) || !Arrays.equals(last, Files.readAllBytes(path)));
    }

    void move(Path target, boolean dirty) throws IOException {
        Path source = path;
        Path out = target.toAbsolutePath().normalize();
        if (source == null || externalChange())
            throw new IOException("源文件已在外部更改，请重新打开");
        if (Files.exists(out, LinkOption.NOFOLLOW_LINKS))
            throw new FileAlreadyExistsException(out.toString());
        Path assets = LayoutDocument.assetRoot(source.getParent());
        if (!dirty && rootedOnDisk && assets != null && assets.equals(LayoutDocument.assetRoot(out.getParent()))) {
            Files.move(source, out);
        } else {
            // Publish the validated copy before removing the original. Do not overwrite concurrent changes.
            LayoutFile copy = new LayoutFile(doc, base);
            copy.save(out, false);
            if (externalChange()) throw new IOException("源文件已变化，已保留两份布局");
            Files.delete(source);
            last = copy.last;
            rootedOnDisk = copy.rootedOnDisk;
        }
        path = out;
    }

    private String relative(Path directory, String value) {
        if (value.isEmpty()) return value;
        Path relative = directory.relativize(base.resolve(value.replace('\\', '/')).normalize());
        if (directory.equals(LayoutDocument.assetRoot(directory)) && relative.startsWith(".."))
            throw new IllegalArgumentException("资源位于 assets 目录之外    " + value);
        return relative.toString().replace('\\', '/');
    }

    private void resources(Node node, JsonValue data, Path directory, JsonValue used, Set<String> known) {
        for (String field : LayoutDocument.RESOURCE_FIELDS) {
            JsonValue file = data.get(field);
            if (file == null || !file.isObject()) continue;
            String key = file.getString("Plist", "").isEmpty() ? "Path" : "Plist";
            String original = file.getString(key, "");
            if (original.isEmpty()) continue;
            String name = relative(directory, original);
            file.get(key).set(name);
            if ((node.inserted || (field.equals("LabelBMFontFile_CNB") && !original.equals(node.originalFont))) && known.add(name))
                used.addChild(new JsonValue(name));
        }
        JsonValue children = data.get("Children");
        int i = 0;
        if (children != null) for (JsonValue child : children)
            resources(node.children.get(i++), child, directory, used, known);
    }

    byte[] encode(Path directory) {
        return encode(directory, false);
    }

    private byte[] encode(Path directory, boolean rooted) {
        JsonValue copy = new JsonReader().parse(doc.json.toJson(OutputType.json));
        copy.remove("ResourceRoot");
        if (rooted) copy.addChild("ResourceRoot", new JsonValue("assets"));
        JsonValue content = copy.get("Content").get("Content");
        if (!content.has("UsedResources"))
            content.addChild("UsedResources", new JsonValue(JsonValue.ValueType.array));
        JsonValue used = content.get("UsedResources");
        Set<String> known = new HashSet<>();
        for (JsonValue item : used) {
            String name = relative(directory, item.asString());
            item.set(name);
            known.add(name);
        }
        resources(doc.root, content.get("ObjectData"), directory, used, known);
        return (copy.prettyPrint(OutputType.json, 0) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    void save(Path target, boolean replace) throws IOException {
        Path out = target.toAbsolutePath().normalize();
        Path dir = out.getParent();
        Path assets = out.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")
                ? LayoutDocument.assetRoot(dir) : null;
        byte[] bytes = assets == null ? encode(dir) : encode(assets, true);
        Path tmp = Files.createTempFile(dir, ".layout-", ".tmp");
        try {
            Files.write(tmp, bytes);
            LayoutDocument.read(tmp);
            if (!replace) Files.move(tmp, out);
            else {
                try {
                    Files.move(tmp, out, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            path = out;
            last = bytes;
            rootedOnDisk = assets != null;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}

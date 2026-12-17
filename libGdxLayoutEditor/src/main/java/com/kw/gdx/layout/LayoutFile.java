package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Keep paths in the live document relative to the initial resource base, including after Save As. */
final class LayoutFile {
    private final LayoutDocument doc;
    private final Path base;
    private byte[] last;
    Path path;

    LayoutFile(LayoutDocument doc,Path base) {
        this.doc=doc;
        this.base=base.toAbsolutePath().normalize();
        path=doc.file;
        last=doc.source;
    }

    boolean externalChange() throws IOException {
        return path!=null && (!Files.isRegularFile(path) || !Arrays.equals(last,Files.readAllBytes(path)));
    }

    private String relative(Path directory,String value) {
        if (directory.equals(base) || value.isEmpty()) return value;
        return directory.relativize(base.resolve(value).normalize()).toString().replace('\\','/');
    }

    private void resources(Node node,JsonValue data,Path directory,JsonValue used,Set<String> known) {
        for (String field : new String[]{"FileData","LabelBMFontFile_CNB","FontResource","ImageFileData"}) {
            JsonValue file=data.get(field);
            if (file==null || !file.isObject()) continue;
            String key=file.getString("Plist","").isEmpty() ? "Path" : "Plist";
            String original=file.getString(key,"");
            if (original.isEmpty()) continue;
            String name=relative(directory,original);
            file.get(key).set(name);
            if ((node.inserted || (field.equals("LabelBMFontFile_CNB") && !original.equals(node.originalFont))) && known.add(name)) used.addChild(new JsonValue(name));
        }
        JsonValue children=data.get("Children");
        int i=0;
        if (children!=null) for (JsonValue child:children) resources(node.children.get(i++),child,directory,used,known);
    }

    byte[] encode(Path directory) {
        JsonValue copy=new JsonReader().parse(doc.json.toJson(OutputType.json));
        JsonValue content=copy.get("Content").get("Content");
        if (!content.has("UsedResources")) content.addChild("UsedResources",new JsonValue(JsonValue.ValueType.array));
        JsonValue used=content.get("UsedResources");
        Set<String> known=new HashSet<>();
        for (JsonValue item:used) {
            String name=relative(directory,item.asString());
            item.set(name);
            known.add(name);
        }
        resources(doc.root,content.get("ObjectData"),directory,used,known);
        return (copy.prettyPrint(OutputType.json, 0)+"\n").getBytes(StandardCharsets.UTF_8);
    }

    void save(Path target,boolean replace) throws IOException {
        Path out=target.toAbsolutePath().normalize();
        Path dir=out.getParent();
        byte[] bytes=encode(dir);
        Path tmp=Files.createTempFile(dir,".layout-",".tmp");
        try {
            Files.write(tmp,bytes);
            LayoutDocument.read(tmp);
            if (!replace) Files.move(tmp,out);
            else {
                try { Files.move(tmp,out,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp,out,StandardCopyOption.REPLACE_EXISTING);
                }
            }
            path=out;
            last=bytes;
        } finally { Files.deleteIfExists(tmp); }
    }
}

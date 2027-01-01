package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.Pose;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Original Cocos fields plus a tree that can be traversed without Swing, Gdx.app or OpenGL.
 */
public final class LayoutDocument {
    public static final String[] RESOURCE_FIELDS = {"FileData", "LabelBMFontFile_CNB", "FontResource", "ImageFileData",
            "ProgressBarData", "BackGroundData", "BallNormalData", "DisableBackFileData", "DisabledFileData",
            "LabelAtlasFileImage_CNB", "NodeDisableFileData", "NodeNormalFileData", "NormalBackFileData",
            "NormalFileData", "PressedBackFileData", "PressedFileData", "TextureFile"};

    public Path file;
    public final JsonValue json;
    public final Node root;
    public float width, height;
    public byte[] source;
    public final Set<String> originalResources = new HashSet<>();

    // 图集的 Path 是子图名，只有 Plist 参与路径转换和资源复制。
    public static void resourcePaths(JsonValue data, Consumer<JsonValue> visit) {
        for (String field : RESOURCE_FIELDS) {
            JsonValue file = data.get(field);
            if (file == null || !file.isObject()) continue;
            String key = file.getString("Plist", "").isEmpty() ? "Path" : "Plist";
            if (!file.getString(key, "").isEmpty()) visit.accept(file.get(key));
        }
        JsonValue children = data.get("Children");
        if (children != null) for (JsonValue child : children) resourcePaths(child, visit);
    }

    public LayoutDocument(Path file, JsonValue json) {
        this.file = file;
        this.json = json;
        JsonValue content = json.get("Content");
        if (content != null) {
            content = content.get("Content");
        }
        if (content == null || !content.has("ObjectData")) {
            throw new IllegalArgumentException("找不到 Cocos 的 Content.Content.ObjectData");
        }
        root = new Node(content.get("ObjectData"), null);
        if (content.has("UsedResources"))
            resourcePaths(root.data, item -> originalResources.add(item.asString().replace('\\', '/')));
        JsonValue size = root.data.get("Size");
        width = size == null ? 0 : size.getFloat("X", 0);
        height = size == null ? 0 : size.getFloat("Y", 0);
        if (!(width > 0 && height > 0)) {
            throw new IllegalArgumentException("布局根节点缺少有效尺寸");
        }
    }

    /** 根节点 Size 被修改（属性面板编辑或撤销 / 重做）后同步布局画布尺寸。 */
    public boolean syncSize() {
        JsonValue size = root.data.get("Size");
        float w = size == null ? 0 : size.getFloat("X", 0);
        float h = size == null ? 0 : size.getFloat("Y", 0);
        if (w == width && h == height) return false;
        width = w;
        height = h;
        return true;
    }

    public static LayoutDocument read(Path file) throws IOException {
        return read(file, false);
    }

    /** 资源批处理可跳过混放的普通配置 JSON，布局数据损坏仍应报错。 */
    public static LayoutDocument read(Path file, boolean skipConfig) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        String text = new String(bytes, StandardCharsets.UTF_8);
        JsonValue json = new JsonReader().parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
        if (skipConfig && json != null) {
            JsonValue outer = json.get("Content");
            JsonValue inner = outer == null ? null : outer.get("Content");
            if (inner == null || !inner.has("ObjectData")) return null;
        }
        LayoutDocument doc = new LayoutDocument(file.toAbsolutePath().normalize(), json);
        doc.source = bytes;
        return doc;
    }

    public static Path assetRoot(Path directory) {
        for (Path p = directory; p != null && p.getFileName() != null; p = p.getParent()) {
            if ("assets".equalsIgnoreCase(p.getFileName().toString())) {
                return p;
            }
        }
        return null;
    }

    //默认大小
    public static LayoutDocument blank() {
        return blank(1080, 1920);
    }

    public static LayoutDocument blank(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("画布宽高必须大于零");
        return new LayoutDocument(null, new JsonReader().parse(
                "{Version:\"3.10.0.0\",Name:Layout,Content:{Content:{UsedResources:[],AnimationList:[]," +
                        "Animation:{Duration:0,Speed:1,Timelines:[],ctype:TimelineActionData},ObjectData:{ctype:SingleNodeObjectData,Name:Root,Size:{X:" + width + ",Y:" + height + "}}}}}"));
    }

    //删除孩子,加入新孩子
    public static void children(Node parent, List<Node> children) {
        parent.data.remove("Children");
        JsonValue list = new JsonValue(JsonValue.ValueType.array);
        parent.data.addChild("Children", list);
        parent.nodes.clear();
        for (Node n : children) {
            list.addChild(n.data);
            n.parent = parent;
            parent.nodes.add(n);
        }
    }

    private static JsonValue pair(String a, float x, String b, float y) {
        JsonValue pair = new JsonValue(JsonValue.ValueType.object);
        pair.addChild(a, Pose.number(x));
        pair.addChild(b, Pose.number(y));
        return pair;
    }

    public Path resourceBase() {
        return resourceBase(null);
    }

    /** ResourceRoot 是寻址方式。标准工程优先使用 assets，独立资源工程使用打开的项目根目录。 */
    public Path resourceBase(Path projectRoot) {
        Path directory = file.getParent();
        if (!"assets".equals(json.getString("ResourceRoot", ""))) return directory;
        Path assets = assetRoot(directory);
        if (assets != null) return assets;
        if (projectRoot != null) {
            Path root = projectRoot.toAbsolutePath().normalize();
            if (directory.startsWith(root)) return root;
        }
        // 直接打开单个 JSON 时尚无项目索引。用文件里的相对路径探测，不递归扫描磁盘。
        Set<Path> probes = new LinkedHashSet<>();
        Consumer<JsonValue> add = item -> {
            if (probes.size() >= 16 || !item.isString() || item.asString().isEmpty()) return;
            Path ref = directory.getFileSystem().getPath(item.asString().replace('\\', '/')).normalize();
            if (ref.getRoot() == null && !ref.startsWith("..")) probes.add(ref);
        };
        resourcePaths(root.data, add);
        JsonValue used = json.get("Content").get("Content").get("UsedResources");
        if (used != null) for (JsonValue item : used) add.accept(item);
        Path best = directory;
        int matches = 0;
        for (Path dir = directory; dir != null && dir.getParent() != null && matches < probes.size(); dir = dir.getParent()) {
            int count = 0;
            for (Path ref : probes) if (Files.isRegularFile(dir.resolve(ref))) count++;
            if (count > matches) {
                best = dir;
                matches = count;
            }
        }
        return best;
    }

    public Node insert(Node parent, String name, String path, String atlas, float x, float y, float w, float h) {
        boolean font =
                path != null
                        && path.toLowerCase(java.util.Locale.ROOT).endsWith(".fnt");
        JsonValue child = new JsonValue(JsonValue.ValueType.object);
        child.addChild("Name", new JsonValue(name));
        child.addChild("ctype", new JsonValue(path == null ? "SingleNodeObjectData" : font ? "TextBMFontObjectData" : "SpriteObjectData"));
        if (path != null) {
            JsonValue file = new JsonValue(JsonValue.ValueType.object);
            file.addChild("Type", new JsonValue(atlas.isEmpty() ? "Normal" : "PlistSubImage"));
            file.addChild("Path", new JsonValue(path));
            file.addChild("Plist", new JsonValue(atlas));
            child.addChild(font ? "LabelBMFontFile_CNB" : "FileData", file);
            if (font) child.addChild("LabelText", new JsonValue("123"));
        }
        child.addChild("Position", pair("X", x, "Y", y));
        child.addChild("Size", pair("X", w, "Y", h));
        child.addChild("AnchorPoint", pair("ScaleX", .5f, "ScaleY", .5f));
        if (!parent.data.has("Children"))
            parent.data.addChild("Children", new JsonValue(JsonValue.ValueType.array));
        parent.data.get("Children").addChild(child);
        int z = 0;
        for (Node sibling : parent.children) z = Math.max(z, sibling.data.getInt("ZOrder", 0));
        child.addChild("ZOrder", new JsonValue(z));
        Node node = new Node(child, parent);
        parent.nodes.add(node);
        return node;
    }

    public void detach(Node node) {
        Node parent = node.parent;
        int index = parent.nodes.indexOf(node);
        parent.nodes.remove(index);
        parent.data.get("Children").remove(index);
    }

    public void attach(Node node) {
        node.parent.nodes.add(node);
        node.parent.data.get("Children").addChild(node.data);
    }

    public static final class Node {
        public final JsonValue data;
        public final String type;
        public final String originalName;
        private final List<Node> nodes = new ArrayList<>();
        public final List<Node> children = Collections.unmodifiableList(nodes);
        public String name;
        public Node parent;

        private Node(JsonValue data, Node parent) {
            this.data = data;
            this.parent = parent;
            type = data.getString("ctype", "");
            originalName = name = data.getString("Name", "");
            JsonValue list = data.get("Children");
            if (list != null) for (JsonValue child : list) nodes.add(new Node(child, this));
        }

        public String kind() {
            switch (type) {
                case "SingleNodeObjectData":
                case "PanelObjectData":
                    return "Group";
                case "SpriteObjectData":
                case "ImageViewObjectData":
                    return data.getBoolean("Scale9Enable", false) ? "NinePatch" : "Image";
                case "TextBMFontObjectData":
                    return "BitmapFont";
                default:
                    return type.replace("ObjectData", "");
            }
        }

        public String resource() {
            JsonValue f = data.get("FileData");
            if (f == null) f = data.get("LabelBMFontFile_CNB");
            if (f == null) return "";
            String atlas = f.getString("Plist", "");
            return (atlas.isEmpty() ? "" : atlas + "  /  ") + f.getString("Path", "");
        }

        @Override
        public String toString() {
            return name.isEmpty() ? kind() : name;
        }
    }
}

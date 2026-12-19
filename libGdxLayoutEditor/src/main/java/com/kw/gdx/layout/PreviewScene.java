package com.kw.gdx.layout;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.kw.gdx.layout.LayoutDocument.Node;
import com.ui.ManagerUIEditor;
import com.ui.plist.PlistAtlas;

import net.mwplay.cocostudio.ui.model.FileData;
import net.mwplay.cocostudio.ui.model.ObjectData;

import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * All GL resources belong to one preview. Never look up game singletons or depend on the game's cwd.
 */
final class PreviewScene implements Disposable {
    final LayoutDocument doc;
    final Path base;
    final Map<Node, Actor> actors = new IdentityHashMap<>();
    final Map<Actor, Node> nodes = new IdentityHashMap<>();
    final Set<String> warnings = new LinkedHashSet<>();
    private final Map<Path, Disposable> assets = new HashMap<>();
    private final Set<Disposable> extras = Collections.newSetFromMap(new IdentityHashMap<Disposable, Boolean>());
    Group root;

    PreviewScene(LayoutDocument doc, Path base) {
        this.doc = doc;
        this.base = base;
    }

    void create() {
        //如果没有cocos文件,就创建一个Root
        if (doc.file == null) {
            root = new Group();
            root.setSize(doc.width, doc.height);
            bind(doc.root, root);
        } else {
            Loader loader = new Loader();
            root = loader.createGroup();
            if (root == null) {
                throw new IllegalArgumentException("没有可显示的根节点");
            }
        }
        root.setPosition(0, 0);
    }

    //节点加入到map中存储
    private void bind(Node node, Actor actor) {
        actors.put(node, actor);
        nodes.put(actor, node);
    }


    private TextureRegion region(Path path, String name) {
        //格式化
        Path key = path.normalize();
        FileHandle file = new FileHandle(key.toFile());
        Disposable loaded = assets.get(key);
        if (loaded == null) {
            if (name == null) {
                loaded = new Texture(file);
            } else if (file.extension().equalsIgnoreCase("plist")) {
                loaded = new PlistAtlas(file);
            } else {
                loaded = new TextureAtlas(file);
            }
            assets.put(key, loaded);
        }
        if (loaded instanceof Texture) {
            return new TextureRegion((Texture) loaded);
        }
        TextureAtlas.AtlasRegion found =
                loaded instanceof PlistAtlas ?
                        ((PlistAtlas) loaded).findRegion(name)
                        : ((TextureAtlas) loaded).findRegion(name);
        if (found == null) {
            throw new IllegalArgumentException("合图中缺少 " + name);
        }
        return new TextureAtlas.AtlasRegion(found);
    }

    BitmapFont font(Path file) {
        BitmapFont font = (BitmapFont) assets.computeIfAbsent(file.normalize(), p -> new BitmapFont(new FileHandle(p.toFile())));
        font.setUseIntegerPositions(false);
        font.getData().ascent = 0;
        font.getData().capHeight = font.getData().lineHeight;
        return font;
    }

    TextureRegion imageRegion(Node node) {
        com.badlogic.gdx.utils.JsonValue f = node.data.get("FileData");
        if (f == null) throw new IllegalArgumentException("图片没有资源路径");
        String atlas = f.getString("Plist", "");
        String path = f.getString("Path", "");
        return region(base.resolve(atlas.isEmpty() ? path : atlas), atlas.isEmpty() ? null : path.replace(".png", ""));
    }

    /** 按资源库条目加载纹理：独立图片直接加载，合图子图加载合图并查找区域。 */
    TextureRegion textureRegion(AssetIndex.Art art) {
        if (art == null) throw new IllegalArgumentException("请选择纹理资源");
        if (art.region == null) {
            String lower = art.file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")))
                throw new IllegalArgumentException("请选择图片或合图子图");
            return region(art.file, null);
        }
        return region(art.file, art.region);
    }

    Node insert(Node selected, AssetIndex.Art art, Float x, Float y) {
        Node parent = selected;
        while (parent != null && (!(actors.get(parent) instanceof Group) || !"Group".equals(parent.kind())))
            parent = parent.parent;
        if (parent == null) parent = doc.root;
        Group group = (Group) actors.get(parent);
        Actor actor;
        String name = "Group", path = null, atlas = "";
        if (art == null) {
            actor = new Group();
            actor.setSize(240, 160);
        } else if (art.font()) {
            BitmapFont font = font(art.file);
            Label label = new Label("123", new Label.LabelStyle(font, com.badlogic.gdx.graphics.Color.WHITE));
            label.setAlignment(Align.center);
            label.setSize(Math.max(100, label.getPrefWidth()), Math.max(font.getLineHeight(), label.getPrefHeight()));
            actor = label;
            name = "Label";
            path = base.relativize(art.file).toString().replace('\\', '/');
        } else {
            TextureRegion region = region(art.file, art.region);
            actor = region instanceof TextureAtlas.AtlasRegion ?
                    new Image(new TextureAtlas.AtlasSprite((TextureAtlas.AtlasRegion) region)) : new Image(region);
            String relative = base.relativize(art.file).toString().replace('\\', '/');
            if (art.region != null) atlas = relative;
            path = art.region == null ? relative : art.region + ".png";
            name = art.title().replaceFirst("^.*/", "").replaceFirst("(?i)\\.(png|jpg)$", "");
        }
        float cx = x == null ? group.getWidth() / 2 : x;
        float cy = y == null ? group.getHeight() / 2 : y;
        if (x != null) {
            com.badlogic.gdx.math.Vector2 local = group.stageToLocalCoordinates(new com.badlogic.gdx.math.Vector2(x, y));
            cx = local.x;
            cy = local.y;
        }
        String unique = name;
        for (int i = 2; root.findActor(unique) != null; i++) unique = name + i;
        actor.setName(unique);
        actor.setOrigin(actor.getWidth() / 2, actor.getHeight() / 2);
        cx = Pose.hundredths(cx).floatValue();
        cy = Pose.hundredths(cy).floatValue();
        actor.setPosition(cx - actor.getOriginX(), cy - actor.getOriginY());
        group.addActor(actor);
        Node node = doc.insert(parent, unique, path, atlas, cx, cy, actor.getWidth(), actor.getHeight());
        bind(node, actor);
        return node;
    }

    Node instantiate(Path file, Node parent) throws java.io.IOException {
        LayoutDocument copy = Prefab.load(file, doc, base, parent);
        Node node = copy.root.children.get(0);
        String json = copy.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
        FileHandle memory = new FileHandle(file.toFile()) {
            @Override
            public String readString(String charset) {
                return json;
            }
        };
        Group wrapper;
        try {
            wrapper = new Loader(memory, copy).createGroup();
        } catch (RuntimeException ex) {
            Prefab.walk(copy.root, n -> nodes.remove(actors.remove(n)));
            throw ex;
        }
        actors.remove(copy.root);
        nodes.remove(wrapper);
        Actor actor = actors.get(node);
        actor.remove();
        node.parent = parent;
        // The wrapper only serves as a parser input. The inserted subtree belongs to the live document.
        if (!parent.data.has("Children"))
            parent.data.addChild("Children", new com.badlogic.gdx.utils.JsonValue(
                    com.badlogic.gdx.utils.JsonValue.ValueType.array));
        doc.attach(node);
        ((Group) actors.get(parent)).addActor(actor);
        return node;
    }

    @Override
    public void dispose() {
        for (Disposable d : assets.values()) d.dispose();
        for (Disposable d : extras) d.dispose();
        assets.clear();
        extras.clear();
    }

    private final class Loader extends ManagerUIEditor {
        private final Map<ObjectData, Node> source = new IdentityHashMap<>();

        Loader() {
            this(new FileHandle(doc.file.toFile()), doc);
        }

        Loader(FileHandle file, LayoutDocument sourceDoc) {
            super(file);
            map(getExport1().Content.Content.ObjectData, sourceDoc.root);
        }

        private void map(ObjectData widget, Node node) {
            source.put(widget, node);
            if (widget.Children != null)
                for (int i = 0; i < widget.Children.size(); i++)
                    map(widget.Children.get(i), node.children.get(i));
        }

        @Override
        public Actor parseWidget(Group parent, ObjectData widget) {
            Node node = source.get(widget);
            Actor actor;
            try {
                actor = super.parseWidget(parent, widget);
            } catch (RuntimeException e) {
                if (!"TextBMFontObjectData".equals(widget.ctype)) throw e;
                warnings.add(widget.Name + "  " + node.resource() + "  " + e.getMessage());
                actor = new Image();
                actor.setName(widget.Name);
                actor.setSize(widget.Size.X, widget.Size.Y);
                if (widget.AnchorPoint != null)
                    actor.setOrigin(widget.AnchorPoint.ScaleX * widget.Size.X, widget.AnchorPoint.ScaleY * widget.Size.Y);
                if (widget.Position != null)
                    actor.setPosition(widget.Position.X - actor.getOriginX(), widget.Position.Y - actor.getOriginY());
            }
            if (actor == null) throw new IllegalArgumentException("暂不支持 " + widget.ctype);
            if (actor instanceof Table && !((Table) actor).isTransform() &&
                    (actor.getRotation() % 360 != 0 || actor.getScaleX() != 1 || actor.getScaleY() != 1)) {
                ((Table) actor).setTransform(true);
            }
            bind(node, actor);
            // CCPanel creates a private solid-color texture for its Table background.
            if (actor instanceof Table && ((Table) actor).getBackground() instanceof TextureRegionDrawable) {
                TextureRegionDrawable bg = (TextureRegionDrawable) ((Table) actor).getBackground();
                extras.add(bg.getRegion().getTexture());
            }
            return actor;
        }

        @Override
        public TextureRegion findTextureRegion(ObjectData widget, FileData f) {
            if (f == null || f.Path == null || f.Path.isEmpty()) return null;
            boolean single = f.Plist == null || f.Plist.isEmpty();
            Path path = base.resolve(single ? f.Path : f.Plist).normalize();
            if (!java.nio.file.Files.isRegularFile(path))
                throw new IllegalArgumentException("文件不存在  " + path);
            return region(path, single ? null : f.Path.replace(".png", ""));
        }

        @Override
        public Drawable findDrawable(ObjectData widget, FileData f) {
            try {
                return super.findDrawable(widget, f);
            } catch (RuntimeException e) {
                warnings.add(widget.Name + "  " + (f == null ? "" : f.Path) + "  " + e.getMessage());
                return null;
            }
        }

        @Override
        public BitmapFont findBitmapFont(FileData f) {
            Path file = base.resolve(f.Path).normalize();
            return font(file);
        }
    }
}
